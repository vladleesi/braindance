// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// What a pasted list or a file held that has no game in the review: it is listed there and counted as left out.

import type { ImportQuestionView, ImportView } from "braindance";
import { fileStrings } from "./fileStrings";
import { importStrings as words } from "./importStrings";
import type { ListDraft } from "./listDraft";

export interface LostTitle {
    /** The line of a list, or the row of a file. */
    row: number;
    name: string;
    reason: "notFound" | "notLookedUp" | "yours" | "noTitle" | "tooManyCells";
    /** What was offered for it. Nothing when the page cannot give it a game. */
    question: ImportQuestionView | null;
}

/**
 * Whether the games come from a list or a file: they say something about themselves, as picked ones never do. A review
 * with no game at all can only be one of a list, as one of picked games always has them.
 */
export function isListed(view: ImportView): boolean {
    return view.rows.some((row) => row.imported != null) || (view.step === "Review" && view.rows.length === 0);
}

/** What a title without one is called: its line of a list, or its row of a file. */
export const placeName = (draft: ListDraft, row: number) =>
    draft.source === "file" ? fileStrings.row(row) : words.match.line(row);

export function lostTitles(view: ImportView, draft: ListDraft): LostTitle[] {
    if (!isListed(view)) return [];
    const unanswered = view.questions
        .filter((question) => !question.choice)
        .map((question): LostTitle => {
            const reason =
                question.result === "not_found"
                    ? "notFound"
                    : question.result === "unavailable"
                      ? "notLookedUp"
                      : "yours";
            return { row: question.row, name: question.title ?? placeName(draft, question.row), reason, question };
        });
    const unread = draft.leftOut.map(
        (left): LostTitle => ({
            row: left.row,
            name: left.title ?? placeName(draft, left.row),
            reason: left.reason === "answer" ? "yours" : left.reason,
            question: null,
        }),
    );
    return [...unanswered, ...unread].sort((one, other) => one.row - other.row);
}
