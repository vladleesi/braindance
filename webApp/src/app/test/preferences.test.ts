// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { runInNewContext } from "node:vm";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createPreferences, LibraryViewKind, restoreTheme, ThemeKind } from "../bridge/preferences";

const keys = () => Object.keys(window.localStorage).sort();

/** What the browser remembers about how the app looks, and nothing about who is signed in. */
describe("The preferences", () => {
    beforeEach(() => window.localStorage.clear());
    afterEach(() => vi.restoreAllMocks());

    it("start as the system theme and the grid, and write nothing until someone chooses", () => {
        const preferences = createPreferences();
        expect(preferences.theme.state.get()).toEqual({ mode: "system", lightOverride: null });
        expect(preferences.libraryView.state.get()).toBe(LibraryViewKind.Grid);
        expect(keys()).toEqual([]);
    });

    it("read the three theme words and the library's two, and treat anything else as the default", () => {
        for (const [word, light] of [
            ["light", true],
            ["dark", false],
            ["system", null],
        ] as const) {
            window.localStorage.setItem("braindance.theme", word);
            expect(createPreferences().theme.state.get()).toEqual({ mode: word, lightOverride: light });
        }
        window.localStorage.setItem("braindance.theme", "<script>");
        expect(createPreferences().theme.state.get().mode).toBe("system");
        window.localStorage.setItem("braindance.libraryView", "list");
        expect(createPreferences().libraryView.state.get()).toBe(LibraryViewKind.List);
        for (const unknown of ["<script>", "LIST", "", "grid2"]) {
            window.localStorage.setItem("braindance.libraryView", unknown);
            expect(createPreferences().libraryView.state.get(), unknown).toBe(LibraryViewKind.Grid);
        }
    });

    it("read the old light-or-dark flag when there is no theme word, as earlier versions wrote it", () => {
        expect(restoreTheme(null, "true")).toBe(ThemeKind.Light);
        expect(restoreTheme(null, "false")).toBe(ThemeKind.Dark);
        expect(restoreTheme(null, "yes")).toBe(ThemeKind.System);
        expect(restoreTheme(null, null)).toBe(ThemeKind.System);
        expect(restoreTheme("system", "true"), "a word wins over the old flag").toBe(ThemeKind.System);
        expect(restoreTheme("junk", "false")).toBe(ThemeKind.Dark);
        window.localStorage.setItem("braindance.lightTheme", "true");
        expect(createPreferences().theme.state.get().mode).toBe("light");
    });

    it("save the theme and the view under the same keys and values as before, and tell each listener once", () => {
        const preferences = createPreferences();
        const told = vi.fn();
        preferences.theme.state.subscribe(told);
        preferences.theme.choose(ThemeKind.Dark);
        expect(window.localStorage.getItem("braindance.theme")).toBe("dark");
        expect(preferences.theme.state.get()).toEqual({ mode: "dark", lightOverride: false });
        expect(told).toHaveBeenCalledTimes(1);
        preferences.theme.choose(ThemeKind.Dark);
        expect(told, "the same choice again changes nothing").toHaveBeenCalledTimes(1);
        preferences.libraryView.choose(LibraryViewKind.List);
        expect(window.localStorage.getItem("braindance.libraryView")).toBe("list");
        preferences.libraryView.choose(LibraryViewKind.Grid);
        expect(window.localStorage.getItem("braindance.libraryView")).toBe("grid");
    });

    it("give the same value instance until it changes, and stop telling an unsubscribed listener", () => {
        const preferences = createPreferences();
        const first = preferences.theme.state.get();
        expect(preferences.theme.state.get()).toBe(first);
        const told = vi.fn();
        const stop = preferences.theme.state.subscribe(told);
        stop();
        stop();
        preferences.theme.choose(ThemeKind.Light);
        expect(told).not.toHaveBeenCalled();
    });

    it("are remembered across a reload", () => {
        const before = createPreferences();
        before.theme.choose(ThemeKind.Light);
        before.libraryView.choose(LibraryViewKind.List);
        const after = createPreferences();
        expect(after.theme.state.get().mode).toBe("light");
        expect(after.libraryView.state.get()).toBe(LibraryViewKind.List);
    });

    it("remove the sidebar flag that nothing reads any more, and only that", () => {
        window.localStorage.setItem("braindance.sidebarCollapsed", "true");
        window.localStorage.setItem("braindance.signedIn", "ann");
        createPreferences();
        expect(window.localStorage.getItem("braindance.sidebarCollapsed")).toBeNull();
        expect(
            window.localStorage.getItem("braindance.signedIn"),
            "the session's keys are Kotlin's, never touched",
        ).toBe("ann");
    });

    it("remember the version whose What's new was opened, tell a listener once, and read nothing odd as unopened", () => {
        const preferences = createPreferences();
        expect(preferences.changelogSeen.state.get()).toBeNull();
        const told = vi.fn();
        preferences.changelogSeen.state.subscribe(told);
        preferences.changelogSeen.markSeen("0.40.0");
        preferences.changelogSeen.markSeen("0.40.0");
        expect(told).toHaveBeenCalledTimes(1);
        expect(window.localStorage.getItem("braindance.changelogSeen")).toBe("0.40.0");
        expect(createPreferences().changelogSeen.state.get()).toBe("0.40.0");
        for (const odd of ["", "<script>", "0.40.0 ", "x".repeat(33)]) {
            preferences.changelogSeen.markSeen(odd);
            expect(window.localStorage.getItem("braindance.changelogSeen"), odd).toBe("0.40.0");
            window.localStorage.setItem("braindance.changelogSeen", odd);
            expect(createPreferences().changelogSeen.state.get(), odd).toBeNull();
            window.localStorage.setItem("braindance.changelogSeen", "0.40.0");
        }
    });

    it("never write a key other than their own, whatever is chosen", () => {
        const preferences = createPreferences();
        preferences.theme.choose(ThemeKind.Dark);
        preferences.theme.choose(ThemeKind.System);
        preferences.libraryView.choose(LibraryViewKind.List);
        preferences.changelogSeen.markSeen("0.40.0");
        preferences.developmentNote.hide("android-alpha");
        expect(keys()).toEqual([
            "braindance.changelogSeen",
            "braindance.developmentNoteHidden",
            "braindance.libraryView",
            "braindance.theme",
        ]);
    });

    it("remember the stage whose development note was closed, tell a listener once, and survive a reload", () => {
        const preferences = createPreferences();
        expect(preferences.developmentNote.state.get(), "nothing was closed yet").toBeNull();
        expect(keys(), "reading writes nothing").toEqual([]);
        const told = vi.fn();
        preferences.developmentNote.state.subscribe(told);
        preferences.developmentNote.hide("android-alpha");
        preferences.developmentNote.hide("android-alpha");
        expect(told).toHaveBeenCalledTimes(1);
        expect(window.localStorage.getItem("braindance.developmentNoteHidden")).toBe("android-alpha");
        expect(createPreferences().developmentNote.state.get()).toBe("android-alpha");
    });

    it("keep only the newest stage when the note is closed again at a later one", () => {
        const preferences = createPreferences();
        preferences.developmentNote.hide("android-alpha");
        preferences.developmentNote.hide("ios-beta");
        expect(window.localStorage.getItem("braindance.developmentNoteHidden")).toBe("ios-beta");
        expect(preferences.developmentNote.state.get()).toBe("ios-beta");
    });

    it("read an odd stored stage as none, and refuse to write one", () => {
        const preferences = createPreferences();
        preferences.developmentNote.hide("android-alpha");
        for (const odd of ["", " ", "<script>", "android alpha", "android-alpha ", "x".repeat(33)]) {
            preferences.developmentNote.hide(odd);
            expect(window.localStorage.getItem("braindance.developmentNoteHidden"), `wrote ${odd}`).toBe(
                "android-alpha",
            );
            expect(preferences.developmentNote.state.get(), `took ${odd}`).toBe("android-alpha");
            window.localStorage.setItem("braindance.developmentNoteHidden", odd);
            expect(createPreferences().developmentNote.state.get(), `read ${odd}`).toBeNull();
            window.localStorage.setItem("braindance.developmentNoteHidden", "android-alpha");
        }
    });

    it("give a tab no live sync: another tab's change shows at its next load, as the theme does", () => {
        const first = createPreferences();
        const second = createPreferences();
        const told = vi.fn();
        second.developmentNote.state.subscribe(told);
        first.developmentNote.hide("android-alpha");
        window.dispatchEvent(
            new StorageEvent("storage", { key: "braindance.developmentNoteHidden", newValue: "android-alpha" }),
        );
        expect(second.developmentNote.state.get()).toBeNull();
        expect(told).not.toHaveBeenCalled();
        expect(createPreferences().developmentNote.state.get()).toBe("android-alpha");
    });

    it("close the note for the page when the store is full, and write nothing else", () => {
        vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
            throw new DOMException("full", "QuotaExceededError");
        });
        const preferences = createPreferences();
        expect(() => preferences.developmentNote.hide("android-alpha")).not.toThrow();
        expect(preferences.developmentNote.state.get()).toBe("android-alpha");
        expect(keys()).toEqual([]);
    });

    it("read blocked storage as the defaults and drop writes, so the choice lasts for the page", () => {
        vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
            throw new DOMException("blocked", "SecurityError");
        });
        vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
            throw new DOMException("blocked", "SecurityError");
        });
        vi.spyOn(Storage.prototype, "removeItem").mockImplementation(() => {
            throw new DOMException("blocked", "SecurityError");
        });
        const preferences = createPreferences();
        expect(preferences.theme.state.get().mode).toBe("system");
        expect(() => preferences.theme.choose(ThemeKind.Dark)).not.toThrow();
        expect(preferences.theme.state.get().mode, "the page still changes").toBe("dark");
        expect(() => preferences.libraryView.choose(LibraryViewKind.List)).not.toThrow();
        expect(preferences.libraryView.state.get()).toBe(LibraryViewKind.List);
        expect(() => preferences.changelogSeen.markSeen("0.40.0")).not.toThrow();
        expect(preferences.changelogSeen.state.get()).toBe("0.40.0");
        expect(() => preferences.developmentNote.hide("android-alpha")).not.toThrow();
        expect(preferences.developmentNote.state.get(), "the note stays closed for the page").toBe("android-alpha");
    });
});

describe("The answer about counting visits", () => {
    const KEY = "braindance.analyticsChoice";
    const word = "allow-2026-12-26-1";

    beforeEach(() => window.localStorage.clear());
    afterEach(() => vi.restoreAllMocks());

    it("starts without an answer, readable, and writes nothing until someone answers", () => {
        const choice = createPreferences(new EventTarget()).analyticsChoice;
        expect(choice.state.get()).toBeNull();
        expect(choice.readable).toBe(true);
        expect(keys()).toEqual([]);
    });

    it("keeps a word under its own key, tells each listener once, and reads it again after a reload", () => {
        const host = new EventTarget();
        const choice = createPreferences(host).analyticsChoice;
        const told = vi.fn();
        choice.state.subscribe(told);
        choice.remember(word);
        expect(window.localStorage.getItem(KEY)).toBe(word);
        expect(choice.state.get()).toBe(word);
        choice.remember(word);
        expect(told, "the same word again changes nothing").toHaveBeenCalledTimes(1);
        expect(createPreferences(host).analyticsChoice.state.get()).toBe(word);
    });

    it("reads anything that is not a word as no answer, and never writes one", () => {
        for (const stored of ["<script>", "a b", "", "x".repeat(33), "allow-2026-12-26-1\n"]) {
            window.localStorage.setItem(KEY, stored);
            expect(createPreferences(new EventTarget()).analyticsChoice.state.get(), stored).toBeNull();
        }
        const choice = createPreferences(new EventTarget()).analyticsChoice;
        window.localStorage.clear();
        for (const bad of ["<script>", "", "a b"]) choice.remember(bad);
        expect(keys()).toEqual([]);
        expect(choice.state.get()).toBeNull();
    });

    it("follows another tab's answer and a cleared store, and nothing else that is written", () => {
        const host = new EventTarget();
        const choice = createPreferences(host).analyticsChoice;
        const told = vi.fn();
        choice.state.subscribe(told);

        window.localStorage.setItem(KEY, word);
        host.dispatchEvent(new StorageEvent("storage", { key: "braindance.theme" }));
        expect(choice.state.get(), "another key says nothing about this one").toBeNull();
        host.dispatchEvent(new StorageEvent("storage", { key: KEY }));
        expect(choice.state.get()).toBe(word);
        expect(told).toHaveBeenCalledTimes(1);

        window.localStorage.clear();
        host.dispatchEvent(new StorageEvent("storage", { key: null }));
        expect(choice.state.get(), "a cleared store has no answer").toBeNull();
        expect(told).toHaveBeenCalledTimes(2);
    });

    it("reads the answer again when the page comes back from the back and forward cache, and not otherwise", () => {
        const host = new EventTarget();
        const choice = createPreferences(host).analyticsChoice;
        window.localStorage.setItem(KEY, word);
        host.dispatchEvent(Object.assign(new Event("pageshow"), { persisted: false }));
        expect(choice.state.get(), "an ordinary load has just read it").toBeNull();
        host.dispatchEvent(Object.assign(new Event("pageshow"), { persisted: true }));
        expect(choice.state.get()).toBe(word);
    });

    it("is not readable when the browser blocks its storage, and then keeps no answer", () => {
        vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
            throw new DOMException("blocked", "SecurityError");
        });
        const choice = createPreferences(new EventTarget()).analyticsChoice;
        expect(choice.readable).toBe(false);
        expect(choice.state.get()).toBeNull();
    });

    it("holds an answer for the open page when it cannot be written", () => {
        vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
            throw new DOMException("full", "QuotaExceededError");
        });
        const choice = createPreferences(new EventTarget()).analyticsChoice;
        expect(choice.readable).toBe(true);
        expect(() => choice.remember(word)).not.toThrow();
        expect(choice.state.get()).toBe(word);
    });
});

describe("The startup script of index.html and the preferences", () => {
    // The script paints the right theme before React runs, so it must read the same keys and words as the module.
    const html = readFileSync(resolve(import.meta.dirname, "../../../index.html"), "utf8");
    const script = html.match(/<script>([\s\S]*?)<\/script>/)?.[1] ?? "";

    /** Runs the page's own script in a sandbox that has only what it reads, and returns what it set on the page. */
    function run(stored: Record<string, string>, systemDark: boolean, search = ""): Record<string, string> {
        const dataset: Record<string, string> = {};
        const sandbox = {
            localStorage: { getItem: (key: string) => stored[key] ?? null },
            matchMedia: () => ({ matches: systemDark }),
            location: { search },
            document: { documentElement: { dataset }, querySelector: () => ({ content: "" }) },
        };
        runInNewContext(script, sandbox);
        return dataset;
    }

    /** The theme the script painted. */
    function paint(stored: Record<string, string>, systemDark: boolean): "light" | "dark" {
        return run(stored, systemDark).theme === "light" ? "light" : "dark";
    }

    it("is found", () => {
        expect(script).toContain("braindance.theme");
        expect(script).toContain("braindance.lightTheme");
    });

    it("paints what the module would choose, for every stored value and either system theme", () => {
        const values: Array<Record<string, string>> = [
            {},
            { "braindance.theme": "light" },
            { "braindance.theme": "dark" },
            { "braindance.theme": "system" },
            { "braindance.theme": "<script>" },
            { "braindance.lightTheme": "true" },
            { "braindance.lightTheme": "false" },
            { "braindance.lightTheme": "maybe" },
            { "braindance.theme": "system", "braindance.lightTheme": "true" },
            { "braindance.theme": "junk", "braindance.lightTheme": "false" },
        ];
        for (const stored of values) {
            for (const systemDark of [false, true]) {
                const mode = restoreTheme(stored["braindance.theme"] ?? null, stored["braindance.lightTheme"] ?? null);
                const expected = mode === "light" ? "light" : mode === "dark" ? "dark" : systemDark ? "dark" : "light";
                expect(paint(stored, systemDark), `${JSON.stringify(stored)} systemDark=${systemDark}`).toBe(expected);
            }
        }
    });

    it("marks only the return of an unfinished sign-in, which hides Home's ready-made banner", () => {
        for (const search of ["?auth_error=account_exists", "?mfa_required=1&mfa_methods=totp", "?a=1&auth_error=x"]) {
            expect(run({}, true, search), search).toHaveProperty("signInReturn");
        }
        for (const search of ["", "?complete=1", "?utm_source=youtube", "?q=auth_error"]) {
            expect(run({}, true, search), search).not.toHaveProperty("signInReturn");
        }
    });
});
