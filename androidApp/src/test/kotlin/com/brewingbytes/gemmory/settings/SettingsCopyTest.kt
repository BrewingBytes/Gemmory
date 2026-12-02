package com.brewingbytes.gemmory.settings

import com.brewingbytes.gemmory.copy.XmlStrings
import com.brewingbytes.gemmory.play.HighlightStyle
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The shared Settings screen (T64) names its copy as strings: the Selected color names and lines read as they did
 * through `R.string`, and the Music volume value is the same percent.
 */
class SettingsCopyTest {
    private val words = XmlStrings.en.words

    @Test
    fun theSelectedColorStylesReadAsBefore() {
        val shown = HighlightStyle.entries.associateWith { words.text(HighlightCopy.name(it)) to words.text(HighlightCopy.description(it)) }
        assertEquals(
            mapOf(
                HighlightStyle.TINT to ("Stronger tint" to "Its cells turn a deeper shade"),
                HighlightStyle.OUTLINE to ("Outline" to "A ring around its cells when zoomed in"),
                HighlightStyle.DIM to ("Dim the rest" to "Every other color steps back"),
            ),
            shown,
        )
    }

    @Test
    fun theMusicVolumeIsAPercent() {
        assertEquals("30%", words.text("percent", 30))
    }

    /** #210: the two rows and the invite line, with the link in its place. */
    @Test
    fun rateAndShareReadAsDesigned() {
        assertEquals("Rate Gemmory", words.text("settings_rate"))
        assertEquals("Share Gemmory", words.text("settings_share_app"))
        assertEquals("I'm turning my photos into diamond paintings with Gemmory: https://x", words.text("invite_text", "https://x"))
    }

    /** #211: How to play has five steps and six questions, each with its line, and a step reads its place. */
    @Test
    fun howToPlayHasEveryStepAndQuestion() {
        assertEquals("How to play", words.text("how_title"))
        for (n in 1..5) {
            assertTrue(words.text("how_step${n}_title").isNotBlank())
            assertTrue(words.text("how_step${n}_body").isNotBlank())
        }
        for (n in 1..6) {
            assertTrue(words.text("faq_q$n").endsWith("?"))
            assertTrue(words.text("faq_a$n").isNotBlank())
        }
        assertEquals("Step 2 of 5", words.text("how_step_a11y", 2, 5))
    }
}
