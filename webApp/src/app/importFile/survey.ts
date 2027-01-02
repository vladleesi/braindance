// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// One look over every value of the columns that are used: which words, stores, and platforms there are, and what the
// scores, days, and playtimes settle about how the file writes them.

import { cut, example, oneLine } from "./cellText";
import { hasDecimalComma, parseDate, parsePlaytime, parseScore, saysPlayed } from "./cellValues";
import { NOTHING, textOf, type View } from "./columns";
import { namesHoursAndMinutes, statusOfWord, type Unit, unitOfName, wordKey } from "./knownWords";
import type { Choices, Use } from "./messages";
import type { SourceRow } from "./table";

/** More different unknown words than this, and a column is not a status. */
const MAX_UNKNOWN_WORDS = 20;
/** More different names than this in one cell are not a list of stores, and the cell is one unknown name. */
const MAX_STORES_IN_CELL = 20;
/** A bare playtime longer than this may be minutes or seconds. */
const LONGEST_SURE_HOURS = 2000;

export interface Tally {
    /** As the file writes it the first time, whole. */
    full: string;
    /** The same, short enough to show, and unlike what any other tally of its kind shows. */
    shown: string;
    rows: number;
    /** The games of these rows: a row each, but in a known file one for the rows of one game. */
    games: Set<object>;
    /** Titles of the first games, to show beside a question. */
    titles: string[];
}

export interface Survey {
    /** The tracker, for a known file. */
    source: View["source"];
    /** Status words by their key. The empty one stands for the rows without a status. */
    words: Map<string, Tally>;
    hasStatus: boolean;
    /** Rows with an empty status and some hours. */
    playedByHours: Tally;
    stores: Map<string, Tally>;
    platforms: Map<string, Tally>;
    /** Whether the playtime column writes decimals with a comma somewhere. */
    commaDecimals: boolean;
    scores: { bare: boolean; highest: number; outOfTen: boolean; percent: boolean };
    dates: {
        dayOnly: boolean;
        monthOnly: boolean;
        ambiguous: { example: string; dayFirst: string; monthFirst: string } | null;
    };
    longest: { bare: number; bareText: string; hours: number; hoursText: string };
}

const titleOf = (row: SourceRow, uses: Use[]) => example(textOf(row, uses, "title"));

/** What two spellings of one status word or store name share. A word of punctuation alone is itself, not nothing. */
export const keyOf = (text: string) => wordKey(text) || text;

const tallyOf = (full: string, shown: string): Tally => ({ full, shown, rows: 0, games: new Set(), titles: [] });

function count(tally: Tally, title: string, row: SourceRow): void {
    const game = row.game ?? row;
    tally.rows++;
    if (title && tally.titles.length < 3 && !tally.games.has(game)) tally.titles.push(title);
    tally.games.add(game);
}

function countIn(tallies: Map<string, Tally>, key: string, shown: string, title: string, row: SourceRow): void {
    let tally = tallies.get(key);
    if (!tally) {
        tally = tallyOf(shown, example(shown));
        tallies.set(key, tally);
    }
    count(tally, title, row);
}

/**
 * Gives each tally a name of its own to show, since two long ones can start alike. The choices go by that name, so
 * [asRead] says when two names are one to whoever reads them.
 */
function tellApart(tallies: Map<string, Tally>, asRead: (shown: string) => string): void {
    const taken = new Set<string>();
    for (const tally of tallies.values()) {
        const short = tally.shown;
        for (let at = 2; taken.has(asRead(tally.shown)); at++) tally.shown = `${cut(short, 72)} (${at})`;
        taken.add(asRead(tally.shown));
    }
}

/** As [tallies], by rows. Names with as many rows stay in the file's order. */
const mostFrequentFirst = (tallies: Map<string, Tally>) =>
    new Map([...tallies].sort(([, one], [, other]) => other.rows - one.rows));

/**
 * One store name of a cell: what stands between `,`, `;`, `|`, and `/`. The slash of "N/A" parts nothing, since that
 * says nothing only as a whole part.
 */
const STORE_NAME = /(?:\bn\/a\b|[^,;|/])+/gi;

/** The store names of one cell, each once, or [""] for an empty cell. */
export function storeNames(cell: string): string[] {
    const parts = (cell.match(STORE_NAME) ?? []).map(oneLine).filter((name) => name && !NOTHING.test(name));
    if (parts.length === 0) return [""];
    const names = [...new Map(parts.map((name) => [keyOf(name), name])).values()];
    return names.length > MAX_STORES_IN_CELL ? [cell] : names;
}

export const isUnknownWord = (key: string, known?: unknown) => key !== "played" && statusOfWord(key, known) === null;

/** Whether the row, or another row of its game, has no status and says it was played. */
export const wasPlayed = (survey: Survey, row: SourceRow) => survey.playedByHours.games.has(row.game ?? row);

/** Whether the column holds more unknown words than a status would. */
export function isNoStatusColumn(view: View, column: number): boolean {
    const unknown = new Set<string>();
    for (const row of view.rows) {
        const key = keyOf(oneLine(row.cells[column] ?? ""));
        if (key && isUnknownWord(key) && !view.wide.has(row)) unknown.add(key);
        if (unknown.size > MAX_UNKNOWN_WORDS) return true;
    }
    return false;
}

export function surveyOf(view: View, uses: Use[], thisYear: number): Survey {
    const survey: Survey = {
        source: view.source,
        words: new Map(),
        hasStatus: false,
        playedByHours: tallyOf("", ""),
        stores: new Map(),
        platforms: new Map(),
        commaDecimals: view.rows.some((row) => !view.wide.has(row) && hasDecimalComma(textOf(row, uses, "hours"))),
        scores: { bare: false, highest: 0, outOfTen: false, percent: false },
        dates: { dayOnly: false, monthOnly: false, ambiguous: null },
        longest: { bare: 0, bareText: "", hours: 0, hoursText: "" },
    };
    const { scores, dates, longest } = survey;
    // Rows with neither a status nor hours.
    const silent: SourceRow[] = [];
    for (const row of view.rows) {
        // The cells of a row that is too wide stand under the wrong names.
        if (view.wide.has(row)) continue;
        const title = titleOf(row, uses);

        const playtimeText = textOf(row, uses, "hours");
        const playtime = playtimeText ? parsePlaytime(playtimeText, survey.commaDecimals) : null;
        const played = saysPlayed(playtimeText);
        if (playtime && "bare" in playtime) {
            if (playtime.bare > longest.bare) {
                longest.bare = playtime.bare;
                longest.bareText = example(playtimeText);
            }
        } else if (playtime) {
            if (playtime.hours > longest.hours) {
                longest.hours = playtime.hours;
                longest.hoursText = example(playtimeText);
            }
        }

        if (uses.includes("status")) {
            const word = textOf(row, uses, "status");
            const key = keyOf(word);
            if (key) {
                survey.hasStatus = true;
                countIn(survey.words, key, word, title, row);
            } else if (played) {
                count(survey.playedByHours, title, row);
            } else {
                silent.push(row);
            }
        }

        if (uses.includes("store")) {
            for (const name of storeNames(textOf(row, uses, "store"))) {
                countIn(survey.stores, keyOf(name), name, title, row);
            }
        }

        const platform = textOf(row, uses, "platform");
        if (platform) countIn(survey.platforms, platform.toLowerCase(), platform, title, row);

        const score = parseScore(textOf(row, uses, "rating"));
        if (score?.outOf === null) {
            scores.bare = true;
            if (score.value <= 100) scores.highest = Math.max(scores.highest, score.value);
        } else if (score) {
            scores.outOfTen ||= score.outOf === 10;
            scores.percent ||= textOf(row, uses, "rating").includes("%");
        }

        for (const use of ["startedOn", "finishedOn"] as const) {
            const text = textOf(row, uses, use);
            const read = text ? parseDate(text, thisYear) : null;
            if (!read || "date" in read) continue;
            const { dayFirst, monthFirst } = read;
            if (dayFirst && monthFirst) {
                if (dayFirst !== monthFirst) dates.ambiguous ??= { example: cut(text, 80), dayFirst, monthFirst };
            } else if (dayFirst) {
                dates.dayOnly = true;
            } else {
                dates.monthOnly = true;
            }
        }
    }
    // A row of a game that was played takes that answer. The other rows without a status are counted with the words.
    if (survey.hasStatus) {
        for (const row of silent) if (!wasPlayed(survey, row)) countIn(survey.words, "", "", "", row);
    }
    tellApart(survey.words, keyOf);
    tellApart(survey.stores, keyOf);
    tellApart(survey.platforms, (shown) => shown.toLowerCase());
    survey.words = mostFrequentFirst(survey.words);
    survey.stores = mostFrequentFirst(survey.stores);
    survey.platforms = mostFrequentFirst(survey.platforms);
    return survey;
}

/** What the values settle without a question, and whether there is one. */
export interface Settled {
    bestScore: { ask: boolean; value: Choices["bestScore"] };
    dateOrder: { ask: boolean; value: Choices["dateOrder"] };
    unit: { ask: boolean; value: Unit | null };
}

/** For scores without their own best one. A 0 means no score, so a highest of 0 leaves nothing to ask. */
function settledScore({ bare, highest, outOfTen, percent }: Survey["scores"]): Settled["bestScore"] {
    if (!bare) return { ask: false, value: null };
    if (highest > 10) return { ask: false, value: 100 };
    if (highest > 5 || highest === 0 || outOfTen || percent) return { ask: false, value: 10 };
    return { ask: true, value: null };
}

function settledOrder({ dayOnly, monthOnly, ambiguous }: Survey["dates"]): Settled["dateOrder"] {
    if (dayOnly !== monthOnly) return { ask: false, value: dayOnly ? "day" : "month" };
    // With days that settle it both ways and none that reads two ways, each is read the only way it can be.
    return { ask: ambiguous !== null, value: null };
}

export function settle(view: View, uses: Use[], survey: Survey): Settled {
    const hours = uses.indexOf("hours");
    const name = view.names[hours] ?? "";
    const named = hours < 0 ? null : unitOfName(name);
    // Neither is what a plain number counts in such a column, so no unit is guessed or asked for.
    const both = namesHoursAndMinutes(name);
    const long = survey.longest.bare > LONGEST_SURE_HOURS;
    return {
        bestScore: settledScore(survey.scores),
        dateOrder: settledOrder(survey.dates),
        unit: {
            ask: hours >= 0 && !named && long && !both,
            value: named ?? (hours < 0 || long || both ? null : "hours"),
        },
    };
}
