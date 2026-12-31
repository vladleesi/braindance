// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Stand-ins for the library part of the Kotlin facade: views with its shape, and screens a test can drive.

import {
    type CollectionPicker,
    ErrorKind,
    GameLibraryKind,
    type GameLibraryView,
    type GameListLink,
    LibraryAccountKind,
    type LibraryListScreen,
    type LibraryListView,
    type LibraryNoticeView,
    type LibraryScreen,
    LibrarySection,
    LibrarySortKey,
    type LibraryView,
    NoticeKind,
    PickerKind,
    type PickerView,
    StandingKind,
} from "braindance";
import { vi } from "vitest";
import { LibraryViewKind } from "../bridge/preferences";
import { LIST_ID, libraryListView, libraryView, pickerView } from "./libraryViews";
import { fakeGameLog } from "./logFakes";
import { FakeObservable } from "./observable";

export {
    LIST_ID,
    libraryCard,
    libraryListView,
    libraryResults,
    libraryView,
    overviewView,
    pickerView,
} from "./libraryViews";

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
    hide: ReturnType<typeof vi.fn>;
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
        hide: vi.fn(),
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
    hide: ReturnType<typeof vi.fn>;
    setSort: ReturnType<typeof vi.fn>;
    setSearch: ReturnType<typeof vi.fn>;
    loadMore: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
    createList: ReturnType<typeof vi.fn>;
    save: ReturnType<typeof vi.fn>;
    delete: ReturnType<typeof vi.fn>;
}

export function fakeLibraryList(listId: string): FakeLibraryList {
    return {
        listId,
        state: new FakeObservable(libraryListView()),
        picker: fakePicker(),
        dispose: vi.fn(),
        revalidate: vi.fn(),
        hide: vi.fn(),
        setSort: vi.fn(),
        setSearch: vi.fn(),
        loadMore: vi.fn(),
        retry: vi.fn(),
        createList: vi.fn(() => ({ id: LIST_ID, problem: null, path: `/lists/${LIST_ID}` })),
        save: vi.fn(),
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
        toastRules: { shownMillis: 4000, shownWithActionMillis: 6000 },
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
        log: fakeGameLog(),
    };
}
