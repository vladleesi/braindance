// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

type Listener = (event: MediaQueryListEvent) => void;

/** A controllable window.matchMedia: tests choose the width class, the pointer, and the system theme. */
class FakeMedia {
    desktop = true;
    /** A window under 1024 px wide, where the header's search is a round button. Wide windows have the field. */
    compactHeader = false;
    /** A window under 760 px wide, where Releases' week is a row that scrolls sideways. */
    compactWeek = false;
    /** A mouse or trackpad that can hover, as on a computer, rather than a touch screen. */
    precisePointer = true;
    systemDark = true;
    reducedMotion = false;
    /** A window short enough for the picker to tighten its rows, and one too short to hold even those. */
    shortWindow = false;
    veryShortWindow = false;
    private readonly listeners = new Map<string, Set<Listener>>();

    reset(): void {
        this.desktop = true;
        this.compactHeader = false;
        this.compactWeek = false;
        this.precisePointer = true;
        this.systemDark = true;
        this.reducedMotion = false;
        this.shortWindow = false;
        this.veryShortWindow = false;
        this.listeners.clear();
    }

    private matches(query: string): boolean {
        if (query.includes("min-width")) return this.desktop;
        if (query.includes("width < 64em")) return this.compactHeader;
        if (query.includes("width < 47.5em")) return this.compactWeek;
        if (query.includes("pointer: fine")) return this.precisePointer;
        if (query.includes("prefers-color-scheme: dark")) return this.systemDark;
        if (query.includes("prefers-reduced-motion")) return this.reducedMotion;
        if (query.includes("max-height: 32.5rem")) return this.veryShortWindow;
        if (query.includes("max-height: 38.5rem")) return this.shortWindow;
        return false;
    }

    /** Changes a setting and tells the listeners, as the browser does. */
    set(
        change: Partial<
            Pick<
                FakeMedia,
                | "desktop"
                | "compactHeader"
                | "compactWeek"
                | "precisePointer"
                | "systemDark"
                | "reducedMotion"
                | "shortWindow"
                | "veryShortWindow"
            >
        >,
    ): void {
        Object.assign(this, change);
        for (const [query, listeners] of this.listeners) {
            for (const listener of listeners)
                listener({ matches: this.matches(query), media: query } as MediaQueryListEvent);
        }
    }

    readonly matchMedia = (query: string): MediaQueryList => {
        const listeners = this.listeners.get(query) ?? new Set<Listener>();
        this.listeners.set(query, listeners);
        return {
            media: query,
            matches: this.matches(query),
            onchange: null,
            addEventListener: (_: string, listener: Listener) => listeners.add(listener),
            removeEventListener: (_: string, listener: Listener) => listeners.delete(listener),
            addListener: (listener: Listener) => listeners.add(listener),
            removeListener: (listener: Listener) => listeners.delete(listener),
            dispatchEvent: () => true,
        } as unknown as MediaQueryList;
    };
}

export const media = new FakeMedia();
