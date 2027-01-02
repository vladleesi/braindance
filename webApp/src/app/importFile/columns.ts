// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The columns of a table: whether the first row names them, how many there are, and what each is taken for.

import { isBlank, oneLine } from "./cellText";
import { isNumberOrDate } from "./cellValues";
import { columnUse, isReasonColumn, namesColumn } from "./knownWords";
import type { Problem, Source, Use } from "./messages";
import { MAX_COLUMNS, MAX_ROWS, type SourceRow, type Table } from "./table";

/** A table read with or without a row of column names. */
export interface View {
    format: Table["format"];
    /** One for each column, "" where there is none. */
    names: string[];
    /** The rows below the names. */
    rows: SourceRow[];
    /** Those of [rows] with more filled cells than the file has columns. */
    wide: ReadonlySet<SourceRow>;
    nested: ReadonlySet<number>;
    /** The row taken for the names though no cell of it is a known name. Null otherwise. */
    unknownNames: SourceRow | null;
    /** Set for the file of a tracker the reader knows, whose columns need no guessing. */
    uses?: Use[];
    source?: Source;
    /** The column of the playtime the reader wrote from a known file's own, where it did. */
    writtenPlaytime?: number;
}

export const cellOf = (row: SourceRow, column: number) => row.cells[column] ?? "";

/** A cell that only says that there is nothing to say. */
export const NOTHING = /^(?:[-–—?]|n\/?a|none|null)$/i;
/** Uses whose text is taken as it stands: a game may be called "?". */
const AS_WRITTEN: ReadonlySet<Use> = new Set<Use>(["title", "gameId", "status", "notes"]);

/** The cell of the column that is used as [use], on one line. "" without such a column, or where it says nothing. */
export function textOf(row: SourceRow, uses: Use[], use: Use): string {
    const column = uses.indexOf(use);
    if (column < 0) return "";
    const text = oneLine(cellOf(row, column));
    // What is left of a cut cell may read as another value. The mark makes it unreadable, so it is listed or asked
    // about. A title is cut further anyway, and the notes say that they were.
    if (use !== "title" && row.cutCells?.includes(column)) return `${text}\u2026`;
    return AS_WRITTEN.has(use) || !NOTHING.test(text) ? text : "";
}

/**
 * Whether the first row of a CSV file holds column names: a cell is a known name, or a column has text there and only
 * numbers or days below.
 */
export function startsWithNames(table: Table): boolean {
    if (table.format !== "csv") return table.format === "json";
    const [first, ...below] = table.rows;
    if (!first) return false;
    return first.cells.some((cell, column) => {
        const name = oneLine(cell);
        if (namesColumn(name)) return true;
        if (name === "" || NOTHING.test(name) || isNumberOrDate(name)) return false;
        const values = below.map((row) => oneLine(cellOf(row, column))).filter(Boolean);
        return values.length > 0 && values.every(isNumberOrDate);
    });
}

/** How many cells most rows were written with, which stands for the number of columns where no row names them. */
function usualWidth(rows: SourceRow[]): number {
    const counts = new Map<number, number>();
    for (const row of rows) counts.set(row.width, (counts.get(row.width) ?? 0) + 1);
    let usual = [0, 0];
    for (const [width, count] of counts) {
        if (count > (usual[1] ?? 0) || (count === usual[1] && width > (usual[0] ?? 0))) usual = [width, count];
    }
    return usual[0] ?? 0;
}

export function viewOf(table: Table, firstRowIsNames: boolean): { view: View } | { problem: Problem } {
    const { format, nested } = table;
    const header = format === "csv" && firstRowIsNames ? table.rows[0] : undefined;
    const rows = header ? table.rows.slice(1) : table.rows;
    const total = table.total - (header ? 1 : 0);
    if (total === 0) return { problem: { code: "empty" } };
    if (total > MAX_ROWS) return { problem: { code: "rows", rows: total } };
    if (format !== "csv") {
        const names = table.keys?.map(oneLine) ?? [""];
        return { view: { format, names, rows, wide: new Set(), nested, unknownNames: null } };
    }
    const declared = header ? header.width : usualWidth(rows);
    const wide = new Set(rows.filter((row) => row.filled > declared));
    // Empty columns that spreadsheets leave at the end are not columns.
    const columns = rows.reduce(
        (most, row) => (row.filled <= declared ? Math.max(most, row.filled) : most),
        header?.filled ?? 0,
    );
    // The reason column of a download does not count, so that the file of a full table comes back. Past the last
    // column it is not one to take anything from either.
    const own = header && isReasonColumn(cellOf(header, columns - 1)) ? 1 : 0;
    if (columns - own > MAX_COLUMNS) return { problem: { code: "columns", columns: columns - own } };
    if (wide.size * 2 > rows.length) return { problem: { code: "broken", line: null } };
    const names = Array.from({ length: Math.min(columns, MAX_COLUMNS) }, (_, column) => {
        const cell = header ? cellOf(header, column) : "";
        return isBlank(cell) ? "" : oneLine(cell);
    });
    const unknownNames = header && !header.cells.some((cell) => namesColumn(oneLine(cell))) ? header : null;
    return { view: { format, names, rows, wide, nested, unknownNames } };
}

/** The reader's first guess: a column is taken by its name, and the first of two names for one use wins. */
export function guessUses(view: View): Use[] {
    if (view.uses) return view.uses;
    if (view.format === "list") return ["title"];
    const taken = new Set<Use>();
    return view.names.map((name, column) => {
        const use = view.nested.has(column) ? null : columnUse(name);
        if (!use || taken.has(use)) return "unused";
        taken.add(use);
        return use;
    });
}
