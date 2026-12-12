package com.example.core

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * Encodes and decodes hidden UTF-8 text inside emoji sequences using four non-ZWJ invisible
 * Unicode characters so compound emojis (which rely on U+200D ZWJ and U+FE0F) remain intact.
 */
object ZeroWidthSteganography {

    private const val CH_00 = '\u200B' // Zero Width Space
    private const val CH_01 = '\u2060' // Word Joiner
    private const val CH_10 = '\u2062' // Invisible Times
    private const val CH_11 = '\u2063' // Invisible Separator
    private const val SENTINEL = '\u2064' // Invisible Plus (frame marker)

    private val PAYLOAD_CHARS = charArrayOf(CH_00, CH_01, CH_10, CH_11)
    private val INVISIBLE_SET = setOf(CH_00, CH_01, CH_10, CH_11, SENTINEL)

    data class DecodeResult(
        val originalText: String?,
        val visibleContent: String,
        val hasHiddenMessage: Boolean,
    )

    fun encode(emojis: String, originalText: String): String {
        val cleanText = originalText.trim()
        val cleanEmojis = stripHiddenCharacters(emojis).trim()
        if (cleanText.isEmpty() || cleanEmojis.isEmpty()) return cleanEmojis

        val hiddenPayload = encodePayload(cleanText)
        val insertionIndex = findFirstEmojiClusterEnd(cleanEmojis)

        return buildString(cleanEmojis.length + hiddenPayload.length) {
            append(cleanEmojis, 0, insertionIndex)
            append(hiddenPayload)
            append(cleanEmojis, insertionIndex, cleanEmojis.length)
        }
    }

    fun decode(message: String): DecodeResult {
        if (message.isEmpty()) {
            return DecodeResult(originalText = null, visibleContent = "", hasHiddenMessage = false)
        }

        val visibleContent = stripHiddenCharacters(message).trim()
        val extractedDigits = extractPayloadDigits(message)

        if (extractedDigits.size < 4 || extractedDigits.size % 4 != 0) {
            return DecodeResult(
                originalText = null,
                visibleContent = visibleContent,
                hasHiddenMessage = false,
            )
        }

        val bytes = ByteArray(extractedDigits.size / 4)
        for (i in bytes.indices) {
            val base = i * 4
            val b =
                (extractedDigits[base] shl 6) or
                    (extractedDigits[base + 1] shl 4) or
                    (extractedDigits[base + 2] shl 2) or
                    extractedDigits[base + 3]
            bytes[i] = b.toByte()
        }

        val decoded = decodeUtf8Strictly(bytes)?.trim()
        return if (!decoded.isNullOrEmpty()) {
            DecodeResult(
                originalText = decoded,
                visibleContent = visibleContent,
                hasHiddenMessage = true,
            )
        } else {
            DecodeResult(
                originalText = null,
                visibleContent = visibleContent,
                hasHiddenMessage = false,
            )
        }
    }

    fun stripHiddenCharacters(text: String): String {
        if (text.none { it in INVISIBLE_SET }) return text
        return buildString(text.length) {
            for (ch in text) {
                if (ch !in INVISIBLE_SET) append(ch)
            }
        }
    }

    private fun encodePayload(text: String): String {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        return buildString(bytes.size * 4 + 2) {
            append(SENTINEL)
            for (byte in bytes) {
                val unsigned = byte.toInt() and 0xFF
                append(PAYLOAD_CHARS[(unsigned ushr 6) and 0x03])
                append(PAYLOAD_CHARS[(unsigned ushr 4) and 0x03])
                append(PAYLOAD_CHARS[(unsigned ushr 2) and 0x03])
                append(PAYLOAD_CHARS[unsigned and 0x03])
            }
            append(SENTINEL)
        }
    }

    private fun extractPayloadDigits(message: String): List<Int> {
        val firstSentinel = message.indexOf(SENTINEL)
        val lastSentinel = message.lastIndexOf(SENTINEL)
        val slice =
            if (firstSentinel != -1 && lastSentinel > firstSentinel) {
                message.substring(firstSentinel + 1, lastSentinel)
            } else {
                message
            }

        val digits = ArrayList<Int>(slice.length)
        for (ch in slice) {
            when (ch) {
                CH_00 -> digits.add(0)
                CH_01 -> digits.add(1)
                CH_10 -> digits.add(2)
                CH_11 -> digits.add(3)
            }
        }
        return digits
    }

    private fun decodeUtf8Strictly(bytes: ByteArray): String? {
        return try {
            val decoder =
                StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Advances past the first complete emoji grapheme cluster (including VS16, skin tone modifiers,
     * regional indicator pairs, and ZWJ-joined emoji) so inserting invisible characters never splits
     * a composite emoji.
     */
    private fun findFirstEmojiClusterEnd(text: String): Int {
        if (text.isEmpty()) return 0
        var index = 0
        val length = text.length

        fun consumeOneCodePoint() {
            if (index < length) {
                index += Character.charCount(text.codePointAt(index))
            }
        }

        val firstCp = text.codePointAt(0)
        consumeOneCodePoint()

        // Handle flag pair (two regional indicators)
        if (firstCp in 0x1F1E6..0x1F1FF && index < length) {
            val nextCp = text.codePointAt(index)
            if (nextCp in 0x1F1E6..0x1F1FF) {
                consumeOneCodePoint()
            }
        }

        while (index < length) {
            val cp = text.codePointAt(index)
            when {
                cp == 0x200D -> {
                    // Zero Width Joiner: consume ZWJ and the joined emoji cluster segment
                    consumeOneCodePoint()
                    consumeOneCodePoint()
                }
                cp == 0xFE0E ||
                    cp == 0xFE0F ||
                    cp in 0x1F3FB..0x1F3FF ||
                    cp == 0x20E3 ||
                    cp in 0xE0020..0xE007F ||
                    Character.getType(cp) == Character.NON_SPACING_MARK.toInt() -> {
                    consumeOneCodePoint()
                }
                else -> break
            }
        }
        return index
    }
}
