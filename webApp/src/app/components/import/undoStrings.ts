// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { importStrings as words } from "./importStrings";

const date = new Intl.DateTimeFormat("en-US", { month: "long", day: "numeric", year: "numeric" });
const time = new Intl.DateTimeFormat("en-US", { hour: "numeric", minute: "2-digit" });
const { count, games } = words;
const is = (total: number) => (total === 1 ? "is" : "are");
const maybeGone = "Some games may already have been taken back.";

/** "added 421 games and changed 31". */
function did(added: number, changed: number): string {
    if (changed === 0) return `added ${games(added)}`;
    return added === 0 ? `changed ${games(changed)}` : `added ${games(added)} and changed ${count(changed)}`;
}

/** An undo can end before its date, when very large imports come after it, so both are always said together. */
const until = (when: string) =>
    `${date.format(new Date(when))}. Very large imports after this one can end that sooner.`;

export const undoStrings = {
    last: (added: number, changed: number) => `Your last import ${did(added, changed)}`,
    earlier: (added: number, changed: number) => `An earlier import ${did(added, changed)}`,
    more: (total: number) => `Earlier imports you can undo (${count(total)})`,
    imported: (at: string) => `${date.format(new Date(at))}.`,
    offer: (when: string) => `Undo it until ${until(when)}`,
    unfinished: (when: string) => `Its undo isn’t finished. Continue it until ${until(when)}`,
    notWanted: "Not what you wanted?",
    keptNote: "Games you change before that stay.",
    undo: "Undo this import",
    resume: "Continue the undo",
    askTitle: "Undo this import?",
    ask: (added: number, changed: number) => {
        const back = `${games(changed)} ${changed === 1 ? "gets back what it" : "get back what they"} had`;
        const leave = `${games(added)} ${added === 1 ? "leaves" : "leave"} your library`;
        const what = added === 0 ? back : changed === 0 ? leave : `${leave}, and ${back}`;
        return `${what}. Games you changed after the import stay.`;
    },
    keep: "Keep them",
    confirm: "Undo the import",

    runningTitle: "Undoing the import",
    ofGames: (total: number) => `of ${games(total)}`,
    progress: (done: number, total: number) => `${count(done)} of ${games(total)}`,

    doneTitle: "The import is undone",
    /** [onlyAdded] says that the import changed no game that was there, so every one taken back left the library. */
    done: (undone: number, kept: number, onlyAdded: boolean) => {
        if (undone === 0) return "No game was taken back.";
        const back = onlyAdded ? "out of your library again" : "back as before the import";
        return `${games(undone)} ${is(undone)} ${back}.${kept === 0 ? " Everything else is as it was." : ""}`;
    },
    // A later import changes a game too, so these do not say who did.
    stayed: (total: number) =>
        total === 1
            ? "One game stayed, because it changed after the import:"
            : `${count(total)} games stayed, because they changed after the import:`,
    removed: (total: number) =>
        total === 1 ? "You had already removed one game:" : `You had already removed ${games(total)}:`,
    others: (total: number) =>
        `${count(total)} more ${total === 1 ? "game was" : "games were"} not taken back, because ${total === 1 ? "it was" : "they were"} changed or removed after the import.`,

    halfTitle: "The undo stopped halfway",
    unknownTitle: "The undo didn’t finish",
    /** After a lost answer the undo may be over. */
    maybeTitle: "The undo may not have finished",
    maybeGone,
    unknown: "We don’t know yet how far it got. Trying again counts nothing twice.",
    /** After a lost answer only what an earlier one counted is known, so [unsure] says nothing about the others. */
    half: (undone: number, rest: number, onlyAdded: boolean, unsure: boolean) => {
        const all = `${count(undone)} of ${games(undone + rest)} ${is(undone)}`;
        const known = `${all} ${onlyAdded ? "out of your library" : "back as before"}.`;
        const others = `The other ${count(rest)} ${is(rest)} ${onlyAdded ? "still in it" : "not yet"}.`;
        return `${unsure ? `At least ${known}` : `${known} ${others}`} Trying again only takes back the rest.`;
    },
    signedOut: "You were signed out.",
    wait: (retryAt: number) => `Too many tries. You can go on after ${time.format(new Date(retryAt))}.`,
    keepRest: "Keep the rest",

    goneTitle: "This import can’t be undone any more",
    gone: (undone: number, unsure: boolean) => {
        const taken = `${games(undone)} ${undone === 1 ? "was" : "were"} already taken back.`;
        const known = `${unsure ? "At least " : ""}${taken}`;
        const more = undone > 0 ? known : unsure ? maybeGone : "";
        return `Your games stay as they are.${more && ` ${more}`}`;
    },
    again: "Import games again",
};
