// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// What a CSV file, a JSON file, or a pasted list turns into before anyone asks what its columns mean, and the limits
// on it.

import { isBlank } from "./cellText";
import type { ChangeKind, Summary, Use } from "./messages";

export const MAX_ROWS = 5000;
export const MAX_COLUMNS = 100;
export const MAX_CELL = 10_000;
/** The most of a title that is taken. */
export const MAX_TITLE = 200;
/** The most a file may hold, in bytes. */
export const MAX_FILE_BYTES = 5 * 1024 * 1024;
/** The longest note a game keeps. */
export const MAX_NOTES = 2000;
/** One cell over the limit is kept, which is where the reason column of a download of a full table stands. */
export const KEPT_CELLS = MAX_COLUMNS + 1;

/** What a known file says that no column holds, and the [uses] without which nobody has to hear it. */
export type Found = [uses: Use[], kind: ChangeKind, value: string];

export interface SourceRow {
    /** The number the player knows the row by. */
    number: number;
    /** By position, at most [KEPT_CELLS]. A JSON row may have holes, which mean the same as "". */
    cells: string[];
    /** The position after the last cell with something in it. */
    filled: number;
    /** How many cells the row was written with. */
    width: number;
    /** The columns whose cell was longer than [MAX_CELL] and was cut. Null when none was. */
    cutCells: number[] | null;
    /** Only a row of a known file has it. */
    found?: Found[];
    /** Only a row of a known file has it, and the rows of one game have the same. */
    game?: object;
    /** Only a row of a known file has it: how much it says of where its game stands, the lower the more. */
    rank?: number;
}

export interface Table {
    format: Summary["format"];
    /** The names of JSON's columns. Null for CSV, where the first row may name them, and for a list. */
    keys: string[] | null;
    /** The columns of JSON that hold objects inside objects, which the import does not use. */
    nested: ReadonlySet<number>;
    /** The rows with something in them, the one with the names included. A table over the limit keeps one more. */
    rows: SourceRow[];
    /** As [rows], counted to the end of the file. */
    total: number;
}

/** One row being filled, cell by cell. */
export class RowBuilder {
    private cells: string[] = [];
    private cutCells: number[] | null = null;
    private filled = 0;
    private width = 0;

    /** Puts [value] at [column]. [wasCut] says that a longer value was cut before it got here. */
    put(column: number, value: string, wasCut = false): void {
        this.width = Math.max(this.width, column + 1);
        const long = wasCut || value.length > MAX_CELL;
        // Behind a cut there may be anything, so a cut cell is never an empty one.
        const blank = !long && isBlank(value);
        if (!blank) this.filled = Math.max(this.filled, column + 1);
        if (column >= KEPT_CELLS) return;
        this.cells[column] = value.length > MAX_CELL ? value.slice(0, MAX_CELL) : value;
        if (long) {
            this.cutCells ??= [];
            this.cutCells.push(column);
        }
    }

    row(number: number): SourceRow {
        const { cells, filled, width, cutCells } = this;
        return { number, cells, filled, width, cutCells };
    }
}
