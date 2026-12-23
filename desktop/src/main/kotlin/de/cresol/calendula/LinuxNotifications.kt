package de.cresol.calendula

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Sends desktop reminders through `org.freedesktop.Notifications` over the
 * session D-Bus Unix socket. All user content is encoded as length-prefixed
 * UTF-8 D-Bus strings (no command line or shell involved).
 *
 * Action callbacks are invoked on the connection's background reader thread.
 */
internal class LinuxNotifications(
    private val busAddress: String? = defaultSessionBusAddress(),
    private val appName: String = "Calendula",
    private val requestTimeoutMillis: Long = 3_000L,
) : AutoCloseable {
    private val ioMutex = Mutex()
    private val connectionLock = Any()
    private var connection: LinuxNotificationsConnection? = null
    private val activeLock = Any()
    private val active = mutableMapOf<Int, ActiveNotification>()
    private val byKey = mutableMapOf<String, Int>()
    private val earlyActions = ArrayDeque<Pair<Int, String>>()

    @Volatile
    private var closed = false

    suspend fun deliver(
        alert: ReminderAlert,
        onOpen: () -> Unit,
        onSnooze: () -> Unit,
        onDismiss: () -> Unit,
    ): Boolean {
        if (closed) return false
        return withContext(Dispatchers.IO) {
            ioMutex.withLock {
                if (closed) return@withLock false
                deliverLocked(alert, onOpen, onSnooze, onDismiss)
            }
        }
    }

    private fun deliverLocked(
        alert: ReminderAlert,
        onOpen: () -> Unit,
        onSnooze: () -> Unit,
        onDismiss: () -> Unit,
    ): Boolean {
        val callbacks = NotificationCallbacks(onOpen, onSnooze, onDismiss)
        for (attempt in 0 until 2) {
            if (closed) return false
            val conn = ensureConnection() ?: return false
            try {
                val capabilities =
                    try {
                        conn.getCapabilities()
                    } catch (_: LinuxNotificationsDbusException) {
                        null
                    }
                val allowActions = capabilities == null || "actions" in capabilities
                val supportsMarkup = capabilities?.contains("body-markup") == true
                val safeSummary = sanitizeNotificationText(alert.title, supportsMarkup)
                val safeBody = sanitizeNotificationText(alert.body, supportsMarkup)
                val safeAppName = sanitizeNotificationText(appName, markup = false)
                val replacesId = synchronized(activeLock) { byKey[alert.key] } ?: 0
                val actions = if (allowActions) NOTIFICATION_ACTIONS else emptyList()
                val id =
                    try {
                        conn.notify(safeAppName, safeSummary, safeBody, replacesId, actions)
                    } catch (e: LinuxNotificationsDbusException) {
                        if (actions.isNotEmpty()) {
                            conn.notify(safeAppName, safeSummary, safeBody, replacesId, emptyList())
                        } else {
                            throw e
                        }
                    }
                registerNotification(alert.key, id, callbacks)
                return true
            } catch (_: LinuxNotificationsDbusException) {
                return false
            } catch (_: IOException) {
                dropConnection(conn)
                if (attempt == 1) return false
            } catch (_: Exception) {
                dropConnection(conn)
                return false
            }
        }
        return false
    }

    private fun ensureConnection(): LinuxNotificationsConnection? {
        synchronized(connectionLock) {
            if (closed) return null
            connection?.let { return it }
            val address = busAddress?.takeIf(String::isNotBlank) ?: return null
            val created =
                try {
                    LinuxNotificationsConnection(
                        busAddress = address,
                        requestTimeoutMillis = requestTimeoutMillis,
                        onAction = ::handleAction,
                        onNotificationClosed = ::handleNotificationClosed,
                        onLost = ::handleConnectionLost,
                    )
                } catch (_: Exception) {
                    null
                } ?: return null
            connection = created
            return created
        }
    }

    private fun dropConnection(conn: LinuxNotificationsConnection) {
        synchronized(connectionLock) {
            if (connection === conn) connection = null
        }
        runCatching { conn.close() }
        synchronized(activeLock) {
            active.clear()
            byKey.clear()
            earlyActions.clear()
        }
    }

    private fun handleConnectionLost(conn: LinuxNotificationsConnection) {
        synchronized(connectionLock) {
            if (connection === conn) connection = null
        }
        synchronized(activeLock) {
            active.clear()
            byKey.clear()
            earlyActions.clear()
        }
    }

    private fun registerNotification(
        key: String,
        id: Int,
        callbacks: NotificationCallbacks,
    ) {
        val replay = mutableListOf<String>()
        synchronized(activeLock) {
            val previous = byKey[key]
            if (previous != null && previous != id) active.remove(previous)
            active[id] = ActiveNotification(key, callbacks)
            byKey[key] = id
            val iterator = earlyActions.iterator()
            while (iterator.hasNext()) {
                val (actionId, action) = iterator.next()
                if (actionId == id) {
                    replay += action
                    iterator.remove()
                }
            }
        }
        replay.forEach { invokeAction(callbacks, it) }
    }

    private fun handleAction(
        id: Int,
        action: String,
    ) {
        if (action !in HANDLED_ACTIONS) return
        var callbacks: NotificationCallbacks? = null
        synchronized(activeLock) {
            val entry = active[id]
            if (entry != null) {
                callbacks = entry.callbacks
            } else if (earlyActions.size < 32) {
                earlyActions.addLast(id to action)
            }
        }
        callbacks?.let { invokeAction(it, action) }
    }

    private fun invokeAction(
        callbacks: NotificationCallbacks,
        action: String,
    ) {
        runCatching {
            when (action) {
                "default", "open" -> callbacks.onOpen()
                "snooze" -> callbacks.onSnooze()
                "dismiss" -> callbacks.onDismiss()
            }
        }
    }

    private fun handleNotificationClosed(id: Int) {
        synchronized(activeLock) {
            val entry = active.remove(id) ?: return
            if (byKey[entry.key] == id) byKey.remove(entry.key)
        }
    }

    override fun close() {
        closed = true
        val conn =
            synchronized(connectionLock) {
                val current = connection
                connection = null
                current
            }
        runCatching { conn?.close() }
        synchronized(activeLock) {
            active.clear()
            byKey.clear()
            earlyActions.clear()
        }
    }

    private data class ActiveNotification(
        val key: String,
        val callbacks: NotificationCallbacks,
    )

    private class NotificationCallbacks(
        val onOpen: () -> Unit,
        val onSnooze: () -> Unit,
        val onDismiss: () -> Unit,
    )

    private companion object {
        val NOTIFICATION_ACTIONS =
            listOf(
                "default",
                "Open",
                "snooze",
                "Snooze",
                "dismiss",
                "Dismiss",
            )
        val HANDLED_ACTIONS = setOf("default", "open", "snooze", "dismiss")
    }
}

private fun sanitizeNotificationText(
    value: String,
    markup: Boolean,
): String {
    val withoutNul = value.replace("\u0000", "")
    if (!markup) return withoutNul
    return withoutNul
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}

private fun defaultSessionBusAddress(): String? {
    val configured = System.getenv("DBUS_SESSION_BUS_ADDRESS")?.trim()
    if (!configured.isNullOrEmpty()) return configured
    val runtimeDir = System.getenv("XDG_RUNTIME_DIR")?.trim()
    if (!runtimeDir.isNullOrEmpty()) {
        val socket = Path.of(runtimeDir, "bus")
        if (Files.exists(socket)) return "unix:path=$socket"
    }
    return null
}

private class LinuxNotificationsDbusException(
    val errorName: String?,
) : IOException("D-Bus error ${errorName ?: "unknown"}")

private class LinuxNotificationsConnection(
    busAddress: String,
    private val requestTimeoutMillis: Long,
    private val onAction: (Int, String) -> Unit,
    private val onNotificationClosed: (Int) -> Unit,
    private val onLost: (LinuxNotificationsConnection) -> Unit,
) : AutoCloseable {
    private val channel: SocketChannel
    private val input: InputStream
    private val writeLock = Any()
    private val nextSerial = AtomicInteger(1)
    private val pending = ConcurrentHashMap<Int, CompletableFuture<DbusMessage>>()
    private var readerThread: Thread? = null

    @Volatile
    private var closed = false

    init {
        val socketPath =
            XdgFilePortal.parseUnixBusPath(busAddress)
                ?: throw IOException("Unsupported or missing D-Bus session address: $busAddress")
        val opened = SocketChannel.open(UnixDomainSocketAddress.of(socketPath))
        channel = opened
        input = ChannelInputStream(opened)
        try {
            authenticate()
            val reader =
                Thread({ readLoop() }, "calendula-notifications-dbus").apply {
                    isDaemon = true
                    start()
                }
            readerThread = reader
            call(
                destination = "org.freedesktop.DBus",
                path = "/org/freedesktop/DBus",
                iface = "org.freedesktop.DBus",
                member = "Hello",
                signature = "",
                body = ByteArray(0),
            )
            call(
                destination = "org.freedesktop.DBus",
                path = "/org/freedesktop/DBus",
                iface = "org.freedesktop.DBus",
                member = "AddMatch",
                signature = "s",
                body =
                    DbusWire.encodeSingleString(
                        "type='signal',sender='org.freedesktop.Notifications'," +
                            "interface='org.freedesktop.Notifications'," +
                            "path='/org/freedesktop/Notifications'",
                    ),
            )
        } catch (t: Throwable) {
            runCatching { close() }
            throw t
        }
    }

    fun getCapabilities(): List<String> {
        val reply =
            call(
                destination = DESTINATION,
                path = OBJECT_PATH,
                iface = INTERFACE,
                member = "GetCapabilities",
                signature = "",
                body = ByteArray(0),
            )
        return LinuxNotificationsWire.decodeStringArray(reply.body)
    }

    fun notify(
        appName: String,
        summary: String,
        bodyText: String,
        replacesId: Int,
        actions: List<String>,
    ): Int {
        val body =
            LinuxNotificationsWire.encodeNotifyBody(
                appName = appName,
                replacesId = replacesId,
                summary = summary,
                bodyText = bodyText,
                actions = actions,
            )
        val reply =
            call(
                destination = DESTINATION,
                path = OBJECT_PATH,
                iface = INTERFACE,
                member = "Notify",
                signature = "susssasa{sv}i",
                body = body,
            )
        return LinuxNotificationsWire.decodeUInt32(reply.body)
    }

    private fun call(
        destination: String,
        path: String,
        iface: String,
        member: String,
        signature: String,
        body: ByteArray,
    ): DbusMessage {
        if (closed) throw IOException("D-Bus connection is closed")
        val serial = nextSerial.getAndUpdate { if (it >= Int.MAX_VALUE) 1 else it + 1 }
        val future = CompletableFuture<DbusMessage>()
        pending[serial] = future
        try {
            val encoded =
                DbusWire.encodeMethodCall(
                    serial = serial,
                    destination = destination,
                    path = path,
                    iface = iface,
                    member = member,
                    signature = signature,
                    body = body,
                )
            writeFully(encoded)
            val message = future.get(requestTimeoutMillis, TimeUnit.MILLISECONDS)
            if (message.type == DbusWire.TYPE_ERROR) {
                throw LinuxNotificationsDbusException(message.errorName)
            }
            if (message.type != DbusWire.TYPE_METHOD_RETURN) {
                throw IOException("Unexpected D-Bus reply type ${message.type}")
            }
            return message
        } catch (e: TimeoutException) {
            throw IOException("Timed out waiting for the notification daemon", e)
        } catch (e: ExecutionException) {
            val cause = e.cause
            if (cause is IOException) throw cause
            throw IOException("D-Bus read failed", cause)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IOException("Interrupted while waiting for D-Bus", e)
        } finally {
            pending.remove(serial)
        }
    }

    private fun authenticate() {
        val uid = resolveUid().toString()
        val hexUid =
            uid
                .toByteArray(StandardCharsets.US_ASCII)
                .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        writeFully(byteArrayOf(0) + "AUTH EXTERNAL $hexUid\r\n".toByteArray(StandardCharsets.US_ASCII))
        val response = readAsciiLine()
        if (!response.startsWith("OK ")) throw IOException("D-Bus authentication failed")
        writeFully("BEGIN\r\n".toByteArray(StandardCharsets.US_ASCII))
    }

    private fun writeFully(bytes: ByteArray) {
        val buffer = ByteBuffer.wrap(bytes)
        synchronized(writeLock) {
            if (closed) throw IOException("D-Bus connection is closed")
            while (buffer.hasRemaining()) {
                val written = channel.write(buffer)
                if (written < 0) throw IOException("D-Bus write failed")
            }
        }
    }

    private fun resolveUid(): Int =
        runCatching {
            val value = Files.getAttribute(Path.of("/proc/self"), "unix:uid")
            (value as? Number)?.toInt()
        }.getOrNull() ?: 1000

    private fun readAsciiLine(): String {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val value = input.read()
            if (value < 0) throw EOFException("Unexpected EOF during D-Bus authentication")
            if (value == '\n'.code) break
            if (value != '\r'.code) buffer.write(value)
        }
        return buffer.toString(StandardCharsets.US_ASCII)
    }

    private fun readLoop() {
        try {
            while (!closed) {
                val message = DbusWire.readMessage(input)
                val replySerial = message.replySerial
                if (replySerial != null) {
                    pending.remove(replySerial)?.complete(message)
                } else if (message.type == DbusWire.TYPE_SIGNAL) {
                    dispatchSignal(message)
                }
            }
        } catch (_: Throwable) {
            // Closing the socket or the daemon going away ends the reader.
        } finally {
            val expectedClose = closed
            closed = true
            val lost = IOException("D-Bus connection closed")
            pending.values.forEach { it.completeExceptionally(lost) }
            pending.clear()
            runCatching { channel.close() }
            if (!expectedClose) runCatching { onLost(this) }
        }
    }

    private fun dispatchSignal(message: DbusMessage) {
        if (message.iface != INTERFACE) return
        if (message.path != null && message.path != OBJECT_PATH) return
        runCatching {
            val body = LinuxNotificationsWire.Reader(message.body)
            when (message.member) {
                "ActionInvoked" -> {
                    val id = body.readUInt32()
                    val action = body.readString()
                    onAction(id, action)
                }
                "NotificationClosed" -> {
                    val id = body.readUInt32()
                    onNotificationClosed(id)
                }
            }
        }
    }

    override fun close() {
        closed = true
        runCatching { channel.close() }
        readerThread?.interrupt()
    }

    private companion object {
        const val DESTINATION = "org.freedesktop.Notifications"
        const val OBJECT_PATH = "/org/freedesktop/Notifications"
        const val INTERFACE = "org.freedesktop.Notifications"
    }
}

private class ChannelInputStream(
    private val channel: SocketChannel,
) : InputStream() {
    override fun read(): Int {
        val one = ByteBuffer.allocate(1)
        while (true) {
            val count = channel.read(one)
            if (count < 0) return -1
            if (count == 1) return one.array()[0].toInt() and 0xFF
        }
    }

    override fun read(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (length == 0) return 0
        if (offset < 0 || length < 0 || offset + length > bytes.size) {
            throw IndexOutOfBoundsException()
        }
        val buffer = ByteBuffer.wrap(bytes, offset, length)
        while (true) {
            val count = channel.read(buffer)
            if (count < 0) return -1
            if (count > 0) return count
        }
    }
}

internal object LinuxNotificationsWire {
    fun encodeNotifyBody(
        appName: String,
        replacesId: Int,
        summary: String,
        bodyText: String,
        actions: List<String>,
    ): ByteArray {
        val body = Writer()
        body.writeString(appName)
        body.writeUInt32(replacesId)
        body.writeString("")
        body.writeString(summary)
        body.writeString(bodyText)
        body.writeStringArray(actions)
        body.writeUInt32(0) // empty hints dictionary
        body.align(8)
        body.writeUInt32(-1) // server default expiry
        return body.toByteArray()
    }

    fun decodeUInt32(body: ByteArray): Int = Reader(body).readUInt32()

    fun decodeStringArray(body: ByteArray): List<String> = Reader(body).readStringArray()

    internal class Reader(
        private val bytes: ByteArray,
    ) {
        private var position = 0

        fun align(boundary: Int) {
            val remainder = position % boundary
            if (remainder != 0) position += boundary - remainder
        }

        fun readUInt32(): Int {
            align(4)
            require(position + 4 <= bytes.size) { "Truncated D-Bus uint32" }
            val value =
                (bytes[position].toInt() and 0xFF) or
                    ((bytes[position + 1].toInt() and 0xFF) shl 8) or
                    ((bytes[position + 2].toInt() and 0xFF) shl 16) or
                    ((bytes[position + 3].toInt() and 0xFF) shl 24)
            position += 4
            return value
        }

        fun readString(): String {
            val length = readUInt32()
            require(length >= 0 && position + length < bytes.size) { "Truncated D-Bus string" }
            val value = String(bytes, position, length, StandardCharsets.UTF_8)
            position += length + 1
            return value
        }

        fun readStringArray(): List<String> {
            val byteLength = readUInt32()
            require(byteLength >= 0 && position + byteLength <= bytes.size) { "Truncated D-Bus array" }
            val end = position + byteLength
            val values = mutableListOf<String>()
            while (position < end) values += readString()
            require(position == end) { "Malformed D-Bus string array" }
            return values
        }
    }

    private class Writer {
        private val out = ByteArrayOutputStream()

        fun align(boundary: Int) {
            val remainder = out.size() % boundary
            if (remainder != 0) repeat(boundary - remainder) { out.write(0) }
        }

        fun writeUInt32(value: Int) {
            align(4)
            repeat(4) { shift -> out.write((value ushr (shift * 8)) and 0xFF) }
        }

        fun writeString(value: String) {
            val encoded = value.toByteArray(StandardCharsets.UTF_8)
            writeUInt32(encoded.size)
            out.write(encoded)
            out.write(0)
        }

        fun writeStringArray(values: List<String>) {
            val elements = Writer()
            values.forEach(elements::writeString)
            val bytes = elements.toByteArray()
            writeUInt32(bytes.size)
            out.write(bytes)
        }

        fun toByteArray(): ByteArray = out.toByteArray()
    }
}
