// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { strings } from "../../strings";

/** The words of a game's log. The apps have no log yet, so their strings do not have them. */
export const gameLogStrings = {
    add: "Add verdict, time, platform",
    /** The line's name, which starts with what it shows, so speech control can say it. */
    edit: (summary: string) => `${summary}. Edit your log`,
    hoursShort: (hours: string) => `${hours} h`,
    saved: "Saved",

    caption: "Your log",
    loading: "Loading your log",
    loadFailed: "Couldn't load your log.",
    notLoaded: "Couldn't load the log editor. Try again.",
    notSet: "Not set",
    done: "Done",

    verdict: "Verdict",
    clearVerdict: "Tap again to clear",
    verdicts: { NotForMe: "Not for me", Mixed: "Mixed", Liked: "Liked", Loved: "Loved it" },

    edition: "Edition",
    baseGame: "Base game",
    unlistedEdition: "Edition no longer listed",
    status: "Status",

    copy: "Your copy",
    copyKinds: { Digital: "Digital", Physical: "Physical", Subscription: "Subscription", Borrowed: "Borrowed" },
    ownedOn: "Owned on",
    includedIn: "Included in",
    places: {
        Steam: "Steam",
        Gog: "GOG",
        EpicGames: "Epic Games",
        PlayStationStore: "PS Store",
        MicrosoftStore: "Microsoft Store",
        NintendoEShop: "Nintendo eShop",
        OtherStore: "Another store",
        PlayStationPlus: "PlayStation Plus",
        GamePass: "Xbox Game Pass",
        EaPlay: "EA Play",
        UbisoftPlus: "Ubisoft+",
        OtherService: "Another service",
    },

    playedOn: "Played on",
    unlistedPlatform: "Platform no longer listed",
    hours: "Time played",
    hoursUnit: "hours",
    mainStory: (hours: number) => `Main story is about ${hours} h`,

    started: "Started",
    finished: "Finished",
    clear: "Clear",
    clearStarted: "Clear the start date",
    clearFinished: "Clear the finish date",

    achievements: "Achievements",
    platinum: { word: "Platinum", hint: "Every trophy earned", name: "Platinum: every trophy earned" },
    allAchievements: { word: "100%", hint: "Every achievement earned", name: "100%: every achievement earned" },

    notes: "Notes",
    notesPrivate: "Only you can see this",

    remove: "Remove from collection",
    cancel: "Cancel",
    save: "Save",
    saving: "Saving\u2026",

    discardTitle: "Discard your changes?",
    discardBody: "What you changed in this log will be lost.",
    keepEditing: "Keep editing",
    discard: "Discard",

    /** Asked instead when removing a game whose log has unsaved changes. */
    removeTitle: "Remove this game from your collection?",
    removeBody: "Your changes in this log will be lost.",
    removeConfirm: "Remove",

    /** Asked instead when a save's outcome is unknown. */
    unsureTitle: "Close your log?",
    unsureBody: "We don't know yet whether your changes were saved.",
    close: "Close",

    /** What a problem tells the player, by the name of Kotlin's `LogProblem`. */
    problems: {
        Hours: "Enter hours as a number up to 99999.9, such as 12 or 12.5.",
        StartOutOfRange: "Choose a start date from 1970 to today.",
        FinishOutOfRange: "Choose a finish date from 1970 to today.",
        FinishBeforeStart: "The finish date is before the start date.",
        HalfTypedDate: "Finish typing the date, or clear it.",
        NotInCollection: "This game is no longer in your collection. Copy what you want to keep before you close.",
        ChangedElsewhere: "This game changed on another device. Check the fields and save again.",
        Network: strings.libraryNotice.network,
        TooManyRequests: strings.libraryNotice.tooManyRequests,
        Unavailable: strings.libraryNotice.unavailable,
        OlderServer: "This can't be saved right now. Try again later.",
        Refused: "This couldn't be saved. Check the fields and try again.",
    },
};

export type LogProblemName = keyof typeof gameLogStrings.problems;
