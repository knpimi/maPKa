package pkwmmap.data.api

/**
 * Lightweight pure-KMP JSON parser (RFC 8259) for decoding PKWMmap `/api/v1` payloads
 * without requiring JVM/Android reflection or heavy runtime dependencies.
 */
sealed interface JsonValue {
    data class Obj(
        val entries: Map<String, JsonValue>
    ) : JsonValue {
        fun str(key: String): String? = (entries[key] as? Str)?.value

        fun num(key: String): Double? = (entries[key] as? Num)?.value

        fun int(key: String): Int? = num(key)?.toInt()

        fun float(key: String): Float? = num(key)?.toFloat()

        fun bool(key: String): Boolean? = (entries[key] as? Bool)?.value

        @Suppress("MemberNameEqualsClassName")
        fun obj(key: String): Obj? = entries[key] as? Obj

        fun arr(key: String): List<JsonValue>? = (entries[key] as? Arr)?.items
    }

    data class Arr(
        val items: List<JsonValue>
    ) : JsonValue

    data class Str(
        val value: String
    ) : JsonValue

    data class Num(
        val value: Double
    ) : JsonValue

    data class Bool(
        val value: Boolean
    ) : JsonValue

    data object Null : JsonValue
}

object SimpleJson {
    fun parse(input: String): JsonValue {
        val reader = Reader(input)
        val value = reader.readValue()
        reader.skipWhitespace()
        require(reader.isAtEnd()) { "Trailing characters after JSON value at position ${reader.pos}" }
        return value
    }

    fun parseObjectOrNull(input: String): JsonValue.Obj? = runCatching { parse(input) as? JsonValue.Obj }.getOrNull()

    private class Reader(
        private val text: String
    ) {
        var pos: Int = 0
            private set

        fun isAtEnd(): Boolean = pos >= text.length

        fun skipWhitespace() {
            while (pos < text.length && text[pos] in " \t\r\n") {
                pos++
            }
        }

        fun readValue(): JsonValue {
            skipWhitespace()
            require(pos < text.length) { "Unexpected end of JSON input" }
            return when (text[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> JsonValue.Str(readString())
                't' -> readLiteral("true", JsonValue.Bool(true))
                'f' -> readLiteral("false", JsonValue.Bool(false))
                'n' -> readLiteral("null", JsonValue.Null)
                '-', in '0'..'9' -> readNumber()
                else -> throw IllegalArgumentException("Unexpected char '${text[pos]}' at $pos")
            }
        }

        private fun readObject(): JsonValue.Obj {
            pos++ // '{'
            skipWhitespace()
            val map = LinkedHashMap<String, JsonValue>()
            if (pos < text.length && text[pos] == '}') {
                pos++
                return JsonValue.Obj(map)
            }
            while (true) {
                skipWhitespace()
                require(pos < text.length && text[pos] == '"') { "Expected string key at $pos" }
                val key = readString()
                skipWhitespace()
                require(pos < text.length && text[pos] == ':') { "Expected ':' at $pos" }
                pos++
                val value = readValue()
                map[key] = value
                skipWhitespace()
                require(pos < text.length) { "Unterminated object" }
                when (text[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return JsonValue.Obj(map)
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun readArray(): JsonValue.Arr {
            pos++ // '['
            skipWhitespace()
            val list = ArrayList<JsonValue>()
            if (pos < text.length && text[pos] == ']') {
                pos++
                return JsonValue.Arr(list)
            }
            while (true) {
                list.add(readValue())
                skipWhitespace()
                require(pos < text.length) { "Unterminated array" }
                when (text[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return JsonValue.Arr(list)
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun readString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < text.length) {
                val c = text[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        require(pos < text.length) { "Unterminated escape sequence" }
                        when (val esc = text[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                require(pos + 4 <= text.length) { "Invalid unicode escape" }
                                val hex = text.substring(pos, pos + 4)
                                pos += 4
                                sb.append(hex.toInt(16).toChar())
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun readNumber(): JsonValue.Num {
            val start = pos
            if (text[pos] == '-') pos++
            while (pos < text.length && text[pos] in '0'..'9') pos++
            if (pos < text.length && text[pos] == '.') {
                pos++
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
                pos++
                if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            val token = text.substring(start, pos)
            val parsed =
                token.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Invalid number '$token' at $start")
            return JsonValue.Num(parsed)
        }

        private fun readLiteral(
            literal: String,
            value: JsonValue
        ): JsonValue {
            require(text.startsWith(literal, pos)) { "Expected '$literal' at $pos" }
            pos += literal.length
            return value
        }
    }
}
