// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The words of an import from a file: the page that takes it, its questions, how it was read, what changed on the way,
// and the download of the rows that did not come in.

import type { ChangeKind, Source, StoreChoice, Use } from "../../importFile/messages";
import { gameLogStrings } from "../library/gameLogStrings";
import { importStrings } from "./importStrings";

const { count } = importStrings;
const rows = (value: number) => `${count(value)} ${value === 1 ? "row" : "rows"}`;
const columns = (value: number) => `${count(value)} ${value === 1 ? "column" : "columns"}`;

/** "“a”, “b” and “c”". */
function quoted(names: string[]): string {
    const all = names.map((name) => `“${name}”`);
    return all.length > 1 ? `${all.slice(0, -1).join(", ")} and ${all.at(-1)}` : (all[0] ?? "");
}

/** At most this many row numbers are named. */
const ROWS_NAMED = 5;

/** "row 4" or "rows 4, 9, 12 and 7 more". */
function rowNumbers(numbers: number[]): string {
    if (numbers.length === 1) return `row ${count(numbers[0] ?? 0)}`;
    const named = numbers.slice(0, ROWS_NAMED).map(count);
    const rest = numbers.length - named.length;
    return rest > 0
        ? `rows ${named.join(", ")} and ${count(rest)} more`
        : `rows ${named.slice(0, -1).join(", ")} and ${named.at(-1)}`;
}

const values = (numbers: number[], one: string, many: string) =>
    numbers.length === 1 ? one : `${count(numbers.length)} ${many}`;

/** What the reader did not take as it stands, one line for each kind. [example] is the first value. */
const changes: Record<ChangeKind, (numbers: number[], example: string) => string> = {
    firstRowAsNames: (_, example) => `The first row, “${example}”, was read as column names, not as a game.`,
    statusPicked: (numbers, example) =>
        `A game has one status, so a second one isn’t kept, such as “${example}” (${rowNumbers(numbers)}).`,
    shelfDropped: (numbers, example) =>
        `Shelves and lists that aren’t a status aren’t kept, such as “${example}” (${rowNumbers(numbers)}).`,
    playsJoined: (numbers) =>
        `Some games were played more than once. They keep the first start, the last finish and all the hours, where those can be taken (${rowNumbers(numbers)}).`,
    scoresConverted: (numbers) => `Scores became one of four verdicts, on ${rows(numbers.length)}.`,
    scoreDropped: (numbers, example) =>
        `${values(numbers, "A score", "scores")} couldn’t be used, such as “${example}” (${rowNumbers(numbers)}). No verdict there.`,
    dateDropped: (numbers, example) =>
        `${values(numbers, "A date", "dates")} couldn’t be used, such as “${example}” (${rowNumbers(numbers)}).`,
    datesDoNotFit: (numbers, example) =>
        `On ${rowNumbers(numbers)} the game was finished before it was started (“${example}”), so it has no dates.`,
    hoursDropped: (numbers, example) =>
        `${values(numbers, "A playtime", "playtimes")} couldn’t be used, such as “${example}” (${rowNumbers(numbers)}).`,
    hoursRepeated: (numbers, example) =>
        `The same copy listed twice keeps its longer playtime. The other isn’t added, such as “${example}” (${rowNumbers(numbers)}).`,
    gameIdDropped: (numbers, example) =>
        `${values(numbers, "A game number", "game numbers")} couldn’t be used, such as “${example}” (${rowNumbers(numbers)}). The title is used there.`,
    platformDropped: (numbers, example) =>
        `A game keeps one platform at most, so some aren’t kept, such as “${example}” (${rowNumbers(numbers)}).`,
    platformList: (numbers, example) =>
        `Your file names several platforms, such as “${example}” (${rowNumbers(numbers)}). We can’t tell which one, so there is no platform there.`,
    platformUnknown: (numbers, example) =>
        `We don’t know the platform “${example}” or another one (${rowNumbers(numbers)}). No platform there.`,
    storeUnknown: (numbers, example) =>
        `We don’t know the store “${example}” or another one (${rowNumbers(numbers)}). It isn’t kept.`,
    storeDropped: (numbers, example) =>
        `A game keeps one kind of copy, so a second store isn’t kept, such as “${example}” (${rowNumbers(numbers)}).`,
    achievementsDropped: (numbers, example) =>
        `Achievements that say neither yes nor no aren’t kept, such as “${example}” (${rowNumbers(numbers)}).`,
    noteShortened: (numbers) =>
        `${values(numbers, "A long note is", "long notes are")} shorter (${rowNumbers(numbers)}).`,
    noteLeftOut: (numbers) =>
        `${values(numbers, "A long note was", "long notes were")} left out (${rowNumbers(numbers)}).`,
};

/** The name of each use of a column. */
const uses: Record<Use, string> = {
    title: "Title",
    gameId: "Game number",
    platform: "Platform",
    status: "Status",
    rating: "Rating",
    hours: "Playtime",
    startedOn: "Start date",
    finishedOn: "Finish date",
    notes: "Notes",
    store: "Owned on",
    achievements: "All achievements",
    unused: "Not used",
};

const { places, copyKinds, verdicts } = gameLogStrings;

/** What a store of the file can mean, in the order of the list. */
const stores: Record<StoreChoice, string> = {
    steam: places.Steam,
    gog: places.Gog,
    epic: places.EpicGames,
    playstation: places.PlayStationStore,
    microsoft: places.MicrosoftStore,
    nintendo: places.NintendoEShop,
    ps_plus: places.PlayStationPlus,
    game_pass: places.GamePass,
    ea_play: places.EaPlay,
    ubisoft_plus: places.UbisoftPlus,
    other: places.OtherStore,
    physical: copyKinds.Physical,
    borrowed: copyKinds.Borrowed,
    none: "Leave it open",
};

const verdictNames = {
    love: verdicts.Loved,
    like: verdicts.Liked,
    mixed: verdicts.Mixed,
    not_for_me: verdicts.NotForMe,
} as const;

/** The trackers and launchers whose files the reader knows. */
const sources: Record<Source, string> = {
    backloggd: "Backloggd",
    hltb: "HowLongToBeat",
    grouvee: "Grouvee",
    playnite: "Playnite",
};

/** A size as a player reads it, rounded up so that one over a limit never reads as the limit. */
function size(bytes: number): string {
    if (bytes < 1024 * 1024) return `${count(Math.max(1, Math.ceil(bytes / 1024)))} KB`;
    return `${(Math.ceil((bytes / 1024 / 1024) * 10) / 10).toFixed(1)} MB`;
}

export const fileStrings = {
    way: "A file from another app",
    wayBody: "A tracker, a launcher or a spreadsheet. CSV or JSON.",

    dropTitle: "Drop your file here",
    chooseTitle: "Choose your file",
    dropBody: "One file with your games in it. Every game needs a title. The rest is extra.",
    choose: "Choose a file",
    chooseAnother: "Choose another file",
    noFile: "I don’t have a file",
    limits: (megabytes: number, mostRows: number) => `CSV or JSON, up to ${megabytes} MB and ${count(mostRows)} rows`,
    letGo: "Let go to add your file",
    readHere: "It is read here, on your device.",
    reading: (name: string) => `Reading “${name}”`,
    readingBody: "This takes a second or two.",
    open: (name: string) => `Go on with “${name}”`,
    showColumns: "Show me the columns",

    problems: {
        several: (files: number) => ({
            title: "One file at a time",
            body: `You dropped ${count(files)} files. Choose the one with your games. You can import the others after it.`,
        }),
        folder: {
            title: "One file at a time",
            body: "That is a folder. Choose the file with your games.",
        },
        spreadsheet: (name: string) => ({
            title: "This kind of file won’t work",
            body: `“${name}” is a spreadsheet file. Save it as CSV and choose that one.`,
        }),
        type: (name: string) => ({
            title: "This kind of file won’t work",
            body: `“${name}” isn’t a list of games we can read. Choose a CSV or JSON file with one game on each row.`,
        }),
        big: (name: string, bytes: number, megabytes: number) => ({
            title: "This file is too big",
            body: `“${name}” is ${size(bytes)} and the most is ${megabytes} MB. Split it in two and import the parts one after the other.`,
        }),
        rows: (name: string, found: number, most: number) => ({
            title: "Too many rows for one import",
            body: `“${name}” has ${rows(found)} and the most is ${count(most)}. Split it in two and import the parts one after the other.`,
        }),
        columns: (name: string, found: number, most: number) => ({
            title: "Too many columns",
            body: `“${name}” has ${columns(found)} and the most is ${count(most)}. Remove the ones you don’t need and choose it again.`,
        }),
        zip: (name: string) => ({
            title: "This is a ZIP file",
            body: `Open “${name}” and choose the CSV file inside. From Grouvee that is “collection.csv”.`,
        }),
        empty: (name: string) => ({ title: "No games in this file", body: `There are no games in “${name}”.` }),
        broken: (name: string, line: number | null) => ({
            title: "This file can’t be read",
            body: `“${name}” ${line === null ? "is broken" : `breaks off at line ${count(line)}`}. Export it again and choose the new copy.`,
        }),
        repeated: (name: string) => ({
            title: "This file can’t be read",
            body: `“${name}” uses the same name twice, so we can’t tell which value counts. Take one of the two out and choose the file again.`,
        }),
        slow: {
            title: "This file took too long to read",
            body: "Split it in two and import the parts one after the other.",
        },
        unreadable: (name: string) => ({
            title: "This file can’t be read",
            body: `We couldn’t open “${name}”. If it is in cloud storage, download it first, then choose it again.`,
        }),
        failed: (name: string) => ({
            title: "This file can’t be read",
            body: `Something went wrong while reading “${name}”. Export it again and choose the new copy.`,
        }),
        noTitles: (name: string, total: number) => ({
            title: "No titles in this file",
            body:
                total === 1
                    ? `Every game needs a title. The column in “${name}” doesn’t look like one.`
                    : `Every game needs a title. None of the ${columns(total)} in “${name}” looks like one.`,
        }),
    },

    promises: [
        {
            title: "Your file stays with you",
            body: "It is opened on your device. Only the rows needed for the import are sent.",
        },
        { title: "Nothing is saved until the end", body: "You see every game before it goes into your library." },
    ],
    where: "Where do I get a file?",
    tracker: { title: "Another tracker", body: "Look for “Export” in its settings and choose CSV or JSON." },
    backloggd: {
        title: "Backloggd",
        body: "It has no export. The browser extension Toolkittd makes a CSV file of your games. We didn’t make it.",
    },
    playnite: {
        title: "Playnite",
        body: "Add “Library Exporter Advanced” to Playnite. We didn’t make it. Find “Open export window” in Playnite’s main menu, under Extensions, Library Exporter Advanced. There, turn on “Completion Status” and “Time Played”, which are off at first. Then choose “Export all games”.",
    },
    spreadsheet: {
        title: "A spreadsheet",
        body: "One game per row, saved as CSV. Our sample shows the columns.",
    },
    sample: (kind: string) => `Download the sample file as ${kind}`,

    meta: (found: number, named: number, bytes: number) => `${rows(found)}, ${columns(named)}, ${size(bytes)}`,
    metaFrom: (source: Source, found: number, bytes: number) =>
        `From ${sources[source]}, ${rows(found)}, ${size(bytes)}`,
    another: "Use another file",
    understood: "We understood your file",
    questions: (total: number) =>
        total === 1
            ? "One quick question"
            : `${total === 2 ? "Two" : total === 3 ? "Three" : count(total)} quick questions`,
    understoodRest: "We understood the rest of your file.",
    answered: "All answered",
    answeredLead: "You can still change your answers.",
    stillNeeds: (total: number) =>
        total === 1 ? "1 question still needs an answer" : `${count(total)} questions still need an answer`,
    left: (total: number) => (total === 1 ? "1 question left." : `${count(total)} questions left.`),

    ask: {
        title: {
            title: "Which column has the titles of your games?",
            hint: "We couldn’t tell from the file, and without titles there is nothing to import.",
            column: (name: string) => `Column ${name}`,
            miss: "Choose the column with the titles.",
        },
        allHint: "One answer for all of them. You can change single games before the import.",
        status: {
            title: (total: number) =>
                total === 1 ? "Where does this game go?" : `Where do these ${count(total)} games go?`,
            miss: "Choose where the games go.",
        },
        word: {
            title: (word: string, total: number) =>
                `Your file says “${word}” for ${importStrings.games(total)}. Where ${total === 1 ? "does it" : "do they"} go?`,
            byHours: (total: number) =>
                total === 1
                    ? "Where does the game you played go?"
                    : `Where do the ${count(total)} games you played go?`,
            unfinished: "It doesn’t say if you finished them.",
            hours: "Your file shows playtime, not if you finished.",
            unknown: "We don’t know this word.",
            noStatus: "Braindance has no status like this.",
            some: (titles: string[]) => (titles.length > 0 ? `Some of them: ${titles.join(", ")}.` : ""),
            /** Says which word, or which questions look alike in the list of what is missing. */
            miss: (word: string, total: number) => {
                const marked = word ? `marked “${word}”` : "you played";
                return total === 1 ? `Choose where the game ${marked} goes.` : `Choose where the games ${marked} go.`;
            },
        },
        others: {
            title: (words: number, total: number) =>
                `Your file has ${count(words)} more ${words === 1 ? "word" : "words"} we don’t know, for ${importStrings.games(total)}. Where do they go?`,
            some: (words: string[]) =>
                `${quoted(words.slice(0, 8))}${words.length > 8 ? ` and ${count(words.length - 8)} more` : ""}.`,
            miss: "Choose where the games with other words go.",
        },
        leaveOut: (total: number) => (total === 1 ? "Leave it out" : `Leave these ${count(total)} out`),
        leaveOutHint: "The other games still come in",
        score: {
            title: "What is the best score you can give?",
            hint: (highest: number) => `Your highest score is ${highest}, so we can’t tell what it is out of.`,
            becomes: (highest: number, verdict: string) => `A ${highest} becomes ${verdict}`,
            unsure: "The games come in without a verdict",
            miss: "Choose the best score, or “I’m not sure”.",
        },
        date: {
            title: (example: string) => `Which day is “${example}” in your file?`,
            hint: "We need this for the days you started and finished your games.",
            dayFirst: "The day comes first",
            monthFirst: "The month comes first",
            unsure: "Dates that read two ways are left out",
            miss: "Choose one of the days, or “I’m not sure”.",
        },
        unit: {
            title: "What does the playtime in your file count?",
            hint: (example: string) => `The longest one says “${example}”.`,
            unsure: "The games come in without hours",
            miss: "Choose what the playtime counts, or “I’m not sure”.",
        },
        notes: {
            title: (total: number) =>
                total === 1
                    ? "One of your notes is too long. What should we do?"
                    : `${count(total)} of your notes are too long. What should we do?`,
            hint: (most: number, titles: string[]) =>
                `A note can have ${count(most)} characters. Longer: ${titles.join(", ")}.`,
            shorten: "Shorten them",
            shortenHint: (most: number) => `We keep the first ${count(most)} characters. Your file still has the rest`,
            leaveOut: (total: number) =>
                total === 1 ? "Leave this note out" : `Leave these ${count(total)} notes out`,
            leaveOutHint: "The games still come in",
            miss: (total: number) =>
                total === 1 ? "Choose what happens to the long note." : "Choose what happens to the long notes.",
        },
        unsure: "I’m not sure",
    },

    read: {
        title: "How we read your file",
        lead: "Look here if a game ends up in the wrong place.",
        change: "Change",
        close: "Close",
        changeWhat: (what: string) => `Change: ${what}`,
        closeWhat: (what: string) => `Close: ${what}`,
        from: "Your file is from",
        known: (source: Source) => `${sources[source]}. We know its columns.`,
        otherApp: "Another app. We go by the names of its columns.",
        anotherApp: "Another app",
        startOver: "If you change this, your answers start over.",
        columns: "Columns",
        usedAll: (total: number) => (total === 1 ? "One column, and it is used." : `All ${count(total)} are used.`),
        used: (used: number, total: number, unused: string[]) =>
            `${count(used)} of ${count(total)} are used. ${quoted(unused.slice(0, 8))}${unused.length > 8 ? ` and ${count(unused.length - 8)} more` : ""} ${unused.length === 1 ? "isn’t" : "aren’t"}.`,
        columnName: (column: number) => `Column ${column + 1}`,
        firstRow: "The first row has column names",
        firstRowStays: "That wouldn’t leave a list of games, so the first row stays as it is.",
        cannotUse: (column: string, use: string) => `“${column}” can’t be used as ${use}.`,
        statuses: "Statuses",
        goes: (word: string, status: string) => `${word} to ${status}`,
        noStatus: "No status",
        choose: "Choose",
        leftOut: "Leave out",
        scores: "Scores",
        outOf: (best: number) => `Out of ${best}. They become one of four verdicts.`,
        ownScale: "Each score says what it is out of.",
        ownUnit: "Each playtime says what it counts.",
        noVerdicts: "They are left out, so the games come in without a verdict.",
        notChosen: "Not chosen yet.",
        scoresOutOf: "Your scores are out of",
        ranges: { love: "9–10", like: "7–8", mixed: "5–6", not_for_me: "1–4" },
        halves: "Half points round up, so 8.5 counts as 9.",
        playtime: "Playtime",
        inUnit: (unit: string) => `In ${unit}.`,
        noHours: "It is left out, so the games come in without hours.",
        counts: "The playtime counts",
        longest: (text: string, hours: number) => `“${text}” becomes ${hours} hours.`,
        units: { hours: "Hours", minutes: "Minutes", seconds: "Seconds" },
        stores: "Stores",
        storeCount: (name: string, total: number) => `${name} ${count(total)}`,
        noStore: (total: number) => `${count(total)} have none.`,
        inFile: "In your file",
        inApp: "In Braindance",
        rows,
        unknownStore: "We don’t know this store.",
    },
    sources,
    uses,
    stores,
    verdictNames,

    /** A row of the file, as a spreadsheet counts them. */
    row: (row: number) => `Row ${count(row)}`,
    onRows: (total: number) => `on ${count(total)} rows`,
    playsOn: (total: number) => `On ${count(total)} rows of your file`,
    inFile: (title: string) => `In your file: “${title}”`,
    hoursShort: (hours: number) => gameLogStrings.hoursShort(count(hours)),
    comesAlong: (parts: string[]) => `Comes along: ${parts.join(", ")}`,
    started: (day: string) => `started ${day}`,
    finished: (day: string) => `finished ${day}`,
    note: "a note",
    allAchievements: "all achievements",

    nothing: {
        title: "None of these titles is a game we know",
        body: (total: number, otherColumn: boolean) => {
            const looked =
                total === 1
                    ? "We looked your title up and nothing fits."
                    : `All ${count(total)} were looked up and nothing fits.`;
            return otherColumn ? `${looked} We may be reading the wrong column as the title.` : looked;
        },
        column: "Choose another column",
        file: "Use another file",
    },
    review: {
        allOwnedLead: "Every game in your file is in your library already. Nothing changes.",
        listStays: "Until then your file stays while this tab is open. If you close it, choose it again later.",
        changes,
        notesJoined: (total: number) =>
            total === 1
                ? "The notes of one game’s rows were too long together, so some are left out."
                : `The notes of ${count(total)} games’ rows were too long together, so some are left out.`,
        datesJoined: (total: number) =>
            total === 1
                ? "One game’s rows have dates that don’t fit together, so it has none."
                : `${count(total)} games’ rows have dates that don’t fit together, so they have none.`,
        unused: (names: string[]) => `Not used: ${quoted(names)}.`,
        details: "Details",
        changed: (total: number) => (total === 1 ? "One thing to know." : `${count(total)} things to know.`),
        keepMine: "Keep what I have",
        replace: "Replace it with the file’s",
        replaced: (total: number) =>
            total === 1 ? "1 game gets the file’s data." : `${importStrings.games(total)} get the file’s data.`,
        existing: "Games you already have",
        replaceUndo: "Undoing the import brings back what you had, for up to 7 days.",
    },

    listKept: "Your file stays on this page while it is open.",
    signedOutList: "Your file stays on this page while it is open, and nothing has been saved.",

    updated: "updated",
    datesDropped: "finished before they were started, so they have no dates",
    download: (total: number) => (total === 1 ? "Download this row" : `Download these ${count(total)} rows`),
    notIn: (total: number) => `${rows(total)} of your file did not come in`,
    notInBody: "The download has them as your file wrote them, and why each one is there.",
    downloadFailed: "We couldn’t make the download. Your file still has these rows.",
    reasons: {
        answer: "Left out by your answer",
        noTitle: "No title",
        tooManyCells: "More cells than the file has columns",
        notFound: "Not found",
        notLookedUp: "Not looked up",
        notPicked: "No game picked",
        yours: "You left it out",
        noReply: "Didn’t get in: no reply",
        rejected: (why: string) => `Didn’t get in: ${why}`,
        notSent: "Not imported, because you stopped",
    },
    /** A made up list, in the columns the reader knows. */
    samples: {
        csv: "title,platform,status,rating,hours,notes\nThe Witcher 3: Wild Hunt,PC,Completed,9,102,Great quests\nHades,Nintendo Switch,Playing,8,40,\nGris,PC,Backlog,,,\n",
        json: '[\n  {"title": "The Witcher 3: Wild Hunt", "platform": "PC", "status": "Completed", "rating": 9, "hours": 102, "notes": "Great quests"},\n  {"title": "Hades", "platform": "Nintendo Switch", "status": "Playing", "rating": 8, "hours": 40},\n  {"title": "Gris", "platform": "PC", "status": "Backlog"}\n]\n',
    },
};
