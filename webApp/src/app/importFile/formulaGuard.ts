// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// A spreadsheet runs a cell that starts like a formula, and one set to another separator starts a cell inside a value.
// The download puts an apostrophe in front of both, and the reader takes it off again, so the value is the same after a
// round trip.

/**
 * `= + - @` and their full-width forms, a tab, or a line break, behind any apostrophes the value has of its own, and
 * behind spaces, which a spreadsheet may trim.
 */
const FORMULA_START = /^[' ]*[=+\-@\uff1d\uff0b\uff0d\uff20\t\r\n]/;
// Inside a value a formula can begin behind a separator or a line break, also behind one quote there, which a
// spreadsheet reads as an empty quoted part. No lookbehind: Safari has it only from 16.4.
const UNGUARDED_INSIDE = /([,;\t|\r\n])(?='*"?[=+\-@\uff1d\uff0b\uff0d\uff20])/g;
const GUARDS_INSIDE = /([,;\t|\r\n])'(?='*"?[=+\-@\uff1d\uff0b\uff0d\uff20])/g;

export function guard(value: string): string {
    const inside = value.replace(UNGUARDED_INSIDE, "$1'");
    return FORMULA_START.test(value) ? `'${inside}` : inside;
}

/** Takes off the apostrophe at the start, which a file of any origin may carry. */
export function unguard(value: string): string {
    return value.startsWith("'") && FORMULA_START.test(value) ? value.slice(1) : value;
}

/** Takes off the apostrophes inside a value. Only for the download's own file, so no other file loses one. */
export function unguardInside(value: string): string {
    return value.replace(GUARDS_INSIDE, "$1");
}
