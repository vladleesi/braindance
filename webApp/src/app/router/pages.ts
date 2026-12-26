// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { PageKind, PageRef } from "braindance";
import type { ComponentType } from "react";
import { securityPage } from "../components/settings/securityLoader";
import { type RetryableLazy, retryableLazy } from "./retryableLazy";

/** A tab of the main navigation. */
export type Tab = "home" | "discover" | "releases" | "news" | "library";

/** What a page component receives: the page Kotlin resolved the address to, or null for an unknown address. */
export interface PageProps {
    page: PageRef | null;
    path: string;
}

export type PageName = PageKind["name"] | "NotFound";

/** How the shell frames a page. The page itself decides everything inside `main`. */
export interface PageFrame {
    /** "minimal" shows only the logo and a way out, for sign-in. */
    chrome: "full" | "minimal";
    /** The desktop header's current tab. */
    tab: Tab | null;
    /** The bottom bar's current tab on phones: a list keeps Home selected. */
    mobileTab: Tab | null;
    /** The account button shows as current, for Settings. */
    account: boolean;
    /** Phones show the bottom navigation bar. Detail and sign-in pages give the whole screen to their content. */
    bottomNav: boolean;
    /**
     * Phones show the default top bar with the logo, search, notifications, and profile. Pages without it draw their
     * own bar at the top of their content, as the phone artboards do: Back and the title, or a tab's large title.
     */
    mobileHeader: boolean;
}

interface PageSpec extends PageFrame {
    load: () => Promise<{ default: ComponentType<PageProps> }>;
}

const browse = { chrome: "full", account: false, bottomNav: true, mobileHeader: true } as const;
// A page below Home or a tab: its own phone bar with Back or a large title, and the bottom bar.
const own = { ...browse, mobileHeader: false } as const;

// Each page is its own chunk, loaded when it first opens. The phone frames follow the WebM artboards.
const specs: Record<PageName, PageSpec> = {
    Home: { ...browse, tab: "home", mobileTab: "home", load: () => import("../pages/HomePage") },
    Discover: { ...own, tab: "discover", mobileTab: "discover", load: () => import("../pages/DiscoverPage") },
    Popular: { ...own, tab: null, mobileTab: "home", load: () => import("../pages/ListPage") },
    Anticipated: { ...own, tab: null, mobileTab: "home", load: () => import("../pages/ListPage") },
    Giveaways: { ...own, tab: null, mobileTab: "home", load: () => import("../pages/ListPage") },
    AllTime: { ...own, tab: null, mobileTab: "discover", load: () => import("../pages/ListPage") },
    Events: { ...own, tab: null, mobileTab: "home", load: () => import("../pages/EventsPage") },
    // The detail pages draw Back and Share over their hero (WebMEvent, WebMGame, WebMGiveaway). Only the event keeps
    // the bottom bar, with Home current.
    Event: { ...own, tab: null, mobileTab: "home", load: () => import("../pages/EventPage") },
    Game: { ...own, tab: null, mobileTab: null, bottomNav: false, load: () => import("../pages/GamePage") },
    Giveaway: { ...own, tab: null, mobileTab: null, bottomNav: false, load: () => import("../pages/GiveawayPage") },
    Releases: { ...own, tab: "releases", mobileTab: "releases", load: () => import("../pages/ReleasesPage") },
    News: { ...own, tab: "news", mobileTab: "news", load: () => import("../pages/NewsPage") },
    Library: { ...own, tab: "library", mobileTab: "library", load: () => import("../pages/LibraryPage") },
    // A list is a page of the library: the Library tab stays current, and one module draws every library address.
    LibraryList: { ...own, tab: "library", mobileTab: "library", load: () => import("../pages/LibraryPage") },
    // Settings draws its own phone bar with Back and the title. Its list of parts keeps the bottom bar (WebMSettings),
    // and a part's page gives phones the whole screen (see pageFrame).
    Settings: { ...own, tab: null, mobileTab: null, account: true, load: () => import("../pages/SettingsPage") },
    // A profile draws its own phone bar with Back, Share, and More (WebMUser), and gives phones the whole screen.
    User: { ...own, tab: null, mobileTab: null, bottomNav: false, load: () => import("../pages/UserPage") },
    // Sign-in draws its own phone bar with Back and the step's title (WebMAuth), and gives phones the whole screen
    // without the bottom bar.
    SignIn: {
        ...own,
        chrome: "minimal",
        tab: null,
        mobileTab: null,
        bottomNav: false,
        load: () => import("../pages/SignInPage"),
    },
    // About, Changelog, and Roadmap are one section with three tabs. On phones each draws its bar with Back and its
    // tab's name, as WebMAbout, WebMChangelog, and WebMRoadmap do, and keeps the bottom bar without a current tab.
    About: { ...own, tab: null, mobileTab: null, load: () => import("../pages/AboutPage") },
    Changelog: { ...own, tab: null, mobileTab: null, load: () => import("../pages/ChangelogPage") },
    Roadmap: { ...own, tab: null, mobileTab: null, load: () => import("../pages/RoadmapPage") },
    // Links is what a printed or filmed QR code opens. On a phone it has no tab bar either (WebMLinks): its button leads
    // into the app. It is in no header, tab bar or footer.
    Links: { ...own, tab: null, mobileTab: null, bottomNav: false, load: () => import("../pages/LinksPage") },
    // The not-found page draws the phone's brand bar with the page, as WebMNotFound does.
    NotFound: { ...own, tab: null, mobileTab: null, load: () => import("../pages/NotFoundPage") },
};

const components = Object.fromEntries(
    Object.entries(specs).map(([name, spec]) => [name, retryableLazy(spec.load)]),
) as Record<PageName, RetryableLazy<PageProps>>;

export function pageName(page: PageRef | null): PageName {
    return page ? page.kind.name : "NotFound";
}

export function pageFrame(page: PageRef | null): PageFrame {
    const spec = specs[pageName(page)];
    // On a phone, the profile and security parts are pages of their own, and the list of parts is the one that keeps
    // the bottom bar (the appearance address shows the list).
    // Someone else's list is a page of its own that keeps the bottom bar (WebMListUser).
    if (page?.kind.name === "User" && page.listId) return { ...spec, bottomNav: true };
    const part = page?.kind.name === "Settings" ? page.settings : undefined;
    return part === "Profile" || part === "Security" ? { ...spec, bottomNav: false } : spec;
}

export function pageComponent(page: PageRef | null): ComponentType<PageProps> {
    return components[pageName(page)].component;
}

/** Loads the code of [page], so it draws at once, without the loading state in between. */
export function preloadPage(page: PageRef | null): Promise<void> {
    return components[pageName(page)].preload();
}

/** Makes every page whose code failed to load load it again the next time it is drawn. */
export function retryFailedPages(): void {
    for (const component of Object.values(components)) component.retry();
    securityPage.retry();
}
