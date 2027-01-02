// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * The roadmap: the four milestones on the way to version 1.0, each a checklist. When work moves to the next
 * milestone, move `current` to it.
 */

export type MilestoneStatus = "testing" | "progress" | "planned";

export interface RoadmapItem {
    text: string;
    /**
     * The release that shipped it. The item reads as done, with a link to that release, once the release is in the
     * changelog this build carries, so an item due in the coming release turns done when that release is dated.
     */
    shippedIn?: string;
    /** Done before the changelog named single features, as every item of the first alpha is. */
    done?: boolean;
}

export interface Milestone {
    title: string;
    summary: string;
    /** What the milestone brings, for the "Up next" card on the other pages. */
    teaser: string;
    status: MilestoneStatus;
    /** The milestone being worked on: "You are here". */
    current?: boolean;
    items: RoadmapItem[];
}

/** The release target of version 1.0. A target, not a date. */
export const RELEASE_TARGET = "Q2 2027";

export const milestones: readonly Milestone[] = [
    {
        title: "First Alpha",
        summary: "The app you can use today.",
        teaser: "Popular and upcoming games, search, giveaways, and events.",
        status: "testing",
        items: [
            { text: "Popular, top-rated, and upcoming games, and this week’s releases", done: true },
            { text: "Editions, DLC, and similar games", done: true },
            { text: "Search with results as you type", done: true },
            { text: "Free game giveaways", done: true },
            { text: "Shareable links to games and lists", done: true },
            { text: "Gaming events on Home", done: true },
            { text: "Game pages with credits, scores, play times, screenshots, trailers, and links", done: true },
        ],
    },
    {
        title: "Accounts and Game Collections",
        summary: "Your own corner of Braindance.",
        teaser: "Wishlist, a personal library, and sync with your stores.",
        status: "progress",
        current: true,
        items: [
            { text: "Sign-in", shippedIn: "0.38.0" },
            { text: "Personal profiles", shippedIn: "0.40.0" },
            { text: "Sync your game libraries from stores" },
            { text: "Import your games", shippedIn: "0.42.0" },
            { text: "Wishlist", shippedIn: "0.40.0" },
            { text: "Personal library to track games you’re playing or have finished", shippedIn: "0.40.0" },
        ],
    },
    {
        title: "Release Calendar and Discovery",
        summary: "Better ways to look ahead and dig deeper.",
        teaser: "A release calendar, advanced search, and a news feed.",
        status: "planned",
        items: [
            { text: "Upcoming game releases" },
            { text: "Calendar navigation" },
            { text: "Advanced search and tag filters" },
            { text: "Improved game details" },
            { text: "A gaming news feed you can customize" },
        ],
    },
    {
        title: "Personalized Recommendations",
        summary: "Picks that fit you.",
        teaser: "Game recommendations tailored to your tastes.",
        status: "planned",
        items: [{ text: "Game recommendations tailored to your tastes" }],
    },
];

/** Whether [item] is done, given the versions of the releases this build knows. */
export function isDone(item: RoadmapItem, releasedVersions: ReadonlySet<string>): boolean {
    return item.done === true || (item.shippedIn !== undefined && releasedVersions.has(item.shippedIn));
}
