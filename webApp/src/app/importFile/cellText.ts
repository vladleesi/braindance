// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// What is done to the text of a cell before anything reads it. Every pattern here makes one pass and cannot go back
// over the text.

const CONTENT = /[^\s\p{Cc}\p{Cs}]/u;
const SPACES = /\s+/g;
/** Control characters and halves of a character that lost their other half. */
const REFUSED = /[\p{Cc}\p{Cs}]/gu;
/** As [REFUSED], but line breaks and tabs stay. */
const REFUSED_IN_NOTES = /[^\P{Cc}\t\n]|\p{Cs}/gu;
const REFUSED_IN_TEXT = /[^\P{Cc}\t\n\r]|\p{Cs}/gu;

/** Whether nothing would be left of [value] once cleaned. */
export function isBlank(value: string): boolean {
    return value === "" || !CONTENT.test(value);
}

/** [value] on one line, trimmed, with spaces collapsed and without control characters. */
export function oneLine(value: string): string {
    return value.replace(SPACES, " ").replace(REFUSED, "").replace(SPACES, " ").trim();
}

/** [value] as notes keep it: trimmed, `\n` for every line break, and no control character but that and the tab. */
export function manyLines(value: string): string {
    return value.replace(/\r\n?/g, "\n").replace(REFUSED_IN_NOTES, "").trim();
}

/** [value] without control characters but line breaks and tabs, and without halves of a character. */
export function withoutRefused(value: string): string {
    return value.replace(REFUSED_IN_TEXT, "");
}

/** At most [length] UTF-16 units of [value], never ending in half a character. */
export function cut(value: string, length: number): string {
    if (value.length <= length) return value;
    const last = value.charCodeAt(length - 1);
    return value.slice(0, last >= 0xd800 && last <= 0xdbff ? length - 1 : length).trimEnd();
}

/** The start of [value] on one line, short enough to show as an example. */
export function example(value: string): string {
    return cut(oneLine(value.slice(0, 200)), 80);
}
