// SPDX-License-Identifier: MPL-2.0

type Listener = (event: MediaQueryListEvent) => void;

/** A controllable window.matchMedia: tests choose the width class, the pointer, and the system theme. */
class FakeMedia {
    desktop = true;
    /** A mouse or trackpad that can hover, as on a computer, rather than a touch screen. */
    precisePointer = true;
    systemDark = true;
    reducedMotion = false;
    private readonly listeners = new Map<string, Set<Listener>>();

    reset(): void {
        this.desktop = true;
        this.precisePointer = true;
        this.systemDark = true;
        this.reducedMotion = false;
        this.listeners.clear();
    }

    private matches(query: string): boolean {
        if (query.includes("min-width")) return this.desktop;
        if (query.includes("pointer: fine")) return this.precisePointer;
        if (query.includes("prefers-color-scheme: dark")) return this.systemDark;
        if (query.includes("prefers-reduced-motion")) return this.reducedMotion;
        return false;
    }

    /** Changes a setting and tells the listeners, as the browser does. */
    set(change: Partial<Pick<FakeMedia, "desktop" | "precisePointer" | "systemDark" | "reducedMotion">>): void {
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
