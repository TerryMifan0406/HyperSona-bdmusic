package com.musicfusion.network

/**
 * Minimal JSON value model used for fake/fixture responses.
 * toString is redacted; callers must use typed accessors.
 */
sealed interface JsonValue {
    class ObjectValue internal constructor(private val fields: Map<String, JsonValue>) : JsonValue {
        fun get(name: String): JsonValue? = fields[name]
        fun keys(): Set<String> = fields.keys
        override fun toString(): String = "JsonObject(fields=${fields.size})"
    }

    class ArrayValue internal constructor(private val values: List<JsonValue>) : JsonValue {
        fun values(): List<JsonValue> = values
        val size: Int get() = values.size
        override fun toString(): String = "JsonArray(size=$size)"
    }

    class StringValue internal constructor(private val value: String) : JsonValue {
        fun value(): String = value
        override fun toString(): String = "JsonString(redacted)"
    }

    class NumberValue internal constructor(val value: Double) : JsonValue {
        override fun toString(): String = "JsonNumber(redacted)"
    }

    class BooleanValue internal constructor(val value: Boolean) : JsonValue {
        override fun toString(): String = "JsonBoolean($value)"
    }

    object NullValue : JsonValue {
        override fun toString(): String = "JsonNull"
    }
}

sealed interface JsonParseResult {
    class Success(val value: JsonValue) : JsonParseResult
    class Failure(val kind: NetworkFailureKind) : JsonParseResult
}

object JsonParser {
    fun parse(text: String, maxBytes: Int = 1_048_576): JsonParseResult {
        if (text.encodeToByteArray().size > maxBytes) {
            return JsonParseResult.Failure(NetworkFailureKind.RESPONSE_TOO_LARGE)
        }
        return try {
            val parser = Parser(text)
            val value = parser.parseValue(0)
            parser.skipWhitespace()
            if (!parser.atEnd()) return JsonParseResult.Failure(NetworkFailureKind.INVALID_RESPONSE)
            JsonParseResult.Success(value)
        } catch (_: Exception) {
            JsonParseResult.Failure(NetworkFailureKind.INVALID_RESPONSE)
        }
    }

    private class Parser(private val text: String) {
        private var index = 0

        fun atEnd(): Boolean = index >= text.length

        fun skipWhitespace() {
            while (!atEnd() && text[index].isWhitespace()) index++
        }

        fun parseValue(depth: Int): JsonValue {
            if (depth > 32) error("depth limit")
            skipWhitespace()
            if (atEnd()) error("unexpected end")
            return when (val c = text[index]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> JsonValue.StringValue(parseString())
                't' -> { expect("true"); JsonValue.BooleanValue(true) }
                'f' -> { expect("false"); JsonValue.BooleanValue(false) }
                'n' -> { expect("null"); JsonValue.NullValue }
                else -> if (c == '-' || c.isDigit()) parseNumber() else error("invalid value")
            }
        }

        private fun parseObject(depth: Int): JsonValue.ObjectValue {
            expect("{")
            val fields = linkedMapOf<String, JsonValue>()
            skipWhitespace()
            if (peek('}')) { index++; return JsonValue.ObjectValue(fields) }
            while (true) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expect(":")
                fields[key] = parseValue(depth)
                skipWhitespace()
                when {
                    peek(',') -> index++
                    peek('}') -> { index++; return JsonValue.ObjectValue(fields) }
                    else -> error("invalid object")
                }
            }
        }

        private fun parseArray(depth: Int): JsonValue.ArrayValue {
            expect("[")
            val values = mutableListOf<JsonValue>()
            skipWhitespace()
            if (peek(']')) { index++; return JsonValue.ArrayValue(values) }
            while (true) {
                values += parseValue(depth)
                skipWhitespace()
                when {
                    peek(',') -> index++
                    peek(']') -> { index++; return JsonValue.ArrayValue(values) }
                    else -> error("invalid array")
                }
            }
        }

        private fun parseString(): String {
            expect("\"")
            val out = StringBuilder()
            while (!atEnd()) {
                val c = text[index++]
                when (c) {
                    '"' -> return out.toString()
                    '\\' -> {
                        if (atEnd()) error("bad escape")
                        when (val escape = text[index++]) {
                            '"', '\\', '/' -> out.append(escape)
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (index + 4 > text.length) error("bad unicode escape")
                                val hex = text.substring(index, index + 4)
                                out.append(hex.toInt(16).toChar())
                                index += 4
                            }
                            else -> error("bad escape")
                        }
                    }
                    else -> out.append(c)
                }
            }
            error("unterminated string")
        }

        private fun parseNumber(): JsonValue.NumberValue {
            val start = index
            if (peek('-')) index++
            while (!atEnd() && text[index].isDigit()) index++
            if (peek('.')) {
                index++
                while (!atEnd() && text[index].isDigit()) index++
            }
            if (!atEnd() && (text[index] == 'e' || text[index] == 'E')) {
                index++
                if (!atEnd() && (text[index] == '+' || text[index] == '-')) index++
                while (!atEnd() && text[index].isDigit()) index++
            }
            val number = text.substring(start, index).toDoubleOrNull() ?: error("bad number")
            return JsonValue.NumberValue(number)
        }

        private fun expect(value: String) {
            if (!text.startsWith(value, index)) error("expected $value")
            index += value.length
        }

        private fun peek(value: Char): Boolean = !atEnd() && text[index] == value
    }
}
