// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// A pasted list, one title per line.

import { cut, isBlank, oneLine } from "./cellText";
import type { Problem } from "./messages";
import { MAX_CELL, MAX_ROWS, RowBuilder, type Table } from "./table";

const MAX_BYTES = 1024 * 1024;
/** A bullet, or a number with a dot or a bracket, and the space behind it. A year or "7 Days" has neither. */
const MARKER = /^(?:[-*\u2022\u25e6\u2013\u00b7]|\d{1,6}[.)])\s+/;

interface Line {
    number: number;
    text: string;
}

export type PastedList = { table: Table; repeatedLines: number; commaTitles: number | null };

/** Drops bullets and numbers, only when at least nine of ten lines have one. */
function withoutMarkers(lines: Line[]): Line[] {
    const marked = lines.filter((line) => MARKER.test(line.text)).length;
    if (marked * 10 < lines.length * 9) return lines;
    return lines.map((line) => ({ number: line.number, text: line.text.replace(MARKER, "") }));
}

/** The lines of a text that hold something, numbered and without their markers, and how many between them are empty. */
export function listLines(text: string): { lines: Line[]; blank: number } {
    const all = text.split(/\r\n|\r|\n/).map((line, at) => ({ number: at + 1, text: oneLine(line) }));
    const filled = all.filter((line) => line.text !== "");
    // Empty lines after the last title are how a text ends, not something of it.
    const last = filled.at(-1)?.number ?? 0;
    return { lines: withoutMarkers(filled), blank: last - filled.length };
}

const LINES = /[^\r\n]+/g;
const BETWEEN_COMMAS = /[^,]+/g;

/** How many of the [parts] of [text] hold something, counted without keeping them: a text may have 500,000 lines. */
function countFilled(text: string, parts: RegExp): number {
    let count = 0;
    for (const [part] of text.matchAll(parts)) if (!isBlank(part)) count++;
    return count;
}

const atCommas = (text: string) => text.split(",").map(oneLine).filter(Boolean);

/**
 * [splitCommas] is null until the player said whether one line with commas is several titles. Split titles are
 * numbered by their place in the line, since they share it.
 */
export function readList(text: string, splitCommas: boolean | null): PastedList | { problem: Problem } {
    // The first check keeps an endless text from being encoded at all.
    if (text.length > MAX_BYTES || new TextEncoder().encode(text).length > MAX_BYTES) {
        return { problem: { code: "big" } };
    }
    const total = countFilled(text, LINES);
    if (total > MAX_ROWS) return { problem: { code: "rows", rows: total } };
    let { lines } = listLines(text);
    const [only] = lines;
    let commaTitles: number | null = null;
    if (only && lines.length === 1 && only.text.includes(",")) {
        const parts = countFilled(only.text, BETWEEN_COMMAS);
        if (splitCommas === null && parts > 1) commaTitles = parts;
        if (splitCommas) {
            if (parts > MAX_ROWS) return { problem: { code: "rows", rows: parts } };
            lines = atCommas(only.text).map((part, at) => ({ number: at + 1, text: part }));
        }
    }
    const seen = new Set<string>();
    const rows = [];
    for (const line of lines) {
        if (line.text === "" || seen.has(line.text)) continue;
        seen.add(line.text);
        const record = new RowBuilder();
        record.put(0, cut(line.text, MAX_CELL), line.text.length > MAX_CELL);
        rows.push(record.row(line.number));
    }
    if (rows.length === 0) return { problem: { code: "empty" } };
    const table: Table = { format: "list", keys: null, nested: new Set(), rows, total: rows.length };
    return { table, repeatedLines: lines.filter((line) => line.text !== "").length - rows.length, commaTitles };
}
