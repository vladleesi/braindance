// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { GameLogForm, GameLogHolder, GameLogView, LogLineView } from "braindance";
import { vi } from "vitest";
import { FakeObservable } from "./observable";

/** An open editor's fields, as a game the player is playing on a PC, with what [over] changes. */
export function logForm(over: Partial<GameLogForm> = {}): GameLogForm {
    return {
        verdict: null,
        status: "playing",
        edition: null,
        editions: null,
        editionId: null,
        unlistedEditionId: null,
        copyKind: null,
        places: ["Steam", "Gog"],
        chosenPlaces: [],
        platforms: [
            { id: 6, name: "PC (Microsoft Windows)" },
            { id: 167, name: "PlayStation 5" },
        ],
        platformId: null,
        hours: "",
        mainStoryHours: null,
        startedOn: "",
        finishedOn: "",
        firstDay: "1970-01-01",
        lastDay: "2026-12-30",
        allAchievements: false,
        platinum: false,
        notes: "",
        notesLimit: 2000,
        saving: false,
        confirmingDiscard: false,
        saveUnknown: false,
        removes: false,
        ...over,
    };
}

export function logView(over: Partial<GameLogView> = {}): GameLogView {
    return {
        kind: "Closed",
        savedCount: 0,
        name: null,
        coverUrl: null,
        problem: null,
        form: null,
        ...over,
    };
}

/** The editor open on Hades with [form]. */
export function openLog(form: Partial<GameLogForm> = {}, over: Partial<GameLogView> = {}): GameLogView {
    return logView({ kind: "Open", name: "Hades", coverUrl: "", form: logForm(form), ...over });
}

/** A game page's log, closed and with no line, as for a game outside the collection. */
export function fakeGameLog() {
    const names = [
        "open",
        "retry",
        "setVerdict",
        "setStatus",
        "setEdition",
        "chooseCopyKind",
        "togglePlace",
        "setPlatform",
        "setHours",
        "setStartedOn",
        "setFinishedOn",
        "setAllAchievements",
        "setNotes",
        "save",
        "close",
        "keepEditing",
        "discard",
        "remove",
    ] as const satisfies readonly (keyof GameLogHolder)[];
    const commands = Object.fromEntries(names.map((name) => [name, vi.fn()])) as Record<
        (typeof names)[number],
        ReturnType<typeof vi.fn>
    >;
    return {
        state: new FakeObservable<GameLogView>(logView()),
        line: new FakeObservable<LogLineView | null | undefined>(null),
        ...commands,
    };
}
