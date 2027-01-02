// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// What the rows mean under the current choices: the questions still open, what the file holds, and the rows, with
// every value that is not taken listed.

import { cut, example, manyLines, oneLine } from "./cellText";
import { parseDate, parseGameId, parsePlaytime, parseScore, saysAll, saysNotAll, two } from "./cellValues";
import { cellOf, textOf, type View } from "./columns";
import { type Kind, kindOf } from "./copyKind";
import { placeOfStore, statusOfWord } from "./knownWords";
import type {
    ChangeKind,
    ChangeNote,
    Choices,
    ImportedRow,
    LeftOutRow,
    Place,
    Question,
    StatusChoice,
    Understanding,
    Use,
} from "./messages";
import { platformIds } from "./platforms";
import { isUnknownWord, keyOf, type Settled, type Survey, storeNames, wasPlayed } from "./survey";
import { MAX_NOTES, MAX_TITLE, type SourceRow } from "./table";

const MAX_HOURS = 99_999.9;
const FIRST_DAY = "1970-01-01";
/** Unknown words with a question of their own. The rest share one. */
const WORDS_ASKED_ALONE = 3;
const CHANGE_ORDER: ChangeKind[] = [
    "firstRowAsNames",
    "statusPicked",
    "shelfDropped",
    "playsJoined",
    "scoresConverted",
    "scoreDropped",
    "dateDropped",
    "datesDoNotFit",
    "hoursDropped",
    "hoursRepeated",
    "gameIdDropped",
    "platformDropped",
    "platformList",
    "platformUnknown",
    "storeUnknown",
    "storeDropped",
    "achievementsDropped",
    "noteShortened",
    "noteLeftOut",
];

type Note = (kind: ChangeKind, value: string) => void;

export interface Meaning {
    understanding: Understanding;
    /** Whether a question is still open, so there are no rows yet. */
    open: boolean;
    rows: ImportedRow[];
    leftOut: LeftOutRow[];
    changed: ChangeNote[];
}

function lastDay(today: Date): string {
    const next = new Date(today.getFullYear(), today.getMonth(), today.getDate() + 1);
    return `${next.getFullYear()}-${two(next.getMonth() + 1)}-${two(next.getDate())}`;
}

/** The verdict of a score, or null for none. 9 and 10 of 10 are "love", 7 and 8 "like", 5 and 6 "mixed". */
function ratingOf(text: string, bestScore: Choices["bestScore"], note: Note): ImportedRow["rating"] {
    if (!text) return null;
    const score = parseScore(text);
    if (score?.value === 0) return null;
    const best = score?.outOf ?? (typeof bestScore === "number" ? bestScore : 0);
    if (!score || best <= 0 || score.value > best) {
        note("scoreDropped", text);
        return null;
    }
    note("scoresConverted", text);
    // Half points go up. The addition is for a half that binary fractions put just below.
    const points = Math.floor((score.value * 10) / best + 0.5 + 1e-9);
    return points >= 9 ? "love" : points >= 7 ? "like" : points >= 5 ? "mixed" : "not_for_me";
}

/** A playtime in hours under [unit], or null when the file or the player gives no unit for a bare number. */
function inHours(text: string, unit: Choices["unit"], commaDecimals: boolean): number | null {
    const playtime = parsePlaytime(text, commaDecimals);
    if (!playtime) return null;
    if ("hours" in playtime) return playtime.hours;
    if (playtime.bare === 0) return 0;
    return unit === "hours"
        ? playtime.bare
        : unit === "minutes"
          ? playtime.bare / 60
          : unit === "seconds"
            ? playtime.bare / 3600
            : null;
}

/** Hours with one decimal. 0 is what trackers write for a playtime they do not know. */
function hoursOf(text: string, unit: Choices["unit"], commaDecimals: boolean, note: Note): number | null {
    if (!text) return null;
    const hours = inHours(text, unit, commaDecimals);
    if (hours === 0) return null;
    const kept = hours === null ? 0 : Math.round(hours * 10) / 10;
    if (kept > 0 && kept <= MAX_HOURS) return kept;
    note("hoursDropped", text);
    return null;
}

export function dateOf(text: string, order: Choices["dateOrder"], today: Date, note: Note): string | null {
    if (!text) return null;
    const read = parseDate(text, today.getFullYear());
    let date: string | null = null;
    if (read && "date" in read) {
        date = read.date;
    } else if (read) {
        const { dayFirst, monthFirst } = read;
        // A day that reads only one way needs no order.
        if (!dayFirst || !monthFirst || dayFirst === monthFirst) date = dayFirst ?? monthFirst;
        else date = order === "day" ? dayFirst : order === "month" ? monthFirst : null;
    }
    if (date && date >= FIRST_DAY && date <= lastDay(today)) return date;
    note("dateDropped", text);
    return null;
}

type Copy = Pick<ImportedRow, "ownedKind" | "ownedPlaces">;

/** The best first. A game keeps one kind of copy. */
const KINDS: Kind[] = ["digital", "physical", "subscription", "borrowed"];

/** The best kind of copy among the stores of [cell], with its places. A store of another kind is listed. */
function copyOf(cell: string, chosen: (name: string) => Choices["stores"][number][1] | undefined, note: Note): Copy {
    const stores: { name: string; place: Place | "physical" | "borrowed"; kind: Kind }[] = [];
    for (const name of storeNames(cell)) {
        const place = chosen(name) ?? placeOfStore(name);
        if (place && place !== "none") stores.push({ name, place, kind: kindOf(place) });
        else if (!place && name) note("storeUnknown", name);
    }
    const kind = KINDS.find((best) => stores.some((store) => store.kind === best)) ?? null;
    for (const store of stores) if (store.kind !== kind) note("storeDropped", store.name);
    const places = stores.flatMap(({ place, kind: its }) =>
        its === kind && place !== "physical" && place !== "borrowed" ? [place] : [],
    );
    return { ownedKind: kind, ownedPlaces: [...new Set(places)] };
}

interface Asking {
    view: View;
    survey: Survey;
    settled: Settled;
    choices: Choices;
    /** Whether the file came without a column of titles, so the question stays listed after its answer. */
    askedTitle: boolean;
}

const hasTitles = (uses: Use[]) => uses.includes("title") || uses.includes("gameId");

function longNotes({ view, choices }: Asking): { rows: number; examples: string[] } {
    const column = choices.uses.indexOf("notes");
    const examples: string[] = [];
    let rows = 0;
    if (column < 0) return { rows, examples };
    for (const row of view.rows) {
        if (view.wide.has(row) || !isLong(row, column, manyLines(cellOf(row, column)))) continue;
        rows++;
        const title = example(textOf(row, choices.uses, "title"));
        if (title && examples.length < 3) examples.push(title);
    }
    return { rows, examples };
}

const isLong = (row: SourceRow, column: number, notes: string) =>
    notes.length > MAX_NOTES || row.cutCells?.includes(column) === true;

/** What the player chose for the status words, by what each is shown as. */
function chosenStatuses({ choices }: Asking) {
    const chosen = new Map(choices.words.map(([word, status]) => [keyOf(word), status]));
    return (shown: string) => chosen.get(keyOf(shown));
}

function statusQuestions(asking: Asking): Question[] {
    const { view, survey, choices } = asking;
    if (!survey.hasStatus) {
        // A row with too many cells is a game of its own, so taking those away leaves the games asked about.
        const rows = new Set(view.rows.map((row) => row.game ?? row)).size - view.wide.size;
        return [{ kind: "statusOfAll", rows, answered: choices.statusOfAll !== null }];
    }
    const questions: Question[] = [];
    const played = survey.words.get("played");
    const byHours = survey.playedByHours;
    if (played || byHours.rows > 0) {
        questions.push({
            kind: "played",
            word: played?.shown ?? "",
            rows: (played?.games.size ?? 0) + byHours.games.size,
            examples: [...(played?.titles ?? []), ...byHours.titles].slice(0, 3),
            answered: choices.played !== null,
        });
    }
    const chosen = chosenStatuses(asking);
    const unknown = [...survey.words].filter(([key]) => key && isUnknownWord(key, view.source));
    // A known file's word that says two things, as "Playing and Played", never shares an answer with other words.
    const alone = unknown.filter(
        ([key], at) => at < WORDS_ASKED_ALONE || (view.source && key.startsWith("playing and ")),
    );
    for (const [, tally] of alone) {
        const answered = Boolean(chosen(tally.shown));
        const rows = tally.games.size;
        questions.push({ kind: "word", word: tally.shown, rows, examples: tally.titles, answered });
    }
    const rest = unknown.filter((word) => !alone.includes(word));
    if (rest.length > 0) {
        questions.push({
            kind: "otherWords",
            rows: rest.reduce((sum, [, tally]) => sum + tally.games.size, 0),
            words: rest.map(([, tally]) => tally.shown),
            answered: choices.otherWords !== null || rest.every(([, tally]) => chosen(tally.shown)),
        });
    }
    return questions;
}

function questionsOf(asking: Asking): Question[] {
    const { survey, settled, choices, askedTitle } = asking;
    if (!hasTitles(choices.uses)) return [{ kind: "title", answered: false }];
    const questions: Question[] = askedTitle ? [{ kind: "title", answered: true }] : [];
    questions.push(...statusQuestions(asking));
    if (settled.bestScore.ask) {
        const answered = choices.bestScore !== null;
        questions.push({ kind: "bestScore", highest: survey.scores.highest, answered });
    }
    const { ambiguous } = survey.dates;
    if (settled.dateOrder.ask && ambiguous) {
        questions.push({ kind: "dateOrder", ...ambiguous, answered: choices.dateOrder !== null });
    }
    if (settled.unit.ask) {
        questions.push({ kind: "unit", example: survey.longest.bareText, answered: choices.unit !== null });
    }
    const long = longNotes(asking);
    if (long.rows > 0) questions.push({ kind: "longNotes", ...long, answered: choices.longNotes !== null });
    return questions;
}

/** What a row's status is and whether the file said it. Null while its question is open. */
function statusReader(asking: Asking) {
    const { survey, choices } = asking;
    const chosen = chosenStatuses(asking);
    return (word: string, row: SourceRow): { status: StatusChoice | null; fromFile: boolean } => {
        if (!survey.hasStatus) return { status: choices.statusOfAll, fromFile: false };
        const key = keyOf(word);
        if (!key) {
            // Played, if any row of its game has hours, so that the answer reaches every row it was asked about.
            return { status: wasPlayed(survey, row) ? choices.played : (chosen("") ?? "backlog"), fromFile: false };
        }
        if (key === "played") return { status: choices.played, fromFile: true };
        const status =
            chosen(survey.words.get(key)?.shown ?? word) ?? statusOfWord(key, survey.source) ?? choices.otherWords;
        return { status, fromFile: true };
    };
}

export function meaningOf(asking: Asking, today: Date): Meaning {
    const { view, survey, choices } = asking;
    const { uses } = choices;
    const questions = questionsOf(asking);
    const open = questions.some((question) => !question.answered);
    const names = [...survey.platforms.values()].map((tally) => tally.full);
    const ids = platformIds(names);
    const platforms = new Map([...survey.platforms.keys()].map((key, at) => [key, ids[at] ?? null]));
    const stores = new Map(choices.stores.map(([name, place]) => [keyOf(name), place]));
    const chosenStore = (name: string) => stores.get(keyOf(survey.stores.get(keyOf(name))?.shown ?? name));
    const statusOf = statusReader(asking);
    const verdicts = { love: 0, like: 0, mixed: 0, not_for_me: 0 };
    const rows: ImportedRow[] = [];
    const leftOut: LeftOutRow[] = [];
    const notes = new Map<ChangeKind, ChangeNote>();
    const header = view.unknownNames;
    if (header) {
        const text = example(header.cells.filter(Boolean).join(", "));
        notes.set("firstRowAsNames", { kind: "firstRowAsNames", rows: [header.number], example: text });
    }

    for (const row of view.rows) {
        const title = cut(textOf(row, uses, "title"), MAX_TITLE) || null;
        const leave = (reason: LeftOutRow["reason"]) => leftOut.push({ row: row.number, title, reason });
        if (view.wide.has(row)) {
            leave("tooManyCells");
            continue;
        }
        // Collected for the row and kept only if the row is taken, since a row left out is listed as a whole.
        const found = (row.found ?? []).flatMap(([about, kind, value]): [ChangeKind, string][] =>
            about.some((use) => uses.includes(use)) ? [[kind, value]] : [],
        );
        const note: Note = (kind, value) => found.push([kind, value]);
        const rating = ratingOf(textOf(row, uses, "rating"), choices.bestScore, note);
        if (rating) verdicts[rating]++;

        const gameIdText = textOf(row, uses, "gameId");
        const gameId = parseGameId(gameIdText);
        if (gameIdText && gameId === null) note("gameIdDropped", gameIdText);
        if (title === null && gameId === null) {
            leave("noTitle");
            continue;
        }
        const playtime = textOf(row, uses, "hours");
        const { status, fromFile } = statusOf(textOf(row, uses, "status"), row);
        if (status === "leaveOut") {
            leave("answer");
            continue;
        }

        const platform = textOf(row, uses, "platform");
        const platformId = platform ? (platforms.get(platform.toLowerCase()) ?? null) : null;
        // Several names are no one platform, which is another thing to say than that a name is unknown.
        if (platform && platformId === null) {
            note(platform.includes(", ") ? "platformList" : "platformUnknown", platform);
        }

        let startedOn = dateOf(textOf(row, uses, "startedOn"), choices.dateOrder, today, note);
        let finishedOn = dateOf(textOf(row, uses, "finishedOn"), choices.dateOrder, today, note);
        if (startedOn && finishedOn && finishedOn < startedOn) {
            note("datesDoNotFit", `${textOf(row, uses, "startedOn")} - ${textOf(row, uses, "finishedOn")}`);
            startedOn = null;
            finishedOn = null;
        }

        const column = uses.indexOf("notes");
        let text = column < 0 ? "" : manyLines(cellOf(row, column));
        let noteShortened = false;
        if (column >= 0 && isLong(row, column, text)) {
            noteShortened = choices.longNotes === "shorten" && text !== "";
            note(noteShortened ? "noteShortened" : "noteLeftOut", text);
            text = noteShortened ? cut(text, MAX_NOTES) : "";
        }

        const copy: Copy = uses.includes("store")
            ? copyOf(textOf(row, uses, "store"), chosenStore, note)
            : { ownedKind: null, ownedPlaces: [] };
        // A known file's playtimes name their units, so "I'm not sure" has to be heard here.
        const unsure = view.source && choices.unit === "none";
        const hours = hoursOf(unsure ? "" : playtime, choices.unit, survey.commaDecimals, note);
        const achievements = textOf(row, uses, "achievements");
        const allAchievements = saysAll(achievements);
        if (achievements && !allAchievements && !saysNotAll(achievements)) note("achievementsDropped", achievements);
        for (const [kind, value] of found) {
            const listed = notes.get(kind) ?? { kind, rows: [], example: example(value) };
            notes.set(kind, listed);
            // A row is listed once however many of its values are of one kind.
            if (listed.rows.at(-1) !== row.number) listed.rows.push(row.number);
        }
        // Without a status a question is open, and no row goes out.
        rows.push({
            row: row.number,
            title,
            gameId,
            status: status ?? "backlog",
            statusFromFile: fromFile,
            rating,
            hours,
            platformId,
            startedOn,
            finishedOn,
            notes: text || null,
            noteShortened,
            ...copy,
            allAchievements,
        });
    }

    const words = [...survey.words.values()].map((tally) => ({ word: tally.shown, rows: tally.rows }));
    const { longest } = survey;
    // Compared as hours. A bare number without a unit cannot be, and is the one to look at.
    const bareHours = inHours(longest.bareText, choices.unit, survey.commaDecimals);
    const bare = longest.bare > 0 && (bareHours === null || bareHours >= longest.hours);
    const longestText = bare ? longest.bareText : longest.hoursText;
    const hasScores = !questions.some((question) => question.kind === "bestScore" && !question.answered);
    const hoursAt = choices.uses.indexOf("hours");
    const understanding: Understanding = {
        ...(hoursAt >= 0 && view.writtenPlaytime === hoursAt && { writtenPlaytime: true }),
        questions,
        words,
        stores: [...survey.stores.values()].map((tally) => ({ name: tally.shown, rows: tally.rows })),
        platforms: [...survey.platforms].map(([key, tally]) => ({
            name: tally.shown,
            rows: tally.rows,
            known: platforms.get(key) !== null,
        })),
        verdicts: hasScores && Object.values(verdicts).some(Boolean) ? verdicts : null,
        longestPlaytime: longestText
            ? { text: longestText, hours: inHours(oneLine(longestText), choices.unit, survey.commaDecimals) }
            : null,
    };
    const changed = CHANGE_ORDER.flatMap((kind) => notes.get(kind) ?? []);
    return { understanding, open, rows, leftOut, changed };
}
