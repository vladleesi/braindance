// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportView } from "braindance";
import { strings } from "../../strings";
import type { IconName } from "../ui/Icon";

const number = new Intl.NumberFormat("en-US");
const count = (value: number) => number.format(value);
const games = (value: number) => `${count(value)} ${strings.gamesUnit(value)}`;
const titles = (value: number) => `${count(value)} ${value === 1 ? "title" : "titles"}`;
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
    /** The platform and store of all picked games, or all titles of a list, which need no answer. */
    optional: {
        title: "Optional",
        lead: "Leave this empty if you like.",
        heading: "Platform and store",
        empty: "Not set. You can add them, or leave it.",
        same: "The same for all of them.",
        add: "Add",
        addWhat: (what: string) => `Add: ${what}`,
        platform: "Platform",
        ownedOn: "Owned on",
        notSet: "Not set",
    },
    allAnswered: "All answered.",
    chooseWhere: (total: number) =>
        total === 1 ? "Choose where the game goes." : `Choose where these ${count(total)} games go.`,

    ready: (total: number) => `Ready to import ${games(total)}`,
    readyLead: "Have a look before you import. You can undo it afterwards for up to 7 days.",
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
    review: {
        ownedTitle: "Already in your library",
        owned: (total: number) =>
            total === 1 ? "1 game. It stays as it is." : `${games(total)}. They stay as they are.`,
        leftOut: (total: number, why: { notFound: number; notLookedUp: number; yours: number; unreadable: number }) => {
            const parts = [
                why.notFound > 0 ? `${count(why.notFound)} ${why.notFound === 1 ? "wasn’t" : "weren’t"} found` : "",
                why.notLookedUp > 0
                    ? `${count(why.notLookedUp)} ${why.notLookedUp === 1 ? "wasn’t" : "weren’t"} looked up`
                    : "",
                why.yours > 0 ? `${count(why.yours)} you left out` : "",
                why.unreadable > 0 ? `${count(why.unreadable)} couldn’t be read` : "",
            ].filter(Boolean);
            return `${titles(total)}: ${parts.join(", ")}.`;
        },
        show: "Show them",
        showLeftOut: "Show what is left out",
        changedTitle: "What we changed",
        joined: (total: number) =>
            total === 1
                ? "One game was on more than one line. It is imported once."
                : `${count(total)} games were on more than one line. Each is imported once.`,
        reasons: {
            notFound: "Not found",
            notLookedUp: "Not looked up",
            yours: "You left it out",
            noTitle: "No title",
            tooManyCells: "More cells than the file has columns",
        },
        changeGame: "Change the game",
        movedTo: (title: string, chip: string) => `“${title}” is now under “${chip}”.`,
        cancel: "Cancel",
        onLines: (total: number) => `On ${count(total)} lines of your list`,
        inList: (title: string) => `In your list: “${title}”`,
        /** How long saving a long list takes, as the server takes only so many games a minute. */
        takes: (minutes: number) =>
            minutes === 1 ? "Saving takes about a minute." : `Saving takes about ${count(minutes)} minutes.`,
        allOwnedLead: "Every game in your list is in your library already. Nothing changes.",
        nothingFoundLead: "There is no new game to import. Search for the titles left out below, or go back a step.",
        nothingAnsweredLead: "There is no new game to import. Go back a step to change your answers.",
        listStays: "Until then your list stays while this tab is open. If you close it, paste it again later.",
    },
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
    unsureTitle: "We don’t know if these were saved. We won’t send them again. Have a look in your library.",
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
    listKept: "Your list stays on this page while it is open.",
    signedOutList: "Your list stays on this page while it is open, and nothing has been saved.",
    backToLibrary: "Back to Library",

    fasterTitle: "Faster with many games",
    pasteWay: "Paste a list",
    pasteWayBody: "If you have the titles as text somewhere.",
    paste: {
        title: "Paste a list",
        lead: "Put one title on each line. You can copy it from anywhere: a note, a web page, a chat.",
        label: "Your titles",
        placeholder: "The Witcher 3: Wild Hunt\nCyberpunk 2077\nGhost of Tsushima",
        upTo: (limit: number) => `Up to ${count(limit)} titles.`,
        blankLines: (total: number) =>
            total === 1 ? "An empty line is left out." : `${count(total)} empty lines are left out.`,
        doubleLines: (total: number) =>
            total === 1
                ? "A line that is there twice is counted once."
                : `${count(total)} lines that are there twice are counted once.`,
        longTitles: (total: number, limit: number) =>
            total === 1
                ? `A title longer than ${count(limit)} characters is cut there.`
                : `${count(total)} titles longer than ${count(limit)} characters are cut there.`,
        nothing: "Put in at least one title.",
        tooMany: (over: number) =>
            `That is ${titles(over)} too many for one import. Take ${over === 1 ? "it" : "them"} out and import ${over === 1 ? "it" : "them"} after this one.`,
        tooBig: "That is too much text for one import. Split the list and import the parts one after the other.",
        failed: "We couldn’t read your list. Try again.",
        commaTitle: "Is this one title or a list?",
        commaBody: (commas: number) =>
            `It is one line with ${count(commas)} ${commas === 1 ? "comma" : "commas"} in it.`,
        split: "Split at the commas",
        keepOne: "Keep it as one title",
        has: (total: number) => `${titles(total)}.`,
        empty: "Nothing here yet.",
        over: (over: number) => `${titles(over)} too many.`,
        overHint: (over: number) => `Take ${over === 1 ? "it" : "them"} out to go on.`,
    },
    pastedSummary: (total: number) => `${titles(total)} you pasted`,
    repeatedLines: (total: number) =>
        total === 1
            ? "A line that was there twice is counted once."
            : `${count(total)} lines that were there twice are counted once.`,
    changeList: "Change the list",
    lookUp: {
        title: "Looking up your games",
        waitingTitle: "Waiting for a turn",
        waitingBody: "Other imports are running. Yours starts by itself.",
        progress: (asked: number, asks: number) => `${count(asked)} of ${titles(asks)}`,
        minutesLeft: (minutes: number) =>
            minutes === 1 ? "About a minute left." : `About ${count(minutes)} minutes left.`,
        keepOpen: "Keep this page open: closing it means starting again.",
        stop: "Stop",
        stoppedTitle: "Stopped",
        stoppedBody: (asked: number) =>
            asked === 0
                ? "You can go on whenever you want."
                : `The ${titles(asked)} looked up so far ${asked === 1 ? "is" : "are"} kept. You can go on with the rest whenever you want.`,
        goOn: "Go on",
        offlineBody: "What was looked up is kept on this page. The rest goes on when you’re back online.",
        droppedBody: "What was looked up is kept on this page.",
        otherTitle: "Something went wrong",
        otherBody: "It is on our side. What was looked up is kept on this page.",
        dayTitle: "That’s all for now",
        dayBody:
            "You’ve looked up as many games as one account can for now. Your library hasn’t changed, and the games found so far are still on this page.",
        goOnAfter: (retryAt: number) => {
            const at = new Date(retryAt);
            return `You can look up the rest after ${time.format(at)} ${dayOf(at)}.`;
        },
        dayOverTitle: "You can go on",
        dayOverBody: "The games found so far are still on this page, and you can look up the rest now.",
        useFound: "Go on with the games found",
    },
    match: {
        title: "Which game did you mean?",
        doneTitle: "Every title has its game",
        doneLead: "There is nothing left to choose.",
        /** [givenUp] is how many of the [fit] titles the player left out, once none of them waits any more. */
        lead: (fit: number, unfound: number, unasked: number, matched: number, givenUp = 0) => {
            const waiting = fit === 1 ? "One title fits more than one game" : `${titles(fit)} fit more than one game`;
            const left = givenUp === 1 ? "One title is left out" : `${titles(givenUp)} are left out`;
            const fits = givenUp > 0 ? left : waiting;
            const parts = [
                unfound > 0 ? `we couldn’t find ${count(unfound)}` : "",
                unasked > 0 ? `${count(unasked)} ${unasked === 1 ? "wasn’t" : "weren’t"} looked up` : "",
            ].filter(Boolean);
            const others = parts.length > 0 ? "The rest" : "The others";
            const done = matched > 0 ? ` ${others} are matched already.` : "";
            return `${[fits, ...parts].join(", and ")}.${done}`;
        },
        chips: { choose: "To pick", not_found: "Not found", unavailable: "Try again" } as Record<string, string>,
        line: (row: number) => `Line ${count(row)}`,
        onLines: (rows: number) => `on ${count(rows)} lines`,
        leaveIt: "None of these, leave it out",
        searchAnother: "Search for another game",
        search: "Search",
        searchFor: (title: string) => `Search for a game for ${title}`,
        nextTitle: "Next title",
        fits: (total: number) => `Fits ${count(total)} ${total === 1 ? "game" : "games"}`,
        leftOut: "Left out",
        choose: "Choose",
        change: "Change",
        chooseFor: (title: string) => `Choose the game for ${title}`,
        changeFor: (title: string) => `Change the game for ${title}`,
        leaveRest: "Leave the rest out",
        notFoundTitle: (total: number) => (total === 1 ? "One title wasn’t found" : `${titles(total)} weren’t found`),
        notFoundLead: "Often it is a typing mistake. Search for the ones you want to keep. The others stay out.",
        unavailableTitle: (total: number) =>
            total === 1 ? "One title wasn’t looked up" : `${titles(total)} weren’t looked up`,
        unavailableLead: "The game database didn’t answer for them.",
        tryThese: (total: number) => (total === 1 ? "Try it again" : "Try these again"),
        /** What still waits, told apart: a title nobody looked up may well be a game we have. */
        stillOpen: (fit: number, unfound: number, unasked: number) =>
            [
                fit > 0 ? `${titles(fit)} to pick.` : "",
                unfound > 0 ? `${titles(unfound)} ${unfound === 1 ? "wasn’t" : "weren’t"} found.` : "",
                unasked > 0 ? `${titles(unasked)} ${unasked === 1 ? "wasn’t" : "weren’t"} looked up.` : "",
            ]
                .filter(Boolean)
                .join(" "),
        leftOutIfGoOn: (total: number) =>
            total === 1 ? "If you continue, it is left out." : `If you continue, ${titles(total)} are left out.`,
        continueWithout: (total: number) => `Continue without ${count(total)}`,
        allAnswered: "All answered.",
    },

    leaveTitle: "Leave the import?",
    leaveBody: "Nothing has been saved and your library hasn’t changed. Next time you start from the beginning.",
    leaveConfirm: "Leave",
    stopTitle: "Stop the import?",
    stopBody: "The games already saved stay in your library.",
    stopConfirm: "Stop",
    keepGoing: "Keep going",
};
