// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.web

/**
 * The one character that stands for [label] in the header's avatar and on Profile, or null when it has none and the
 * page shows the user icon instead. It is the first grapheme cluster that starts with a letter or a digit, in capitals,
 * so a leading symbol, space, or emoji is skipped and an accent or a joined emoji is never cut apart.
 *
 * [clusters] splits a text into grapheme clusters, or answers null when the browser cannot. Then the first letter or
 * digit stands in with the combining marks that follow it.
 */
internal fun initialOf(
    label: String?,
    clusters: (String) -> List<String>? = ::graphemeClusters,
): String? {
    val text = label?.trim().orEmpty()
    if (text.isEmpty()) return null
    val first =
        clusters(text)?.firstOrNull { cluster -> LetterOrDigit.containsMatchIn(cluster.firstCodePoint()) }
            ?: LetterOrDigitWithMarks.find(text)?.value
    return first?.capitalized()
}

private val LetterOrDigit = Regex("^[\\p{L}\\p{Nd}]")
private val LetterOrDigitWithMarks = Regex("[\\p{L}\\p{Nd}]\\p{M}*")

/** The text's first code point, whole when it is outside the Basic Multilingual Plane. */
private fun String.firstCodePoint(): String {
    val high = firstOrNull() ?: return ""
    return if (high.isHighSurrogate() && length > 1 && this[1].isLowSurrogate()) substring(0, 2) else high.toString()
}

/**
 * [this] in capitals for every language alike, never the device's own rules. A letter that grows when capitalized,
 * such as the German sharp s, which becomes two letters, stays as it was: one avatar character cannot hold two.
 */
private fun String.capitalized(): String = uppercase().takeIf { it.length == length } ?: this

private fun graphemeClusters(text: String): List<String>? = if (hasSegmenter()) segment(text).toList() else null

private fun hasSegmenter(): Boolean = js("typeof Intl !== 'undefined' && typeof Intl.Segmenter === 'function'")

private fun segment(text: String): Array<String> =
    js(
        """Array.from((new Intl.Segmenter(undefined, {granularity: 'grapheme'})).segment(text),
        function (part) { return part.segment; })""",
    )
