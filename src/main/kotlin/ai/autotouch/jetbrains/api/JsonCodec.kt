package ai.autotouch.jetbrains.api

/**
 * Minimal, dependency-free RFC 8259 JSON parser, serializer, and pretty-printer.
 */
object JsonCodec {

    fun stringify(value: Any?, pretty: Boolean = false): String {
        val sb = StringBuilder()
        writeValue(value, sb, pretty, 0)
        return sb.toString()
    }

    fun parse(json: String): Any? {
        val parser = Parser(json)
        val result = parser.parseValue()
        parser.skipWhitespace()
        if (!parser.isAtEnd()) {
            throw IllegalArgumentException("Unexpected trailing JSON content at position ${parser.pos}")
        }
        return result
    }

    @Suppress("UNCHECKED_CAST")
    fun parseObject(json: String): Map<String, Any?> {
        val parsed = parse(json)
        return parsed as? Map<String, Any?>
            ?: throw IllegalArgumentException("Expected JSON object")
    }

    private fun writeValue(value: Any?, sb: StringBuilder, pretty: Boolean, indent: Int) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (value) "true" else "false")
            is Number -> {
                if (value is Double && (!value.isFinite())) {
                    throw IllegalArgumentException("Non-finite Double cannot be serialized to JSON")
                }
                if (value is Float && (!value.isFinite())) {
                    throw IllegalArgumentException("Non-finite Float cannot be serialized to JSON")
                }
                sb.append(value.toString())
            }
            is String -> writeString(value, sb)
            is Map<*, *> -> writeObject(value, sb, pretty, indent)
            is Iterable<*> -> writeArray(value, sb, pretty, indent)
            is Array<*> -> writeArray(value.asList(), sb, pretty, indent)
            else -> writeString(value.toString(), sb)
        }
    }

    private fun writeObject(map: Map<*, *>, sb: StringBuilder, pretty: Boolean, indent: Int) {
        if (map.isEmpty()) {
            sb.append("{}")
            return
        }
        sb.append('{')
        var first = true
        for ((rawKey, v) in map) {
            if (!first) {
                sb.append(',')
            }
            first = false
            if (pretty) {
                sb.append('\n')
                appendIndent(sb, indent + 1)
            }
            writeString(rawKey?.toString() ?: "null", sb)
            sb.append(if (pretty) ": " else ":")
            writeValue(v, sb, pretty, indent + 1)
        }
        if (pretty) {
            sb.append('\n')
            appendIndent(sb, indent)
        }
        sb.append('}')
    }

    private fun writeArray(items: Iterable<*>, sb: StringBuilder, pretty: Boolean, indent: Int) {
        val list = items.toList()
        if (list.isEmpty()) {
            sb.append("[]")
            return
        }
        sb.append('[')
        list.forEachIndexed { index, item ->
            if (index > 0) {
                sb.append(',')
            }
            if (pretty) {
                sb.append('\n')
                appendIndent(sb, indent + 1)
            }
            writeValue(item, sb, pretty, indent + 1)
        }
        if (pretty) {
            sb.append('\n')
            appendIndent(sb, indent)
        }
        sb.append(']')
    }

    private fun writeString(text: String, sb: StringBuilder) {
        sb.append('"')
        for (ch in text) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private fun appendIndent(sb: StringBuilder, level: Int) {
        repeat(level * 2) { sb.append(' ') }
    }

    private class Parser(private val input: String) {
        var pos: Int = 0

        fun isAtEnd(): Boolean = pos >= input.length

        fun skipWhitespace() {
            while (!isAtEnd()) {
                when (input[pos]) {
                    ' ', '\t', '\r', '\n' -> pos++
                    else -> return
                }
            }
        }

        fun parseValue(): Any? {
            skipWhitespace()
            if (isAtEnd()) {
                throw IllegalArgumentException("Unexpected end of JSON input")
            }
            return when (val ch = input[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '$ch' at position $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            expect('{')
            skipWhitespace()
            val map = LinkedHashMap<String, Any?>()
            if (!isAtEnd() && input[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (isAtEnd() || input[pos] != '"') {
                    throw IllegalArgumentException("Expected object key string at position $pos")
                }
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (isAtEnd()) {
                    throw IllegalArgumentException("Unterminated JSON object")
                }
                when (input[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at position $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            skipWhitespace()
            val list = ArrayList<Any?>()
            if (!isAtEnd() && input[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (isAtEnd()) {
                    throw IllegalArgumentException("Unterminated JSON array")
                }
                when (input[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at position $pos")
                }
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (!isAtEnd()) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (isAtEnd()) {
                            throw IllegalArgumentException("Unterminated escape sequence in JSON string")
                        }
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) {
                                    throw IllegalArgumentException("Incomplete unicode escape at position $pos")
                                }
                                val hex = input.substring(pos, pos + 4)
                                val codePoint = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Invalid unicode escape '\\u$hex'")
                                sb.append(codePoint.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape character '\\$esc'")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun parseLiteral(expected: String, result: Any?): Any? {
            if (!input.startsWith(expected, pos)) {
                throw IllegalArgumentException("Expected '$expected' at position $pos")
            }
            pos += expected.length
            return result
        }

        private fun parseNumber(): Number {
            val start = pos
            if (input[pos] == '-') {
                pos++
            }
            if (isAtEnd() || input[pos] !in '0'..'9') {
                throw IllegalArgumentException("Invalid number at position $start")
            }
            if (input[pos] == '0') {
                pos++
            } else {
                while (!isAtEnd() && input[pos] in '0'..'9') {
                    pos++
                }
            }
            var isFloating = false
            if (!isAtEnd() && input[pos] == '.') {
                isFloating = true
                pos++
                if (isAtEnd() || input[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid fractional number at position $start")
                }
                while (!isAtEnd() && input[pos] in '0'..'9') {
                    pos++
                }
            }
            if (!isAtEnd() && (input[pos] == 'e' || input[pos] == 'E')) {
                isFloating = true
                pos++
                if (!isAtEnd() && (input[pos] == '+' || input[pos] == '-')) {
                    pos++
                }
                if (isAtEnd() || input[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid exponent in number at position $start")
                }
                while (!isAtEnd() && input[pos] in '0'..'9') {
                    pos++
                }
            }
            val token = input.substring(start, pos)
            return if (isFloating) {
                token.toDouble()
            } else {
                token.toLongOrNull() ?: token.toDouble()
            }
        }

        private fun expect(ch: Char) {
            if (isAtEnd() || input[pos] != ch) {
                throw IllegalArgumentException("Expected '$ch' at position $pos")
            }
            pos++
        }
    }
}
