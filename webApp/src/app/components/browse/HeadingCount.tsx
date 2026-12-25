// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * The number after a section's heading, a muted numeral. It stays outside the h2, so the section keeps its name, and
 * its word is hidden text, so a screen reader hears "5 events" and sighted readers see the number alone. Its look is
 * `eventSection.css`, which the pages that draw it load.
 */
export function HeadingCount({ count, word }: { count: number; word: string }) {
    return (
        <span className="bd-count-header__count">
            <span className="bd-numeral">{count}</span>
            <span className="bd-visually-hidden"> {word}</span>
        </span>
    );
}
