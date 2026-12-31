// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder, ImportRowView, ImportView, SearchView } from "braindance";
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
        ...changes,
    } as unknown as ImportView;
}

export function importRow(game: unknown, status = "completed", kind = "Add", leavesWishlist = false): ImportRowView {
    return { game, status, kind, leavesWishlist } as unknown as ImportRowView;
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
    };
    const holder = { state: view, search, ...calls } as unknown as ImportHolder;
    return { holder, view, found, search, calls };
}
