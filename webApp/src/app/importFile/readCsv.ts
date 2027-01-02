// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// CSV as RFC 4180 writes it, with the separators and habits spreadsheets have. One walk over the text.

import { unguard, unguardInside } from "./formulaGuard";
import { isReasonColumn } from "./knownWords";
import type { Problem } from "./messages";
import { MAX_CELL, MAX_ROWS, RowBuilder, type SourceRow, type Table } from "./table";

/** Where two fit equally well the first wins, but see [LOOSE_COMMA]. */
const SEPARATORS = [";", ",", "\t", "|"];
/**
 * A comma that does not stand between digits. With one outside quotes, a comma that fits as well as the semicolon wins:
 * only a decimal comma should not split a file with semicolons.
 */
const LOOSE_COMMA = /(?:^|\D),|,(?:\D|$)/;
/** How many rows decide which separator a file uses. */
const SAMPLE = 20;
const QUOTE = 34;
const LINE_FEED = 10;
const CARRIAGE_RETURN = 13;

/** How much of a cell is kept while it is read, and what takes the guards off. */
interface Cell {
    room: number;
    read(value: string): string;
}

/** Any file: an apostrophe at the start may be a guard, which does not count against the limit of a cell. */
const FOREIGN: Cell = { room: MAX_CELL + 1, read: unguard };
/** The download's own file has guards inside its cells too, at most one for each of their characters. */
const OWN: Cell = { room: 2 * MAX_CELL + 1, read: (value) => unguardInside(unguard(value)) };

/**
 * Walks the records of [text] from [start] and hands each to [visit] with its number, as a spreadsheet counts them,
 * until [visit] answers false. With semicolons, [visit] also learns whether the record has a [LOOSE_COMMA]. Gives the
 * line on which a quote opens that is never closed, or null.
 */
function eachRecord(
    text: string,
    start: number,
    firstLine: number,
    separator: string,
    visit: (row: SourceRow, looseComma: boolean) => boolean,
    cell: Cell = FOREIGN,
): number | null {
    const end = text.length;
    const separatorCode = separator.charCodeAt(0);
    let at = start;
    let line = firstLine;
    let number = 0;
    while (at < end) {
        const record = new RowBuilder();
        let looseComma = false;
        for (let column = 0; ; column++) {
            let value = "";
            let long = false;
            const add = (from: number, to: number) => {
                const room = cell.room - value.length;
                if (to - from > room) long = true;
                value += text.slice(from, Math.min(to, from + room));
            };
            if (text.charCodeAt(at) === QUOTE) {
                const openedOn = line;
                for (let from = at + 1; ; ) {
                    const quote = text.indexOf('"', from);
                    if (quote < 0) return openedOn;
                    for (let inside = from; inside < quote; inside++) {
                        const code = text.charCodeAt(inside);
                        if (code === LINE_FEED) line++;
                        if (code === CARRIAGE_RETURN && text.charCodeAt(inside + 1) !== LINE_FEED) line++;
                    }
                    const doubled = text.charCodeAt(quote + 1) === QUOTE;
                    add(from, doubled ? quote + 1 : quote);
                    at = quote + (doubled ? 2 : 1);
                    if (!doubled) break;
                    from = at;
                }
            }
            // What follows the closing quote, or the whole of a cell without one. A quote in here is a character.
            let rest = at;
            while (rest < end) {
                const code = text.charCodeAt(rest);
                if (code === separatorCode || code === LINE_FEED || code === CARRIAGE_RETURN) break;
                rest++;
            }
            add(at, rest);
            looseComma ||= separator === ";" && LOOSE_COMMA.test(text.slice(at, rest));
            record.put(column, cell.read(value), long);
            at = rest + 1;
            if (rest < end && text.charCodeAt(rest) === separatorCode) continue;
            if (text.charCodeAt(rest) === CARRIAGE_RETURN && text.charCodeAt(at) === LINE_FEED) at++;
            line++;
            break;
        }
        number++;
        if (!visit(record.row(number), looseComma)) return null;
    }
    return null;
}

/** The separator that gives the most rows of the sample the same number of columns, which is two or more. */
function mostEvenSeparator(text: string, start: number): string {
    let best = { separator: ",", rows: 0, columns: 1 };
    let looseComma = false;
    for (const separator of SEPARATORS) {
        const widths = new Map<number, number>();
        let sampled = 0;
        eachRecord(text, start, 1, separator, (row, loose) => {
            if (row.filled === 0) return true;
            widths.set(row.width, (widths.get(row.width) ?? 0) + 1);
            looseComma ||= loose;
            return ++sampled < SAMPLE;
        });
        let columns = 1;
        let rows = 0;
        for (const [width, count] of widths) {
            if (count > rows || (count === rows && width > columns)) [columns, rows] = [width, count];
        }
        if (columns < 2) continue;
        const share = rows / sampled;
        const tie = share === best.rows && columns === best.columns;
        const wins = share > best.rows || (share === best.rows && columns > best.columns);
        if (wins || (tie && separator === "," && looseComma)) {
            best = { separator, rows: share, columns };
        }
    }
    return best.separator;
}

/** Excel's first line `sep=;`, which names the separator and is not a row. */
function separatorLine(text: string): { separator: string; next: number } | null {
    const match = /^sep=([,;\t|])(\r\n|\r|\n|$)/i.exec(text.slice(0, 7));
    return match?.[1] ? { separator: match[1], next: match[0].length } : null;
}

/** Whether the file is a download of left-out rows, read at [separator]. Its last column name says that it is one. */
function isOwnDownload(text: string, start: number, separator: string): boolean {
    let own = false;
    eachRecord(text, start, 1, separator, (row) => {
        if (row.filled === 0) return true;
        own = row.filled > 1 && isReasonColumn(row.cells[row.filled - 1] ?? "");
        return false;
    });
    return own;
}

export function readCsv(text: string): { table: Table } | { problem: Problem } {
    const named = separatorLine(text);
    const start = named?.next ?? 0;
    // The download is written with commas, whatever its column names hold, so nothing has to be guessed for it.
    const separator = named?.separator ?? (isOwnDownload(text, start, ",") ? "," : mostEvenSeparator(text, start));
    const cell = isOwnDownload(text, start, separator) ? OWN : FOREIGN;
    const rows: SourceRow[] = [];
    let total = 0;
    const openQuote = eachRecord(
        text,
        start,
        named ? 2 : 1,
        separator,
        (row) => {
            if (row.filled === 0) return true;
            total++;
            // One more than the limit, which may be the row with the names.
            if (rows.length <= MAX_ROWS) rows.push(row);
            return true;
        },
        cell,
    );
    if (openQuote !== null) return { problem: { code: "broken", line: openQuote } };
    if (total === 0) return { problem: { code: "empty" } };
    return { table: { format: "csv", keys: null, nested: new Set(), rows, total } };
}
