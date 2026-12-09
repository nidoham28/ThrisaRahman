package com.naira.assistant.util

/** Thrown when a payload is not valid JSON. */
class JsonParseException(message: String, val offset: Int) :
    IllegalArgumentException("$message (offset $offset)")

/**
 * Recursive-descent JSON reader.
 *
 * It is intentionally strict: providers are expected to return valid JSON, and a clear parse
 * failure is far more useful than a silently empty result.
 */
object JsonParser {

    /** Parses [text] into a [JsonValue]. */
    fun parse(text: String): JsonValue {
        val reader = JsonReader(text)
        val value = reader.readValue(depth = 0)
        reader.skipWhitespace()
        if (!reader.atEnd()) throw JsonParseException("Unexpected trailing content", reader.position)
        return value
    }

    /** Parses [text], returning `null` instead of throwing when it is malformed. */
    fun parseOrNull(text: String): JsonValue? = try {
        parse(text)
    } catch (_: JsonParseException) {
        null
    }
}

internal const val MAX_JSON_DEPTH = 64

internal class JsonReader(private val text: String) {

    var position: Int = 0
        private set

    fun atEnd(): Boolean = position >= text.length

    fun skipWhitespace() {
        while (position < text.length && text[position].isWhitespace()) position++
    }

    fun readValue(depth: Int): JsonValue {
        if (depth > MAX_JSON_DEPTH) throw JsonParseException("JSON nested too deeply", position)
        skipWhitespace()
        if (atEnd()) throw JsonParseException("Unexpected end of JSON", position)
        return when (val character = text[position]) {
            '{' -> readObject(depth)
            '[' -> readArray(depth)
            '"' -> JsonString(readString())
            't' -> readLiteral("true", JsonBool(true))
            'f' -> readLiteral("false", JsonBool(false))
            'n' -> readLiteral("null", JsonNull)
            else -> if (character == '-' || character.isDigit()) {
                readNumber()
            } else {
                throw JsonParseException("Unexpected character '$character'", position)
            }
        }
    }

    private fun readObject(depth: Int): JsonObject {
        expect('{')
        skipWhitespace()
        val fields = LinkedHashMap<String, JsonValue>()
        if (peek() == '}') {
            position++
            return JsonObject(fields)
        }
        while (true) {
            skipWhitespace()
            val key = readString()
            skipWhitespace()
            expect(':')
            fields[key] = readValue(depth + 1)
            skipWhitespace()
            when (peek()) {
                ',' -> position++
                '}' -> {
                    position++
                    return JsonObject(fields)
                }
                else -> throw JsonParseException("Expected ',' or '}'", position)
            }
        }
    }

    private fun readArray(depth: Int): JsonArray {
        expect('[')
        skipWhitespace()
        val items = mutableListOf<JsonValue>()
        if (peek() == ']') {
            position++
            return JsonArray(items)
        }
        while (true) {
            items += readValue(depth + 1)
            skipWhitespace()
            when (peek()) {
                ',' -> position++
                ']' -> {
                    position++
                    return JsonArray(items)
                }
                else -> throw JsonParseException("Expected ',' or ']'", position)
            }
        }
    }

    private fun readString(): String {
        expect('"')
        val builder = StringBuilder()
        while (true) {
            if (atEnd()) throw JsonParseException("Unterminated string", position)
            when (val character = text[position]) {
                '"' -> {
                    position++
                    return builder.toString()
                }
                '\\' -> {
                    position++
                    if (atEnd()) throw JsonParseException("Unterminated escape", position)
                    when (val escaped = text[position]) {
                        '"' -> { builder.append('"'); position++ }
                        '\\' -> { builder.append('\\'); position++ }
                        '/' -> { builder.append('/'); position++ }
                        'b' -> { builder.append('\b'); position++ }
                        'f' -> { builder.append('\u000C'); position++ }
                        'n' -> { builder.append('\n'); position++ }
                        'r' -> { builder.append('\r'); position++ }
                        't' -> { builder.append('\t'); position++ }
                        'u' -> {
                            position++
                            builder.append(readUnicodeEscape())
                        }
                        else -> throw JsonParseException("Unsupported escape '\\$escaped'", position)
                    }
                }
                else -> {
                    if (character < ' ') {
                        throw JsonParseException("Unescaped control character", position)
                    }
                    builder.append(character)
                    position++
                }
            }
        }
    }

    private fun readUnicodeEscape(): Char {
        if (position + 4 > text.length) throw JsonParseException("Truncated unicode escape", position)
        val hex = text.substring(position, position + 4)
        val code = hex.toIntOrNull(radix = 16)
            ?: throw JsonParseException("Invalid unicode escape", position)
        position += 4
        return code.toChar()
    }

    private fun readNumber(): JsonNumber {
        val start = position
        if (peek() == '-') position++
        while (!atEnd() && text[position].isDigit()) position++
        if (peek() == '.') {
            position++
            while (!atEnd() && text[position].isDigit()) position++
        }
        if (peek() == 'e' || peek() == 'E') {
            position++
            if (peek() == '+' || peek() == '-') position++
            while (!atEnd() && text[position].isDigit()) position++
        }
        val literal = text.substring(start, position)
        val number = literal.toDoubleOrNull()
            ?: throw JsonParseException("Invalid number '$literal'", start)
        return JsonNumber(number)
    }

    private fun readLiteral(literal: String, value: JsonValue): JsonValue {
        if (!text.startsWith(literal, position)) {
            throw JsonParseException("Expected '$literal'", position)
        }
        position += literal.length
        return value
    }

    private fun expect(character: Char) {
        skipWhitespace()
        if (atEnd() || text[position] != character) {
            throw JsonParseException("Expected '$character'", position)
        }
        position++
    }

    private fun peek(): Char = if (atEnd()) '\u0000' else text[position]
}