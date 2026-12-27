// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The Unicode ranges are data, and read better as the numbers the standard prints.
@file:Suppress("MagicNumber")

package dev.vladleesi.braindanceapp.data.text

/**
 * The characters that the text anyone may read on a public profile never holds: a display name, a bio, and a list's
 * name and description. It is the backend's rule (its `RefusedText`, the same ranges and the same checks), so a form
 * refuses before a request is sent and a value accepted here is not refused there for these characters.
 *
 * Refused: control characters (except those a field allows), the line and paragraph separators, a blank Braille cell
 * (U+2800), a surrogate that is not half of a pair, and every character with Unicode's `Default_Ignorable_Code_Point`
 * property (soft hyphen, combining grapheme joiner, the Hangul and Khmer fillers, zero-width characters,
 * bidirectional marks, overrides and isolates, invisible operators, variation selectors, and the tag characters).
 * Two uses stay, because emoji need them: a zero-width joiner between two emoji, and a variation selector 15 or 16
 * right after an emoji (or after the base of a keycap: a digit, `#`, or `*`).
 *
 * The server allows more, and judges the context: a joiner or non-joiner after a virama or between joining letters
 * (Hindi, Bengali, Persian, RFC 5892), and the tag characters of a subdivision flag (UTS #51). This copy never refuses
 * what the server accepts, so it allows the zero-width joiner and non-joiner and the tag characters U+E0020 to
 * U+E007F wherever they stand, and leaves the context to the server. Its joining tables are not ported: they would
 * cost more of the web bundle than a form's early refusal is worth. It also skips what needs Unicode tables the page
 * does not carry: unassigned code points, the format characters that are not default ignorable, and the server's limit
 * of four nonspacing marks in a row and no mark twice (after NFC). The server refuses those. Private-use characters and
 * the 66 noncharacters are refused here too, by fixed ranges. Every other refusal is the server's exactly.
 */
object RefusedText {
    /**
     * `Default_Ignorable_Code_Point` of Unicode 16, the same ranges as the backend's list, as a gap and a length
     * per range, in order (see [inRanges]). Generated from `core/unicode/refused-text-ranges.txt` by
     * `.github/scripts/generate-refused-text.py`. Never edit the numbers by hand.
     */
    private val DEFAULT_IGNORABLE =
        intArrayOf(
            173,
            0,
            674,
            0,
            717,
            0,
            2883,
            1,
            1620,
            1,
            86,
            4,
            2044,
            4,
            27,
            4,
            50,
            15,
            4341,
            0,
            52380,
            15,
            240,
            0,
            161,
            0,
            80,
            8,
            48296,
            3,
            5328,
            7,
            798342,
            4095,
        )

    /**
     * `Extended_Pictographic` of Unicode 16, the same ranges as the backend's list, as a gap and a length
     * per range, in order (see [inRanges]). Generated from `core/unicode/refused-text-ranges.txt` by
     * `.github/scripts/generate-refused-text.py`. Never edit the numbers by hand.
     */
    private val PICTOGRAPHIC =
        intArrayOf(
            169,
            0,
            5,
            0,
            8078,
            0,
            13,
            0,
            217,
            0,
            23,
            0,
            91,
            5,
            16,
            1,
            368,
            1,
            13,
            0,
            96,
            0,
            71,
            0,
            26,
            10,
            5,
            2,
            200,
            0,
            232,
            1,
            11,
            0,
            10,
            0,
            59,
            3,
            2,
            5,
            2,
            11,
            2,
            113,
            11,
            117,
            3,
            10,
            2,
            0,
            2,
            0,
            7,
            0,
            4,
            0,
            7,
            0,
            11,
            1,
            16,
            0,
            3,
            0,
            5,
            0,
            2,
            0,
            5,
            2,
            2,
            0,
            12,
            4,
            46,
            2,
            10,
            0,
            15,
            0,
            15,
            0,
            373,
            1,
            464,
            2,
            20,
            1,
            52,
            0,
            5,
            0,
            1243,
            0,
            13,
            0,
            602,
            0,
            2,
            0,
            114023,
            255,
            14,
            2,
            32,
            0,
            61,
            5,
            13,
            1,
            15,
            0,
            3,
            9,
            19,
            56,
            28,
            14,
            11,
            0,
            21,
            0,
            3,
            8,
            2,
            3,
            10,
            433,
            6,
            317,
            9,
            265,
            49,
            127,
            117,
            11,
            86,
            42,
            13,
            3,
            57,
            7,
            11,
            5,
            41,
            7,
            31,
            81,
            13,
            46,
            2,
            9,
            2,
            440,
            257,
            1021,
        )

    private const val EMOJI_MODIFIER_FIRST = 0x1F3FB
    private const val EMOJI_MODIFIER_LAST = 0x1F3FF

    // Next to each other: the non-joiner and the joiner, the two variation selectors, the two separators.
    private const val ZERO_WIDTH_NON_JOINER = 0x200C
    private const val ZERO_WIDTH_JOINER = 0x200D
    private const val FIRST_TAG = 0xE0020
    private const val CANCEL_TAG = 0xE007F
    private const val VARIATION_SELECTOR_15 = 0xFE0E
    private const val VARIATION_SELECTOR_16 = 0xFE0F
    private const val BRAILLE_BLANK = 0x2800
    private const val LINE_SEPARATOR = 0x2028
    private const val PARAGRAPH_SEPARATOR = 0x2029
    private const val SUPPLEMENTARY_START = 0x10000
    private const val SURROGATE_SHIFT = 10
    private const val LOW_BITS = 0x3FF
    private const val DELETE = 0x7F
    private const val LAST_C1_CONTROL = 0x9F
    private const val LAST_C0_CONTROL = 0x1F
    private const val FIRST_IGNORABLE = 0x00AD
    private const val FIRST_NONCHARACTER = 0xFDD0
    private const val LAST_NONCHARACTER = 0xFDEF
    private const val PLANE_END_MASK = 0xFFFE
    private const val BMP_PRIVATE_FIRST = 0xE000
    private const val BMP_PRIVATE_LAST = 0xF8FF
    private const val PLANE_15_FIRST = 0xF0000
    private const val NONE = -1

    /**
     * Whether [text] holds a control character that is not in [allowedControls], or any other refused character. One
     * pass over the code points with a constant-size look at the neighbours, so the cost grows with the length of
     * [text] and nothing backtracks.
     */
    fun isRefused(
        text: String,
        allowedControls: Set<Char> = emptySet(),
    ): Boolean {
        var previous = NONE
        var index = 0
        while (index < text.length) {
            val codePoint = codePointAt(text, index)
            if (codePoint == NONE) return true
            val width = if (codePoint >= SUPPLEMENTARY_START) 2 else 1
            if (!isAllowed(codePoint, previous, allowedControls)) return true
            previous = codePoint
            index += width
        }
        return false
    }

    private fun isAllowed(
        codePoint: Int,
        previous: Int,
        allowedControls: Set<Char>,
    ): Boolean =
        when {
            isControl(codePoint) -> codePoint.toChar() in allowedControls
            // The server judges where a joiner or a non-joiner, and a tag character, may stand. See the class text.
            codePoint in ZERO_WIDTH_NON_JOINER..ZERO_WIDTH_JOINER -> true
            codePoint in FIRST_TAG..CANCEL_TAG -> true
            codePoint in VARIATION_SELECTOR_15..VARIATION_SELECTOR_16 -> isEmojiBase(previous)
            codePoint in LINE_SEPARATOR..PARAGRAPH_SEPARATOR || codePoint == BRAILLE_BLANK -> false
            codePoint < FIRST_IGNORABLE -> true
            else -> !inRanges(codePoint, DEFAULT_IGNORABLE) && !isFixedRangeRefused(codePoint)
        }

    /**
     * What the server refuses by a fixed range: the 66 noncharacters (U+FDD0 to U+FDEF, and the last two code points of
     * every plane), and private use, which draws differently on every device (the BMP area, and planes 15 and 16, whose
     * last two code points are noncharacters and so refused all the same).
     */
    private fun isFixedRangeRefused(codePoint: Int) =
        codePoint in FIRST_NONCHARACTER..LAST_NONCHARACTER ||
            (codePoint and PLANE_END_MASK) == PLANE_END_MASK ||
            codePoint in BMP_PRIVATE_FIRST..BMP_PRIVATE_LAST ||
            codePoint >= PLANE_15_FIRST

    private fun isControl(codePoint: Int) = codePoint <= LAST_C0_CONTROL || codePoint in DELETE..LAST_C1_CONTROL

    /** What a variation selector may follow: an emoji, a modifier, or the base of a keycap (`1`, `#`, `*`). */
    private fun isEmojiBase(codePoint: Int): Boolean =
        codePoint != NONE &&
            (
                isPictographic(codePoint) ||
                    isModifier(codePoint) ||
                    codePoint in '0'.code..'9'.code ||
                    codePoint == '#'.code ||
                    codePoint == '*'.code
            )

    private fun isModifier(codePoint: Int) = codePoint in EMOJI_MODIFIER_FIRST..EMOJI_MODIFIER_LAST

    private fun isPictographic(codePoint: Int) = inRanges(codePoint, PICTOGRAPHIC)

    /**
     * Whether [codePoint] is in one of the ranges [ranges] holds, in order. Each range is two numbers: how far its
     * first code point is past the last of the range before, and how many more code points it holds. Counting from the
     * last one keeps the numbers short, which keeps the page's download small.
     */
    private fun inRanges(
        codePoint: Int,
        ranges: IntArray,
    ): Boolean {
        var last = 0
        var at = 0
        while (at < ranges.size) {
            val first = last + ranges[at]
            if (codePoint < first) return false
            last = first + ranges[at + 1]
            if (codePoint <= last) return true
            at += 2
        }
        return false
    }

    /** The code point at [index], or [NONE] for a surrogate that is not half of a pair. */
    private fun codePointAt(
        text: String,
        index: Int,
    ): Int {
        val char = text[index]
        return when {
            char.isHighSurrogate() -> {
                val low = text.getOrNull(index + 1)
                if (low != null && low.isLowSurrogate()) {
                    SUPPLEMENTARY_START + ((char.code and LOW_BITS) shl SURROGATE_SHIFT) + (low.code and LOW_BITS)
                } else {
                    NONE
                }
            }
            char.isLowSurrogate() -> NONE
            else -> char.code
        }
    }
}
