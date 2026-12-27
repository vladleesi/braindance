// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

const LETTER_OR_DIGIT = /^[\p{L}\p{Nd}]/u;
const LETTER_OR_DIGIT_WITH_MARKS = /[\p{L}\p{Nd}]\p{M}*/u;

/**
 * The one character that stands for [label] in the header's avatar and on Profile, or null when it has none and the
 * page shows the user icon instead. It is the first grapheme cluster that starts with a letter or a digit, in capitals,
 * so a leading symbol, space, or emoji is skipped and an accent or a joined emoji is never cut apart.
 *
 * [clusters] splits a text into grapheme clusters, or answers null when the browser cannot. Then the first letter or
 * digit stands in with the combining marks that follow it.
 */
export function initialOf(
    label: string | null | undefined,
    clusters: (text: string) => string[] | null = graphemeClusters,
): string | null {
    const text = label?.trim() ?? "";
    if (text === "") return null;
    const first =
        clusters(text)?.find((cluster) => LETTER_OR_DIGIT.test(cluster)) ??
        text.match(LETTER_OR_DIGIT_WITH_MARKS)?.[0] ??
        null;
    return first === null ? null : capitalized(first);
}

/**
 * [text] in capitals for every language alike, never the device's own rules. A letter that grows when capitalized, such
 * as the German sharp s, which becomes two letters, stays as it was: one avatar character cannot hold two.
 */
function capitalized(text: string): string {
    const upper = text.toUpperCase();
    return upper.length === text.length ? upper : text;
}

function graphemeClusters(text: string): string[] | null {
    if (typeof Intl === "undefined" || typeof Intl.Segmenter !== "function") return null;
    return Array.from(new Intl.Segmenter(undefined, { granularity: "grapheme" }).segment(text), (part) => part.segment);
}
