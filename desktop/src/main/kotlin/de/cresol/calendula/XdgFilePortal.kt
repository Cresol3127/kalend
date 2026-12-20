package de.cresol.calendula

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.net.URI
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.util.UUID

/**
 * Native Linux file dialogs via `org.freedesktop.portal.FileChooser`
 * (`SaveFile`, `OpenFile`) over the session D-Bus Unix domain socket. Keeping
 * one D-Bus connection open until `Request.Response` guarantees the portal
 * delivers the selected URI without needing external CLI dependencies.
 */
internal object XdgFilePortal {
    fun saveFile(
        title: String,
        suggestedFileName: String,
        initialDirectory: Path = Path.of(System.getProperty("user.home")),
        busAddress: String? = System.getenv("DBUS_SESSION_BUS_ADDRESS"),
    ): Path? =
        requestFile(
            title = title,
            initialDirectory = initialDirectory,
            busAddress = busAddress,
            member = "SaveFile",
        ) { token ->
            DbusWire.encodeSaveFileBody(
                parentWindow = "",
                title = title,
                token = token,
                suggestedFileName = suggestedFileName,
                initialDirectory = initialDirectory,
            )
        }

    fun openFile(
        title: String,
        initialDirectory: Path = Path.of(System.getProperty("user.home")),
        busAddress: String? = System.getenv("DBUS_SESSION_BUS_ADDRESS"),
    ): Path? =
        requestFile(
            title = title,
            initialDirectory = initialDirectory,
            busAddress = busAddress,
            member = "OpenFile",
        ) { token ->
            DbusWire.encodeOpenFileBody(
                parentWindow = "",
                title = title,
                token = token,
                initialDirectory = initialDirectory,
                directory = false,
            )
        }

    fun chooseFolder(
        title: String,
        initialDirectory: Path = Path.of(System.getProperty("user.home")),
        busAddress: String? = System.getenv("DBUS_SESSION_BUS_ADDRESS"),
    ): Path? =
        requestFile(
            title = title,
            initialDirectory = initialDirectory,
            busAddress = busAddress,
            member = "OpenFile",
        ) { token ->
            DbusWire.encodeOpenFileBody(
                parentWindow = "",
                title = title,
                token = token,
                initialDirectory = initialDirectory,
                directory = true,
            )
        }

    private fun requestFile(
        title: String,
        initialDirectory: Path,
        busAddress: String?,
        member: String,
        encodeBody: (token: String) -> ByteArray,
    ): Path? {
        val socketPath = parseUnixBusPath(busAddress) ?: return null
        val uidBytes = resolveUidAsciiBytes()
        val channel = SocketChannel.open(UnixDomainSocketAddress.of(socketPath))
        return channel.use { sock ->
            val input = Channels.newInputStream(sock)
            val output = Channels.newOutputStream(sock)

            // D-Bus SASL EXTERNAL authentication.
            val hexUid = uidBytes.joinToString("") { "%02x".format(it) }
            output.write(byteArrayOf(0))
            output.write("AUTH EXTERNAL $hexUid\r\n".toByteArray(StandardCharsets.US_ASCII))
            output.flush()
            val authLine = readAsciiLine(input)
            if (!authLine.startsWith("OK ")) {
                throw IllegalStateException("D-Bus SASL auth failed: $authLine")
            }
            output.write("BEGIN\r\n".toByteArray(StandardCharsets.US_ASCII))
            output.flush()

            var nextSerial = 1

            // 1. Hello() -> obtain our unique bus name.
            val helloSerial = nextSerial++
            sendMessage(
                output,
                DbusWire.encodeMethodCall(
                    serial = helloSerial,
                    destination = "org.freedesktop.DBus",
                    path = "/org/freedesktop/DBus",
                    iface = "org.freedesktop.DBus",
                    member = "Hello",
                    signature = "",
                    body = ByteArray(0),
                ),
            )
            val helloReply = awaitMethodReturn(input, helloSerial)
            val uniqueName = DbusWire.decodeSingleString(helloReply.body)
            val senderSegment = uniqueName.removePrefix(":").replace('.', '_')
            val token = "calendula_${UUID.randomUUID().toString().replace("-", "")}"
            val expectedHandlePath = "/org/freedesktop/portal/desktop/request/$senderSegment/$token"

            // 2. Subscribe to Request.Response before calling the chooser to avoid races.
            val matchRule =
                "type='signal',interface='org.freedesktop.portal.Request',member='Response'"
            val matchSerial = nextSerial++
            sendMessage(
                output,
                DbusWire.encodeMethodCall(
                    serial = matchSerial,
                    destination = "org.freedesktop.DBus",
                    path = "/org/freedesktop/DBus",
                    iface = "org.freedesktop.DBus",
                    member = "AddMatch",
                    signature = "s",
                    body = DbusWire.encodeSingleString(matchRule),
                ),
            )
            awaitMethodReturn(input, matchSerial)

            // 3. Call org.freedesktop.portal.FileChooser.<member>.
            val callSerial = nextSerial++
            val callBody = encodeBody(token)
            sendMessage(
                output,
                DbusWire.encodeMethodCall(
                    serial = callSerial,
                    destination = "org.freedesktop.portal.Desktop",
                    path = "/org/freedesktop/portal/desktop",
                    iface = "org.freedesktop.portal.FileChooser",
                    member = member,
                    signature = "ssa{sv}",
                    body = callBody,
                ),
            )

            var handlePath = expectedHandlePath
            var gotMethodReturn = false
            while (true) {
                val message = DbusWire.readMessage(input)
                when {
                    message.type == DbusWire.TYPE_METHOD_RETURN && message.replySerial == callSerial -> {
                        handlePath = DbusWire.decodeSingleString(message.body)
                        gotMethodReturn = true
                    }
                    message.type == DbusWire.TYPE_ERROR && message.replySerial == callSerial -> {
                        throw IllegalStateException("Portal $member failed: ${message.errorName}")
                    }
                    message.type == DbusWire.TYPE_SIGNAL &&
                        message.iface == "org.freedesktop.portal.Request" &&
                        message.member == "Response" &&
                        (message.path == handlePath || (!gotMethodReturn && message.path == expectedHandlePath)) -> {
                        val (code, uris) = DbusWire.decodePortalResponse(message.body)
                        if (code != 0u) return@use null
                        val firstUri = uris.firstOrNull() ?: return@use null
                        return@use Path.of(URI.create(firstUri))
                    }
                }
            }
            @Suppress("UNREACHABLE_CODE")
            null
        }
    }

    internal fun parseUnixBusPath(busAddress: String?): Path? {
        val raw = busAddress?.trim()?.takeIf(String::isNotEmpty) ?: return null
        for (entry in raw.split(';')) {
            if (!entry.startsWith("unix:")) continue
            val params = entry.removePrefix("unix:").split(',')
            for (param in params) {
                if (param.startsWith("path=")) {
                    val path = param.removePrefix("path=").trim()
                    if (path.isNotEmpty()) return Path.of(path)
                }
            }
        }
        return null
    }

    private fun resolveUidAsciiBytes(): ByteArray {
        val uid =
            runCatching {
                val process = hostCommandProcessBuilder("id", "-u").start()
                process.inputStream
                    .bufferedReader()
                    .readText()
                    .trim()
            }.getOrNull()?.takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
                ?: "1000"
        return uid.toByteArray(StandardCharsets.US_ASCII)
    }

    private fun sendMessage(
        output: java.io.OutputStream,
        bytes: ByteArray,
    ) {
        output.write(bytes)
        output.flush()
    }

    private fun awaitMethodReturn(
        input: java.io.InputStream,
        serial: Int,
    ): DbusMessage {
        while (true) {
            val msg = DbusWire.readMessage(input)
            if (msg.replySerial == serial) {
                if (msg.type == DbusWire.TYPE_ERROR) {
                    throw IllegalStateException("D-Bus error ${msg.errorName}")
                }
                if (msg.type == DbusWire.TYPE_METHOD_RETURN) {
                    return msg
                }
            }
        }
    }

    private fun readAsciiLine(input: java.io.InputStream): String {
        val buf = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) throw EOFException("Unexpected EOF during D-Bus auth")
            if (b == '\n'.code) break
            if (b != '\r'.code) buf.write(b)
        }
        return buf.toString(StandardCharsets.US_ASCII)
    }
}

internal data class DbusMessage(
    val type: Int,
    val serial: Int,
    val replySerial: Int?,
    val path: String?,
    val iface: String?,
    val member: String?,
    val errorName: String?,
    val signature: String?,
    val body: ByteArray,
)

internal object DbusWire {
    const val TYPE_METHOD_CALL = 1
    const val TYPE_METHOD_RETURN = 2
    const val TYPE_ERROR = 3
    const val TYPE_SIGNAL = 4

    fun encodeMethodCall(
        serial: Int,
        destination: String,
        path: String,
        iface: String,
        member: String,
        signature: String,
        body: ByteArray,
    ): ByteArray {
        val fieldsWriter = DbusBuffer()
        fieldsWriter.writeHeaderField(1, "o", path)
        fieldsWriter.writeHeaderField(6, "s", destination)
        fieldsWriter.writeHeaderField(2, "s", iface)
        fieldsWriter.writeHeaderField(3, "s", member)
        if (signature.isNotEmpty()) {
            fieldsWriter.writeHeaderField(8, "g", signature)
        }
        val fieldsBytes = fieldsWriter.toByteArray()

        val msg = DbusBuffer()
        msg.writeByte('l'.code) // little-endian
        msg.writeByte(TYPE_METHOD_CALL)
        msg.writeByte(0) // flags
        msg.writeByte(1) // protocol version
        msg.writeUInt32(body.size)
        msg.writeUInt32(serial)
        msg.writeUInt32(fieldsBytes.size)
        msg.writeBytes(fieldsBytes)
        msg.align(8)
        msg.writeBytes(body)
        return msg.toByteArray()
    }

    fun encodeSingleString(value: String): ByteArray = DbusBuffer().apply { writeString(value) }.toByteArray()

    fun encodeSaveFileBody(
        parentWindow: String,
        title: String,
        token: String,
        suggestedFileName: String,
        initialDirectory: Path,
    ): ByteArray {
        val body = DbusBuffer()
        body.writeString(parentWindow)
        body.writeString(title)

        val dict = DbusBuffer()
        dict.writeDictStringVariant("handle_token", token)
        dict.writeDictStringVariant("current_name", suggestedFileName)
        dict.writeDictByteArrayVariant(
            "current_folder",
            initialDirectory.toAbsolutePath().toString().toByteArray(StandardCharsets.UTF_8) + 0.toByte(),
        )
        dict.writeDictBooleanVariant("modal", true)
        val dictBytes = dict.toByteArray()

        body.writeUInt32(dictBytes.size)
        body.align(8)
        body.writeBytes(dictBytes)
        return body.toByteArray()
    }

    fun encodeOpenFileBody(
        parentWindow: String,
        title: String,
        token: String,
        initialDirectory: Path,
        directory: Boolean,
    ): ByteArray {
        val body = DbusBuffer()
        body.writeString(parentWindow)
        body.writeString(title)

        val dict = DbusBuffer()
        dict.writeDictStringVariant("handle_token", token)
        dict.writeDictByteArrayVariant(
            "current_folder",
            initialDirectory.toAbsolutePath().toString().toByteArray(StandardCharsets.UTF_8) + 0.toByte(),
        )
        dict.writeDictBooleanVariant("modal", true)
        dict.writeDictBooleanVariant("multiple", false)
        dict.writeDictBooleanVariant("directory", directory)
        val dictBytes = dict.toByteArray()

        body.writeUInt32(dictBytes.size)
        body.align(8)
        body.writeBytes(dictBytes)
        return body.toByteArray()
    }

    fun decodeSingleString(body: ByteArray): String {
        val reader = DbusReader(body, ByteOrder.LITTLE_ENDIAN)
        return reader.readString()
    }

    fun decodePortalResponse(body: ByteArray): Pair<UInt, List<String>> {
        val reader = DbusReader(body, ByteOrder.LITTLE_ENDIAN)
        val code = reader.readUInt32().toUInt()
        val dictLen = reader.readUInt32()
        reader.align(8)
        val dictEnd = reader.position + dictLen
        var uris = emptyList<String>()
        while (reader.position < dictEnd) {
            reader.align(8)
            val key = reader.readString()
            val sig = reader.readSignature()
            if (key == "uris" && sig == "as") {
                val arrLen = reader.readUInt32()
                val arrEnd = reader.position + arrLen
                val list = mutableListOf<String>()
                while (reader.position < arrEnd) {
                    list += reader.readString()
                }
                uris = list
            } else {
                reader.skipVariantValue(sig)
            }
        }
        return code to uris
    }

    fun readMessage(input: java.io.InputStream): DbusMessage {
        val fixed = readFully(input, 16)
        val order =
            when (fixed[0].toInt().toChar()) {
                'l' -> ByteOrder.LITTLE_ENDIAN
                'B' -> ByteOrder.BIG_ENDIAN
                else -> error("Invalid D-Bus endian byte: ${fixed[0]}")
            }
        val fixedBuf = ByteBuffer.wrap(fixed).order(order)
        val type = fixed[1].toInt() and 0xFF
        val bodyLen = fixedBuf.getInt(4)
        val serial = fixedBuf.getInt(8)
        val fieldsLen = fixedBuf.getInt(12)
        val paddedHeaderLen = (16 + fieldsLen + 7) and 7.inv()
        val remainingHeader = paddedHeaderLen - 16
        val headerAndBody = readFully(input, remainingHeader + bodyLen)

        val fieldReader = DbusReader(headerAndBody.copyOfRange(0, fieldsLen), order)
        var replySerial: Int? = null
        var path: String? = null
        var iface: String? = null
        var member: String? = null
        var errorName: String? = null
        var signature: String? = null
        while (fieldReader.position < fieldsLen) {
            fieldReader.align(8)
            val code = fieldReader.readByte()
            val sig = fieldReader.readSignature()
            when (code) {
                1 -> path = fieldReader.readString()
                2 -> iface = fieldReader.readString()
                3 -> member = fieldReader.readString()
                4 -> errorName = fieldReader.readString()
                5 -> replySerial = fieldReader.readUInt32()
                8 -> signature = fieldReader.readSignature()
                else -> fieldReader.skipVariantValue(sig)
            }
        }
        val body = headerAndBody.copyOfRange(remainingHeader, remainingHeader + bodyLen)
        return DbusMessage(
            type = type,
            serial = serial,
            replySerial = replySerial,
            path = path,
            iface = iface,
            member = member,
            errorName = errorName,
            signature = signature,
            body = body,
        )
    }

    private fun readFully(
        input: java.io.InputStream,
        length: Int,
    ): ByteArray {
        val out = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(out, offset, length - offset)
            if (read < 0) throw EOFException("Unexpected EOF reading D-Bus frame")
            offset += read
        }
        return out
    }
}

private class DbusBuffer {
    private val out = ByteArrayOutputStream()

    fun align(boundary: Int) {
        val rem = out.size() % boundary
        if (rem != 0) {
            repeat(boundary - rem) { out.write(0) }
        }
    }

    fun writeByte(v: Int) {
        out.write(v and 0xFF)
    }

    fun writeBytes(bytes: ByteArray) {
        out.write(bytes)
    }

    fun writeUInt32(v: Int) {
        align(4)
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }

    fun writeString(value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        writeUInt32(bytes.size)
        out.write(bytes)
        out.write(0)
    }

    fun writeSignature(sig: String) {
        val bytes = sig.toByteArray(StandardCharsets.US_ASCII)
        writeByte(bytes.size)
        out.write(bytes)
        out.write(0)
    }

    fun writeHeaderField(
        code: Int,
        sig: String,
        value: String,
    ) {
        align(8)
        writeByte(code)
        writeSignature(sig)
        if (sig == "g") writeSignature(value) else writeString(value)
    }

    fun writeDictStringVariant(
        key: String,
        value: String,
    ) {
        align(8)
        writeString(key)
        writeSignature("s")
        writeString(value)
    }

    fun writeDictBooleanVariant(
        key: String,
        value: Boolean,
    ) {
        align(8)
        writeString(key)
        writeSignature("b")
        writeUInt32(if (value) 1 else 0)
    }

    fun writeDictByteArrayVariant(
        key: String,
        bytes: ByteArray,
    ) {
        align(8)
        writeString(key)
        writeSignature("ay")
        writeUInt32(bytes.size)
        writeBytes(bytes)
    }

    fun toByteArray(): ByteArray = out.toByteArray()
}

private class DbusReader(
    private val bytes: ByteArray,
    private val order: ByteOrder,
) {
    var position: Int = 0
        private set

    fun align(boundary: Int) {
        val rem = position % boundary
        if (rem != 0) position += (boundary - rem)
    }

    fun readByte(): Int = bytes[position++].toInt() and 0xFF

    fun readUInt32(): Int {
        align(4)
        val v = ByteBuffer.wrap(bytes, position, 4).order(order).int
        position += 4
        return v
    }

    fun readUInt64(): Long {
        align(8)
        val v = ByteBuffer.wrap(bytes, position, 8).order(order).long
        position += 8
        return v
    }

    fun readString(): String {
        val len = readUInt32()
        val str = String(bytes, position, len, StandardCharsets.UTF_8)
        position += len + 1
        return str
    }

    fun readSignature(): String {
        val len = readByte()
        val str = String(bytes, position, len, StandardCharsets.US_ASCII)
        position += len + 1
        return str
    }

    fun skipVariantValue(sig: String) {
        when (sig) {
            "y" -> readByte()
            "b", "u", "i" -> readUInt32()
            "n", "q" -> {
                align(2)
                position += 2
            }
            "x", "t", "d" -> readUInt64()
            "s", "o" -> readString()
            "g" -> readSignature()
            "h" -> readUInt32()
            else -> {
                if (sig.startsWith("a")) {
                    val len = readUInt32()
                    val elem = sig.drop(1)
                    if (elem.startsWith("{") || elem.startsWith("(")) align(8)
                    position += len
                } else {
                    position = bytes.size
                }
            }
        }
    }
}
