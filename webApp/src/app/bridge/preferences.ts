// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * What the web app remembers in the browser about how it looks and is arranged: the theme, grid or list, the release
 * whose notes were opened last, the stage whose development note was closed, and whether visits may be counted and
 * when that was answered, and nothing else. This is the only module of the web app that touches browser storage, and
 * it knows seven keys.
 *
 * Whatever has to do with who is signed in stays in Kotlin: the signed-in flag, the passkey IDs, and the page to
 * return to after a provider. A test proves this file never names them, so a sign-in value can never be written here.
 * Reads never throw: a blocked store, an unknown value, or a failure reads as the default, and a write that fails is
 * dropped, so a preference then lasts for the page. The keys and values are the ones earlier versions wrote, so what
 * people saved survives an update.
 */

/** The theme as someone chose it. `system` follows the device. The page's startup script in index.html reads it too. */
export const ThemeKind = { Light: "light", System: "system", Dark: "dark" } as const;
export type ThemeKind = (typeof ThemeKind)[keyof typeof ThemeKind];

/** How library pages show games: covers in a grid, or rows. */
export const LibraryViewKind = { Grid: "grid", List: "list" } as const;
export type LibraryViewKind = (typeof LibraryViewKind)[keyof typeof LibraryViewKind];

const THEME_KEY = "braindance.theme";
// Written by versions before the three-way choice: whether the light theme was on.
const LEGACY_LIGHT_THEME_KEY = "braindance.lightTheme";
const LIBRARY_VIEW_KEY = "braindance.libraryView";
// The version whose What's new page was opened last, so the New tag beside What's new goes away until the next one.
const CHANGELOG_SEEN_KEY = "braindance.changelogSeen";
// The Compose web app's collapsed sidebar. Nothing reads it any more.
const LEGACY_SIDEBAR_KEY = "braindance.sidebarCollapsed";
// The stage of development whose note on Home was closed, so the note stays away until the stage changes.
const DEVELOPMENT_NOTE_KEY = "braindance.developmentNoteHidden";
// The answer to whether visits may be counted, with the day it was given and the version of the text it answered. The
// shared Kotlin code says what the word means (AnalyticsChoice), and this module only keeps it.
const ANALYTICS_CHOICE_KEY = "braindance.analyticsChoice";

/**
 * The chosen theme, and what it decides: true or false when the person chose light or dark, null to follow the
 * device.
 */
export interface ThemeView {
    readonly mode: ThemeKind;
    readonly lightOverride: boolean | null;
}

/** A value that changes, which React reads with `useObservable`. The same instance is given until the value changes. */
export interface Store<T> {
    get(): T;
    subscribe(listener: () => void): () => void;
}

export interface Preferences {
    readonly theme: { readonly state: Store<ThemeView>; choose(kind: ThemeKind): void };
    readonly libraryView: { readonly state: Store<LibraryViewKind>; choose(kind: LibraryViewKind): void };
    /** The version whose What's new page was opened last on this device, or null before any was. */
    readonly changelogSeen: { readonly state: Store<string | null>; markSeen(version: string): void };
    /**
     * The stage whose development note was closed on this device, or null before any was. The note shows unless this
     * is the stage the build is in, so a new stage brings it back.
     */
    readonly developmentNote: { readonly state: Store<string | null>; hide(stage: string): void };
    /**
     * The word that records whether visits may be counted, or null before an answer. Unlike the other keys it follows
     * the browser's other tabs and the back and forward cache, so an answer given in one tab holds in every tab.
     * [readable] is false when the browser would not let the page read its storage, and then visits are never counted:
     * nothing could keep an answer. A write that fails leaves the answer for the open page only.
     */
    readonly analyticsChoice: {
        readonly state: Store<string | null>;
        readonly readable: boolean;
        remember(word: string): void;
    };
}

function read(key: string): string | null {
    try {
        return localStorage.getItem(key);
    } catch {
        return null;
    }
}

/** Whether the store can be read at all, which a blocked store cannot. A missing key is still readable. */
function isReadable(key: string): boolean {
    try {
        localStorage.getItem(key);
        return true;
    } catch {
        return false;
    }
}

function write(key: string, value: string): void {
    try {
        localStorage.setItem(key, value);
    } catch {
        // Private modes and embedded frames can block storage. The choice then lasts for the page.
    }
}

function remove(key: string): void {
    try {
        localStorage.removeItem(key);
    } catch {
        // Blocked: there is nothing to remove.
    }
}

/** A value that changes, whose listeners hear of each change once. */
export class Cell<T> implements Store<T> {
    private listeners: Array<() => void> = [];

    constructor(private value: T) {}

    get(): T {
        return this.value;
    }

    subscribe(listener: () => void): () => void {
        this.listeners.push(listener);
        return () => {
            this.listeners = this.listeners.filter((it) => it !== listener);
        };
    }

    set(next: T): void {
        if (Object.is(next, this.value)) return;
        this.value = next;
        for (const listener of [...this.listeners]) listener();
    }
}

function themeView(mode: ThemeKind): ThemeView {
    return { mode, lightOverride: mode === ThemeKind.Light ? true : mode === ThemeKind.Dark ? false : null };
}

/** The stored theme: the three words, else the old light-or-not flag, else the device's. */
export function restoreTheme(stored: string | null, legacyLight: string | null): ThemeKind {
    if (stored === ThemeKind.Light || stored === ThemeKind.System || stored === ThemeKind.Dark) return stored;
    if (legacyLight === "true") return ThemeKind.Light;
    if (legacyLight === "false") return ThemeKind.Dark;
    return ThemeKind.System;
}

/** A remembered word, such as a version or a stage: a short run of letters, digits, dots, plus signs and hyphens. */
const WORD = /^[0-9A-Za-z.+-]{1,32}$/;

/** A word kept under [key], read once from the store. Anything that is not a word reads as none and is never written. */
function rememberedWord(key: string) {
    const stored = read(key);
    const state = new Cell<string | null>(stored !== null && WORD.test(stored) ? stored : null);
    return {
        state,
        remember(word: string) {
            if (!WORD.test(word) || state.get() === word) return;
            write(key, word);
            state.set(word);
        },
    };
}

/**
 * The answer about counting visits. It is read again whenever another tab writes the key or clears the store (the
 * `storage` event, which only other tabs raise), and when the page comes back from the back and forward cache, whose
 * copy may be older than what another tab answered meanwhile.
 */
function analyticsChoice(host: Pick<Window, "addEventListener">) {
    const word = () => {
        const stored = read(ANALYTICS_CHOICE_KEY);
        return stored !== null && WORD.test(stored) ? stored : null;
    };
    const state = new Cell<string | null>(word());
    const readable = isReadable(ANALYTICS_CHOICE_KEY);
    const reread = () => state.set(word());
    host.addEventListener("storage", (event) => {
        if (event.key === null || event.key === ANALYTICS_CHOICE_KEY) reread();
    });
    host.addEventListener("pageshow", (event) => {
        if (event.persisted) reread();
    });
    return {
        state,
        readable,
        remember(next: string) {
            if (!WORD.test(next)) return;
            write(ANALYTICS_CHOICE_KEY, next);
            state.set(next);
        },
    };
}

/**
 * Reads the preferences from the browser and removes the sidebar's flag, which nothing reads any more. [host] is the
 * window whose tabs and back and forward cache the answer about counting visits follows.
 */
export function createPreferences(host: Pick<Window, "addEventListener"> = window): Preferences {
    remove(LEGACY_SIDEBAR_KEY);
    const theme = new Cell<ThemeView>(themeView(restoreTheme(read(THEME_KEY), read(LEGACY_LIGHT_THEME_KEY))));
    const libraryView = new Cell<LibraryViewKind>(
        read(LIBRARY_VIEW_KEY) === LibraryViewKind.List ? LibraryViewKind.List : LibraryViewKind.Grid,
    );
    const changelogSeen = rememberedWord(CHANGELOG_SEEN_KEY);
    const developmentNote = rememberedWord(DEVELOPMENT_NOTE_KEY);
    return {
        theme: {
            state: theme,
            choose(kind) {
                write(THEME_KEY, kind);
                if (theme.get().mode !== kind) theme.set(themeView(kind));
            },
        },
        libraryView: {
            state: libraryView,
            choose(kind) {
                const word = kind === LibraryViewKind.List ? LibraryViewKind.List : LibraryViewKind.Grid;
                write(LIBRARY_VIEW_KEY, word);
                libraryView.set(word);
            },
        },
        changelogSeen: { state: changelogSeen.state, markSeen: changelogSeen.remember },
        developmentNote: { state: developmentNote.state, hide: developmentNote.remember },
        analyticsChoice: analyticsChoice(host),
    };
}

let page: Preferences | undefined;

/** The page's preferences, read from the browser the first time anything asks for them, and the same ever after. */
export function pagePreferences(): Preferences {
    page ??= createPreferences();
    return page;
}
