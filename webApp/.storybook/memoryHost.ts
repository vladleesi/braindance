// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { RouterHost } from "../src/app/router/router";

/**
 * A browser history kept in memory for the app's router, so a link clicked in a story opens nothing in Storybook's
 * frame and the story stays where it is. [onNavigate] hears every address the router writes.
 */
export function memoryHost(onNavigate: (address: string) => void): RouterHost {
    const listeners = new Set<(event: PopStateEvent) => void>();
    const location = new MemoryLocation();
    const entries: { state: unknown; url: string }[] = [{ state: null, url: location.href }];
    let index = 0;
    const write = (state: unknown, url: string | URL | null | undefined, push: boolean) => {
        const address = new URL(url ?? location.href, location.href).href;
        if (push) {
            entries.splice(index + 1, entries.length, { state, url: address });
            index += 1;
        } else {
            entries[index] = { state, url: address };
        }
        location.href = address;
        onNavigate(location.pathname + location.search + location.hash);
    };
    const history: History = {
        scrollRestoration: "auto",
        get length() {
            return entries.length;
        },
        get state() {
            return entries[index]?.state ?? null;
        },
        pushState: (state, _unused, url) => write(state, url, true),
        replaceState: (state, _unused, url) => write(state, url, false),
        back: () => history.go(-1),
        forward: () => history.go(1),
        go(delta = 0) {
            const next = entries[index + delta];
            if (delta === 0 || !next) return;
            index += delta;
            location.href = next.url;
            const event = new PopStateEvent("popstate", { state: next.state });
            for (const listener of listeners) listener(event);
        },
    };
    return {
        history,
        location,
        addEventListener: (_type, listener) => listeners.add(listener),
        removeEventListener: (_type, listener) => listeners.delete(listener),
        scrollTo: () => {},
        scrollY: 0,
        document,
    };
}

/** The address part of [memoryHost]: a URL that starts at the site's root and never changes the frame's address. */
class MemoryLocation implements Location {
    private url = new URL("/", window.location.origin);
    readonly ancestorOrigins = window.location.ancestorOrigins;

    get href() {
        return this.url.href;
    }
    set href(value: string) {
        this.url = new URL(value, this.url);
    }
    get origin() {
        return this.url.origin;
    }
    get protocol() {
        return this.url.protocol;
    }
    set protocol(value: string) {
        this.url.protocol = value;
    }
    get host() {
        return this.url.host;
    }
    set host(value: string) {
        this.url.host = value;
    }
    get hostname() {
        return this.url.hostname;
    }
    set hostname(value: string) {
        this.url.hostname = value;
    }
    get port() {
        return this.url.port;
    }
    set port(value: string) {
        this.url.port = value;
    }
    get pathname() {
        return this.url.pathname;
    }
    set pathname(value: string) {
        this.url.pathname = value;
    }
    get search() {
        return this.url.search;
    }
    set search(value: string) {
        this.url.search = value;
    }
    get hash() {
        return this.url.hash;
    }
    set hash(value: string) {
        this.url.hash = value;
    }
    assign(url: string | URL) {
        this.href = String(url);
    }
    replace(url: string | URL) {
        this.href = String(url);
    }
    reload() {}
    toString() {
        return this.href;
    }
}
