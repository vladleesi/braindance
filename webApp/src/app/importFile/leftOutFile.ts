// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The download of the rows that did not come in: the file's own columns and why each row is here, as CSV a
// spreadsheet opens and the reader takes back.

import { withoutRefused } from "./cellText";
import { cellOf, type View } from "./columns";
import { guard } from "./formulaGuard";
import { REASON_COLUMN, type Unit } from "./knownWords";
import type { Choices, Use } from "./messages";
import { MAX_COLUMNS } from "./table";

/** A name the reader knows again, for a column the file did not name. */
const NAMES: Record<Exclude<Use, "hours" | "unused">, string> = {
    title: "title",
    gameId: "igdb id",
    platform: "platform",
    status: "status",
    rating: "rating",
    startedOn: "started",
    finishedOn: "finished",
    notes: "notes",
    store: "store",
    achievements: "achievements",
};

function nameOf(use: Use | undefined, unit: Choices["unit"], column: number): string {
    if (use === "hours") {
        const named: Unit | null = unit === "none" ? null : unit;
        return named === "hours" ? "hours" : named ? `playtime ${named}` : "playtime";
    }
    return use && use !== "unused" ? NAMES[use] : `column ${column + 1}`;
}

/** A separator a spreadsheet may split at, a quote, a line break, or a space or an apostrophe at an end. */
const NEEDS_QUOTES = /[,;\t|"\r\n]|^[ ']|[ ']$/;
/** The reader takes a file that starts like this for a web page or for JSON. */
const OTHER_KIND = /^[<{[]/;

function written(cell: string, opensFile: boolean): string {
    // What the reader refuses in a file or takes out of a value is not written, so the file reads back the same.
    const safe = guard(withoutRefused(cell));
    const quoted = NEEDS_QUOTES.test(safe) || (opensFile && OTHER_KIND.test(safe));
    return quoted ? `"${safe.replaceAll('"', '""')}"` : safe;
}

const line = (cells: string[], first = false) => cells.map((cell, at) => written(cell, first && at === 0)).join(",");

/** The whole file, with the byte order mark that makes a spreadsheet read it as UTF-8. */
export function leftOutText(view: View, choices: Choices, asked: { row: number; reason: string }[]): string {
    const byNumber = new Map(view.rows.map((row) => [row.number, row]));
    const found = asked.flatMap(({ row, reason }) => {
        const source = byNumber.get(row);
        return source ? [{ source, reason }] : [];
    });
    // A row that was too wide keeps its extra cells, so the columns go as far as the widest row here, but not past
    // what the reader takes back.
    const widest = found.reduce((most, { source }) => Math.max(most, source.filled), view.names.length);
    const columns = Math.min(widest, MAX_COLUMNS);
    const header = Array.from(
        { length: columns },
        (_, column) => view.names[column] || nameOf(choices.uses[column], choices.unit, column),
    );
    const rows = found.map(({ source, reason }) => {
        const lost = [
            source.cutCells?.some((column) => column < columns) && "a cell was cut at 10,000 characters",
            source.filled > columns && `cells past column ${columns} are missing`,
        ].filter(Boolean);
        const why = lost.length > 0 ? `${reason} (${lost.join(" and ")})` : reason;
        return line([...Array.from({ length: columns }, (_, column) => cellOf(source, column)), why]);
    });
    return `\uFEFF${[line([...header, REASON_COLUMN], true), ...rows].join("\r\n")}\r\n`;
}
