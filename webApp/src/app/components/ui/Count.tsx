// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import "./count.css";

/**
 * A count beside a title, as the boards draw it: the number as an italic numeral, then its word in muted type, in one
 * phrase such as "33 games". It is plain inline text with a real space, so a screen reader reads one phrase and
 * `textContent` is the phrase. A number that Kotlin formatted ("12,480", or "100+" for a search with more to load)
 * comes in as [number], and the [word] follows the count's plural.
 */
export function Count({ number, word }: { number: string; word: string }) {
    return (
        <span className="bd-count">
            <span className="bd-numeral">{number}</span> {word}
        </span>
    );
}

/**
 * The place of a count that is not known yet, as tall as a count and drawn as nothing, so the games under it do not
 * move when the count arrives. It is hidden from screen readers.
 */
export function CountPlace() {
    return (
        <span className="bd-count bd-count--place">
            <span className="bd-numeral">0</span> games
        </span>
    );
}
