// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.text

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The characters public text never holds (D27), and the emoji it keeps. */
class RefusedTextTest {
    private fun point(code: Int): String =
        if (code < 0x10000) {
            code.toChar().toString()
        } else {
            val shifted = code - 0x10000
            "${(0xD800 + (shifted shr 10)).toChar()}${(0xDC00 + (shifted and 0x3FF)).toChar()}"
        }

    private fun name(text: String) = text.map { it.code.toString(16) }.toString()

    @Test
    fun everyDefaultIgnorableCodePointIsRefused() {
        val ranges =
            listOf(
                0x00AD..0x00AD,
                0x034F..0x034F,
                0x061C..0x061C,
                0x115F..0x1160,
                0x17B4..0x17B5,
                0x180B..0x180F,
                0x200B..0x200B,
                0x200E..0x200F,
                0x202A..0x202E,
                0x2060..0x206F,
                0x3164..0x3164,
                0xFE00..0xFE0D,
                0xFEFF..0xFEFF,
                0xFFA0..0xFFA0,
                0xFFF0..0xFFF8,
                0x1BCA0..0x1BCA3,
                0x1D173..0x1D17A,
                // U+E0020 to U+E007F are the tag characters of a subdivision flag, which the server judges.
                0xE0000..0xE001F,
                0xE0080..0xE0FFF,
            )
        for (range in ranges) {
            for (code in range) {
                val text = "a${point(code)}b"
                assertTrue(RefusedText.isRefused(text), name(text))
            }
        }
    }

    @Test
    fun theBlankBrailleCellAndTheSeparatorsAndControlsAreRefused() {
        for (text in listOf("a\u2800b", "a\u2028b", "a\u2029b", "a\u0000b", "a\u007Fb", "a\u0085b", "a\nb")) {
            assertTrue(RefusedText.isRefused(text), name(text))
        }
        assertFalse(RefusedText.isRefused("a\nb", setOf('\n')), "a bio allows a line break")
        assertTrue(RefusedText.isRefused("a\tb", setOf('\n')), "and no other control")
    }

    @Test
    fun aSurrogateThatIsNotHalfOfAPairIsRefusedAndAPairIsText() {
        for (text in listOf(
            "a\uD800b",
            "a\uDC00b",
            "a\uD83D",
            "\uDE00a",
        )) {
            assertTrue(RefusedText.isRefused(text), name(text))
        }
        assertFalse(RefusedText.isRefused("a${point(0x1F600)}b"))
    }

    @Test
    fun emojiSequencesStayAllowed() {
        val family = "${point(0x1F468)}\u200D${point(0x1F469)}\u200D${point(0x1F467)}"
        val sequences =
            listOf(
                family,
                "\u2764\uFE0F",
                "\u2764\uFE0E",
                "${point(0x1F44D)}${point(0x1F3FD)}",
                "${point(0x1F1F2)}${point(0x1F1FD)}",
                "1\uFE0F\u20E3",
                "1\uFE0E",
                "*\uFE0E",
                "#\uFE0F\u20E3",
                "${point(0x1F3F3)}\uFE0F\u200D${point(0x1F308)}",
                "${point(0x1F468)}${point(0x1F3FD)}\u200D${point(0x1F4BB)}",
                "Ann \u2764\uFE0F Zoë 日本語 ñ",
            )
        for (text in sequences) assertFalse(RefusedText.isRefused(text), name(text))
    }

    @Test
    fun aJoinerOrAVariationSelectorOutsideAnEmojiIsRefused() {
        val refused =
            listOf(
                "a\uFE0F",
                "a\uFE0E",
                "\uFE0Fa",
                "${point(0x1F600)}\uFE00",
                "${point(0x1F468)}${point(0xE0001)}",
            )
        for (text in refused) assertTrue(RefusedText.isRefused(text), name(text))
    }

    @Test
    fun aTagCharacterOutsideTheTagLettersIsRefused() {
        for (code in listOf(0xE0000, 0xE0001, 0xE001F, 0xE0080, 0xE0100)) {
            assertTrue(RefusedText.isRefused("a${point(code)}b"), name(point(code)))
        }
    }

    @Test
    fun privateUseAndNoncharactersAreRefusedByTheirFixedRanges() {
        val refused =
            listOf(
                0xFDD0,
                0xFDEF,
                0xFFFE,
                0xFFFF,
                0x1FFFE,
                0x1FFFF,
                0x10FFFE,
                0x10FFFF,
                0xE000,
                0xF8FF,
                0xF0000,
                0xFFFFD,
            ) +
                listOf(0x100000, 0x10FFFD)
        for (code in refused) assertTrue(RefusedText.isRefused("a${point(code)}b"), code.toString(16))
        for (code in listOf(0xF900, 0xFDF0, 0xFFFD, 0xFB00)) {
            assertFalse(RefusedText.isRefused("a${point(code)}b"), code.toString(16))
        }
    }

    /** The server allows these where their context is right and judges it. The client allows them anywhere. */
    @Test
    fun theJoinersAndTheTagsTheServerJudgesAreAllowedAnywhere() {
        val england =
            point(0x1F3F4) + listOf(0xE0067, 0xE0062, 0xE0065, 0xE006E, 0xE0067).joinToString("") { point(it) }
        val persian = "\u0645\u06CC\u200C\u062E\u0648\u0627\u0647\u0645"
        val hindi = "\u0915\u094D\u200D\u0937"
        val allowed =
            listOf(
                england + point(0xE007F),
                persian,
                hindi,
                // Where the server refuses, because there is no context: the client leaves that to the server.
                "a\u200Cb",
                "a\u200Db",
                "\u200Da",
                "a\u200D",
                england,
                "a${point(0xE0067)}",
                "${point(0xE007F)}",
                "${point(0x1F468)}\u200D${point(0x1F3FD)}",
            )
        for (text in allowed) assertFalse(RefusedText.isRefused(text), name(text))
    }
}
