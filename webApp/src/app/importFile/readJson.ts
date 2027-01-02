// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// A list of objects as rows. The names in the file are only ever values here, never the keys of an object of ours.

import type { Problem } from "./messages";
import { MAX_CELL, MAX_COLUMNS, MAX_ROWS, RowBuilder, type SourceRow, type Table } from "./table";

const MAX_DEPTH = 20;
const MAX_VALUES = 1_000_000;

const NUMBER_TOKEN = /-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?/y;

/** Whether the number would be read as another one. Fifteen digits always come through. */
function isInexact(token: string): boolean {
    const [mantissa = ""] = token.split(/[eE]/);
    const digits = mantissa.replace(/[-.]/g, "").replace(/^0+/, "");
    const value = Number(token);
    return digits.length > 15 || !Number.isFinite(value) || (value === 0 && digits !== "");
}

/** A name as JSON means it, so that two ways of writing one are the same. */
function nameOf(written: string): string {
    if (!written.includes("\\")) return written;
    try {
        return JSON.parse(`"${written}"`);
    } catch {
        // The file is not JSON, which parsing it says.
        return written;
    }
}

interface Measure {
    overLimit: boolean;
    /** Whether the text ends inside a string, an object, or a list. */
    endsOpen: boolean;
    /** Whether an object holds one name twice, of which parsing would keep only the last. */
    repeated: boolean;
    /** Where the numbers stand that parsing would change. */
    inexact: [from: number, to: number][];
}

/** Walks the text once before it is parsed. */
function measure(text: string): Measure {
    const found: Measure = { overLimit: false, endsOpen: false, repeated: false, inexact: [] };
    /** The names of each open object, and null for each open list. */
    const open: (Set<string> | null)[] = [];
    let values = 1;
    let inString = false;
    let nameNext = false;
    let nameFrom = -1;
    for (let at = 0; at < text.length; at++) {
        const char = text[at] as string;
        if (inString) {
            if (char === "\\") at++;
            else if (char === '"') {
                inString = false;
                const names = open.at(-1);
                if (nameFrom >= 0 && names) {
                    const name = nameOf(text.slice(nameFrom, at));
                    found.repeated ||= names.has(name);
                    names.add(name);
                }
                nameFrom = -1;
            }
        } else if (char === '"') {
            inString = true;
            if (nameNext) nameFrom = at + 1;
            nameNext = false;
        } else if (char === "{" || char === "[") {
            open.push(char === "{" ? new Set() : null);
            nameNext = char === "{";
            if (open.length > MAX_DEPTH) return { ...found, overLimit: true };
            let next = at + 1;
            while (next < text.length && " \t\r\n".includes(text[next] as string)) next++;
            if (text[next] !== "}" && text[next] !== "]") values++;
        } else if (char === "}" || char === "]") {
            open.pop();
            nameNext = false;
        } else if (char === ",") {
            values++;
            nameNext = Boolean(open.at(-1));
        } else if (char === "-" || (char >= "0" && char <= "9")) {
            NUMBER_TOKEN.lastIndex = at;
            const token = NUMBER_TOKEN.exec(text)?.[0];
            if (token) {
                if (isInexact(token)) found.inexact.push([at, at + token.length]);
                at += token.length - 1;
            }
        }
        if (values > MAX_VALUES) return { ...found, overLimit: true };
    }
    found.endsOpen = inString || open.length > 0;
    return found;
}

/** [text] with each of [numbers] as a string, so that a cell holds it as it was written. */
function quoted(text: string, numbers: Measure["inexact"]): string {
    let result = "";
    let from = 0;
    for (const [start, end] of numbers) {
        result += `${text.slice(from, start)}"${text.slice(start, end)}"`;
        from = end;
    }
    return result + text.slice(from);
}

type JsonObject = Record<string, unknown>;

const isObject = (value: unknown): value is JsonObject =>
    typeof value === "object" && value !== null && !Array.isArray(value);

/** A list of objects with at least one in it. An empty place in it is null. */
const isListOfObjects = (value: unknown): value is (JsonObject | null)[] =>
    Array.isArray(value) && value.every((item) => item === null || isObject(item)) && value.some(isObject);

const isEmptyList = (value: unknown) => Array.isArray(value) && value.every((item) => item === null);

/** The list itself, or the only one an object holds. */
function findList(value: unknown): (JsonObject | null)[] | Problem {
    const places = Array.isArray(value) ? [value] : isObject(value) ? Object.values(value) : [];
    const lists = places.filter(isListOfObjects);
    const [list] = lists;
    if (list && lists.length === 1) return list;
    return lists.length === 0 && places.some(isEmptyList) ? { code: "empty" } : { code: "type" };
}

const isScalar = (value: unknown) => value === null || typeof value !== "object";

/** A value as a cell. `nested` is an object or a list too deep to be a column, kept as its JSON for a download. */
function toCell(value: unknown): { text: string; nested: boolean } {
    if (value === null) return { text: "", nested: false };
    if (Array.isArray(value) && value.every(isScalar)) {
        return { text: value.filter((item) => item !== null).join(", "), nested: false };
    }
    if (typeof value === "object") return { text: JSON.stringify(value), nested: true };
    return { text: String(value), nested: false };
}

/** Grouvee's export, which holds other lists and the account beside the games. Only the games are read. */
const isGrouvee = (value: unknown): value is JsonObject & { collection: unknown[] } =>
    isObject(value) &&
    "export_format_version" in value &&
    isObject(value.account) &&
    Array.isArray(value.collection) &&
    // Another app may keep a "collection" too, which is read as any other list.
    value.collection.every((game) => game === null || (isObject(game) && "shelves" in game));

/** [whole] keeps an object inside a game as one cell of JSON, as Grouvee's CSV writes it. */
function toTable(items: (JsonObject | null)[], whole: boolean): { table: Table } | { problem: Problem } {
    // A field inside another is found by its parent, then by itself, so a parent's name is held once however many
    // fields it has, and a key with a dot in it stays another column.
    const own = new Map<string, number>();
    const inside = new Map<string, Map<string, number>>();
    let count = 0;
    const keys: string[] = [];
    const nested = new Set<number>();
    const rows: SourceRow[] = [];
    let total = 0;
    items.forEach((item, at) => {
        if (!item) return;
        const record = new RowBuilder();
        const put = (columns: Map<string, number>, key: string, value: unknown, parent?: string) => {
            let column = columns.get(key);
            if (column === undefined) {
                column = count++;
                columns.set(key, column);
                if (column < MAX_COLUMNS) {
                    const path = parent === undefined ? key : `${parent.slice(0, MAX_CELL)}.${key.slice(0, MAX_CELL)}`;
                    keys.push(path.slice(0, MAX_CELL));
                }
            }
            const cell = toCell(value);
            if (cell.nested && column < MAX_COLUMNS) nested.add(column);
            record.put(column, cell.text);
        };
        for (const [key, value] of Object.entries(item)) {
            if (isObject(value) && !whole) {
                const fields = inside.get(key) ?? new Map<string, number>();
                inside.set(key, fields);
                for (const [inner, innerValue] of Object.entries(value)) put(fields, inner, innerValue, key);
            } else {
                put(own, key, value);
            }
        }
        const row = record.row(at + 1);
        if (row.filled === 0) return;
        total++;
        if (rows.length < MAX_ROWS) rows.push(row);
    });
    if (total === 0) return { problem: { code: "empty" } };
    if (total > MAX_ROWS) return { problem: { code: "rows", rows: total } };
    if (count > MAX_COLUMNS) return { problem: { code: "columns", columns: count } };
    return { table: { format: "json", keys, nested, rows, total } };
}

/** [syntax] says that the text is not JSON at all, so it may be something else. */
export function readJson(text: string): { table: Table } | { problem: Problem; syntax?: true } {
    const { overLimit, endsOpen, repeated, inexact } = measure(text);
    const broken: { problem: Problem } = { problem: { code: "broken", line: null } };
    if (overLimit) return broken;
    let value: unknown;
    try {
        value = JSON.parse(text);
    } catch {
        // The parser's message quotes the file, so nothing of it is used. A file that ends early says on which line.
        const line = endsOpen ? text.trimEnd().split("\n").length : null;
        return { problem: { code: "broken", line }, syntax: true };
    }
    if (repeated) return { problem: { code: "repeated" } };
    if (inexact.length > 0) value = JSON.parse(quoted(text, inexact));
    // A constant, so that the check below says what it holds.
    const held = value;
    const grouvee = isGrouvee(held);
    const list = findList(grouvee ? held.collection : held);
    return Array.isArray(list) ? toTable(list, grouvee) : { problem: list };
}
