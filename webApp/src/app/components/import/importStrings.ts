// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportView } from "braindance";
import { strings } from "../../strings";
import type { IconName } from "../ui/Icon";

const number = new Intl.NumberFormat("en-US");
const count = (value: number) => number.format(value);
const games = (value: number) => `${count(value)} ${strings.gamesUnit(value)}`;
const time = new Intl.DateTimeFormat("en-US", { hour: "numeric", minute: "2-digit" });
const day = new Intl.DateTimeFormat("en-US", { month: "long", day: "numeric" });

/** How far a run got, from the server's answers. */
type Progress = Pick<ImportView, "imported" | "unchanged" | "foundAgain" | "saved" | "total" | "unsureCount">;

/** Says of the games with no reply yet that nobody knows about them, when no reply says anything about any game. */
function nothingKnown(unsure: number, total: number): string {
    const which =
        unsure < total
            ? `${count(unsure)} of your ${games(total)}`
            : total === 1
              ? "your game"
              : `your ${games(total)}`;
    return `We don’t know yet whether ${which} ${unsure === 1 ? "was" : "were"} imported.`;
}

/** What a run that did not finish has done. With the games still waiting, the parts add up to all that were sent. */
function soFar({ imported, unchanged, foundAgain, saved, total, unsureCount }: Progress): string {
    if (saved === 0 && unsureCount > 0) return nothingKnown(unsureCount, total);
    const failed = saved - imported - unchanged - foundAgain;
    return [
        `${count(imported)} of ${games(total)} ${imported === 1 || total === 1 ? "was" : "were"} imported.`,
        unchanged > 0 ? `${count(unchanged)} ${importStrings.wereAlready(unchanged)}.` : "",
        foundAgain > 0 ? `${count(foundAgain)} ${importStrings.foundAgain}.` : "",
        failed > 0 ? `${count(failed)} ${importStrings.didNotGetIn}.` : "",
        unsureCount > 0 ? `We don’t know yet about ${games(unsureCount)}.` : "",
    ]
        .filter(Boolean)
        .join(" ");
}

/** A status as a destination: "Backlog" or "your wishlist". */
function destination(status: string): string | undefined {
    return status === "wishlist" ? "your wishlist" : importStatuses.find((option) => option.value === status)?.name;
}

/** "today", "tomorrow" or "on January 5", seen from now. */
function dayOf(at: Date): string {
    const now = new Date();
    if (at.toDateString() === now.toDateString()) return "today";
    now.setDate(now.getDate() + 1);
    return at.toDateString() === now.toDateString() ? "tomorrow" : `on ${day.format(at)}`;
}

/** The statuses a game can be imported into, the server's names, in the library menu's order. */
export const importStatuses: { value: string; name: string; hint: string; icon: IconName }[] = [
    { value: "playing", name: strings.libraryNotice.status.Playing, hint: "Started, not finished", icon: "play" },
    { value: "completed", name: strings.libraryNotice.status.Completed, hint: "Finished it", icon: "check" },
    { value: "backlog", name: strings.libraryNotice.status.Backlog, hint: "Own it, not started", icon: "clock" },
    { value: "paused", name: strings.libraryNotice.status.Paused, hint: "On hold for now", icon: "pause" },
    { value: "dropped", name: strings.libraryNotice.status.Dropped, hint: "Not going back", icon: "dropped" },
    { value: "wishlist", name: strings.libraryNotice.status.Wishlist, hint: "Don’t have it yet", icon: "heart" },
];

interface PlatformWords {
    /** The tile on the first step. */
    name: string;
    title: string;
    lead: string;
    popular: string;
    /** Where the platform shows the player's games, or nothing for games from nowhere in particular. */
    where?: { question: string; steps: string[] };
}

function platformWords(name: string, short: string, lead: string, steps: string[]): PlatformWords {
    return {
        name,
        title: `Pick your ${short} games`,
        lead,
        popular: `Popular on ${name}`,
        where: { question: `Where do I see my ${short} games?`, steps },
    };
}

const cannotSend = (name: string) => `${name} can’t send your games to us, so pick them here.`;

export const importPlatforms: Record<string, PlatformWords> = {
    Steam: platformWords("Steam", "Steam", "Pick the games you have on Steam.", [
        "Open Steam and go to Library. Your games are in the list on the left.",
    ]),
    PlayStation: platformWords("PlayStation", "PlayStation", cannotSend("PlayStation"), [
        "On the console, open your Game Library. It has the games you got from PlayStation Store.",
        "On a computer or phone, sign in to Account Management on PlayStation’s website and open Transaction History. It shows the last two years until you pick other dates.",
        "Games on disc aren’t in the store’s history. Pick those from memory.",
        "Some sites offer to fetch your games if you paste a token from your account. Don’t: a token works like a password.",
    ]),
    Xbox: platformWords("Xbox", "Xbox", cannotSend("Xbox"), [
        "On the console, open My games & apps, then See all, then Full library.",
    ]),
    Switch: platformWords("Nintendo Switch", "Nintendo Switch", cannotSend("Nintendo"), [
        "Open the Nintendo Store app, go to your user page and tap Play Activity.",
        "Scroll to All Activity. It has the games you played since you linked your Nintendo Account to the console.",
        "For games you bought and never played, open Virtual Game Cards on the console’s HOME Menu.",
    ]),
    Epic: platformWords("Epic Games", "Epic", cannotSend("Epic Games"), [
        "Open the Epic Games Launcher and go to Library. Games you bought on a console aren’t there.",
    ]),
    Gog: platformWords("GOG", "GOG", cannotSend("GOG"), [
        "Sign in on GOG.com and open your games page, or look in GOG Galaxy.",
    ]),
    Elsewhere: {
        name: "Discs, cartridges or just a few games",
        title: "Pick your games",
        lead: "Discs, cartridges, old favourites: search for them, or start with the popular ones.",
        popular: "Popular games",
    },
};

export const importStrings = {
    title: strings.importGames,
    kicker: strings.navigation.library,
    stepsNav: "Import steps",
    steps: ["Add your games", "Answer questions", "Match titles", "Check and import"],
    stepOf: (at: number, name: string) => `Step ${at} of 4: ${name}`,
    finished: "Import finished",
    leave: "Leave the import",
    back: strings.back,
    continue: "Continue",
    count,
    games,

    platformsTitle: "Where are your games?",
    platformsLead: "Start with one place. You can add the others after.",
    elsewhere: "Somewhere else",
    elsewhereBody: "Search for them and pick them by their cover.",
    promises: [
        { title: "Nothing is saved until the end", body: "You see every game before it goes into your library." },
        { title: "Nothing gets removed", body: "The games you already have here stay." },
    ],

    searchLabel: "Search for a game",
    searchPlaceholder: "For example, Witcher",
    searching: "Searching…",
    found: (total: number, query: string) => `${games(total)} for “${query}”`,
    foundSoFar: (loaded: number) => `${games(loaded)} so far`,
    noGame: (query: string) => `No game for “${query}”`,
    noGameHint: "Check the spelling, or type only one word of the title.",
    popularFailed: "Popular games didn’t load",
    popularFailedBody: "Search still works. Only the suggestions are missing.",
    loadAgain: "Load them again",
    searchFailed: "The search didn’t work",
    searchFailedBody: "The game database didn’t reply. Your picks are kept.",
    offline: "You’re offline",
    offlineBody: "Your picks are kept on this page. Search works again when you’re back online.",
    tryAgain: "Try again",
    loadMore: "Load more",
    picked: "Picked",
    inLibrary: "In your library already",
    onWishlist: "On your wishlist",
    yearUnknown: "Year not known",
    nothingPicked: "Nothing picked yet.",
    pickedCount: (total: number) => `${games(total)} picked.`,
    seeThem: "See them",
    pickMore: "Pick more",
    yourPicks: (total: number) => `Your ${games(total)}`,
    pickOne: "Pick at least one game",

    pickedSummary: (total: number) => `${games(total)} you picked`,
    change: "Change",
    question: (total: number) =>
        total === 1 ? "Where does this game go?" : `Where do these ${count(total)} games go?`,
    questionLead: "One answer for all of them. You can change single games before the import.",
    oneLeft: "1 question left.",
    allAnswered: "All answered.",
    chooseWhere: (total: number) =>
        total === 1 ? "Choose where the game goes." : `Choose where these ${count(total)} games go.`,

    ready: (total: number) => `Ready to import ${games(total)}`,
    readyLead: "Have a look before you import. There is no undo.",
    checking: "Checking your library…",
    unchecked: "We couldn’t check your library. Games you already have stay as they are.",
    audienceTitle: "Who can see them",
    audience: {
        OnlyYou: "Only you.",
        Everyone: "Everyone who opens your profile.",
        Unknown: "Your profile settings decide who sees them.",
    } as Record<string, string>,
    forCollection: (total: number, audience: string) => `Collection, ${games(total)}: ${audience}`,
    forWishlist: (total: number, audience: string) => `Wishlist, ${games(total)}: ${audience}`,
    yourGames: "Your games",
    findLabel: "Search these games",
    matches: (shown: number, total: number) => `${count(shown)} of ${games(total)}`,
    noTitle: (query: string) => `No game in this import is called “${query}”.`,
    noTitleHere: (query: string, chip: string) => `No game under “${chip}” is called “${query}”.`,
    chips: { Add: "To add", Owned: "Already yours", LeftOut: "Left out" } as Record<string, string>,
    leftOut: "Left out",
    alreadyYours: "Stays as it is",
    movesFromWishlist: "On your wishlist. Moves to your collection.",
    showing: (shown: number, total: number) => `Showing ${count(shown)} of ${count(total)}`,
    rowMenu: (game: string) => `More for ${game}`,
    changeStatus: "Change the status",
    leaveOut: "Leave it out",
    dontImport: "Don’t import",
    putBack: "Put it back",
    nothingSaved: "Nothing is saved yet.",
    importCount: (total: number) => `Import ${games(total)}`,
    tooManyTitle: "Too many games",
    tooManyLead: "Leave some out, then import the rest.",
    pastLimit: (cap: number) => `This would take you past ${count(cap)} games`,
    pastLimitBody: (held: number, adding: number, over: number) =>
        `You have ${games(held)} and this adds ${count(adding)}, which makes ${count(held + adding)}. Leave out at least ${count(over)} in the list below to go on.`,
    tooManyBar: (over: number) => `${games(over)} too many.`,
    tooManyBarHint: "Leave some out to go on.",
    allOwnedTitle: "You already have all of these",
    allOwnedLead: "Every game you picked is in your library already. Nothing changes.",
    nothingTitle: "Nothing to import",
    nothingLead: "Every game is left out. Use the menu of a game to put it back, or go back a step.",
    nothingMixedLead: "Every new game is left out. Use the menu of a game to put it back, or go back a step.",
    goToLibrary: "Go to Library",

    savingTitle: "Saving your games",
    progress: (saved: number, total: number) => `${count(saved)} of ${games(total)}`,
    progressUnit: (total: number) => `of ${games(total)}`,
    keepOpen: "Keep this page open until it is done.",
    connectionTitle: "The connection dropped",
    dayLimitTitle: "That’s all for one day",
    stoppedTitle: "We couldn’t save the rest",
    unsavedTitle: "Your games weren’t saved",
    ourFault: "Something went wrong on our side.",
    lostConnection: "The connection dropped.",
    unchanged: (total: number) =>
        `Your library hasn’t changed, and your ${games(total)} ${total === 1 ? "is" : "are"} still on this page.`,
    stopped: (progress: Progress) => {
        const rest = progress.total - progress.saved - progress.unsureCount;
        return [
            soFar(progress),
            rest === 1 ? "The other game is still on this page." : "",
            rest > 1 ? `The other ${count(rest)} are still on this page.` : "",
            "Nothing gets added twice when you try again.",
        ]
            .filter(Boolean)
            .join(" ");
    },
    saveAfter: (retryAt: number) => {
        const at = new Date(retryAt);
        return `You can save the rest after ${time.format(at)} ${dayOf(at)}.`;
    },
    picksStay: "Until then your picks stay while this tab is open. If you close it, pick the rest again later.",
    saveRest: "Save the rest",
    stopHere: "Stop here",

    doneTitle: (total: number) => `${games(total)} imported`,
    noneImported: "No games were imported",
    doneOpen: "We don’t know about every game yet",
    wentTo: (status: string, total: number) => `${total === 1 ? "It" : "They"} went to ${destination(status)}.`,
    toPlace: (status: string) => `to ${destination(status)}`,
    wereAlready: (total: number) => (total === 1 ? "was already in your library" : "were already in your library"),
    foundAgain: "may be from this import, because the connection dropped",
    wereLeftOut: "left out",
    wereNotSent: "not imported, because you stopped",
    didNotGetIn: "didn’t get in",
    failedTitle: (total: number) => `${games(total)} didn’t get in`,
    tryThemAgain: (total: number) => (total === 1 ? "Try the game again" : `Try the ${count(total)} again`),
    // Where only some of the failed games can go again, the button says which, in the words that stand beside them.
    tryUnanswered: (total: number) =>
        total === 1 ? "Try the one with no reply again" : `Try the ${count(total)} with no reply again`,
    failedReasons: {
        library_full: "Your library is full",
        game_not_found: "We don’t have this game any more",
    } as Record<string, string>,
    noReply: "No reply",
    notAdded: "It could not be added",
    unsureTitle: "These may be in your library already. Have a look there.",
    importMore: "Import more games",

    guestTitle: "Sign in to import games",
    guestBody:
        "Your games go into your own library, so you need an account. You come back to this page after signing in.",
    signIn: "Sign in",
    signedOutTitle: "You’ve been signed out",
    signedOutUnsaved: "Your picks stay on this page while it is open, and nothing has been saved.",
    signedOutStopped: "Nothing has been saved.",
    signedOutSaved: (progress: Progress, unanswered: number) => {
        const known = soFar(progress);
        if (unanswered === 0) return known;
        const others = unanswered === 1 ? "the other game" : `the other ${count(unanswered)}`;
        const stay = unanswered === 1 ? "It stays" : "They stay";
        return `${known} Sign in again to save ${progress.unsureCount > 0 ? "the rest" : others}. ${stay} on this page while it is open.`;
    },
    closedTitle: "Imports are switched off for now",
    closedBody: "We turned them off for a short while to fix something. Your library is fine.",
    closedSaved: soFar,
    picksKept: "Your picks stay on this page while it is open.",
    backToLibrary: "Back to Library",

    leaveTitle: "Leave the import?",
    leaveBody: "Nothing has been saved and your library hasn’t changed. Next time you start from the beginning.",
    leaveConfirm: "Leave",
    stopTitle: "Stop the import?",
    stopBody: "The games already saved stay in your library.",
    stopConfirm: "Stop",
    keepGoing: "Keep going",
};
