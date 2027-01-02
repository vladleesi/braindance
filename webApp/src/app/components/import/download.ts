// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Which rows of a file did not come in, and the file of them. Everything is made in the browser.

import type { ImportHolder, ImportQuestionView, ImportView } from "braindance";
import type { ImportedRow } from "../../importFile/messages";
import { fileStrings as words } from "./fileStrings";
import { importStrings } from "./importStrings";
import type { ListDraft } from "./listDraft";

/** A row of the file and why it is in the download. */
export interface LostRow {
    row: number;
    reason: string;
}

/** Hands [text] to the browser as a file to keep. */
export function saveFile(name: string, type: string, text: string): void {
    const address = URL.createObjectURL(new Blob([text], { type }));
    const link = document.createElement("a");
    link.href = address;
    link.download = name;
    document.body.append(link);
    link.click();
    link.remove();
    // Some browsers read the address only after the click has returned.
    setTimeout(() => URL.revokeObjectURL(address), 60_000);
}

/** What two rows share when they are looked up as one, as Kotlin does it. */
const askedAs = (row: ImportedRow) => `${row.gameId ?? ""} ${row.title?.toLowerCase() ?? ""}`;

/** Every row behind each of [questions], with the reason [why] gives its question. */
export function rowsBehind(
    draft: ListDraft,
    questions: ImportQuestionView[],
    why: (question: ImportQuestionView) => string,
): LostRow[] {
    const byNumber = new Map(draft.rows.map((row) => [row.row, row]));
    const reasons = new Map<string, string>();
    for (const question of questions) {
        const first = byNumber.get(question.row);
        if (first) reasons.set(askedAs(first), why(question));
    }
    return draft.rows.flatMap((row) => {
        const reason = reasons.get(askedAs(row));
        return reason === undefined ? [] : [{ row: row.row, reason }];
    });
}

const reasonOf = (question: ImportQuestionView) => {
    if (question.leftOut) return words.reasons.yours;
    if (question.result === "not_found") return words.reasons.notFound;
    return question.result === "unavailable" ? words.reasons.notLookedUp : words.reasons.notPicked;
};

/** The rows that have no game, as the review knows them: by the player's answers and by their title. */
export function rowsWithoutGame(view: ImportView, draft: ListDraft): LostRow[] {
    const unread = draft.leftOut.map((left) => ({ row: left.row, reason: words.reasons[left.reason] }));
    const unmatched = view.questions.filter((question) => !question.choice);
    return [...unread, ...rowsBehind(draft, unmatched, reasonOf)];
}

/**
 * Every row that does not come in, each once, in the file's order. [lost] are those without a game, which a press of
 * Import keeps in [draft].
 */
export function rowsNotImported(
    holder: ImportHolder,
    view: ImportView,
    draft: ListDraft,
    lost: LostRow[] = draft.lost,
): LostRow[] {
    const found = new Map<number, string>(lost.map(({ row, reason }) => [row, reason]));
    // Asked once for every game, as a file can have thousands.
    const pairs = holder.gameRows();
    const rowsOf = new Map<number, number[]>();
    for (let at = 0; at < pairs.length; at += 2) {
        const gameId = pairs[at + 1] as number;
        const rows = rowsOf.get(gameId) ?? [];
        rows.push(pairs[at] as number);
        rowsOf.set(gameId, rows);
    }
    const add = (gameId: number, reason: string) => {
        for (const row of rowsOf.get(gameId) ?? []) if (!found.has(row)) found.set(row, reason);
    };
    for (const row of view.rows) if (row.kind === "LeftOut") add(row.game.id, words.reasons.yours);
    for (const { game, code } of view.failed) {
        const why = code == null ? null : (importStrings.failedReasons[code] ?? importStrings.notAdded);
        add(game.id, why == null ? words.reasons.noReply : words.reasons.rejected(why));
    }
    for (const gameId of holder.notSent()) add(gameId, words.reasons.notSent);
    return [...found].map(([row, reason]) => ({ row, reason })).sort((one, other) => one.row - other.row);
}

/** Saves the file's own columns for [rows], or says that it could not. */
export async function downloadRows(draft: ListDraft, rows: LostRow[]): Promise<boolean> {
    const answer = await draft.reader().leftOutFile(rows);
    // Nothing means a newer request overtook this one.
    if (!answer) return true;
    if (answer.type === "problem") return false;
    saveFile("braindance-left-out.csv", "text/csv;charset=utf-8", answer.text);
    return true;
}
