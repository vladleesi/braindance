// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type {
    ImportHolder,
    ImportQuestionView,
    ImportRowView,
    ImportUndoView,
    ImportView,
    RecentImportView,
    SearchView,
} from "braindance";
import { vi } from "vitest";
import { FakeObservable } from "./observable";

/** The import as Kotlin gives it: a player's empty draft on the first step, unless [changes] say otherwise. */
export function importView(changes: Partial<Record<keyof ImportView, unknown>> = {}): ImportView {
    return {
        gate: null,
        step: "Platform",
        platform: null,
        popular: null,
        popularFailed: false,
        popularOfAll: false,
        picks: [],
        owned: [],
        wishlisted: [],
        status: null,
        rows: [],
        checking: false,
        unchecked: false,
        held: 0,
        newGames: 0,
        overBy: 0,
        collectionAudience: "Unknown",
        wishlistAudience: "Unknown",
        total: 0,
        saved: 0,
        imported: 0,
        places: [],
        unchanged: 0,
        already: 0,
        foundAgain: 0,
        failed: [],
        unsure: [],
        unsureCount: 0,
        notImported: 0,
        stop: null,
        retryAt: null,
        draft: 0,
        canMatch: false,
        looking: false,
        waiting: false,
        asked: 0,
        asks: 0,
        questions: [],
        repeated: 0,
        updated: 0,
        recent: [],
        result: null,
        undo: null,
        ...changes,
    } as unknown as ImportView;
}

/** A recent import of the player, one that added a game and can be undone, unless [changes] say otherwise. */
export function recentImport(changes: Partial<Record<keyof RecentImportView, unknown>> = {}): RecentImportView {
    return {
        id: "first",
        createdAt: "2026-12-29T10:00:00.000000Z",
        added: 1,
        changed: 0,
        undoUntil: "2027-01-05T10:00:00Z",
        undoStarted: false,
        ...changes,
    } as unknown as RecentImportView;
}

/** An undo of the import [recentImport] gives, stopped before any answer, unless [changes] say otherwise. */
export function undoView(changes: Partial<Record<keyof ImportUndoView, unknown>> = {}): ImportUndoView {
    return {
        importId: "first",
        running: false,
        answered: false,
        done: false,
        undone: 0,
        kept: 0,
        remaining: 0,
        stayed: [],
        removed: [],
        unavailable: false,
        unsure: false,
        stop: null,
        retryAt: null,
        ...changes,
    } as unknown as ImportUndoView;
}

export function importRow(game: unknown, status = "completed", kind = "Add", leavesWishlist = false): ImportRowView {
    return { game, status, kind, leavesWishlist, imported: null } as unknown as ImportRowView;
}

/** A row of a list's review, with what [imported] says of its lines. */
export function listedRow(game: unknown, kind = "Add", imported: object = { plays: 1 }): ImportRowView {
    return { game, status: "backlog", kind, leavesWishlist: false, imported } as unknown as ImportRowView;
}

/** A title to choose a game for, from line [row] of a list. */
export function importQuestion(
    row: number,
    title: string,
    result = "choose",
    changes: Partial<Record<keyof ImportQuestionView, unknown>> = {},
): ImportQuestionView {
    return {
        row,
        title,
        rows: 1,
        result,
        games: [],
        choice: null,
        leftOut: false,
        ...changes,
    } as unknown as ImportQuestionView;
}

export type FakeImport = ReturnType<typeof fakeImport>;

/** The page's one import holder. A test sets [view] as Kotlin would, and reads the calls. */
export function fakeImport(idle: SearchView) {
    const view = new FakeObservable(importView());
    const found = new FakeObservable(idle);
    const search = {
        state: found,
        maxLength: 128,
        setText: vi.fn(),
        submit: vi.fn(),
        clear: vi.fn(),
        loadMore: vi.fn(),
        retry: vi.fn(),
    };
    const calls = {
        show: vi.fn(),
        choosePlatform: vi.fn(),
        loadPopular: vi.fn(),
        toggle: vi.fn(),
        next: vi.fn(),
        back: vi.fn(),
        answer: vi.fn(),
        change: vi.fn(),
        putBack: vi.fn(),
        startImport: vi.fn(),
        saveRest: vi.fn(),
        retryPostponed: vi.fn(),
        stop: vi.fn(),
        stopHere: vi.fn(),
        leave: vi.fn(),
        leftDone: vi.fn(),
        warnsBeforeClosing: vi.fn(() => false),
        keepsHiddenPicks: vi.fn(() => false),
        openSource: vi.fn(),
        keepText: vi.fn(),
        askAboutText: vi.fn(),
        takeRows: vi.fn((_source: string, _rows: unknown[], _isNewInput: boolean) => true),
        lookUpAgain: vi.fn(),
        stopLookUp: vi.fn(),
        choose: vi.fn(),
        leaveRest: vi.fn(),
        changeGame: vi.fn(),
        gameRows: vi.fn((): number[] => []),
        notSent: vi.fn((): number[] => []),
        replaceExisting: vi.fn(),
        setPlatformAndCopy: vi.fn(),
        undoImport: vi.fn(),
        retryUndo: vi.fn(),
        closeUndo: vi.fn(),
        leftUndo: vi.fn(),
    };
    const holder = { state: view, search, ...calls } as unknown as ImportHolder;
    return { holder, view, found, search, calls };
}
