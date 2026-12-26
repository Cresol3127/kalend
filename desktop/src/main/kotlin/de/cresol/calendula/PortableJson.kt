package de.cresol.calendula

/** A small strict JSON reader/writer used by portable settings files. */
internal sealed interface PJsonValue

internal data class PJsonObject(
    val values: Map<String, PJsonValue>,
) : PJsonValue {
    operator fun get(key: String): PJsonValue? = values[key]

    fun string(key: String): String? = (values[key] as? PJsonString)?.value

    fun long(key: String): Long? = (values[key] as? PJsonNumber)?.value

    fun int(key: String): Int? = long(key)?.toInt()

    fun boolean(key: String): Boolean? = (values[key] as? PJsonBoolean)?.value

    fun array(key: String): List<PJsonValue>? = (values[key] as? PJsonArray)?.values

    fun objectValue(key: String): PJsonObject? = values[key] as? PJsonObject
}

internal data class PJsonArray(
    val values: List<PJsonValue>,
) : PJsonValue

internal data class PJsonString(
    val value: String,
) : PJsonValue

internal data class PJsonNumber(
    val value: Long,
) : PJsonValue

internal data class PJsonBoolean(
    val value: Boolean,
) : PJsonValue

internal data object PJsonNull : PJsonValue

internal object PortableJson {
    fun parse(source: String): PJsonValue? = Reader(source).parse()

    fun encode(value: PJsonValue): String = buildString { appendValue(value) }

    private fun StringBuilder.appendValue(value: PJsonValue) {
        when (value) {
            is PJsonObject -> {
                append('{')
                value.values.entries.forEachIndexed { index, (key, item) ->
                    if (index > 0) append(',')
                    appendString(key)
                    append(':')
                    appendValue(item)
                }
                append('}')
            }
            is PJsonArray -> {
                append('[')
                value.values.forEachIndexed { index, item ->
                    if (index > 0) append(',')
                    appendValue(item)
                }
                append(']')
            }
            is PJsonString -> appendString(value.value)
            is PJsonNumber -> append(value.value)
            is PJsonBoolean -> append(if (value.value) "true" else "false")
            PJsonNull -> append("null")
        }
    }

    private fun StringBuilder.appendString(value: String) {
        append('"')
        for (character in value) {
            when (character) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else ->
                    if (character.code < 0x20) {
                        append("\\u")
                        append(character.code.toString(16).padStart(4, '0'))
                    } else {
                        append(character)
                    }
            }
        }
        append('"')
    }

    private class Reader(
        private val source: String,
    ) {
        private var index = 0

        fun parse(): PJsonValue? =
            runCatching {
                skip()
                val result = value()
                skip()
                if (index == source.length) result else null
            }.getOrNull()

        private fun skip() {
            while (index < source.length && source[index].isWhitespace()) index++
        }

        private fun value(): PJsonValue {
            skip()
            require(index < source.length)
            return when (source[index]) {
                '{' -> {
                    index++
                    skip()
                    val values = linkedMapOf<String, PJsonValue>()
                    if (source.getOrNull(index) == '}') {
                        index++
                        return PJsonObject(values)
                    }
                    while (true) {
                        skip()
                        val key = string()
                        skip()
                        require(source.getOrNull(index) == ':')
                        index++
                        values[key] = value()
                        skip()
                        when (source.getOrNull(index)) {
                            ',' -> index++
                            '}' -> {
                                index++
                                return PJsonObject(values)
                            }
                            else -> throw IllegalArgumentException("Expected comma or closing brace.")
                        }
                    }
                    @Suppress("UNREACHABLE_CODE")
                    throw IllegalStateException()
                }
                '[' -> {
                    index++
                    skip()
                    val values = mutableListOf<PJsonValue>()
                    if (source.getOrNull(index) == ']') {
                        index++
                        return PJsonArray(values)
                    }
                    while (true) {
                        values += value()
                        skip()
                        when (source.getOrNull(index)) {
                            ',' -> index++
                            ']' -> {
                                index++
                                return PJsonArray(values)
                            }
                            else -> throw IllegalArgumentException("Expected comma or closing bracket.")
                        }
                    }
                    @Suppress("UNREACHABLE_CODE")
                    throw IllegalStateException()
                }
                '"' -> PJsonString(string())
                't' -> {
                    require(source.startsWith("true", index))
                    index += 4
                    PJsonBoolean(true)
                }
                'f' -> {
                    require(source.startsWith("false", index))
                    index += 5
                    PJsonBoolean(false)
                }
                'n' -> {
                    require(source.startsWith("null", index))
                    index += 4
                    PJsonNull
                }
                else -> {
                    val start = index
                    if (source.getOrNull(index) == '-') index++
                    while (source.getOrNull(index)?.isDigit() == true) index++
                    if (source.getOrNull(index) == '.') {
                        index++
                        while (source.getOrNull(index)?.isDigit() == true) index++
                    }
                    val raw = source.substring(start, index)
                    PJsonNumber(raw.toLongOrNull() ?: throw IllegalArgumentException("Expected an integer value."))
                }
            }
        }

        private fun string(): String {
            require(index < source.length && source[index++] == '"')
            val out = StringBuilder()
            while (index < source.length) {
                when (val c = source[index++]) {
                    '"' -> return out.toString()
                    '\\' -> {
                        require(index < source.length)
                        when (val escaped = source[index++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                require(index + 4 <= source.length)
                                val code = source.substring(index, index + 4).toIntOrNull(16)
                                require(code != null)
                                out.append(code.toChar())
                                index += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape $escaped.")
                        }
                    }
                    else -> out.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated string.")
        }
    }
}
