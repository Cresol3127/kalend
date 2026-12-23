package de.cresol.calendula

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

class LinuxNotificationsTest {
    @TempDir
    lateinit var tempDir: Path

    private val alert =
        ReminderAlert(
            key = "event-42-2026-12-22",
            eventId = "event-42",
            title = "Meeting \"Q&A\" <tag> & <b>\nSecond line",
            body = "Line one\r\nLine two — 'quoted' \"literal \$HOME\" and \u0000end",
            date = LocalDate.of(2026, 12, 22),
        )

    @Test
    fun `delivers notification with actions and dispatches action callbacks`() {
        val server =
            MockNotificationDbusServer(
                tempDir,
                capabilities = listOf("actions", "body"),
                signalActions = listOf("default", "unrelated", "snooze", "dismiss"),
            )
        val client = clientFor(server)
        val latch = CountDownLatch(3)
        val opened = AtomicBoolean(false)
        val snoozed = AtomicBoolean(false)
        val dismissed = AtomicBoolean(false)
        var delivered = false
        try {
            delivered =
                runBlocking {
                    client.deliver(
                        alert = alert,
                        onOpen = {
                            opened.set(true)
                            latch.countDown()
                        },
                        onSnooze = {
                            snoozed.set(true)
                            latch.countDown()
                        },
                        onDismiss = {
                            dismissed.set(true)
                            latch.countDown()
                        },
                    )
                }
            assertTrue(latch.await(3, TimeUnit.SECONDS))
        } finally {
            client.close()
            server.close()
        }

        assertTrue(delivered)
        assertTrue(opened.get())
        assertTrue(snoozed.get())
        assertTrue(dismissed.get())
        val matchRule = server.addMatchRules.single()
        assertTrue(matchRule.contains("sender='org.freedesktop.Notifications'"))
        assertTrue(matchRule.contains("interface='org.freedesktop.Notifications'"))
        val call = server.notifyCalls.single()
        assertEquals("Calendula", call.appName)
        assertEquals(alert.title, call.summary)
        assertEquals(alert.body.replace("\u0000", ""), call.body)
        assertEquals(
            listOf("default", "Open", "snooze", "Snooze", "dismiss", "Dismiss"),
            call.actions,
        )
    }

    @Test
    fun `omits actions when daemon reports no action capability`() {
        val server =
            MockNotificationDbusServer(
                tempDir,
                capabilities = listOf("body", "icon-static"),
            )
        val client = clientFor(server)
        var delivered = false
        try {
            delivered =
                runBlocking {
                    client.deliver(alert, onOpen = {}, onSnooze = {}, onDismiss = {})
                }
        } finally {
            client.close()
            server.close()
        }

        assertTrue(delivered)
        assertEquals(emptyList<String>(), server.notifyCalls.single().actions)
    }

    @Test
    fun `retries without actions when daemon rejects action list`() {
        val server =
            MockNotificationDbusServer(
                tempDir,
                capabilities = listOf("actions", "body"),
                rejectActionsOnce = true,
            )
        val client = clientFor(server)
        var delivered = false
        try {
            delivered =
                runBlocking {
                    client.deliver(alert, onOpen = {}, onSnooze = {}, onDismiss = {})
                }
        } finally {
            client.close()
            server.close()
        }

        assertTrue(delivered)
        assertEquals(2, server.notifyCalls.size)
        assertTrue(server.notifyCalls[0].actions.isNotEmpty())
        assertEquals(emptyList<String>(), server.notifyCalls[1].actions)
    }

    @Test
    fun `replaces previous notification for same alert key`() {
        val server =
            MockNotificationDbusServer(
                tempDir,
                capabilities = listOf("actions"),
                notificationId = 77,
            )
        val client = clientFor(server)
        var delivered = false
        try {
            delivered =
                runBlocking {
                    val first = client.deliver(alert, onOpen = {}, onSnooze = {}, onDismiss = {})
                    val second = client.deliver(alert, onOpen = {}, onSnooze = {}, onDismiss = {})
                    first && second
                }
        } finally {
            client.close()
            server.close()
        }

        assertTrue(delivered)
        assertEquals(2, server.notifyCalls.size)
        assertEquals(0, server.notifyCalls[0].replacesId)
        assertEquals(77, server.notifyCalls[1].replacesId)
    }

    @Test
    fun `returns false when notification daemon rejects delivery`() {
        val server =
            MockNotificationDbusServer(
                tempDir,
                capabilities = listOf("body"),
                notifyError = "org.freedesktop.DBus.Error.ServiceUnknown",
            )
        val client = clientFor(server)
        var delivered = true
        try {
            delivered =
                runBlocking {
                    client.deliver(alert, onOpen = {}, onSnooze = {}, onDismiss = {})
                }
        } finally {
            client.close()
            server.close()
        }

        assertFalse(delivered)
        assertEquals(1, server.notifyCalls.size)
    }

    @Test
    fun `returns false without a usable session bus`() {
        val noAddress = LinuxNotifications(busAddress = null, requestTimeoutMillis = 250)
        try {
            assertFalse(runBlocking { noAddress.deliver(alert, {}, {}, {}) })
        } finally {
            noAddress.close()
        }

        val missingSocket =
            LinuxNotifications(
                busAddress = "unix:path=${tempDir.resolve("missing.sock")}",
                requestTimeoutMillis = 250,
            )
        try {
            assertFalse(runBlocking { missingSocket.deliver(alert, {}, {}, {}) })
        } finally {
            missingSocket.close()
        }

        val unsupported =
            LinuxNotifications(
                busAddress = "tcp:host=127.0.0.1,port=1234",
                requestTimeoutMillis = 250,
            )
        try {
            assertFalse(runBlocking { unsupported.deliver(alert, {}, {}, {}) })
        } finally {
            unsupported.close()
        }
    }

    @Test
    fun `escapes markup and strips nul when body-markup is supported`() {
        val markupAlert =
            ReminderAlert(
                key = "event-markup",
                eventId = "event-markup",
                title = "A & B <tag> \"quoted\"",
                body = "x\u0000y & <z>",
                date = LocalDate.of(2026, 12, 22),
            )
        val server =
            MockNotificationDbusServer(
                tempDir,
                capabilities = listOf("actions", "body", "body-markup"),
            )
        val client = clientFor(server)
        var delivered = false
        try {
            delivered = runBlocking { client.deliver(markupAlert, {}, {}, {}) }
        } finally {
            client.close()
            server.close()
        }

        assertTrue(delivered)
        val call = server.notifyCalls.single()
        assertEquals("A &amp; B &lt;tag&gt; \"quoted\"", call.summary)
        assertEquals("xy &amp; &lt;z&gt;", call.body)
    }

    @Test
    fun `delivers strings of varied lengths without trailing alignment bytes`() {
        val lengths = listOf(0, 1, 4, 5, 17, 31)
        val server =
            MockNotificationDbusServer(
                tempDir,
                capabilities = listOf("body"),
            )
        val client = clientFor(server)
        var delivered = true
        try {
            delivered =
                runBlocking {
                    lengths.all { length ->
                        val payload = (0 until length).joinToString("") { (it % 10).toString() }
                        val varied =
                            ReminderAlert(
                                key = "event-$length",
                                eventId = "event-$length",
                                title = "T$payload",
                                body = "B$payload",
                                date = LocalDate.of(2026, 12, 22),
                            )
                        client.deliver(varied, {}, {}, {})
                    }
                }
        } finally {
            client.close()
            server.close()
        }

        assertTrue(delivered)
        assertEquals(lengths.size, server.notifyCalls.size)
        server.notifyCalls.forEachIndexed { index, call ->
            val payload = (0 until lengths[index]).joinToString("") { (it % 10).toString() }
            assertEquals("T$payload", call.summary)
            assertEquals("B$payload", call.body)
        }
    }

    private fun clientFor(server: MockNotificationDbusServer): LinuxNotifications =
        LinuxNotifications(
            busAddress = "unix:path=${server.socketPath}",
            requestTimeoutMillis = 2_000,
        )

    internal data class NotifyCall(
        val appName: String,
        val replacesId: Int,
        val icon: String,
        val summary: String,
        val body: String,
        val actions: List<String>,
    )

    private inner class MockNotificationDbusServer(
        dir: Path,
        private val capabilities: List<String> = listOf("actions", "body"),
        private val rejectActionsOnce: Boolean = false,
        private val notifyError: String? = null,
        private val signalActions: List<String> = emptyList(),
        private val notificationId: Int = 42,
    ) : AutoCloseable {
        val socketPath: Path = dir.resolve("notify-bus-${UUID.randomUUID()}.sock")
        val addMatchRules = CopyOnWriteArrayList<String>()
        val notifyCalls = CopyOnWriteArrayList<NotifyCall>()

        private val listener =
            ServerSocketChannel.open(StandardProtocolFamily.UNIX).apply {
                bind(UnixDomainSocketAddress.of(socketPath))
            }
        private val failure = AtomicReference<Throwable?>(null)
        private val done = CountDownLatch(1)

        @Volatile
        private var closing = false

        init {
            thread(isDaemon = true) { serve() }
        }

        private fun serve() {
            try {
                listener.use { server ->
                    server.accept().use { client ->
                        val input = Channels.newInputStream(client)
                        val output = Channels.newOutputStream(client)
                        check(input.read() == 0) { "Expected D-Bus nul byte" }
                        readAsciiLine(input)
                        output.write("OK 1234567890abcdef\r\n".toByteArray(StandardCharsets.US_ASCII))
                        output.flush()
                        readAsciiLine(input)

                        var nextSerial = 100
                        var rejectedActions = false
                        while (true) {
                            val message =
                                try {
                                    DbusWire.readMessage(input)
                                } catch (_: EOFException) {
                                    break
                                } catch (e: IOException) {
                                    if (closing) break else throw e
                                }
                            when {
                                message.type == DbusWire.TYPE_METHOD_CALL &&
                                    message.member == "Hello" -> {
                                    sendReply(
                                        output,
                                        nextSerial++,
                                        message.serial,
                                        "s",
                                        DbusWire.encodeSingleString(":1.42"),
                                    )
                                }
                                message.member == "AddMatch" -> {
                                    addMatchRules += DbusWire.decodeSingleString(message.body)
                                    sendReply(output, nextSerial++, message.serial)
                                }
                                message.member == "GetCapabilities" -> {
                                    sendReply(
                                        output,
                                        nextSerial++,
                                        message.serial,
                                        "as",
                                        encodeStringArray(capabilities),
                                    )
                                }
                                message.member == "Notify" -> {
                                    val call = decodeNotify(message.body)
                                    notifyCalls += call
                                    when {
                                        notifyError != null -> {
                                            sendError(
                                                output,
                                                nextSerial++,
                                                message.serial,
                                                notifyError,
                                            )
                                        }
                                        rejectActionsOnce &&
                                            !rejectedActions &&
                                            call.actions.isNotEmpty() -> {
                                            rejectedActions = true
                                            sendError(
                                                output,
                                                nextSerial++,
                                                message.serial,
                                                "org.freedesktop.DBus.Error.NotSupported",
                                            )
                                        }
                                        else -> {
                                            sendReply(
                                                output,
                                                nextSerial++,
                                                message.serial,
                                                "u",
                                                encodeUInt32(notificationId),
                                            )
                                            signalActions.forEach { action ->
                                                sendSignal(
                                                    output,
                                                    nextSerial++,
                                                    "ActionInvoked",
                                                    "us",
                                                    encodeActionInvoked(notificationId, action),
                                                )
                                            }
                                        }
                                    }
                                }
                                message.member == "CloseNotification" -> {
                                    sendReply(output, nextSerial++, message.serial)
                                }
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                if (!closing) failure.compareAndSet(null, t)
            } finally {
                done.countDown()
            }
        }

        override fun close() {
            closing = true
            runCatching { listener.close() }
            check(done.await(3, TimeUnit.SECONDS)) { "Mock D-Bus server did not stop" }
            failure.get()?.let { throw it }
        }
    }

    private fun decodeNotify(body: ByteArray): NotifyCall {
        val reader = TestReader(body)
        val appName = reader.readString()
        val replacesId = reader.readUInt32()
        val icon = reader.readString()
        val summary = reader.readString()
        val text = reader.readString()
        val actions = reader.readStringArray()
        assertEquals(0, reader.readUInt32(), "expected empty hints dictionary")
        reader.align(8)
        assertEquals(-1, reader.readUInt32(), "expected default expiry")
        assertEquals(body.size, reader.position, "unexpected trailing D-Bus body bytes")
        return NotifyCall(appName, replacesId, icon, summary, text, actions)
    }

    private class TestReader(
        private val bytes: ByteArray,
    ) {
        var position = 0
            private set

        fun align(boundary: Int) {
            val remainder = position % boundary
            if (remainder != 0) position += boundary - remainder
        }

        fun readUInt32(): Int {
            align(4)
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
            val value = String(bytes, position, length, StandardCharsets.UTF_8)
            position += length + 1
            return value
        }

        fun readStringArray(): List<String> {
            val byteLength = readUInt32()
            val end = position + byteLength
            val values = mutableListOf<String>()
            while (position < end) values += readString()
            assertEquals(end, position)
            return values
        }
    }

    private fun encodeUInt32(value: Int): ByteArray =
        ByteBuffer
            .allocate(4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(value)
            .array()

    private fun encodeStringArray(values: List<String>): ByteArray {
        val elements = ByteArrayOutputStream()
        values.forEach { writeString(elements, it) }
        val bytes = elements.toByteArray()
        val out = ByteArrayOutputStream()
        writeUInt32(out, bytes.size)
        out.write(bytes)
        return out.toByteArray()
    }

    private fun encodeActionInvoked(
        id: Int,
        action: String,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        writeUInt32(out, id)
        writeString(out, action)
        return out.toByteArray()
    }

    private fun sendReply(
        output: java.io.OutputStream,
        serial: Int,
        replySerial: Int,
        signature: String = "",
        body: ByteArray = ByteArray(0),
    ) {
        val fields = ByteArrayOutputStream()
        writeUIntField(fields, 5, replySerial)
        if (signature.isNotEmpty()) writeSignatureField(fields, 8, signature)
        output.write(frame(DbusWire.TYPE_METHOD_RETURN, serial, fields.toByteArray(), body))
        output.flush()
    }

    private fun sendError(
        output: java.io.OutputStream,
        serial: Int,
        replySerial: Int,
        errorName: String,
    ) {
        val fields = ByteArrayOutputStream()
        writeStringField(fields, 4, "s", errorName)
        writeUIntField(fields, 5, replySerial)
        output.write(frame(DbusWire.TYPE_ERROR, serial, fields.toByteArray(), ByteArray(0)))
        output.flush()
    }

    private fun sendSignal(
        output: java.io.OutputStream,
        serial: Int,
        member: String,
        signature: String,
        body: ByteArray,
    ) {
        val fields = ByteArrayOutputStream()
        writeStringField(fields, 1, "o", "/org/freedesktop/Notifications")
        writeStringField(fields, 2, "s", "org.freedesktop.Notifications")
        writeStringField(fields, 3, "s", member)
        writeSignatureField(fields, 8, signature)
        output.write(frame(DbusWire.TYPE_SIGNAL, serial, fields.toByteArray(), body))
        output.flush()
    }

    private fun frame(
        type: Int,
        serial: Int,
        fields: ByteArray,
        body: ByteArray,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write('l'.code)
        out.write(type)
        out.write(0)
        out.write(1)
        writeUInt32(out, body.size)
        writeUInt32(out, serial)
        writeUInt32(out, fields.size)
        out.write(fields)
        align(out, 8)
        out.write(body)
        return out.toByteArray()
    }

    private fun writeUIntField(
        out: ByteArrayOutputStream,
        code: Int,
        value: Int,
    ) {
        align(out, 8)
        out.write(code)
        out.write(1)
        out.write('u'.code)
        out.write(0)
        writeUInt32(out, value)
    }

    private fun writeStringField(
        out: ByteArrayOutputStream,
        code: Int,
        signature: String,
        value: String,
    ) {
        align(out, 8)
        out.write(code)
        out.write(1)
        out.write(signature[0].code)
        out.write(0)
        writeString(out, value)
    }

    private fun writeSignatureField(
        out: ByteArrayOutputStream,
        code: Int,
        signature: String,
    ) {
        align(out, 8)
        out.write(code)
        out.write(1)
        out.write('g'.code)
        out.write(0)
        val bytes = signature.toByteArray(StandardCharsets.US_ASCII)
        out.write(bytes.size)
        out.write(bytes)
        out.write(0)
    }

    private fun writeString(
        out: ByteArrayOutputStream,
        value: String,
    ) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        writeUInt32(out, bytes.size)
        out.write(bytes)
        out.write(0)
    }

    private fun writeUInt32(
        out: ByteArrayOutputStream,
        value: Int,
    ) {
        align(out, 4)
        out.write(
            ByteBuffer
                .allocate(4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(value)
                .array(),
        )
    }

    private fun align(
        out: ByteArrayOutputStream,
        boundary: Int,
    ) {
        val remainder = out.size() % boundary
        if (remainder != 0) repeat(boundary - remainder) { out.write(0) }
    }

    private fun readAsciiLine(input: java.io.InputStream): String {
        val out = ByteArrayOutputStream()
        while (true) {
            val value = input.read()
            if (value < 0 || value == '\n'.code) break
            if (value != '\r'.code) out.write(value)
        }
        return out.toString(StandardCharsets.US_ASCII)
    }
}
