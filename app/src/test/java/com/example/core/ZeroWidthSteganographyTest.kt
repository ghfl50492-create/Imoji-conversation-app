package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZeroWidthSteganographyTest {

    @Test
    fun `encode and decode Hinglish sentence preserves ZWJ emojis and text`() {
        val emojis = "🌅☀️🚶‍♂️🏠"
        val original = "kal subah mere ghar aa jana"

        val encoded = ZeroWidthSteganography.encode(emojis, original)
        val decoded = ZeroWidthSteganography.decode(encoded)

        assertTrue(decoded.hasHiddenMessage)
        assertEquals(original, decoded.originalText)
        assertEquals(emojis, decoded.visibleContent)
    }

    @Test
    fun `encode and decode Hindi Devanagari sentence round-trips accurately`() {
        val emojis = "☀️🏠🍛☕"
        val original = "कल सुबह मेरे घर आ जाना"

        val encoded = ZeroWidthSteganography.encode(emojis, original)
        val decoded = ZeroWidthSteganography.decode(encoded)

        assertTrue(decoded.hasHiddenMessage)
        assertEquals(original, decoded.originalText)
        assertEquals(emojis, decoded.visibleContent)
    }

    @Test
    fun `encode and decode complex family ZWJ emoji keeps cluster intact`() {
        val emojis = "👨‍👩‍👧❤️🏡"
        val original = "Family dinner tonight"

        val encoded = ZeroWidthSteganography.encode(emojis, original)
        val decoded = ZeroWidthSteganography.decode(encoded)

        assertTrue(decoded.hasHiddenMessage)
        assertEquals(original, decoded.originalText)
        assertEquals(emojis, decoded.visibleContent)
        // Ensure payload is placed after the entire 👨‍👩‍👧 cluster, not inside it
        assertTrue(encoded.startsWith("👨‍👩‍👧"))
    }

    @Test
    fun `plain emoji message without payload reports no hidden message`() {
        val plain = "🌅☀️🏠😊"
        val decoded = ZeroWidthSteganography.decode(plain)

        assertFalse(decoded.hasHiddenMessage)
        assertNull(decoded.originalText)
        assertEquals(plain, decoded.visibleContent)
    }
}
