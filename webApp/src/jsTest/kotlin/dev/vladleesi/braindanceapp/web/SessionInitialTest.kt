// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The one character the avatar shows for a label, with the browser's grapheme segmenter and without it. */
internal class SessionInitialTest {
    private val cases: List<Pair<String?, String?>> =
        listOf(
            "ann@example.com" to "A",
            "Émile" to "É",
            "émile" to "É",
            // A letter that grows when capitalized stays as it is.
            "ßarah" to "ß",
            "_ann" to "A",
            "+1 player" to "1",
            "山田" to "山",
            "🎮 Gamer" to "G",
            // A joined emoji has no letter or digit anywhere.
            "👩‍💻" to null,
            "" to null,
            "   " to null,
            null to null,
        )

    @Test
    fun theBrowsersSegmenterFindsTheInitial() {
        assertTrue(js("typeof Intl.Segmenter === 'function'") as Boolean, "the test browser has Intl.Segmenter")
        cases.forEach { (label, expected) -> assertEquals(expected, initialOf(label), "with segmenter: $label") }
    }

    @Test
    fun withoutASegmenterTheFirstLetterOrDigitStandsIn() {
        cases.forEach { (label, expected) ->
            assertEquals(expected, initialOf(label) { null }, "without segmenter: $label")
        }
    }

    @Test
    fun anAccentThatIsAMarkStaysWithItsLetter() {
        val decomposed = "émile"
        assertEquals("É", initialOf(decomposed))
        assertEquals("É", initialOf(decomposed) { null })
    }

    @Test
    fun aLetterBeyondTheBasicPlaneIsOneInitial() {
        // Mathematical script capital A, two UTF-16 units.
        assertEquals("𝒜", initialOf("𝒜 name"))
        assertEquals("𝒜", initialOf("𝒜 name") { null })
    }

    @Test
    fun anEmojiWithALetterAfterItIsSkipped() {
        assertNull(initialOf("🎮"))
        assertEquals("X", initialOf("🎮🎮 x"))
    }
}
