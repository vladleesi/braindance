// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** What the page and the reader's worker send each other, and the shapes inside. Types only. */

export type Use =
    | "title"
    | "gameId"
    | "platform"
    | "status"
    | "rating"
    | "hours"
    | "startedOn"
    | "finishedOn"
    | "notes"
    | "store"
    | "achievements"
    | "unused";

export type Status = "playing" | "completed" | "backlog" | "paused" | "dropped" | "wishlist";

export type StatusChoice = Status | "leaveOut";

export type Place =
    | "steam"
    | "gog"
    | "epic"
    | "playstation"
    | "microsoft"
    | "nintendo"
    | "ps_plus"
    | "game_pass"
    | "ea_play"
    | "ubisoft_plus"
    | "other";

/** What the player or the reader says a store name of the file means. "none" keeps no copy for it. */
export type StoreChoice = Place | "physical" | "borrowed" | "none";

export type Problem =
    /** `repeated`: an object of the file holds one name twice, so only one of the two values would be read. */
    | { code: "type" | "big" | "empty" | "repeated" | "unreadable" | "slow" | "failed" }
    /** Counted to the end of the file. */
    | { code: "rows"; rows: number }
    | { code: "columns"; columns: number }
    | { code: "broken"; line: number | null };

/** A tracker or a launcher the reader knows by the names of its columns. */
export type Source = "backloggd" | "hltb" | "grouvee" | "playnite";

export interface Summary {
    format: "csv" | "json" | "list";
    /** Rows with something in them. Column names are not counted. */
    rows: number;
    /** A column's name is "" when there is none. At most 3 examples of 80 characters. */
    columns: { name: string; examples: string[] }[];
    /** Lines of a list that repeat an earlier one, already dropped. */
    repeatedLines: number;
    /** Set only for one line with commas: how many titles it would be. */
    commaTitles: number | null;
    /** The tracker the file's columns say it is from, and whether it is read as one. */
    from?: { source: Source; used: boolean };
}

/** What the player and the reader decided. Lists of pairs, never objects with keys from the file. */
export interface Choices {
    firstRowIsNames: boolean;
    /** One for each column. */
    uses: Use[];
    /** When the file has no status. */
    statusOfAll: StatusChoice | null;
    played: StatusChoice | null;
    words: [word: string, status: StatusChoice | null][];
    otherWords: StatusChoice | null;
    stores: [name: string, place: StoreChoice][];
    bestScore: 5 | 10 | 100 | "none" | null;
    dateOrder: "day" | "month" | "none" | null;
    unit: "hours" | "minutes" | "seconds" | "none" | null;
    longNotes: "shorten" | "leaveOut" | null;
}

export interface Understanding {
    /** Set while the hours are those the reader wrote from a known file's own columns, which say their unit. */
    writtenPlaytime?: true;
    /** In the order they are shown, answered ones too. */
    questions: Question[];
    /** "" is the empty status without hours. */
    words: { word: string; rows: number }[];
    /** "" is no store. */
    stores: { name: string; rows: number }[];
    platforms: { name: string; rows: number; known: boolean }[];
    verdicts: { love: number; like: number; mixed: number; not_for_me: number } | null;
    longestPlaytime: { text: string; hours: number | null } | null;
}

export type Question = { answered: boolean } & (
    | { kind: "title" }
    | { kind: "statusOfAll"; rows: number }
    /** `word` is "" when only hours say that the games were played. */
    | { kind: "played" | "word"; word: string; rows: number; examples: string[] }
    | { kind: "otherWords"; rows: number; words: string[] }
    | { kind: "bestScore"; highest: number }
    /** The two readings of `example` as YYYY-MM-DD. */
    | { kind: "dateOrder"; example: string; dayFirst: string; monthFirst: string }
    | { kind: "unit"; example: string }
    /** `examples` are titles. */
    | { kind: "longNotes"; rows: number; examples: string[] }
);

/** A row of the file as the import takes it over. Every field is always there, and null means the file has nothing. */
export interface ImportedRow {
    /** From 1. CSV as a spreadsheet counts, JSON the place in the list, a pasted list the line. */
    row: number;
    title: string | null;
    gameId: number | null;
    status: Status;
    /** True when the row has a status word, also when a question settled it. */
    statusFromFile: boolean;
    rating: "love" | "like" | "mixed" | "not_for_me" | null;
    hours: number | null;
    platformId: number | null;
    startedOn: string | null;
    finishedOn: string | null;
    notes: string | null;
    noteShortened: boolean;
    ownedKind: "digital" | "physical" | "subscription" | "borrowed" | null;
    ownedPlaces: Place[];
    allAchievements: boolean;
}

export interface LeftOutRow {
    row: number;
    title: string | null;
    reason: "answer" | "noTitle" | "tooManyCells";
}

export type ChangeKind =
    | "firstRowAsNames"
    | "statusPicked"
    | "shelfDropped"
    | "playsJoined"
    | "hoursRepeated"
    | "platformDropped"
    | "platformList"
    | "scoresConverted"
    | "scoreDropped"
    | "dateDropped"
    | "datesDoNotFit"
    | "hoursDropped"
    | "gameIdDropped"
    | "platformUnknown"
    | "storeUnknown"
    | "storeDropped"
    | "achievementsDropped"
    | "noteShortened"
    | "noteLeftOut";

export interface ChangeNote {
    kind: ChangeKind;
    rows: number[];
    /** 80 characters of the first row's value. */
    example: string;
}

/** `n` grows by one with each request, and its answers carry it. */
export type ReaderRequest = { n: number } & (
    | { type: "openFile"; file: File }
    /** `splitCommas` is null until the player was asked whether one line with commas is several titles. */
    | { type: "openList"; text: string; splitCommas: boolean | null }
    /** The file's columns read as the tracker's, or by their names alone, with fresh choices. Answered as opened. */
    | { type: "reread"; asKnown: boolean }
    /**
     * `base` is the `n` of the answer the choices were made from. Without it they are read against the latest. Choices
     * of a `base` that is gone, as all are after `reread`, are not applied: the answer has the latest in their place.
     */
    | { type: "understand"; choices: Choices; base?: number | undefined }
    | { type: "rows"; choices: Choices; base?: number | undefined }
    /** The reasons are in the page's words. */
    | { type: "leftOutFile"; rows: { row: number; reason: string }[] }
);

export type ReaderAnswer = { n: number } & (
    | { type: "received" }
    | { type: "opened"; summary: Summary; choices: Choices; understanding: Understanding }
    /** `summary` follows the "first row has column names" choice, which changes the rows and the column names. */
    | { type: "understood"; summary: Summary; choices: Choices; understanding: Understanding }
    | { type: "rowsRead"; rows: ImportedRow[]; leftOut: LeftOutRow[]; changed: ChangeNote[] }
    | { type: "leftOutText"; text: string }
    | { type: "problem"; problem: Problem }
);

/** A request or an answer before it has its number. */
export type Unnumbered<Message> = Message extends unknown ? Omit<Message, "n"> : never;

/** The answer of one kind. */
export type AnswerOf<Type extends ReaderAnswer["type"]> = Extract<ReaderAnswer, { type: Type }>;
