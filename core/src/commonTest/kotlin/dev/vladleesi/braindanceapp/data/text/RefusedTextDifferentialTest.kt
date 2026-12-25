// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * The same inputs as `refused-text-differential.tsv`, which is run against the backend's `RefusedText` too. A case
 * says what the server answers and what this copy answers, true being refused. The rule between them: the client
 * never refuses what the server accepts, and where it allows what the server refuses it leaves the context to the
 * server (a joiner or non-joiner, a tag character, marks, and the characters that need Unicode's category tables).
 */
class RefusedTextDifferentialTest {
    private class Case(
        val id: String,
        val codePoints: List<Int>,
        val controls: Set<Char>,
        val server: Boolean,
        val client: Boolean,
    ) {
        /** Code points above 0xFFFF are a pair, and D800 to DFFF are single code units, as the list says. */
        val text: String =
            buildString {
                for (code in codePoints) {
                    if (code >= 0x10000) {
                        val shifted = code - 0x10000
                        append((0xD800 + (shifted shr 10)).toChar())
                        append((0xDC00 + (shifted and 0x3FF)).toChar())
                    } else {
                        append(code.toChar())
                    }
                }
            }
    }

    /** [hex] is the list's code points. */
    private fun case(
        id: String,
        hex: String,
        controls: Set<Char>,
        server: Boolean,
        client: Boolean,
    ) = Case(id, hex.split(' ').map { it.toInt(16) }, controls, server, client)

    private val none = emptySet<Char>()
    private val lineBreak = setOf('\n')
    private val description = setOf('\n', '\t', '\r')

    private val cases: List<Case> by lazy {
        listOf(
            case("plain-latin", "0061 0020 0062", none, server = false, client = false),
            case("accents-cjk", "00E9 00F1 65E5 672C 8A9E", none, server = false, client = false),
            case("persian", "0645 06CC 200C 062E 0648 0627 0647 0645", none, server = false, client = false),
            case("hindi-zwj", "0915 094D 200D 0937", none, server = false, client = false),
            case("hindi-zwnj", "0915 094D 200C 0937", none, server = false, client = false),
            case("zwnj-latin", "0061 200C 0062", none, server = true, client = false),
            case("zwnj-after-right-joining", "0627 200C 0628", none, server = true, client = false),
            case("zwnj-alone", "200C", none, server = true, client = false),
            case("zwj-after-letter", "0061 200D 0062", none, server = true, client = false),
            case("zwj-start", "200D 0061", none, server = true, client = false),
            case("zwj-end", "0061 200D", none, server = true, client = false),
            case("family", "1F468 200D 1F469 200D 1F467", none, server = false, client = false),
            case("technologist-skin", "1F468 1F3FD 200D 1F4BB", none, server = false, client = false),
            case("rainbow-flag", "1F3F3 FE0F 200D 1F308", none, server = false, client = false),
            case("zwj-before-modifier", "1F468 200D 1F3FD", none, server = true, client = false),
            case("zwj-regional", "1F1F2 200D 1F1FD", none, server = true, client = false),
            case("england-flag", "1F3F4 E0067 E0062 E0065 E006E E0067 E007F", none, server = false, client = false),
            case("scotland-flag", "1F3F4 E0067 E0062 E0073 E0063 E0074 E007F", none, server = false, client = false),
            case("tag-after-letter", "0061 E0067", none, server = true, client = false),
            case("tag-unterminated", "1F3F4 E0067", none, server = true, client = false),
            case("ascii-after-tag", "1F3F4 E0067 0061", none, server = true, client = false),
            case("cancel-alone", "E007F", none, server = true, client = false),
            case("tag-space", "1F3F4 E0020 E007F", none, server = true, client = false),
            case("language-tag", "E0001", none, server = true, client = true),
            case("tag-block-low", "E0000", none, server = true, client = true),
            case("tag-block-high", "E0080", none, server = true, client = true),
            case("variation-selector-17", "E0100", none, server = true, client = true),
            case("braille-blank", "0061 2800 0062", none, server = true, client = true),
            case("combining-grapheme-joiner", "0061 034F 0062", none, server = true, client = true),
            case("soft-hyphen", "0061 00AD 0062", none, server = true, client = true),
            case("zero-width-space", "0061 200B 0062", none, server = true, client = true),
            case("left-to-right-mark", "0061 200E 0062", none, server = true, client = true),
            case("bidi-override", "202E 0061", none, server = true, client = true),
            case("word-joiner", "0061 2060 0062", none, server = true, client = true),
            case("bom", "FEFF 0061", none, server = true, client = true),
            case("hangul-filler", "3164", none, server = true, client = true),
            case("halfwidth-hangul-filler", "FFA0", none, server = true, client = true),
            case("musical-invisible", "1D173", none, server = true, client = true),
            case("variation-selector-1", "0061 FE00", none, server = true, client = true),
            case("heart-vs16", "2764 FE0F", none, server = false, client = false),
            case("heart-vs15", "2764 FE0E", none, server = false, client = false),
            case("vs16-after-letter", "0061 FE0F", none, server = true, client = true),
            case("vs16-alone", "FE0F", none, server = true, client = true),
            case("keycap-vs16", "0031 FE0F 20E3", none, server = false, client = false),
            case("keycap-vs15", "0031 FE0E", none, server = false, client = false),
            case("thumbs-skin", "1F44D 1F3FD", none, server = false, client = false),
            case("flag-regional", "1F1F2 1F1FD", none, server = false, client = false),
            case("nul", "0061 0000 0062", none, server = true, client = true),
            case("tab-no-controls", "0061 0009 0062", none, server = true, client = true),
            case("newline-no-controls", "0061 000A 0062", none, server = true, client = true),
            case("del", "007F", none, server = true, client = true),
            case("c1", "0085", none, server = true, client = true),
            case("line-separator", "2028", none, server = true, client = true),
            case("paragraph-separator", "2029", none, server = true, client = true),
            case("bio-newline", "0061 000A 0062", lineBreak, server = false, client = false),
            case("bio-tab", "0061 0009 0062", lineBreak, server = true, client = true),
            case("description-controls", "0061 000A 0009 000D 0062", description, server = false, client = false),
            case("description-nul", "0061 0000", description, server = true, client = true),
            case("lone-high-surrogate", "0061 D800 0062", none, server = true, client = true),
            case("lone-low-surrogate", "DC00 0061", none, server = true, client = true),
            case("trailing-high-surrogate", "0061 D83D", none, server = true, client = true),
            case("astral-emoji", "0061 1F600 0062", none, server = false, client = false),
            case("noncharacter-fdd0", "0061 FDD0 0062", none, server = true, client = true),
            case("noncharacter-fdef", "FDEF", none, server = true, client = true),
            case("noncharacter-fffe", "FFFE", none, server = true, client = true),
            case("noncharacter-ffff", "0061 FFFF", none, server = true, client = true),
            case("noncharacter-plane-1", "1FFFE", none, server = true, client = true),
            case("noncharacter-plane-16", "10FFFF", none, server = true, client = true),
            case("private-use-bmp-first", "E000", none, server = true, client = true),
            case("private-use-bmp-last", "0061 F8FF", none, server = true, client = true),
            case("private-use-plane-15-first", "F0000", none, server = true, client = true),
            case("private-use-plane-15-last", "FFFFD", none, server = true, client = true),
            case("private-use-plane-16-first", "100000", none, server = true, client = true),
            case("private-use-plane-16-last", "10FFFD", none, server = true, client = true),
            case("assigned-next-to-noncharacters", "FDF0 FFFD FB00", none, server = false, client = false),
            case("assigned-next-to-private-use", "F900 0061", none, server = false, client = false),
            case("zalgo-five-marks", "0061 0301 0302 0303 0304 0305", none, server = true, client = false),
            case("zalgo-four-marks", "0061 0301 0302 0303 0304", none, server = false, client = false),
            case("zalgo-repeated-mark", "0061 0301 0301", none, server = true, client = false),
            case("unassigned", "0061 0378", none, server = true, client = false),
            case("format-non-ignorable-fff9", "0061 FFF9", none, server = true, client = false),
            case("format-non-ignorable-0600", "0600 0061", none, server = true, client = false),
            case("format-non-ignorable-13430", "13430", none, server = true, client = false),
            case("flag-tags-other-than-rgi", "1F3F4 E0061 E0062 E007F", none, server = true, client = false),
            case("heart-vs14", "2764 FE0D", none, server = true, client = true),
        )
    }

    @Test
    fun theClientAnswersAsTheListSaysForEveryInput() {
        for (case in cases) {
            assertEquals(case.client, RefusedText.isRefused(case.text, case.controls), case.id)
        }
    }

    @Test
    fun theClientNeverRefusesWhatTheServerAccepts() {
        for (case in cases.filter { !it.server }) {
            assertFalse(RefusedText.isRefused(case.text, case.controls), case.id)
        }
    }

    @Test
    fun theClientAllowsMoreOnlyWhereTheServerJudgesTheContext() {
        // Joiners and tags (judged by context), a mark (a run of more than four, or one twice, needs the mark table),
        // an unassigned code point and the format characters that are not default ignorable (they need the category
        // table). The client carries none of the tables.
        val judgedByTheServer = setOf(0x200C, 0x200D, 0x0301, 0x0378, 0xFFF9, 0x0600, 0x13430) + (0xE0020..0xE007F)
        for (case in cases.filter { it.server && !it.client }) {
            assertFalse(case.codePoints.none { it in judgedByTheServer }, "${case.id} differs for another reason")
        }
    }
}
