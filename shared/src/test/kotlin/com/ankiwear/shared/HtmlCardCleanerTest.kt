package com.ankiwear.shared

import com.ankiwear.shared.text.HtmlCardCleaner
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HtmlCardCleanerTest {

    @Test
    fun `strips styles scripts and separates answer after hr id answer`() {
        val rawQ = """
            <style>.card { font-size: 20px; color: black; }</style>
            <script>console.log("hi");</script>
            <div class="front">Hello &amp; <b>World</b></div>
        """.trimIndent()

        val rawA = """
            <style>.card { font-size: 20px; }</style>
            <div class="front">Hello &amp; <b>World</b></div>
            <hr id=answer>
            <div class="back">Привет<br>Мир &mdash; тест</div>
        """.trimIndent()

        val cleaned = HtmlCardCleaner.cleanCard(rawQ, rawA)
        assertEquals("Hello & World", cleaned.front)
        assertEquals("Привет\nМир — тест", cleaned.back)
        assertFalse(cleaned.hasAudio)
        assertFalse(cleaned.hasImage)
    }

    @Test
    fun `detects audio and images and formats cloze spans`() {
        val rawQ = """
            The capital of France is <span class="cloze">[...]</span>. [sound:france.mp3]
        """.trimIndent()
        val rawA = """
            The capital of France is <span class="cloze">Paris</span>.<br><img src="paris.jpg">
        """.trimIndent()

        val cleaned = HtmlCardCleaner.cleanCard(rawQ, rawA)
        assertEquals("The capital of France is [...].", cleaned.front)
        assertTrue(cleaned.back.contains("«Paris»"))
        assertTrue(cleaned.back.contains("[изображение]"))
        assertTrue(cleaned.hasAudio)
        assertTrue(cleaned.hasImage)
    }

    @Test
    fun `truncates overly long card content safely for watch RAM`() {
        val longText = "A".repeat(2000)
        val cleaned = HtmlCardCleaner.cleanSide(longText, maxChars = 120)
        assertEquals(120, cleaned.length)
        assertTrue(cleaned.endsWith("…"))
    }
}
