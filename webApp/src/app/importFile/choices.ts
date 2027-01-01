// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The reader's guesses, and what is kept of the player's choices after a change to them.

import { guessUses, type View } from "./columns";
import { placeOfStore, statusOfWord } from "./knownWords";
import type { Choices, Use } from "./messages";
import { isNoStatusColumn, keyOf, type Settled, type Survey } from "./survey";

const USES: ReadonlySet<Use> = new Set<Use>([
    "title",
    "gameId",
    "platform",
    "status",
    "rating",
    "hours",
    "startedOn",
    "finishedOn",
    "notes",
    "store",
    "achievements",
    "unused",
]);

export function blankChoices(view: View, firstRowIsNames: boolean): Choices {
    return {
        firstRowIsNames,
        uses: guessUses(view),
        statusOfAll: null,
        played: null,
        words: [],
        otherWords: null,
        stores: [],
        bestScore: null,
        dateOrder: null,
        unit: null,
        longNotes: null,
    };
}

/** One use for each column, each use once, and none for a column that cannot have it. */
export function fitUses(view: View, wanted: Use[]): Use[] {
    const taken = new Set<Use>();
    return view.names.map((_, column) => {
        const use = wanted[column];
        if (!use || use === "unused" || !USES.has(use) || taken.has(use) || view.nested.has(column)) return "unused";
        if (use === "status" && isNoStatusColumn(view, column)) return "unused";
        taken.add(use);
        return use;
    });
}

/** The status words that can be given a status, the most frequent first. "Played" has its own choice. */
function wordsToChoose(survey: Survey): [key: string, shown: string][] {
    if (!survey.hasStatus) return [];
    const words: [string, string, number][] = [...survey.words]
        .filter(([key]) => key !== "played")
        .map(([key, tally]) => [key, tally.shown, tally.rows]);
    if (survey.unplayed > 0) words.push(["", "", survey.unplayed]);
    return words.sort((one, other) => other[2] - one[2]).map(([key, shown]) => [key, shown]);
}

/** The answers the reader can give itself. */
export type Guessable = "bestScore" | "dateOrder" | "unit";

export interface Reconciling {
    previous: Choices | null;
    next: Choices;
    /** The answers of [previous] that are the reader's own, which the player has not touched. */
    guessed: ReadonlySet<Guessable>;
    /** Whether the first row just became names, or stopped being them. */
    switched: boolean;
}

/**
 * [next] without what no longer fits the columns, with the guesses where nothing was chosen. [previous] is what the
 * page last had: when a column changed since, the answer about its values is asked again.
 */
export function reconcile(
    survey: Survey,
    settled: Settled,
    { previous, next, guessed, switched }: Reconciling,
): { choices: Choices; guessed: Set<Guessable> } {
    const moved = (...uses: Use[]) =>
        previous !== null && uses.some((use) => previous.uses.indexOf(use) !== next.uses.indexOf(use));
    function kept<Key extends "played" | "otherWords" | "longNotes">(key: Key, stale: boolean): Choices[Key] {
        return stale && next[key] === previous?.[key] ? null : next[key];
    }
    const own = new Set<Guessable>();
    function answer<Key extends Guessable>(key: Key, stale: boolean): Choices[Key] | Settled[Key]["value"] {
        const unchanged = next[key] === previous?.[key];
        // What the player did not send anew is guessed again after the switch, or when its column changed.
        const again = next[key] === null || (unchanged && (stale || (switched && guessed.has(key))));
        const value = again ? settled[key].value : next[key];
        if (value !== null && (again || (unchanged && guessed.has(key)))) own.add(key);
        return value;
    }
    // The choices name words and stores as they are shown, and no two of the file are shown the same.
    const words = new Map(next.words.map(([word, status]) => [keyOf(word), status]));
    const stores = new Map(next.stores.map(([name, place]) => [keyOf(name), place]));
    const choices: Choices = {
        ...next,
        words: wordsToChoose(survey).map(([key, shown]) => [
            shown,
            words.get(keyOf(shown)) ?? (key === "" ? "backlog" : statusOfWord(key)),
        ]),
        stores: [...survey.stores.values()].flatMap(({ shown, full }) => {
            const place = stores.get(keyOf(shown)) ?? placeOfStore(full);
            return place ? [[shown, place] as Choices["stores"][number]] : [];
        }),
        played: kept("played", moved("status")),
        otherWords: kept("otherWords", moved("status")),
        longNotes: kept("longNotes", moved("notes")),
        bestScore: answer("bestScore", moved("rating")),
        dateOrder: answer("dateOrder", moved("startedOn", "finishedOn")),
        unit: answer("unit", moved("hours")),
    };
    return { choices, guessed: own };
}
