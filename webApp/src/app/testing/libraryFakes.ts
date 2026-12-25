// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Stand-ins for the library part of the Kotlin facade: views with its shape, and screens a test can drive.

import {
    type CollectionPicker,
    ErrorKind,
    GameLibraryKind,
    type GameLibraryView,
    type GameListLink,
    LibraryAccountKind,
    type LibraryCard,
    type LibraryListScreen,
    type LibraryListView,
    type LibraryNoticeView,
    type LibraryResults,
    type LibraryScreen,
    LibrarySection,
    LibrarySortKey,
    type LibraryView,
    LoadStatus,
    MoreKind,
    NoticeKind,
    type OverviewView,
    PickerKind,
    type PickerView,
    ReleaseKind,
    StandingKind,
} from "braindance";
import { vi } from "vitest";
import { LibraryViewKind } from "../bridge/preferences";
import { FakeObservable } from "./observable";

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

export interface FakePicker {
    state: FakeObservable<PickerView>;
    open: ReturnType<typeof vi.fn>;
    close: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
    pickStatus: ReturnType<typeof vi.fn>;
    removeFromCollection: ReturnType<typeof vi.fn>;
    removeFromWishlist: ReturnType<typeof vi.fn>;
    toggleList: ReturnType<typeof vi.fn>;
    removeFromList: ReturnType<typeof vi.fn>;
    prefetch: ReturnType<typeof vi.fn>;
    createList: ReturnType<typeof vi.fn>;
}

export function fakePicker(): FakePicker {
    const state = new FakeObservable(pickerView({ kind: PickerKind.Closed }));
    return {
        state,
        open: vi.fn(() => state.set(pickerView())),
        close: vi.fn(() => state.set(pickerView({ kind: PickerKind.Closed }))),
        retry: vi.fn(),
        pickStatus: vi.fn(),
        removeFromCollection: vi.fn(),
        removeFromWishlist: vi.fn(),
        toggleList: vi.fn(),
        removeFromList: vi.fn(),
        prefetch: vi.fn(),
        createList: vi.fn(() => null),
    };
}

export interface FakeLibrary {
    section: LibrarySection;
    state: FakeObservable<LibraryView>;
    picker: FakePicker;
    dispose: ReturnType<typeof vi.fn>;
    revalidate: ReturnType<typeof vi.fn>;
    setSort: ReturnType<typeof vi.fn>;
    setSearch: ReturnType<typeof vi.fn>;
    loadMore: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
    createList: ReturnType<typeof vi.fn>;
}

export function fakeLibrary(section: LibrarySection): FakeLibrary {
    return {
        section,
        state: new FakeObservable(libraryView({}, section)),
        picker: fakePicker(),
        dispose: vi.fn(),
        revalidate: vi.fn(),
        setSort: vi.fn(),
        setSearch: vi.fn(),
        loadMore: vi.fn(),
        retry: vi.fn(),
        createList: vi.fn(() => ({ id: LIST_ID, problem: null, path: `/lists/${LIST_ID}` })),
    };
}

export interface FakeLibraryList {
    listId: string;
    state: FakeObservable<LibraryListView>;
    picker: FakePicker;
    dispose: ReturnType<typeof vi.fn>;
    revalidate: ReturnType<typeof vi.fn>;
    setSort: ReturnType<typeof vi.fn>;
    setSearch: ReturnType<typeof vi.fn>;
    loadMore: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
    createList: ReturnType<typeof vi.fn>;
    edit: ReturnType<typeof vi.fn>;
    setPublic: ReturnType<typeof vi.fn>;
    delete: ReturnType<typeof vi.fn>;
}

export function fakeLibraryList(listId: string): FakeLibraryList {
    return {
        listId,
        state: new FakeObservable(libraryListView()),
        picker: fakePicker(),
        dispose: vi.fn(),
        revalidate: vi.fn(),
        setSort: vi.fn(),
        setSearch: vi.fn(),
        loadMore: vi.fn(),
        retry: vi.fn(),
        createList: vi.fn(() => ({ id: LIST_ID, problem: null, path: `/lists/${LIST_ID}` })),
        edit: vi.fn(() => null),
        setPublic: vi.fn(),
        delete: vi.fn(),
    };
}

export function gameLibraryView(kind: GameLibraryKind, status: string | null = null): GameLibraryView {
    return { kind, status: status ? { name: status } : null } as unknown as GameLibraryView;
}

export function noticeView(overrides: Partial<Record<keyof LibraryNoticeView, unknown>> = {}): LibraryNoticeView {
    return {
        id: 1,
        kind: NoticeKind.AddedToStatus,
        status: { name: "Playing" },
        name: null,
        listPath: null,
        count: null,
        countText: null,
        canUndo: true,
        ...overrides,
    } as unknown as LibraryNoticeView;
}

export function fakeNotices() {
    return {
        state: new FakeObservable<LibraryNoticeView | null>(null),
        undo: vi.fn(),
        dismiss: vi.fn(),
    };
}

export function fakeLibraryView() {
    const state = new FakeObservable<LibraryViewKind>(LibraryViewKind.Grid);
    return { state, choose: vi.fn((kind: LibraryViewKind) => state.set(kind)) };
}

export type { CollectionPicker, LibraryListScreen, LibraryScreen };
export {
    ErrorKind,
    GameLibraryKind,
    LibraryAccountKind,
    LibrarySection,
    LibrarySortKey,
    NoticeKind,
    PickerKind,
    StandingKind,
};

/** The library's members of a fake app, with the screens they opened. */
export function fakeLibraryParts() {
    const libraries: FakeLibrary[] = [];
    const libraryLists: FakeLibraryList[] = [];
    const notices = fakeNotices();
    const view = fakeLibraryView();
    const parts = {
        libraryNotices: notices,
        libraryRules: { maxName: 60, maxDescription: 300, maxSearch: 100 },
        openLibrary: vi.fn((section: LibrarySection): LibraryScreen => {
            const screen = fakeLibrary(section);
            libraries.push(screen);
            return screen as unknown as LibraryScreen;
        }),
        openLibraryList: vi.fn((id: string): LibraryListScreen => {
            const screen = fakeLibraryList(id);
            libraryLists.push(screen);
            return screen as unknown as LibraryListScreen;
        }),
    };
    return { parts, libraries, libraryLists, notices, view };
}

/** The library buttons of a fake game page, which starts signed out like the rest of the fake app. */
export function fakeGameLibrary(gameId: number) {
    return {
        library: new FakeObservable(gameLibraryView(GameLibraryKind.SignedOut)),
        lists: new FakeObservable<GameListLink[]>([]),
        picker: fakePicker(),
        toggleWishlist: vi.fn(),
        retryLibrary: vi.fn(),
        libraryGameId: gameId,
    };
}
