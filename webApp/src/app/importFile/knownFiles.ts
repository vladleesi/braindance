// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The files of trackers and launchers the reader knows by the names of their columns. Such a file is read as a second
// table: what already says what it means is taken as it stands, and the rest, such as the lists a game is on, is read
// into one column each. Whatever is not understood stays as it is written, so that it is asked about or listed. The
// file's own columns are kept for the download.

import { cut, manyLines, oneLine } from "./cellText";
import { parseGameId, parsePlaytime, two } from "./cellValues";
import { cellOf, type View } from "./columns";
import { sellsForPcOnly, statusOfWord, wordKey } from "./knownWords";
import { dateOf } from "./meaning";
import type { Source, Use } from "./messages";
import { platformIds } from "./platforms";
import { storeNames } from "./survey";
import { type Found, MAX_TITLE, type SourceRow } from "./table";

/** The cell of a row in the column of that name. */
type Cell = (name: string) => string;

interface Format {
    source: Source;
    /** The columns taken as they stand. */
    kept: [name: string, use: Use][];
    /** The columns read into [made], which are not shown by themselves. */
    read: string[];
    /** The columns the file is known by, and one of [oneOf] too. Where not set, every one of [kept] and [read]. */
    needed?: string[];
    oneOf?: string[];
    /**
     * The column that is the same in two rows of one game: the game number where the file has one, since two games can
     * share a title. Without a number it is the title, which is what Kotlin joins such rows by anyway.
     */
    gameColumn: string;
    /** What the tracker writes for nothing in a column taken as it stands, where the reader would take it as a value. */
    emptyMark?: string;
    /** The columns the lists are read from, beside the player's own. One that is not in [read] may be missing. */
    listColumns: string[];
    /** The columns made after the status, each [from] those named, whose values [values] gives in this order. */
    made: [name: string, use: Use, from: string[]][];
    /** The names of the tracker's own lists a row is on. */
    lists(cell: Cell): string[];
    values(cell: Cell, found: Found[], today: Date): string[];
    /** Settles what the rows of one game say against each other. [at] is the place of a column of the read rows. */
    join?(rows: SourceRow[], at: (name: string) => number): void;
}

/** What a tracker writes where it has nothing. */
const NOTHING = /^(?:--|none|null)?$/i;
/** [value] clean, so that nothing compares it while a control character still hides what it is. */
const said = (value: string) => oneLine(value).replace(NOTHING, "");
/** Notes keep every word the player wrote, "none" too. */
const written = (cells: string[]) =>
    cells
        .map((cell) => cell.trim())
        .filter((cell) => cell !== "" && cell !== "--")
        .join("\n\n");

/** A playtime of [seconds] as a cell says it, and "" for none. */
const clock = (seconds: number) =>
    seconds > 0 ? `${Math.floor(seconds / 3600)}:${two(Math.floor(seconds / 60) % 60)}:${two(seconds % 60)}` : "";

/** The list [name] when the cell says yes. Anything else it says, but no, is a word to ask about. */
function listed(name: string, cell: string): string[] {
    const value = said(cell);
    if (!value || /^false$/i.test(value)) return [];
    return [/^(?:true|x)$/i.test(value) ? name : `${name}: ${value}`];
}

/** A score with its best one behind it. What is no number stays as written. */
const scored = (cell: string, best: number) => {
    const value = said(cell);
    return /^\d+(?:[.,]\d+)?$/.test(value) ? `${value}/${best}` : value;
};

const isObject = (value: unknown): value is Record<string, unknown> =>
    typeof value === "object" && value !== null && !Array.isArray(value);

/** The value of a cell that holds JSON, or undefined. Nothing here writes it out again, however deep it is. */
function parsed(cell: string): unknown {
    try {
        return JSON.parse(cell);
    } catch {
        return undefined;
    }
}

/** The names of an object in a cell, as written. A cell that holds no object is one name, which nothing knows. */
function namesIn(cell: string): string[] {
    const value = parsed(cell);
    if (isObject(value)) return Object.keys(value);
    const text = said(cell);
    return text && text !== "[]" ? [cell] : [];
}

const HLTB_TIMES = ["Progress", "Main Story", "Main + Sides", "Completionist"];
/** HowLongToBeat's own columns that are neither taken nor read. */
const HLTB_UNREAD =
    /^(Playthrough|Added|Updated|Co-Op|Multi-Player|(Main Story|Main \+ Sides|Completionist) Notes|Speed (Any|100)%( Notes)?)$/;

/** The longest of the times, which are the player's own, each as hours, minutes, and seconds. */
function longestTime(cell: Cell, found: Found[]): string {
    let longest = { text: "", hours: -1 };
    for (const name of HLTB_TIMES) {
        const text = said(cell(name));
        if (!text) continue;
        const time = /^\d+:\d\d:\d\d$/.test(text) ? parsePlaytime(text, false) : null;
        if (!time || !("hours" in time)) found.push([["hours"], "hoursDropped", text]);
        else if (time.hours > longest.hours) longest = { text, hours: time.hours };
    }
    return longest.text;
}

/** [value] as whole seconds. What is something else is listed and counts as none, as an empty value does. */
function wholeSeconds(value: string, found: Found[]): number {
    if (/^\d{1,9}$/.test(value)) return Number(value);
    if (value) found.push([["hours"], "hoursDropped", value]);
    return 0;
}

/** Grouvee's plays, read into the first start, the last finish, the hours of all, and the platforms named. */
function grouveePlays(cell: Cell, found: Found[], today: Date) {
    const dates = cell("dates");
    const value = said(dates) ? parsed(dates) : [];
    const list = Array.isArray(value) ? value : [null];
    // A play, or a value in one, that is not what it should be costs nothing but itself.
    const about: Use[] = ["startedOn", "finishedOn", "hours"];
    const odd = () => found.push([about, "dateDropped", dates]);
    const plays = list.filter(isObject);
    if (plays.length < list.length) odd();
    if (plays.length > 1) found.push([about, "playsJoined", String(plays.length)]);
    const all = (field: string): string[] =>
        plays.flatMap((play) => {
            const held = play[field] ?? "";
            if (typeof held !== "object") return said(String(held)) || [];
            odd();
            return [];
        });
    const days = (field: string, use: Use) =>
        all(field)
            .flatMap((text) => dateOf(text, null, today, (kind, day) => found.push([[use], kind, day])) ?? [])
            .sort();
    let total = 0;
    for (const seconds of all("seconds_played")) total += wholeSeconds(seconds, found);
    return {
        startedOn: days("date_started", "startedOn")[0] ?? "",
        finishedOn: days("date_finished", "finishedOn").at(-1) ?? "",
        hours: clock(total),
        // Several names are no one platform, so they are listed, as a cell with several is.
        platform: [...new Set([...all("platform"), ...namesIn(cell("platforms")).map(oneLine)])]
            .filter(Boolean)
            .join(", "),
        levels: [...new Set(all("level_of_completion"))].join(", "),
    };
}

type Listing = "playing" | "completed" | "paused" | "dropped" | "played" | "own" | "unsaid" | "backlog" | "wishlist";
/** The first of these a game is on is its status. */
const RANK: Listing[] = ["playing", "completed", "paused", "dropped", "played", "own", "unsaid", "backlog", "wishlist"];
/** What a game can have been while it is being played again. */
const ENDED: ReadonlySet<Listing> = new Set<Listing>(["completed", "dropped", "played"]);

const listingOf = (name: string, known: unknown = true): Listing | null =>
    wordKey(name) === "played"
        ? "played"
        : (statusOfWord(name, known) ?? (known === "playnite" ? (name ? "own" : "unsaid") : null));

/** How much the status of a Playnite row, its one list, says of where its game stands: the lower, the more. */
const rankOf = ([status]: string[]) => (status ? RANK.indexOf(listingOf(status, "playnite") as Listing) : RANK.length);

/** A tab or shelf of the player's own. One named like a status goes by a name that no status has. */
const ownList = (name: string, kind: "tab" | "shelf") => (listingOf(name) ? `${name} (${kind})` : name);

/** The shelves every Grouvee account has that say where a game stands. */
const GROUVEE_SHELVES = ["Played", "Playing", "Backlog", "Wish List"];

/** Playnite's names that the platform table does not take, or takes only beside a later console of the brand. */
const PLAYNITE_PLATFORMS = new Map([
    ["PC (Linux)", "Linux"],
    ["Microsoft Xbox", "Original Xbox"],
    ["Sony PlayStation", "PlayStation 1"],
]);
const PC = 6;

/** The names of a Playnite platform cell, as the platform table takes them. */
const playniteNames = (written: string) => written.split(", ").map((name) => PLAYNITE_PLATFORMS.get(name) ?? name);

/** The one platform of a Playnite game: of several, PC where its store sells for nothing else. Others are listed. */
function playnitePlatform(cell: Cell, found: Found[]): string {
    const written = said(cell("Platforms"));
    const names = playniteNames(written);
    if (names.length === 1) return names[0] ?? "";
    const pc = platformIds(names).indexOf(PC);
    if (pc < 0 || !storeNames(cell("Sources")).every(sellsForPcOnly)) return written;
    const [kept = ""] = names.splice(pc, 1);
    for (const name of names) found.push([["platform"], "platformDropped", name]);
    return kept;
}

/**
 * Kotlin makes one game of the rows of one title. It drops a row that is like another, adds the hours of the rest, joins
 * their notes, and keeps the platform of the last row that has one. So the reader adds the hours up itself, without
 * those of a copy listed twice, gives them to one row, and leaves a note only once.
 *
 * The platform is that of the row played longest, then of the one whose status says more, then of the first. Where
 * that row names several, it is the one of them that the other rows name, if they name no other. Where none was played,
 * it is that of the first row in that order that names one known platform. No row keeps another, and a list that holds
 * it says no more.
 */
function joinPlaynite(rows: SourceRow[], at: (name: string) => number): void {
    const hours = at("Playtime");
    const notes = at("Notes");
    const platform = at("Platform");
    const time = (row: SourceRow) => Number(cellOf(row, hours));
    const idOf = (row: SourceRow) => platformIds([cellOf(row, platform)])[0] ?? null;
    // Rows that are alike in both stay in the file's order.
    const best = [...rows].sort(
        (one, other) => time(other) - time(one) || (one.rank as number) - (other.rank as number),
    );
    const listOf = (row: SourceRow) => platformIds(playniteNames(cellOf(row, platform)));
    const longest = best[0] as SourceRow;
    const known = best.map(idOf).find(Boolean);
    // Of a list, the one platform the other rows name, where they name no other.
    const agreed =
        !time(longest) ||
        (listOf(longest).includes(known as number) &&
            best.every((row) => listOf(row).length > 1 || !cellOf(row, platform) || idOf(row) === known));
    const kept = (time(longest) && idOf(longest)) || (agreed ? known : null);

    // A platform of null is one that is unknown and may be any. A copy that has it is the only one of its store until
    // it meets a row that names a platform, and is from then on the copy of that one.
    const copies: [store: string, id: number | null][] = [];
    let total = 0;
    for (const row of best) {
        // GOG and GOG.com are one store.
        const store = wordKey(cellOf(row, at("Sources"))).replace(".com", "");
        const id = idOf(row);
        const copy = copies.find(
            ([heldStore, heldId]) => heldStore === store && (id === null || heldId === null || heldId === id),
        );
        if (!copy) {
            copies.push([store, id]);
            total += time(row);
        } else {
            copy[1] ??= id;
            if (time(row)) row.found?.push([["hours"], "hoursRepeated", clock(time(row))]);
        }
    }

    const noted = new Set<string>();
    for (const row of rows) {
        if (hours >= 0) row.cells[hours] = row === longest ? clock(total) : "";
        const note = manyLines(cellOf(row, notes));
        if (note && noted.has(note)) row.cells[notes] = "";
        noted.add(note);

        const id = idOf(row);
        if (id === kept || (id === null && !listOf(row).includes(kept as number))) continue;
        if (id !== null) row.found?.push([["platform"], "platformDropped", cellOf(row, platform)]);
        row.cells[platform] = "";
    }
}

const FORMATS: Format[] = [
    {
        source: "backloggd",
        kept: [
            ["ID", "gameId"],
            ["Game Name", "title"],
            ["Start Date", "startedOn"],
            ["Finish Date", "finishedOn"],
            ["Review", "notes"],
            // Only this says that a column named "ID" holds the game number.
            ["Backloggd URL", "unused"],
        ],
        read: [
            ...["Played", "Currently Playing", "In Backlog", "In Wishlist", "Mastered", "Rating"],
            ...["Total Hours", "Total Minutes"],
        ],
        gameColumn: "ID",
        listColumns: ["Played", "Currently Playing", "In Backlog", "In Wishlist", "Mastered", "Replay"],
        made: [
            ["Rating", "rating", ["Rating"]],
            ["Playtime", "hours", ["Total Hours", "Total Minutes"]],
        ],
        lists(cell) {
            const played = listed("Played", cell("Played"));
            const mastered = listed("Mastered", cell("Mastered"));
            const both = played[0] === "Played" && mastered[0] === "Mastered";
            return [
                ...listed("Playing", cell("Currently Playing")),
                ...(both ? ["Played and mastered"] : [...played, ...mastered]),
                ...listed("Backlog", cell("In Backlog")),
                ...listed("Wishlist", cell("In Wishlist")),
                ...listed("Replay", cell("Replay")),
            ];
        },
        values(cell, found) {
            const time = [said(cell("Total Hours")), said(cell("Total Minutes"))];
            const odd = time.filter((part) => part && !/^\d+$/.test(part));
            for (const part of odd) found.push([["hours"], "hoursDropped", part]);
            const [hours, minutes] = time;
            const known = odd.length === 0 && time.some((part) => /[1-9]/.test(part));
            return [scored(cell("Rating"), 10), known ? `${hours || 0}h ${minutes || 0}m` : ""];
        },
    },
    {
        source: "hltb",
        kept: [
            ["Title", "title"],
            ["Platform", "platform"],
            ["Start Date", "startedOn"],
            ["Completion Date", "finishedOn"],
            ["Storefront", "store"],
        ],
        read: [
            ...["Playing", "Backlog", "Replay", "Completed", "Retired", "Review", ...HLTB_TIMES],
            ...["General Notes", "Review Notes", "Retired Notes"],
        ],
        gameColumn: "Title",
        emptyMark: "--",
        listColumns: ["Playing", "Backlog", "Replay", "Completed", "Retired"],
        made: [
            ["Rating", "rating", ["Review"]],
            ["Playtime", "hours", HLTB_TIMES],
            ["Notes", "notes", ["General Notes", "Review Notes", "Retired Notes"]],
        ],
        lists: (cell) =>
            ["Playing", "Backlog", "Replay", "Completed", "Retired"].flatMap((name) => listed(name, cell(name))),
        values: (cell, found) => [
            scored(cell("Review"), 100),
            longestTime(cell, found),
            written([cell("General Notes"), cell("Review Notes"), cell("Retired Notes")]),
        ],
    },
    {
        source: "grouvee",
        kept: [
            ["name", "title"],
            ["igdb_id", "gameId"],
        ],
        read: ["shelves", "platforms", "rating", "dates", "review_title", "review"],
        gameColumn: "igdb_id",
        listColumns: ["shelves"],
        made: [
            ["Rating", "rating", ["rating"]],
            ["Started", "startedOn", ["dates"]],
            ["Finished", "finishedOn", ["dates"]],
            ["Playtime", "hours", ["dates"]],
            ["Platform", "platform", ["platforms", "dates"]],
            ["Notes", "notes", ["review_title", "review"]],
            // Named as not used: the default, "Main Story", is no proof that a game was finished.
            ["level_of_completion", "unused", ["dates"]],
        ],
        lists: (cell) =>
            // Grouvee's own by the name as written: one that only looks like it once clean is the player's.
            namesIn(cell("shelves"))
                .map((name) => (GROUVEE_SHELVES.includes(name) ? name : ownList(oneLine(name), "shelf")))
                .filter(Boolean),
        values(cell, found, today) {
            const { startedOn, finishedOn, hours, platform, levels } = grouveePlays(cell, found, today);
            const notes = written([cell("review_title"), cell("review")]);
            return [scored(cell("rating"), 5), startedOn, finishedOn, hours, platform, notes, levels];
        },
    },
    {
        source: "playnite",
        kept: [
            ["Name", "title"],
            ["Sources", "store"],
            ["Notes", "notes"],
        ],
        read: ["Completion Status", "Time Played", "Platforms", "User Score"],
        needed: ["Name", "Platforms", "Sources"],
        oneOf: ["Completion Status", "Time Played", "Installed"],
        gameColumn: "Name",
        listColumns: ["Completion Status"],
        made: [
            ["Rating", "rating", ["User Score"]],
            ["Playtime", "hours", ["Time Played"]],
            ["Platform", "platform", ["Platforms"]],
        ],
        lists: (cell) => [oneLine(cell("Completion Status"))].filter(Boolean),
        values(cell, found) {
            // Seconds until the rows are joined, which writes what stays as a clock.
            const time = String(wholeSeconds(said(cell("Time Played")), found));
            return [scored(cell("User Score"), 100), time, playnitePlatform(cell, found)];
        },
        join: joinPlaynite,
    },
];

/**
 * What the status word of a game on the lists [game] says: one name, or two where it is being played again, which is
 * for the player to settle. A list that is no status is the word only where there is nothing else. In Playnite's file
 * every name is a status, and the empty one is asked about as a game played under none.
 */
function wordOf(game: string[], source: Source): string[] {
    const names = [...new Set(game)];
    const ranked = names
        .flatMap((name) => {
            const listing = listingOf(name, source);
            return listing ? [{ name, listing }] : [];
        })
        .sort((one, other) => RANK.indexOf(one.listing) - RANK.indexOf(other.listing));
    const [first] = ranked;
    const ended = first?.listing === "playing" ? ranked.find((entry) => ENDED.has(entry.listing)) : undefined;
    if (first && ended) return [first.name, ended.name];
    return [first?.name ?? names.find((name) => name === "Collection") ?? names[0] ?? ""];
}

/** The word of every row's game, one and the same for the rows of one game. A row that names no game has its own. */
function wordsByGame(view: View, format: Format, cellFor: (row: SourceRow) => Cell, own: Map<SourceRow, string[]>) {
    const byColumn = view.names.indexOf(format.gameColumn);
    // The lists of each game at first, then its word.
    const games = new Map<string | number | SourceRow, string[]>();
    const keyOf = (row: SourceRow) => {
        const text = oneLine(cellFor(row)(format.gameColumn));
        // Only a number the import takes is a game's: "None" and "0" stand in many rows, and "007" is 7.
        const byTitle = /Title|Name/.test(format.gameColumn);
        // A title counts as far as it is taken.
        const key = byTitle ? cut(text, MAX_TITLE).toLowerCase() : parseGameId(text);
        // A cut name may be the start of two names, and the cells of a wide row may have moved.
        return !key || view.wide.has(row) || row.cutCells?.includes(byColumn) ? row : key;
    };
    for (const row of view.rows) {
        const lists = games.get(keyOf(row)) ?? [];
        games.set(keyOf(row), lists);
        const held = own.get(row) ?? [];
        const silent = format.source === "playnite" && !held.length && Number(cellFor(row)("Time Played")) > 0;
        lists.push(...(silent ? [""] : held));
    }
    for (const [key, lists] of games) games.set(key, wordOf(lists, format.source));
    return (row: SourceRow) => games.get(keyOf(row)) ?? [];
}

/** [view] with the columns of the tracker that wrote it read for what they mean, or null for any other file. */
export function knownView(view: View, today: Date): View | null {
    const { names } = view;
    const columnOf = new Map(names.map((name, column) => [name, column]));
    const has = (name: string) => columnOf.has(name);
    // The map holds the last place of a name, which is its first one too only where the name stands once.
    const isOnce = (name: string) => columnOf.get(name) === names.indexOf(name);
    const format = FORMATS.find(({ kept, read, needed, oneOf }) => {
        const own = [...kept.map(([name]) => name), ...read];
        const either = oneOf ?? own;
        // A column the file can do without is not there twice either.
        return (needed ?? own).every(has) && either.some(has) && [...own, ...either].filter(has).every(isOnce);
    });
    if (!format || view.format === "list") return null;
    const uses = new Map(format.kept);
    // HowLongToBeat's tabs of the player's own stand between these two, under any names. Its own columns may too.
    const tabs =
        format.source === "hltb"
            ? names
                  .slice(names.indexOf("Replay") + 1, names.indexOf("Completed"))
                  .filter((name) => !HLTB_UNREAD.test(name) && !uses.has(name) && !format.read.includes(name))
                  .filter(isOnce)
            : [];
    const gone = new Set([...format.read, ...format.listColumns, ...tabs]);
    // Every column of the file that is not read into another, in the file's order.
    const others = names.flatMap((name, column) => (gone.has(name) ? [] : [{ name, column, use: uses.get(name) }]));

    const cellFor =
        (row: SourceRow): Cell =>
        (name) =>
            cellOf(row, columnOf.get(name) ?? -1);
    const lists = (cell: Cell) => [
        ...format.lists(cell),
        ...tabs.flatMap((name) => listed(ownList(name, "tab"), cell(name))),
    ];
    const own = new Map(view.rows.map((row) => [row, lists(cellFor(row))]));
    const shared = wordsByGame(view, format, cellFor, own);
    const taken = (row: SourceRow, column: number, use: Use | undefined) => {
        const cell = cellOf(row, column);
        return use && use !== "title" && cell === format.emptyMark ? "" : cell;
    };

    // A column is made only of what the file has.
    const there = format.made.map(([, , from]) => from.some(has));
    const made: Format["made"] = [
        ["Status", "status", [...format.listColumns, ...tabs]],
        ...format.made.filter((_, at) => there[at]),
    ];
    const sources = made.map(([, , from]) => from.map((name) => columnOf.get(name) ?? -1));
    const wide = new Set<SourceRow>();
    const games = new Map<object, SourceRow[]>();
    const rows = view.rows.map((row) => {
        const found: Found[] = [];
        const game = shared(row);
        for (const name of new Set(own.get(row))) {
            // Playnite has no shelves: every status of its file that is not kept is a second one.
            const status = format.source === "playnite" || listingOf(name) !== null;
            if (!game.includes(name)) found.push([["status"], status ? "statusPicked" : "shelfDropped", name]);
        }
        const cells = [
            game.join(" and "),
            ...format.values(cellFor(row), found, today).filter((_, at) => there[at]),
            ...others.map(({ column, use }) => taken(row, column, use)),
        ];
        // A made column is cut when a column that is read into it was.
        const cut = row.cutCells;
        const cutCells =
            cut &&
            [...sources, ...others.map(({ column }) => [column])].flatMap((columns, at) =>
                columns.some((column) => cut.includes(column)) ? [at] : [],
            );
        // By its own lists, while its status cell says those of its game.
        const rank = rankOf(own.get(row) ?? []);
        const read: SourceRow = {
            ...row,
            cells,
            filled: cells.length,
            width: cells.length,
            cutCells,
            found,
            game,
            rank,
        };
        if (view.wide.has(row)) wide.add(read);
        const held = games.get(game) ?? [];
        games.set(game, held);
        held.push(read);
        return read;
    });
    const columns = [...made.map(([name]) => name), ...others.map(({ name }) => name)];
    for (const rowsOfGame of games.values()) format.join?.(rowsOfGame, (name) => columns.indexOf(name));
    return {
        format: view.format,
        names: columns,
        uses: [...made.map(([, use]) => use), ...others.map(({ use }) => use ?? "unused")],
        rows,
        wide,
        nested: new Set(others.flatMap(({ column }, at) => (view.nested.has(column) ? [made.length + at] : []))),
        unknownNames: null,
        source: format.source,
        writtenPlaytime: made.findIndex(([, use]) => use === "hours"),
    };
}
