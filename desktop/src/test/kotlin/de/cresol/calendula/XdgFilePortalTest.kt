package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.concurrent.thread

class XdgFilePortalTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `parseUnixBusPath extracts unix path from session bus address`() {
        assertEquals(
            Path.of("/run/user/1000/bus"),
            XdgFilePortal.parseUnixBusPath("unix:path=/run/user/1000/bus"),
        )
        assertEquals(
            Path.of("/tmp/dbus-abc"),
            XdgFilePortal.parseUnixBusPath("tcp:host=127.0.0.1;unix:path=/tmp/dbus-abc,guid=123"),
        )
        assertNull(XdgFilePortal.parseUnixBusPath(null))
        assertNull(XdgFilePortal.parseUnixBusPath("tcp:host=127.0.0.1"))
    }

    @Test
    fun `encodeMethodCall and readMessage round trip header fields and body`() {
        val body =
            DbusWire.encodeSaveFileBody(
                parentWindow = "",
                title = "Export event (.ics)",
                token = "tok_123",
                suggestedFileName = "meeting.ics",
                initialDirectory = Path.of("/home/cresol"),
            )
        val wire =
            DbusWire.encodeMethodCall(
                serial = 7,
                destination = "org.freedesktop.portal.Desktop",
                path = "/org/freedesktop/portal/desktop",
                iface = "org.freedesktop.portal.FileChooser",
                member = "SaveFile",
                signature = "ssa{sv}",
                body = body,
            )

        val decoded = DbusWire.readMessage(ByteArrayInputStream(wire))
        assertEquals(DbusWire.TYPE_METHOD_CALL, decoded.type)
        assertEquals(7, decoded.serial)
        assertEquals("/org/freedesktop/portal/desktop", decoded.path)
        assertEquals("org.freedesktop.portal.FileChooser", decoded.iface)
        assertEquals("SaveFile", decoded.member)
        assertEquals("ssa{sv}", decoded.signature)
        assertEquals(body.size, decoded.body.size)
    }

    @Test
    fun `saveFile exchanges D-Bus frames and returns selected path`() {
        val socketPath = tempDir.resolve("dbus-test.sock")
        val expectedTarget = tempDir.resolve("Team dhRuVa Interview.ics")
        val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)
        server.bind(UnixDomainSocketAddress.of(socketPath))
        val serverThread =
            thread(isDaemon = true) {
                server.use { srv ->
                    srv.accept().use { client ->
                        val input = Channels.newInputStream(client)
                        val output = Channels.newOutputStream(client)
                        // Consume leading NUL + AUTH + BEGIN
                        assertEquals(0, input.read())
                        readLine(input) // AUTH EXTERNAL ...
                        output.write("OK 1234567890abcdef\r\n".toByteArray(StandardCharsets.US_ASCII))
                        output.flush()
                        readLine(input) // BEGIN

                        val hello = DbusWire.readMessage(input)
                        assertEquals("Hello", hello.member)
                        output.write(
                            encodeReply(
                                serial = 10,
                                replySerial = hello.serial,
                                signature = "s",
                                body = DbusWire.encodeSingleString(":1.42"),
                            ),
                        )
                        output.flush()

                        val addMatch = DbusWire.readMessage(input)
                        assertEquals("AddMatch", addMatch.member)
                        output.write(
                            encodeReply(
                                serial = 11,
                                replySerial = addMatch.serial,
                                signature = "",
                                body = ByteArray(0),
                            ),
                        )
                        output.flush()

                        val saveCall = DbusWire.readMessage(input)
                        assertEquals("SaveFile", saveCall.member)
                        val handlePath = "/org/freedesktop/portal/desktop/request/1_42/test_tok"
                        output.write(
                            encodeReply(
                                serial = 12,
                                replySerial = saveCall.serial,
                                signature = "o",
                                body = DbusWire.encodeSingleString(handlePath),
                            ),
                        )
                        output.flush()

                        output.write(
                            encodeSignal(
                                serial = 13,
                                path = handlePath,
                                iface = "org.freedesktop.portal.Request",
                                member = "Response",
                                signature = "ua{sv}",
                                body = encodePortalResponseBody(0, listOf(expectedTarget.toUri().toString())),
                            ),
                        )
                        output.flush()
                    }
                }
            }

        val chosen =
            XdgFilePortal.saveFile(
                title = "Export event (.ics)",
                suggestedFileName = "Team-dhRuVa-Interview.ics",
                initialDirectory = tempDir,
                busAddress = "unix:path=$socketPath",
            )
        serverThread.join(2000)

        assertEquals(expectedTarget, chosen)
    }

    @Test
    fun `open file and folder requests exchange D-Bus frames`() {
        val file = tempDir.resolve("backup.ics")
        val folder = tempDir.resolve("Backups")
        Files.createDirectories(folder)

        assertEquals(
            file,
            runPortalSelection(directory = false, expected = file),
        )
        assertEquals(
            folder,
            runPortalSelection(directory = true, expected = folder),
        )
    }

    @Test
    fun `open file bodies differ for files and folders`() {
        val fileBody =
            DbusWire.encodeOpenFileBody(
                parentWindow = "",
                title = "Choose",
                token = "tok",
                initialDirectory = tempDir,
                directory = false,
            )
        val folderBody =
            DbusWire.encodeOpenFileBody(
                parentWindow = "",
                title = "Choose",
                token = "tok",
                initialDirectory = tempDir,
                directory = true,
            )

        assertFalse(fileBody.contentEquals(folderBody))
    }

    private fun runPortalSelection(
        directory: Boolean,
        expected: Path,
    ): Path? {
        val socketPath = tempDir.resolve("dbus-${if (directory) "folder" else "file"}.sock")
        val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)
        server.bind(UnixDomainSocketAddress.of(socketPath))
        val serverThread =
            thread(isDaemon = true) {
                server.use { srv ->
                    srv.accept().use { client ->
                        val input = Channels.newInputStream(client)
                        val output = Channels.newOutputStream(client)
                        assertEquals(0, input.read())
                        readLine(input)
                        output.write("OK 1234567890abcdef\r\n".toByteArray(StandardCharsets.US_ASCII))
                        output.flush()
                        readLine(input)

                        val hello = DbusWire.readMessage(input)
                        assertEquals("Hello", hello.member)
                        output.write(
                            encodeReply(
                                serial = 10,
                                replySerial = hello.serial,
                                signature = "s",
                                body = DbusWire.encodeSingleString(":1.42"),
                            ),
                        )
                        output.flush()

                        val addMatch = DbusWire.readMessage(input)
                        assertEquals("AddMatch", addMatch.member)
                        output.write(
                            encodeReply(
                                serial = 11,
                                replySerial = addMatch.serial,
                                signature = "",
                                body = ByteArray(0),
                            ),
                        )
                        output.flush()

                        val openCall = DbusWire.readMessage(input)
                        assertEquals("OpenFile", openCall.member)
                        assertTrue(
                            String(openCall.body, StandardCharsets.ISO_8859_1).contains("directory"),
                        )
                        val handlePath = "/org/freedesktop/portal/desktop/request/1_42/test_tok"
                        output.write(
                            encodeReply(
                                serial = 12,
                                replySerial = openCall.serial,
                                signature = "o",
                                body = DbusWire.encodeSingleString(handlePath),
                            ),
                        )
                        output.flush()

                        output.write(
                            encodeSignal(
                                serial = 13,
                                path = handlePath,
                                iface = "org.freedesktop.portal.Request",
                                member = "Response",
                                signature = "ua{sv}",
                                body = encodePortalResponseBody(0, listOf(expected.toUri().toString())),
                            ),
                        )
                        output.flush()
                    }
                }
            }

        val chosen =
            if (directory) {
                XdgFilePortal.chooseFolder(
                    title = "Choose folder",
                    initialDirectory = tempDir,
                    busAddress = "unix:path=$socketPath",
                )
            } else {
                XdgFilePortal.openFile(
                    title = "Choose file",
                    initialDirectory = tempDir,
                    busAddress = "unix:path=$socketPath",
                )
            }
        serverThread.join(2000)
        return chosen
    }

    private fun readLine(input: java.io.InputStream): String {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0 || b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
        }
        return out.toString(StandardCharsets.US_ASCII)
    }

    private fun encodeReply(
        serial: Int,
        replySerial: Int,
        signature: String,
        body: ByteArray,
    ): ByteArray {
        val fields = ByteArrayOutputStream()
        writeUIntField(fields, 5, replySerial)
        if (signature.isNotEmpty()) writeSigField(fields, 8, signature)
        return frame(DbusWire.TYPE_METHOD_RETURN, serial, fields.toByteArray(), body)
    }

    private fun encodeSignal(
        serial: Int,
        path: String,
        iface: String,
        member: String,
        signature: String,
        body: ByteArray,
    ): ByteArray {
        val fields = ByteArrayOutputStream()
        writeStrField(fields, 1, "o", path)
        writeStrField(fields, 2, "s", iface)
        writeStrField(fields, 3, "s", member)
        writeSigField(fields, 8, signature)
        return frame(DbusWire.TYPE_SIGNAL, serial, fields.toByteArray(), body)
    }

    private fun encodePortalResponseBody(
        code: Int,
        uris: List<String>,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        writeInt32(out, code)
        val dict = ByteArrayOutputStream()
        writeString(dict, "uris")
        dict.write(2)
        dict.write("as".toByteArray(StandardCharsets.US_ASCII))
        dict.write(0)
        val strArr = ByteArrayOutputStream()
        uris.forEach { writeString(strArr, it) }
        val strArrBytes = strArr.toByteArray()
        writeInt32(dict, strArrBytes.size)
        dict.write(strArrBytes)
        val dictBytes = dict.toByteArray()
        writeInt32(out, dictBytes.size)
        align(out, 8)
        out.write(dictBytes)
        return out.toByteArray()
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
        writeInt32(out, body.size)
        writeInt32(out, serial)
        writeInt32(out, fields.size)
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
        writeInt32(out, value)
    }

    private fun writeStrField(
        out: ByteArrayOutputStream,
        code: Int,
        sig: String,
        value: String,
    ) {
        align(out, 8)
        out.write(code)
        out.write(1)
        out.write(sig[0].code)
        out.write(0)
        writeString(out, value)
    }

    private fun writeSigField(
        out: ByteArrayOutputStream,
        code: Int,
        sig: String,
    ) {
        align(out, 8)
        out.write(code)
        out.write(1)
        out.write('g'.code)
        out.write(0)
        val b = sig.toByteArray(StandardCharsets.US_ASCII)
        out.write(b.size)
        out.write(b)
        out.write(0)
    }

    private fun writeString(
        out: ByteArrayOutputStream,
        value: String,
    ) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        writeInt32(out, bytes.size)
        out.write(bytes)
        out.write(0)
    }

    private fun writeInt32(
        out: ByteArrayOutputStream,
        v: Int,
    ) {
        align(out, 4)
        val buf =
            ByteBuffer
                .allocate(4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(v)
                .array()
        out.write(buf)
    }

    private fun align(
        out: ByteArrayOutputStream,
        boundary: Int,
    ) {
        val rem = out.size() % boundary
        if (rem != 0) repeat(boundary - rem) { out.write(0) }
    }
}
