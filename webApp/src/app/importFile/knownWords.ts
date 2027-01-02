// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The words a file may use: names of columns, of statuses, and of stores.

import type { Status, StoreChoice, Use } from "./messages";

/** A column name without case, accents, spaces, `_`, `-`, or brackets. */
const columnKey = (name: string) =>
    name
        .normalize("NFD")
        .replace(/\p{M}/gu, "")
        .toLowerCase()
        .replace(/[\s_\-()[\]]/g, "");

/** A value without case and with one space wherever `_` or `-` stood. */
export const wordKey = (word: string) =>
    word
        .toLowerCase()
        .replace(/[\s_-]+/g, " ")
        .trim();

function byKey<Value>(key: (name: string) => string, entries: [Value, string[]][]): ReadonlyMap<string, Value> {
    return new Map(entries.flatMap(([value, names]) => names.map((name) => [key(name), value] as const)));
}

const COLUMNS = byKey<Use>(columnKey, [
    ["title", ["title", "name", "game", "game title", "game name", "titulo", "nombre", "juego"]],
    // A column "id" is never taken by itself.
    ["gameId", ["igdb id", "igdb"]],
    ["platform", ["platform", "platforms", "system", "console", "plataforma"]],
    ["status", ["status", "state", "play status", "completion status", "estado"]],
    [
        "rating",
        ["rating", "score", "my rating", "my score", "user rating", "user score", "personal rating", "puntuacion"],
    ],
    ["hours", ["hours", "hours played", "playtime", "time played", "total hours", "horas"]],
    ["startedOn", ["started", "start date", "started on", "date started"]],
    [
        "finishedOn",
        ["finished", "finish date", "finished on", "completed on", "date finished", "date completed", "beaten"],
    ],
    ["notes", ["notes", "note", "review", "comment", "comments", "notas"]],
    ["store", ["store", "source", "owned on", "service", "launcher", "tienda"]],
]);

/** Names of a column that mean a header row though nothing is taken from it, the download's own last column too. */
const OTHER_COLUMNS = new Set(
    ["id", "edition", "achievements", "shelf", "shelves", "lists", "tags", "why it was left out"].map(columnKey),
);

/** What may stand beside the word for a unit in the name of a playtime column. */
const UNIT_NAMES = new Set(
    [
        ...["", "played", "playtime", "time played", "total", "total playtime", "total time played"],
        ...["jugado", "jugados", "jugadas", "de juego", "tiempo jugado", "tiempo de juego"],
    ].map(columnKey),
);

export type Unit = "hours" | "minutes" | "seconds";

/** The last column of the download of left-out rows. */
export const REASON_COLUMN = "Why it was left out";
export const isReasonColumn = (name: string) => columnKey(name) === columnKey(REASON_COLUMN);

/**
 * The words for a unit, the first that fits winning: those that count inside a joined name too, as in `minutesplayed`,
 * and those that count only alone.
 */
const UNIT_WORDS: [unit: Unit, joined: string[], alone: string[]][] = [
    ["minutes", ["minutes", "minutos"], ["min", "mins", "minute", "minuto"]],
    ["seconds", ["seconds", "segundos"], ["sec", "secs"]],
    ["hours", ["hours", "horas"], ["hour", "hrs", "hora"]],
    // "Second" and "segundo" also say which one, so any word for hours goes first.
    ["seconds", [], ["second", "segundo"]],
];
/** Names that say too little to be taken for the playtime by themselves. */
const TOO_SHORT = new Set(["min", "sec", "second", "segundo"]);
/** A unit as one letter in brackets, as in "playtime (m)". "Hour(s)" is a plural, so an "s" needs a space before it. */
const BRACKETED = /[([]([hm])[)\]]| [([](s)[)\]]/i;
const LETTERS: Record<string, Unit> = { h: "hours", m: "minutes", s: "seconds" };
/** A plural in brackets, as in "Minute(s)". */
const PLURAL = /\b\(s\)/gi;

/** The words of a column name, without case and accents. `PlayTime_min` is "play", "time", and "min". */
const wordsOfName = (name: string) =>
    name
        .replace(PLURAL, "s")
        .replace(/(\p{Ll})(\p{Lu})/gu, "$1 $2")
        .normalize("NFD")
        .replace(/\p{M}/gu, "")
        .toLowerCase()
        .split(/[^\p{L}\p{N}]+/u)
        .filter(Boolean);

/** The unit a column's name gives, and what the name says without it. */
function splitUnit(name: string): { unit: Unit; rest: string } | null {
    const words = wordsOfName(name);
    let found: { unit: Unit; rest: string } | null = null;
    for (const [unit, joined, alone] of UNIT_WORDS) {
        const rest = words.map((word) =>
            alone.includes(word) ? "" : joined.reduce((left, part) => left.replace(part, ""), word),
        );
        if (rest.every((left, at) => left === words[at])) continue;
        // Words for two units give neither. "Second" alone, listed last, also says which one and does not count then.
        if (found) return joined.length ? null : found;
        found = { unit, rest: rest.join(" ") };
    }
    if (found) return found;
    const match = BRACKETED.exec(name);
    const unit = LETTERS[(match?.[1] ?? match?.[2] ?? "").toLowerCase()];
    return unit ? { unit, rest: name.replace(BRACKETED, "") } : null;
}

/** The unit a column's name gives, or null. */
export const unitOfName = (name: string): Unit | null => splitUnit(name)?.unit ?? null;

/**
 * Whether a column is named for hours and minutes in full, as "Hours:Minutes". Such a name gives neither unit, so only a
 * cell that says its own is read.
 */
export function namesHoursAndMinutes(name: string): boolean {
    const words = wordsOfName(name);
    const rest = words.filter((word) => !["hours", "horas", "minutes", "minutos"].includes(word));
    const both = ["hours", "horas"].some((word) => words.includes(word));
    return (
        both && ["minutes", "minutos"].some((word) => words.includes(word)) && UNIT_NAMES.has(columnKey(rest.join("")))
    );
}

/** What the import does with a column of this name, or null when the name is not one it takes. */
export function columnUse(name: string): Use | null {
    const known = COLUMNS.get(columnKey(name));
    if (known) return known;
    if (namesHoursAndMinutes(name)) return "hours";
    const split = splitUnit(name);
    if (!split || TOO_SHORT.has(wordsOfName(name).join(" "))) return null;
    const rest = columnKey(split.rest);
    return UNIT_NAMES.has(rest) || COLUMNS.get(rest) === "hours" ? "hours" : null;
}

const isColumnName = (name: string) => columnUse(name) !== null || OTHER_COLUMNS.has(columnKey(name));

const STATUSES = byKey<Status>(wordKey, [
    ["playing", ["playing", "currently playing", "now", "in progress", "started", "replaying", "ongoing"]],
    ["completed", ["completed", "complete", "finished", "beaten", "beat", "done"]],
    ["backlog", ["backlog", "unplayed", "never played", "not started", "to play", "plan to play", "owned"]],
    ["paused", ["paused", "on hold", "shelved"]],
    ["dropped", ["dropped", "abandoned", "retired", "quit"]],
    ["wishlist", ["wishlist", "wish list", "wishlisted", "want", "wanted"]],
]);

/** Playnite's own statuses, beside "Not Played" and "Played". Any other in its file is the player's own. */
const PLAYNITE = new Set(["plan to play", "playing", "beaten", "completed", "on hold", "abandoned"]);

/**
 * The status a word stands for, or null for a word the reader asks about. [known] is set for a known file, by its
 * tracker: two columns together make a word of their own, and Playnite's statuses are the only words its file has.
 */
export function statusOfWord(word: string, known?: unknown): Status | null {
    const key = wordKey(word);
    if (known === "playnite") return key === "not played" ? "backlog" : PLAYNITE.has(key) ? statusOfWord(word) : null;
    return STATUSES.get(key) ?? (known && key === "played and mastered" ? "completed" : null);
}

/**
 * Whether a cell can only be the name of a column. "Finished" and "Beaten" are also what a game's status says. A unit
 * in the plural, as "Minute(s)", may be what a cell of a file without names says, so its "(s)" is read apart here,
 * which makes it no plural.
 */
export const namesColumn = (name: string) => isColumnName(name.replace(PLURAL, " (s)")) && statusOfWord(name) === null;

/** Launchers that sell games for PC only, and that the app has no store of their own for. */
const PC_LAUNCHERS = ["ubisoft connect", "ea app", "battle.net"];

const STORES = byKey<StoreChoice>(wordKey, [
    ["other", PC_LAUNCHERS],
    ["steam", ["steam"]],
    ["gog", ["gog", "gog.com"]],
    ["epic", ["epic", "epic games", "epic games store"]],
    ["playstation", ["playstation", "playstation store", "psn"]],
    ["microsoft", ["microsoft", "microsoft store", "xbox"]],
    ["nintendo", ["nintendo", "nintendo eshop", "eshop"]],
    ["ps_plus", ["ps plus", "playstation plus"]],
    ["game_pass", ["game pass", "xbox game pass"]],
    ["ea_play", ["ea play"]],
    ["ubisoft_plus", ["ubisoft+", "ubisoft plus"]],
    ["physical", ["physical", "disc", "cartridge"]],
    ["borrowed", ["borrowed"]],
]);

/** What a store name stands for, or null when the reader does not know it. */
export const placeOfStore = (name: string): StoreChoice | null => STORES.get(wordKey(name)) ?? null;

export const sellsForPcOnly = (store: string) =>
    PC_LAUNCHERS.includes(wordKey(store)) || ["steam", "gog", "epic"].includes(placeOfStore(store) ?? "");
