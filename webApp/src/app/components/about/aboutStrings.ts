// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * The words of the About, Changelog, and Roadmap pages. They are the web's own, since the apps link to these pages
 * instead of drawing them, and they load with the pages, never with the first download. Keep the FAQ
 * answers and the platform statuses in step with the facts they state.
 */
export const aboutStrings = {
    tabsLabel: "About Braindance",
    tabAbout: "About",
    tabChangelog: "Changelog",
    tabRoadmap: "Roadmap",
    jumpToFaq: "Jump to the FAQ",

    heroTitle: "Find what to play next.",
    heroLead:
        "Braindance helps you pick your next game. It shows what people are playing right now and what’s coming out soon, finds games like the ones you already love, and keeps a list of free game giveaways.",
    exploreGames: "Explore games",
    joinAndroidAlpha: "Join the Android alpha",
    noAccountNeeded: "No account needed to browse.",
    atAGlance: "At a glance",
    glance: [
        { label: "Web", value: "Available now" },
        { label: "Android", value: "Alpha open on Discord" },
        { label: "iOS", value: "After Android" },
        { label: "Version 1.0", value: "Target: Q2 2027" },
        { label: "Source", value: "Readable on GitHub" },
    ],
    releasesSince: (count: number, firstDay: string) => `${count} releases since ${firstDay}`,
    releasesSinceLink: (count: number, firstDay: string) => `${count} releases since ${firstDay}. Open the changelog`,
    releaseHistory: (count: number, shown: number) => `Release history: ${count} releases, number ${shown} is shown`,

    whatItDoes: "01 / What it does",
    whatItDoesTitle: "One place for what to play next",
    features: {
        popular: {
            title: "Popular right now",
            body: "What people are playing, the best rated games of the year, and the most scored of all time.",
            action: "Open Discover",
        },
        upcoming: {
            title: "Coming soon",
            body: "The most anticipated games, this week’s releases, and gaming events as they are announced.",
            action: "See most anticipated",
        },
        similar: {
            title: "Games like yours",
            body: "Every game page lists similar titles, editions and DLC, with trailers, scores and time to beat.",
            action: "Pick a game",
        },
        giveaways: {
            title: "Free giveaways",
            body: "A running list of free game giveaways, with where to claim each one before it ends.",
            action: "See giveaways",
        },
    },

    whoMakesIt: "02 / Who makes it",
    whoMakesItTitle: "Made by one person",
    developerName: "vladleesi",
    developerRole: "Developer of Braindance",
    developerInitial: "V",
    github: "GitHub",
    email: "Email",
    noteTitle: "A note from the developer",
    note: [
        "I build Braindance on my own, in the open. It started because I kept losing track of what I wanted to play next: a wishlist in every store, release dates in my head, and giveaways I found a day too late.",
        "So this is the app I wanted. One place for what is popular, what is coming, and what is free, with a library of my own on the way.",
        "It is still in development, and most of what ships next comes from people who try it. If something is missing or broken, tell me.",
    ],

    community: "03 / Community",
    communityTitle: "Help shape Braindance",
    communityLead:
        "Videos are on YouTube. Testing, feedback, feature ideas and plain game talk happen on Discord and Reddit. Anyone can join, and you don’t need to know anything technical.",
    mainChannel: "Main channel",
    youtubeTitle: "Braindance on YouTube",
    youtubeBody: "Game news, release roundups and compilations. This is the main place to follow Braindance.",
    watchOnYoutube: "Watch on YouTube",
    handle: "@braindancegg",
    discordEyebrow: "Android alpha and chat",
    discordTitle: "Discord",
    discordBody: "Get the Android alpha and say what you think. People also just hang out and talk about games.",
    joinDiscord: "Join the Discord",
    redditEyebrow: "Reddit",
    redditTitle: "r/BraindanceGG",
    redditBody: "Suggest a feature or point out what’s missing. Everything there is public.",
    visitReddit: "Visit r/BraindanceGG",
    elsewhereEyebrow: "Elsewhere",
    elsewhereTitle: "Follow @braindancegg",
    elsewhereBody: "Short updates between videos, and the code.",

    faq: "04 / FAQ",
    faqTitle: "Frequently asked questions",
    faqLead: "Short answers about Braindance and where it stands.",
    somethingElse: "Something else?",

    keepReading: "05 / Keep reading",
    keepReadingTitle: "What changed and what comes next",
    credits:
        "Game data and cover art provided by IGDB. Giveaways from GamerPower. Game titles, cover art and trademarks belong to their respective owners. Braindance is not affiliated with or endorsed by IGDB, Twitch or GamerPower. Source code under MPL-2.0.",
    latestRelease: "Latest release",
    upNext: "Up next",
    inProgress: "In progress",
    readChangelog: "Read the changelog",
    seeRoadmap: "See the roadmap",

    changelogTitle: "Changelog",
    changelogLead: (count: number) => `Every release of Braindance, newest first. ${count} so far.`,
    githubReleases: "GitHub releases",
    platform: "Platform",
    platformAll: "All",
    findVersion: "Find a version",
    noVersionFound: (query: string) => `No release matches “${query}”.`,
    releases: "Releases",
    older: "Older",
    newer: "Newer",
    nothingChangedOn: (platform: string, version: string) => `Nothing changed on ${platform} in ${version}`,
    // "This release was for Android only." or "for Android and iOS only.", then its count of changes.
    releaseWasFor: (platforms: readonly string[], changes: number) =>
        `This release was for ${listOf(platforms)} only. It has ${changes} ${changes === 1 ? "change" : "changes"}.`,
    showAllPlatforms: "Show all platforms",
    bigRelease: "Big release",
    showOlder: (count: number) => `Show ${count} older ${count === 1 ? "release" : "releases"}`,
    release: "Release",
    releaseNumber: (number: number) => `Release ${number}`,
    latest: "Latest",
    oneBarPerRelease: (changes: number) =>
        `One bar per release · ${changes} ${changes === 1 ? "change" : "changes"} here`,
    highlights: "Highlights",
    changes: (count: number) => `${count} ${count === 1 ? "change" : "changes"}`,
    showMore: (count: number) => `Show ${count} more`,
    chooseRelease: "Choose a release",
    releaseNotFoundTitle: "This release isn’t in the changelog",
    releaseNotFoundBody: (version: string) =>
        `There is no release ${version}. The latest one and every release before it are here.`,
    seeLatestRelease: "See the latest release",
    upNextOnRoadmap: "Up next on the roadmap",

    roadmapTitle: "Roadmap",
    roadmapLead: "What Braindance does today and what comes next. Plans change, and this page changes with them.",
    suggestFeature: "Suggest a feature",
    roadToOne: "Road to 1.0",
    targeting: (target: string) => `Targeting ${target}`,
    targetNote:
        "Version 1.0 will be the first full release. That’s a target, not a fixed date, and work keeps going after it.",
    milestones: "Milestones",
    status: { testing: "In testing", progress: "In progress", planned: "Planned" },
    youAreHere: "You are here",
    doneCount: (done: number, total: number) => `${done} of ${total} done`,
    done: "Done:",
    toDo: "To do:",
    shippedIn: (version: string) => `Shipped in ${version}`,
    platformsTitle: "One app, every platform",
    platforms: [
        { name: "Web", status: "Available now", note: "You are using it." },
        { name: "Android", status: "Alpha open on Discord", note: "Join the Discord to get it." },
        { name: "iOS", status: "After Android", note: "Testing starts once the Android alpha settles." },
    ],
    missingSomething: "Missing something?",
    missingSomethingBody:
        "Suggest a feature or point out what’s missing. The roadmap changes with what people ask for.",
} as const;

/** The words of the Links page, which a printed or filmed QR code opens (WebLinks, WebMLinks). */
export const linksStrings = {
    title: "Links",
    kicker: "Where to find Braindance",
    lead: "Videos on YouTube, the alpha on Discord, and every place Braindance posts.",
    openBraindance: "Open Braindance",
    mainChannel: "Main channel",
    alphaOpen: "Alpha open",
    youtube: { name: "YouTube", line: "@braindancegg · game news and picks" },
    discord: { name: "Discord", line: "Android alpha, feedback and game talk" },
    reddit: { name: "Reddit", line: "r/BraindanceGG" },
    x: { name: "X", line: "@braindancegg" },
    bluesky: { name: "Bluesky", line: "@braindancegg.com" },
    threads: { name: "Threads", line: "@braindancegg" },
    github: { name: "GitHub", line: "vladleesi/braindance · the code" },
    email: { name: "Email" },
} as const;

/** A question of the FAQ and its answer, whose links are filled in where the page draws it. */
export type FaqId = "what" | "when" | "account" | "phone" | "data" | "source" | "help";

export const faqQuestions: ReadonlyArray<{ id: FaqId; question: string }> = [
    { id: "what", question: "What is Braindance?" },
    { id: "when", question: "When will Braindance be released?" },
    { id: "account", question: "Do I need an account?" },
    { id: "phone", question: "Can I use Braindance on my phone?" },
    { id: "data", question: "Where does the game and giveaway data come from?" },
    { id: "source", question: "Is Braindance open source?" },
    { id: "help", question: "How can I help improve Braindance?" },
];

function listOf(items: readonly string[]): string {
    if (items.length <= 2) return items.join(" and ");
    return `${items.slice(0, -1).join(", ")}, and ${items.at(-1)}`;
}
