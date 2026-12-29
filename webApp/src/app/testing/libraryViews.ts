// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Views with the shape the library part of the Kotlin facade gives: cards, results, the overview, a page, a list's page
// and the picker. Plain data with no test runner in it, so Storybook draws them as the tests do.

import {
    LibraryAccountKind,
    type LibraryCard,
    type LibraryListView,
    type LibraryResults,
    LibrarySection,
    LibrarySortKey,
    type LibraryView,
    LoadStatus,
    MoreKind,
    type OverviewView,
    PickerKind,
    type PickerView,
    ReleaseKind,
    StandingKind,
} from "braindance";

export const LIST_ID = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b";

const statusNames = ["Playing", "Completed", "Backlog", "Paused", "Dropped"] as const;

export function libraryCard(id: number, overrides: Partial<Record<keyof LibraryCard, unknown>> = {}): LibraryCard {
    return {
        id,
        title: `Game ${id}`,
        path: `/games/${id}`,
        image: null,
        adult: false,
        standing: StandingKind.InCollection,
        status: { name: "Playing" },
        releaseKind: ReleaseKind.Year,
        releaseText: "2026",
        releaseYear: 2026,
        addedText: "Dec 14, 2026",
        addedShortText: "Dec 14",
        ...overrides,
    } as unknown as LibraryCard;
}

export function libraryResults(
    overrides: Partial<Record<keyof LibraryResults, unknown>> = {},
    cards: LibraryCard[] = [],
): LibraryResults {
    return {
        phase: cards.length === 0 ? LoadStatus.Empty : LoadStatus.Ready,
        error: null,
        cards,
        total: cards.length,
        totalText: String(cards.length),
        loadedCount: cards.length,
        loadedCountText: String(cards.length),
        more: MoreKind.None,
        moreError: null,
        reloading: false,
        reloadFailed: false,
        sort: LibrarySortKey.Added,
        searchText: "",
        query: null,
        ...overrides,
    } as unknown as LibraryResults;
}

export function overviewView(overrides: Partial<Record<keyof OverviewView, unknown>> = {}): OverviewView {
    const counts = [3, 2, 1, 0, 0];
    return {
        statuses: statusNames.map((name, index) => ({
            status: { name },
            count: counts[index],
            countText: String(counts[index]),
            path: `/library/${name.toLowerCase()}`,
        })),
        collectionCount: 6,
        collectionCountText: "6",
        wishlistCount: 2,
        wishlistCountText: "2",
        lists: [
            {
                id: LIST_ID,
                name: "Co-op nights",
                path: `/lists/${LIST_ID}`,
                count: 2,
                countText: "2",
                covers: [],
            },
        ],
        canCreateList: true,
        maxLists: 50,
        maxGamesPerList: 500,
        maxGames: 5000,
        isEmpty: false,
        ...overrides,
    } as unknown as OverviewView;
}

export function libraryView(
    overrides: Partial<Record<keyof LibraryView, unknown>> = {},
    section: LibrarySection = LibrarySection.All,
): LibraryView {
    return {
        account: LibraryAccountKind.SignedIn,
        section,
        overview: overviewView(),
        overviewFailed: false,
        results: section === LibrarySection.Lists ? null : libraryResults({}, [libraryCard(1), libraryCard(2)]),
        ...overrides,
    } as unknown as LibraryView;
}

export function libraryListView(overrides: Partial<Record<keyof LibraryListView, unknown>> = {}): LibraryListView {
    return {
        account: LibraryAccountKind.SignedIn,
        header: {
            id: LIST_ID,
            name: "Co-op nights",
            description: "Games for Friday",
            count: 2,
            countText: "2",
            isPublic: false,
        },
        overview: overviewView(),
        notFound: false,
        accountChanges: 0,
        shareUrl: `https://braindancegg.com/lists/${LIST_ID}`,
        results: libraryResults({}, [libraryCard(1, { standing: StandingKind.NotInLibrary, status: null })]),
        ...overrides,
    } as unknown as LibraryListView;
}

export function pickerView(overrides: Partial<Record<keyof PickerView, unknown>> = {}): PickerView {
    // As Kotlin has it, only an open picker has read the lists, and every other kind has none.
    const open = (overrides.kind ?? PickerKind.Open) === PickerKind.Open;
    return {
        kind: PickerKind.Open,
        standing: StandingKind.NotInLibrary,
        status: null,
        lists: open ? [{ id: LIST_ID, name: "Co-op nights", count: 2, countText: "2", ticked: false }] : [],
        listsKnown: open,
        listsRead: open,
        listsFailed: false,
        canCreateList: true,
        maxLists: 50,
        maxGamesPerList: 500,
        ...overrides,
    } as unknown as PickerView;
}
