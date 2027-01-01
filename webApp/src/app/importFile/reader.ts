// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// What the worker does with each message. It keeps the table of the one file or list it was given, so the page gets
// only the summary, the questions, and at the end the rows.

import { example } from "./cellText";
import { blankChoices, fitUses, type Guessable, reconcile } from "./choices";
import { guessUses, startsWithNames, type View, viewOf } from "./columns";
import { decodeText } from "./decodeText";
import { leftOutText } from "./leftOutFile";
import { meaningOf } from "./meaning";
import type { Choices, Problem, ReaderAnswer, ReaderRequest, Summary, Unnumbered, Use } from "./messages";
import { readCsv } from "./readCsv";
import { readJson } from "./readJson";
import { readList } from "./readList";
import { settle, surveyOf } from "./survey";
import { MAX_FILE_BYTES, type Table } from "./table";

/** What one answer left behind, for the choices that are made from it. */
interface State {
    view: View;
    choices: Choices;
    /** Which of the answers in [choices] the reader gave itself. */
    guessed: ReadonlySet<Guessable>;
    askedTitle: boolean;
}

interface Loaded {
    table: Table;
    repeatedLines: number;
    commaTitles: number | null;
    /** By the number of the request, from the one the page last built on. */
    states: Map<number, State>;
    latest: State;
}

type Reply = Unnumbered<ReaderAnswer>;

const problem = (found: Problem): Reply => ({ type: "problem", problem: found });

function summaryOf({ table, repeatedLines, commaTitles }: Loaded, view: View): Summary {
    return {
        format: table.format,
        rows: view.rows.length,
        columns: view.names.map((name, column) => {
            const examples: string[] = [];
            for (const row of view.rows) {
                const value = view.wide.has(row) ? "" : example(row.cells[column] ?? "");
                if (value) examples.push(value);
                if (examples.length === 3) break;
            }
            return { name: example(name), examples };
        }),
        repeatedLines,
        commaTitles,
    };
}

/** New names say more about the columns nothing is taken from. What is taken stays taken. */
function withNamedGuesses(view: View, uses: Use[]): Use[] {
    const guesses = guessUses(view);
    return view.names.map((_, column) => {
        const use = uses[column] ?? "unused";
        const guess = guesses[column] ?? "unused";
        return use !== "unused" || uses.includes(guess) ? use : guess;
    });
}

/** Reads [table] under [wanted], which was made from the state [base]. */
function apply(table: Table, base: State, wanted: Choices, previous: Choices | null, today: Date) {
    let { view } = base;
    let { firstRowIsNames, uses } = wanted;
    if (previous && firstRowIsNames !== previous.firstRowIsNames) {
        // Only CSV has the choice. One that would leave no rows, or more than a file may have, is not taken either.
        const changed = table.format === "csv" ? viewOf(table, firstRowIsNames) : null;
        if (changed && "view" in changed) {
            // The player has said what the first row is, so there is nothing left to point out about it.
            view = { ...changed.view, unknownNames: null };
            uses = withNamedGuesses(view, uses);
        } else {
            firstRowIsNames = previous.firstRowIsNames;
        }
    }
    const next = { ...wanted, firstRowIsNames, uses: fitUses(view, uses) };
    const survey = surveyOf(view, next.uses, today.getFullYear());
    const settled = settle(view, next.uses, survey);
    const switched = previous !== null && firstRowIsNames !== previous.firstRowIsNames;
    const { guessed } = base;
    const { choices, guessed: own } = reconcile(survey, settled, { previous, next, guessed, switched });
    const askedTitle = previous ? base.askedTitle : !choices.uses.some((use) => use === "title" || use === "gameId");
    const state: State = { view, choices, guessed: own, askedTitle };
    return { state, meaning: meaningOf({ view, survey, settled, choices, askedTitle }, today) };
}

type Read = { table: Table; repeatedLines?: number; commaTitles?: number | null };

function open(read: Read, n: number, today: Date) {
    const names = startsWithNames(read.table);
    const viewed = viewOf(read.table, names);
    if ("problem" in viewed) return viewed;
    const blank = blankChoices(viewed.view, names);
    const start: State = { view: viewed.view, choices: blank, guessed: new Set(), askedTitle: false };
    const { state, meaning } = apply(read.table, start, blank, null, today);
    const loaded: Loaded = {
        table: read.table,
        repeatedLines: read.repeatedLines ?? 0,
        commaTitles: read.commaTitles ?? null,
        states: new Map([[n, state]]),
        latest: state,
    };
    const reply: Reply = {
        type: "opened",
        summary: summaryOf(loaded, state.view),
        choices: state.choices,
        understanding: meaning.understanding,
    };
    return { loaded, reply };
}

/**
 * CSV or JSON by what the text holds. The name only settles a text that starts like JSON and is not JSON. One that is,
 * and that is over a limit or says something twice, is refused under any name.
 */
function readTable(text: string, name: string) {
    const first = text[text.search(/\S/)];
    if (first !== "[" && first !== "{") return readCsv(text);
    const json = readJson(text);
    return "syntax" in json && !name.toLowerCase().endsWith(".json") ? readCsv(text) : json;
}

/**
 * A reader of one file or list. [post] sends an answer, and a date may name any day up to the one after [today].
 * Every request is answered, and a failure is answered with a code: the text of an error can quote the file.
 */
export function createReader(post: (answer: ReaderAnswer) => void, today: () => Date) {
    let loaded: Loaded | null = null;
    let newestOpen = 0;

    async function openFile(file: File, n: number): Promise<Reply> {
        if (file.size > MAX_FILE_BYTES) return problem({ code: "big" });
        let bytes: Uint8Array;
        try {
            // One byte over the limit shows that the size was wrong.
            bytes = new Uint8Array(await file.slice(0, MAX_FILE_BYTES + 1).arrayBuffer());
        } catch {
            return problem({ code: "unreadable" });
        }
        if (bytes.length > MAX_FILE_BYTES) return problem({ code: "big" });
        post({ type: "received", n });
        const decoded = decodeText(bytes);
        if ("problem" in decoded) return problem(decoded.problem);
        return opened(readTable(decoded.text, file.name), n);
    }

    function opened(read: ReturnType<typeof readTable> | ReturnType<typeof readList>, n: number): Reply {
        if ("problem" in read) return problem(read.problem);
        const result = open(read, n, today());
        if ("problem" in result) return problem(result.problem);
        // A file that took long to read never replaces what was opened after it.
        if (n === newestOpen) loaded = result.loaded;
        return result.reply;
    }

    function answer(request: Exclude<ReaderRequest, { type: "openFile" | "openList" }>): Reply {
        if (!loaded) return problem({ code: "failed" });
        const { table, states, latest } = loaded;
        if (request.type === "leftOutFile") {
            return { type: "leftOutText", text: leftOutText(latest.view, latest.choices, request.rows) };
        }
        const base = (request.base === undefined ? undefined : states.get(request.base)) ?? latest;
        const { state, meaning } = apply(table, base, request.choices, base.choices, today());
        // The page builds on a later answer each time, so nothing before this base is asked for again.
        for (const n of states.keys()) if (n < (request.base ?? 0)) states.delete(n);
        states.set(request.n, state);
        loaded.latest = state;
        if (request.type === "rows" && !meaning.open) {
            const { rows, leftOut, changed } = meaning;
            return { type: "rowsRead", rows, leftOut, changed };
        }
        const { understanding } = meaning;
        const summary = summaryOf(loaded, state.view);
        return { type: "understood", summary, choices: state.choices, understanding };
    }

    return async (request: ReaderRequest): Promise<void> => {
        const { n } = request;
        try {
            let reply: Reply;
            if (request.type === "openFile" || request.type === "openList") newestOpen = n;
            if (request.type === "openFile") reply = await openFile(request.file, n);
            else if (request.type === "openList") reply = opened(readList(request.text, request.splitCommas), n);
            else reply = answer(request);
            post({ ...reply, n } as ReaderAnswer);
        } catch {
            post({ type: "problem", n, problem: { code: "failed" } });
        }
    };
}
