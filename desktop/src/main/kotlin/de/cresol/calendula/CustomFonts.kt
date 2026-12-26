package de.cresol.calendula

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Locale
import androidx.compose.ui.text.platform.Font as PlatformFileFont

/** The two Material 3 typeface roles a user can set independently. */
internal enum class FontRole { BRAND, PLAIN }

/**
 * Desktop counterpart of Calendula for Android's [CustomFontStore]: a font
 * picked from a file is copied into per-role app storage so the choice
 * survives the original moving or being deleted. The copied bytes are
 * validated as a real font before replacing the previous selection.
 */
internal object CustomFontStore {
    fun defaultDirectory(
        environment: Map<String, String> = System.getenv(),
        userHome: String? = System.getProperty("user.home"),
    ): Path {
        val dataHome =
            environment["XDG_DATA_HOME"]
                ?.takeIf(String::isNotBlank)
                ?.let { raw -> runCatching { Path.of(raw) }.getOrNull() }
                ?.takeIf(Path::isAbsolute)
                ?: Path.of(userHome?.takeIf(String::isNotBlank) ?: ".", ".local", "share")
        return dataHome.resolve("calendula-desktop").resolve("fonts")
    }

    fun file(
        role: FontRole,
        directory: Path = defaultDirectory(),
    ): Path = directory.resolve("${role.name.lowercase(Locale.ROOT)}.ttf")

    fun exists(
        role: FontRole,
        directory: Path = defaultDirectory(),
    ): Boolean {
        val file = file(role, directory)
        return Files.isRegularFile(file) && runCatching { Files.size(file) > 0L }.getOrDefault(false)
    }

    fun import(
        role: FontRole,
        source: Path,
        directory: Path = defaultDirectory(),
    ): Boolean {
        if (!Files.isRegularFile(source)) return false
        return try {
            Files.createDirectories(directory)
            val tmp = Files.createTempFile(directory, "${role.name.lowercase(Locale.ROOT)}-", ".tmp")
            try {
                Files.copy(source, tmp, StandardCopyOption.REPLACE_EXISTING)
                if (!isValidFontFile(tmp)) {
                    false
                } else {
                    val target = file(role, directory)
                    try {
                        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                    } catch (_: AtomicMoveNotSupportedException) {
                        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
                    }
                    true
                }
            } finally {
                Files.deleteIfExists(tmp)
            }
        } catch (_: Exception) {
            false
        }
    }

    fun clear(
        role: FontRole,
        directory: Path = defaultDirectory(),
    ) {
        runCatching { Files.deleteIfExists(file(role, directory)) }
    }

    internal fun isValidFontFile(file: Path): Boolean =
        runCatching {
            if (!Files.isRegularFile(file)) return false
            isValidFontBytes(Files.readAllBytes(file))
        }.getOrDefault(false)
}

/**
 * Structural SFNT check (TrueType/OpenType/collection). Compose Desktop's
 * Skia loader is native and may be unavailable off the render path, so import
 * validation parses the container tables directly: every table must lie inside
 * the file and the required `head` and `maxp` tables must be present. This
 * rejects empty files, arbitrary bytes and truncated downloads while accepting
 * real TTF/OTF/TTC fonts.
 */
internal fun isValidFontBytes(bytes: ByteArray): Boolean {
    if (bytes.size < 12) return false
    val signature = readU32(bytes, 0)
    return when (signature) {
        TTC_TAG -> {
            val fontCount = readU32(bytes, 8)
            if (fontCount !in 1L..256L) return false
            val offsetTableEnd = 12L + fontCount * 4L
            if (offsetTableEnd > bytes.size) return false
            (0 until fontCount.toInt()).all { index ->
                val fontOffset = readU32(bytes, 12 + index * 4)
                fontOffset <= Int.MAX_VALUE.toLong() && isValidSfnt(bytes, fontOffset.toInt())
            }
        }
        else -> isValidSfnt(bytes, 0)
    }
}

private const val TTC_TAG = 0x74746366L // "ttcf"
private const val TRUE_TYPE_TAG = 0x00010000L
private const val OTTO_TAG = 0x4F54544FL // "OTTO"
private const val TRUE_TAG = 0x74727565L // "true"
private const val TYP1_TAG = 0x74797031L // "typ1"

private fun isValidSfnt(
    bytes: ByteArray,
    base: Int,
): Boolean {
    if (base < 0 || base + 12 > bytes.size) return false
    val signature = readU32(bytes, base)
    if (signature !in setOf(TRUE_TYPE_TAG, OTTO_TAG, TRUE_TAG, TYP1_TAG)) return false
    val tableCount = readU16(bytes, base + 4)
    if (tableCount !in 1..4096) return false
    val recordsEnd = base.toLong() + 12L + tableCount.toLong() * 16L
    if (recordsEnd > bytes.size) return false
    var hasHead = false
    var hasMaxp = false
    var hasOutlines = false
    for (index in 0 until tableCount) {
        val record = base + 12 + index * 16
        val tag =
            String(
                byteArrayOf(bytes[record], bytes[record + 1], bytes[record + 2], bytes[record + 3]),
                Charsets.ISO_8859_1,
            )
        val offset = readU32(bytes, record + 8)
        val length = readU32(bytes, record + 12)
        if (offset > bytes.size.toLong() || length > bytes.size.toLong() - offset) return false
        when (tag) {
            "head" -> hasHead = true
            "maxp" -> hasMaxp = true
            "glyf", "CFF ", "CFF2" -> hasOutlines = true
        }
    }
    return hasHead && hasMaxp && hasOutlines
}

private fun readU16(
    bytes: ByteArray,
    offset: Int,
): Int = ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)

private fun readU32(
    bytes: ByteArray,
    offset: Int,
): Long =
    ((bytes[offset].toLong() and 0xFF) shl 24) or
        ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
        ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
        (bytes[offset + 3].toLong() and 0xFF)

internal fun customFontFamily(
    role: FontRole,
    directory: Path = CustomFontStore.defaultDirectory(),
): FontFamily? {
    val file = CustomFontStore.file(role, directory)
    if (!CustomFontStore.exists(role, directory)) return null
    if (!CustomFontStore.isValidFontFile(file)) return null
    return runCatching {
        FontFamily(PlatformFileFont(file.toFile(), FontWeight.Normal))
    }.getOrNull()
}

internal fun resolveFontFamily(
    font: AppFont,
    role: FontRole,
    directory: Path = CustomFontStore.defaultDirectory(),
): FontFamily =
    if (font == AppFont.CUSTOM) {
        customFontFamily(role, directory) ?: CalendulaFontFamily
    } else {
        font.fontFamily()
    }
