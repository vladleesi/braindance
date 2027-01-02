// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// What the page holds of a file or a pasted list beside the draft in Kotlin: the chosen file or typed text, the reader
// that has read it, and what the reader said. It is kept for the whole page, so another page of the app and Back find
// it again.

import type { ImportHolder } from "braindance";
import type { AnswerOf, ChangeNote, Choices, ImportedRow, LeftOutRow, Problem } from "../../importFile/messages";
import { type ReaderSession, readerSession } from "../../importFile/readerSession";
import { type GivenCopy, nothingGiven } from "./givenCopy";

/** Why the chosen or dropped files were not taken. */
export type Refusal =
    | { code: "several"; files: number }
    | { code: "folder" }
    | { code: "problem"; problem: Problem; name: string; size: number };

export interface ListDraft {
    text: string;
    /** The file that is being read or was read, or null. */
    file: { name: string; size: number } | null;
    /** Settles when the file that is being read has been, however that went. */
    reading: Promise<void> | null;
    refusal: Refusal | null;
    /** What the reader made of the file or text, or null before it read it and after the text changed. */
    opened: AnswerOf<"opened" | "understood"> | null;
    /** The answers so far to what the file or text leaves unclear. */
    choices: Choices | null;
    /** Where the rows that were sent came from. */
    source: "file" | "paste";
    /** The rows that were sent to be looked up. */
    rows: ImportedRow[];
    /** The file, or the typed list, whose rows Kotlin took last. */
    input: { name: string; size: number } | "paste" | null;
    /** Rows the answers left out, and what the reader changed, both for the review. */
    leftOut: LeftOutRow[];
    changed: ChangeNote[];
    /** The rows that had no game when the player pressed Import, for the page after saving. */
    lost: { row: number; reason: string }[];
    /** How many titles those were. */
    unmatched: number;
    /** The platform and store the player gave all picked games, or all titles of a list. It stays with the draft. */
    copy: GivenCopy;
    /** What the reader could not do after the player left the page of the text, which says it on returning. */
    problem: Problem | null;
    /** The reader of this file or text. A new one starts after [end]. */
    reader(): ReaderSession;
    /** Ends the reader and with it its copy of the file or text. */
    end(): void;
}

/** Everything that is about one reading, as it is before there is one. */
const unread = () => ({
    file: null,
    reading: null,
    opened: null,
    choices: null,
    rows: [],
    leftOut: [],
    changed: [],
    lost: [],
    unmatched: 0,
});

function emptyDraft(): ListDraft {
    let session: ReaderSession | null = null;
    return {
        ...unread(),
        text: "",
        refusal: null,
        source: "paste",
        input: null,
        problem: null,
        copy: nothingGiven,
        reader() {
            session ??= readerSession();
            return session;
        },
        end() {
            session?.end();
            session = null;
        },
    };
}

const drafts = new WeakMap<ImportHolder, ListDraft>();

/** Ends the reader and forgets what it was given and what it said. The typed text stays. */
export function forgetReading(draft: ListDraft): void {
    draft.end();
    Object.assign(draft, unread());
}

/**
 * The list of [holder]'s draft. It is emptied, and its reader ended, as soon as Kotlin replaces the draft: after
 * leaving, a sign-out or another account. That happens whether or not the import page is on screen.
 */
export function listDraft(holder: ImportHolder): ListDraft {
    const held = drafts.get(holder);
    if (held) return held;
    let { draft: number, step } = holder.state.get();
    const draft = emptyDraft();
    drafts.set(holder, draft);
    holder.state.subscribe(() => {
        const next = holder.state.get();
        const left = step === "File" && (next.step === "Platform" || next.step === "Pick");
        step = next.step;
        if (next.draft !== number) {
            number = next.draft;
            forgetReading(draft);
            Object.assign(draft, { text: "", refusal: null, problem: null, copy: nothingGiven });
        } else if (left) {
            // Back from the page that takes a file gives the file up.
            forgetReading(draft);
            draft.refusal = null;
            holder.keepText(draft.text.trim() !== "");
        }
    });
    return draft;
}

/**
 * Hands the rows of [draft] to Kotlin, which says whether it took them. Another file, or a list after a file and the
 * other way round, is another input, so that what the player chose by hand for the one before does not count for it.
 * The same list with its text edited is not.
 */
export function takeRows(holder: ImportHolder, draft: ListDraft): boolean {
    const input = draft.source === "file" ? draft.file : "paste";
    const taken = holder.takeRows(draft.source, draft.rows, input !== draft.input);
    if (!taken) return false;
    draft.input = input;
    // A file takes the place of a typed list only here: one that is refused or given up leaves the list as it was. What
    // was given to that list does not go on to the file, or to the list after it.
    if (input !== "paste" && draft.text) {
        draft.copy = nothingGiven;
        holder.setPlatformAndCopy(null, null, []);
    }
    return true;
}

/** Whether the file has nothing to take titles or game numbers from, until a column is pointed to. */
export const needsTitles = (opened: AnswerOf<"opened" | "understood">) =>
    opened.understanding.questions.some((question) => question.kind === "title" && !question.answered);

/** Shows [refusal] on the page that takes files, and holds nothing of what was refused. */
export function refuse(holder: ImportHolder, draft: ListDraft, refusal: Refusal): void {
    forgetReading(draft);
    draft.refusal = refusal;
    holder.keepText(draft.text.trim() !== "");
}

/** Reads [file] in place of whatever was read before, and goes on to its questions when it can be. */
export function readFile(holder: ImportHolder, draft: ListDraft, file: File): void {
    forgetReading(draft);
    draft.refusal = null;
    const chosen = { name: file.name, size: file.size };
    draft.file = chosen;
    holder.keepText(true);
    draft.reading = draft
        .reader()
        .openFile(file)
        .then((answer) => {
            // Nothing means another file or the end of the draft overtook this one.
            if (!answer) return;
            draft.reading = null;
            if (answer.type === "problem") {
                refuse(holder, draft, { code: "problem", problem: answer.problem, ...chosen });
                return;
            }
            draft.opened = answer;
            draft.choices = answer.choices;
            if (!needsTitles(answer)) holder.askAboutText();
        });
}
