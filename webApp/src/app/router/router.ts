// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { PageRef } from "braindance";

/** The Kotlin route table: it reads an app path into a page and names each page's one address. */
export interface RouteTable {
    resolve(appPath: string): PageRef | null | undefined;
    canonicalPath(page: PageRef): string;
}

/** A Kotlin screen holder or anything else a history entry owns until it leaves the cache. */
export interface Disposable {
    dispose(): void;
}

/** The browser parts the router uses, so tests can supply them. */
export interface RouterHost {
    readonly history: History;
    readonly location: Location;
    addEventListener(type: "popstate", listener: (event: PopStateEvent) => void): void;
    removeEventListener(type: "popstate", listener: (event: PopStateEvent) => void): void;
    scrollTo(x: number, y: number): void;
    readonly scrollY: number;
    /** For the element a #fragment names on the page that is open. */
    readonly document: Pick<Document, "getElementById">;
}

export type NavigationCause = "start" | "push" | "replace" | "address" | "pop" | "overlay";

/** Where the app is: one entry of the tab's history. */
export interface RouterLocation {
    /** The page entry. Back and Forward to the same entry show the same holders. */
    readonly key: number;
    /** The page itself. The tabs of one page are entries with the same page key, so the page stays while they change. */
    readonly pageKey: number;
    /** The app path, without the base path. */
    readonly path: string;
    /** The page the path names, or null for an address the app does not serve. */
    readonly page: PageRef | null;
    /** An overlay with its own history entry, such as the media viewer, or null. */
    readonly overlay: string | null;
    /** The app path of the page this one was opened from in this tab, or null. */
    readonly from: string | null;
    readonly cause: NavigationCause;
}

/** How many history entries keep their holders, so Back shows a loaded page without loading it again. */
export const MAX_CACHED_ENTRIES = 10;

interface Entry {
    readonly key: number;
    readonly pageKey: number;
    path: string;
    page: PageRef | null;
    readonly from: string | null;
    /** One map for all entries of a page with tabs. */
    readonly holders: Map<string, Disposable>;
    scrollY: number;
    lastSeen: number;
}

/** The overlay name every open dialog and sheet shares: they have one history entry together. */
const DIALOG_OVERLAY = "dialog";

interface Slot {
    readonly key: number;
    readonly overlay: string | null;
}

interface EntryState {
    readonly bd: number;
    readonly slot: number;
    readonly overlay?: string;
}

function isEntryState(value: unknown): value is EntryState {
    if (typeof value !== "object" || value === null) return false;
    const state = value as Record<string, unknown>;
    return (
        typeof state.bd === "number" &&
        typeof state.slot === "number" &&
        (state.overlay === undefined || typeof state.overlay === "string")
    );
}

/** Names a page whose tabs have addresses of their own, which is a profile. Null for a page that is whole. */
function tabbedPage(page: PageRef | null): string | null {
    return page?.kind.name === "User" && !page.listId ? `user:${page.handle?.toLowerCase()}` : null;
}

/**
 * The web app's history. It reads addresses only through the Kotlin route table, gives every history entry a key in
 * `history.state`, keeps the holders of the last [MAX_CACHED_ENTRIES] entries and disposes the rest, never pushes an
 * entry while it handles the browser's Back or Forward, and asks the page it opens to take focus and scroll.
 */
export class Router {
    private readonly entries = new Map<number, Entry>();
    private readonly slots = new Map<number, Slot>();
    private order: number[] = [];
    private index = 0;
    private nextId: number;
    private visits = 0;
    private current: RouterLocation;
    private readonly listeners = new Set<() => void>();
    // Set while the browser's Back or Forward is handled, when navigation must not push.
    private popping = false;
    private focusFor: number | null = null;
    private scrollFor: { key: number; y: number } | null = null;
    // The element a navigation's #fragment names, to show in place of the top of page [key] once it has drawn.
    private anchorFor: { key: number; id: string } | null = null;
    private started = false;
    // The close functions of the open dialogs, the last opened on top.
    private readonly dialogs: (() => void)[] = [];
    // Set from the Back that leaves the dialogs' entry until the browser reports it, when history must stay still.
    private leavingDialogs = false;
    private afterDialogs: (() => void) | null = null;

    constructor(
        private readonly routes: RouteTable,
        private readonly host: RouterHost,
        readonly basePath: string,
        startPath: string | null = null,
        firstId: number = Date.now(),
    ) {
        this.nextId = firstId;
        const location = host.location;
        const address = startPath ?? this.appPath(location.pathname);
        const suffix = startPath === null ? location.search + location.hash : "";
        const page = address === null ? null : (this.routes.resolve(address) ?? null);
        const path = page ? this.routes.canonicalPath(page) : (address ?? location.pathname);
        const entry = this.createEntry(this.newId(), path, page, null);
        const slot = this.newSlot(entry.key, null);
        this.order = [slot];
        this.index = 0;
        const url = page || startPath !== null ? this.href(path) + suffix : location.href;
        host.history.replaceState(this.stateFor(slot), "", url);
        this.current = {
            key: entry.key,
            pageKey: entry.pageKey,
            path,
            page,
            overlay: null,
            from: null,
            cause: "start",
        };
        const startFragment = startPath === null ? fragmentId(location.hash) : null;
        if (page && startFragment) this.anchorFor = { key: entry.key, id: startFragment };
    }

    /** Starts following the browser's Back and Forward. */
    start(): void {
        if (this.started) return;
        this.started = true;
        this.host.history.scrollRestoration = "manual";
        this.host.addEventListener("popstate", this.onPopState);
    }

    /** Stops following the browser. The holders stay, so a start after it shows the same pages. */
    stop(): void {
        if (!this.started) return;
        this.started = false;
        this.host.removeEventListener("popstate", this.onPopState);
    }

    /** Stops following the browser and disposes every holder. */
    dispose(): void {
        this.stop();
        for (const entry of [...this.entries.values()]) this.disposeEntry(entry);
    }

    readonly subscribe = (listener: () => void): (() => void) => {
        this.listeners.add(listener);
        return () => {
            this.listeners.delete(listener);
        };
    };

    readonly getLocation = (): RouterLocation => this.current;

    /** The address of [appPath] on this site, with the base path. */
    href(appPath: string): string {
        return this.basePath + appPath.replace(/^\//, "");
    }

    /** The page an app path opens, or null for a path that is no page. */
    pageAt(appPath: string): PageRef | null {
        return this.routes.resolve(appPath) ?? null;
    }

    /**
     * Opens [appPath] in a new history entry, or in place of the current one with [options.replace]. While the router
     * handles Back or Forward, every navigation replaces instead, so the browser's forward entries survive. With
     * [options.keepPlace], another tab of the open page leaves the scroll and the focus where they are.
     */
    navigate(appPath: string, options: { replace?: boolean; keepPlace?: boolean } = {}): void {
        if (this.leavingDialogs) {
            // The browser is still on its way back from a closed dialog, and would step over a page opened now.
            this.afterDialogs = () => this.navigate(appPath, options);
            return;
        }
        const replace = options.replace === true || this.popping;
        const overDialog = this.current.overlay === DIALOG_OVERLAY;
        if (overDialog && replace && !this.popping) {
            // What has to go is the page under the dialog, such as a list that was just deleted, so step back to it.
            this.leaveDialogs();
            this.navigate(appPath, options);
            return;
        }
        // A page opened from a dialog takes the place of the dialog's entry, so Back returns to the page under it.
        // A #fragment names a part of the page, such as /about#faq. Only the path before it names the page.
        const fragmentStart = appPath.indexOf("#");
        const pagePath = fragmentStart < 0 ? appPath : appPath.slice(0, fragmentStart);
        const fragment = fragmentStart < 0 ? null : fragmentId(appPath.slice(fragmentStart));
        const page = this.routes.resolve(pagePath) ?? null;
        const path = page ? this.routes.canonicalPath(page) : pagePath;
        const suffix = page && fragment ? `#${encodeURIComponent(fragment)}` : "";
        const leaving = this.entries.get(this.current.key);
        if (leaving) leaving.scrollY = this.host.scrollY;
        if (!replace && path === this.current.path && (this.current.overlay === null || overDialog)) {
            const slot = this.order[this.index];
            if (suffix && slot !== undefined && fragment) {
                // A part of the page that is open already: show it, and give the address its fragment.
                this.host.history.replaceState(this.stateFor(slot), "", this.href(path) + suffix);
                this.host.document.getElementById(fragment)?.scrollIntoView();
                return;
            }
            if (options.keepPlace) return;
            // The page that is open already: start it again from the top, as a fresh visit would.
            this.scrollFor = { key: this.current.key, y: 0 };
            this.host.scrollTo(0, 0);
            return;
        }
        const from = replace ? this.current.from : this.current.path;
        const entry = this.createEntry(this.newId(), path, page, from);
        const slot = this.newSlot(entry.key, null);
        const replaced = replace || overDialog ? this.order[this.index] : undefined;
        if (replace || overDialog) {
            this.truncateForward();
            this.order[this.index] = slot;
            this.host.history.replaceState(this.stateFor(slot), "", this.href(path) + suffix);
        } else {
            this.truncateForward();
            this.order.push(slot);
            this.index = this.order.length - 1;
            this.host.history.pushState(this.stateFor(slot), "", this.href(path) + suffix);
        }
        const staysInPlace = options.keepPlace === true && entry.pageKey === this.current.pageKey;
        this.focusFor = staysInPlace ? null : entry.key;
        this.scrollFor = staysInPlace ? null : { key: entry.key, y: 0 };
        this.anchorFor = suffix && fragment ? { key: entry.key, id: fragment } : null;
        if (!staysInPlace) this.host.scrollTo(0, 0);
        this.show({
            key: entry.key,
            pageKey: entry.pageKey,
            path,
            page,
            overlay: null,
            from,
            cause: replace ? "replace" : "push",
        });
        // The replaced page leaves the history, so its holders go once the new page is current.
        if (replaced !== undefined) this.forgetSlot(replaced);
    }

    /**
     * Changes the address of the open page without opening another: the page, its holders, focus, and scroll stay. A
     * game's version switch uses it.
     */
    replaceAddress(appPath: string): void {
        const page = this.routes.resolve(appPath) ?? null;
        const path = page ? this.routes.canonicalPath(page) : appPath;
        const entry = this.entries.get(this.current.key);
        if (entry) {
            entry.path = path;
            entry.page = page;
        }
        const slot = this.order[this.index];
        if (slot === undefined) return;
        this.host.history.replaceState(this.stateFor(slot), "", this.href(path));
        this.show({ ...this.current, path, page, cause: "address" });
    }

    /** Opens [name] over the page in a history entry of its own, so the browser's Back closes it. */
    openOverlay(name: string): void {
        if (this.current.overlay === name) return;
        const slot = this.newSlot(this.current.key, name);
        this.truncateForward();
        this.order.push(slot);
        this.index = this.order.length - 1;
        this.host.history.pushState(this.stateFor(slot), "", this.host.location.href);
        this.show({ ...this.current, overlay: name, cause: "overlay" });
    }

    /** Closes the open overlay: through Back when the overlay's entry was pushed over the page, else in place. */
    closeOverlay(): void {
        if (this.current.overlay === null) return;
        const previous = this.order[this.index - 1];
        const below = previous === undefined ? undefined : this.slots.get(previous);
        if (below && below.key === this.current.key && below.overlay === null) {
            this.host.history.back();
            return;
        }
        const slot = this.newSlot(this.current.key, null);
        const replaced = this.order[this.index];
        this.order[this.index] = slot;
        if (replaced !== undefined) this.forgetSlot(replaced);
        this.host.history.replaceState(this.stateFor(slot), "", this.host.location.href);
        this.show({ ...this.current, overlay: null, cause: "overlay" });
    }

    /**
     * Keeps a history entry for an open dialog or sheet, so the browser's Back calls [close] in place of leaving the
     * page. Call the returned function when the dialog is gone, however it closed. Dialogs open at once, or one right
     * after another, share the entry, and Back closes the last opened first.
     */
    holdDialog(close: () => void): () => void {
        // A function of its own, so the same [close] twice is still two dialogs.
        const dialog = () => close();
        this.dialogs.push(dialog);
        this.settleDialogsSoon();
        return () => {
            const at = this.dialogs.indexOf(dialog);
            if (at < 0) return;
            this.dialogs.splice(at, 1);
            this.settleDialogsSoon();
        };
    }

    /** Waits until React has drawn, so a dialog that takes another's place does not leave and enter history. */
    private settleDialogsSoon(): void {
        queueMicrotask(() => this.settleDialogs());
    }

    /** Gives the open dialogs their history entry, or leaves it once none is open. */
    private settleDialogs(): void {
        if (!this.started || this.leavingDialogs) return;
        const inEntry = this.current.overlay === DIALOG_OVERLAY;
        if (this.dialogs.length > 0) {
            if (this.current.overlay === null) this.openOverlay(DIALOG_OVERLAY);
        } else if (inEntry) {
            this.leaveDialogs();
        }
    }

    private leaveDialogs(): void {
        this.closeOverlay();
        // Still in the entry: the browser goes back on its own time, and reports it to [onPopState].
        this.leavingDialogs = this.current.overlay === DIALOG_OVERLAY;
    }

    /**
     * The holder [name] of entry [key], made by [create] the first time. The entry owns it and disposes it when the
     * entry leaves the cache or the forward history, so rendering again never makes a second one.
     */
    holder<T extends Disposable>(key: number, name: string, create: () => T): T {
        let entry = this.entries.get(key);
        if (!entry) {
            // Only an entry that left the cache while still shown gets here; it joins the cache again.
            entry = this.createEntry(key, this.current.path, this.current.page, this.current.from);
        }
        const existing = entry.holders.get(name);
        if (existing) return existing as T;
        const made = create();
        entry.holders.set(name, made);
        return made;
    }

    /** True once for the page [key] that a navigation opened: that page's heading takes focus. */
    takeFocus(key: number): boolean {
        if (this.focusFor !== key) return false;
        this.focusFor = null;
        return true;
    }

    /** Lets the heading of the page [key] on screen take focus again, for a page drawn again in place. */
    focusAgain(key: number): void {
        if (this.current.key === key) this.focusFor = key;
    }

    /** The scroll position to show page [key] at once it has drawn, or null to leave the scroll alone. */
    takeScroll(key: number): number | null {
        if (this.scrollFor?.key !== key) return null;
        const y = this.scrollFor.y;
        this.scrollFor = null;
        return y;
    }

    /**
     * The id of the element that the navigation to page [key] named with a #fragment, to show once the page has drawn
     * instead of its top, or null for none. It is taken once.
     */
    takeAnchor(key: number): string | null {
        if (this.anchorFor?.key !== key) return null;
        const id = this.anchorFor.id;
        this.anchorFor = null;
        return id;
    }

    /** How many entries keep holders now; for tests. */
    get cachedEntries(): number {
        return this.entries.size;
    }

    private readonly onPopState = (event: PopStateEvent): void => {
        const left = this.current;
        const expected = this.leavingDialogs;
        this.leavingDialogs = false;
        this.popping = true;
        try {
            this.handlePop(event.state);
            // Back while a dialog is open closes it, and the page under it stays.
            const underDialog = this.current.key === left.key && this.current.overlay === null;
            if (!expected && left.overlay === DIALOG_OVERLAY && underDialog) this.dialogs.at(-1)?.();
        } finally {
            this.popping = false;
        }
        const next = this.afterDialogs;
        this.afterDialogs = null;
        next?.();
        this.settleDialogsSoon();
    };

    private handlePop(state: unknown): void {
        const leaving = this.entries.get(this.current.key);
        if (leaving) leaving.scrollY = this.host.scrollY;
        const address = this.appPath(this.host.location.pathname);
        if (!isEntryState(state)) {
            // An entry the app did not write, such as the one a skip link's #main adds. It becomes an entry of the
            // page it shows, without opening that page again when it is the one already open.
            if (address === this.current.path) {
                const slot = this.newSlot(this.current.key, null);
                this.adoptSlot(slot);
                this.host.history.replaceState(this.stateFor(slot), "", this.host.location.href);
                if (this.current.overlay !== null) this.show({ ...this.current, overlay: null, cause: "pop" });
                return;
            }
            this.enter(this.newId(), address, null, null);
            return;
        }
        if (!this.slots.has(state.slot)) this.slots.set(state.slot, { key: state.bd, overlay: state.overlay ?? null });
        this.adoptSlot(state.slot);
        const overlay = state.overlay ?? null;
        if (state.bd === this.current.key) {
            if (overlay !== this.current.overlay) this.show({ ...this.current, overlay, cause: "pop" });
            return;
        }
        this.enter(state.bd, address, overlay, state.slot);
    }

    /** Shows the entry [key] the browser moved to, with its holders when it still has them. */
    private enter(key: number, address: string | null, overlay: string | null, slot: number | null): void {
        const page = address === null ? null : (this.routes.resolve(address) ?? null);
        const path = page ? this.routes.canonicalPath(page) : (address ?? this.host.location.pathname);
        let entry = this.entries.get(key);
        if (entry) {
            entry.path = path;
            entry.page = page;
            entry.lastSeen = ++this.visits;
        } else {
            entry = this.createEntry(key, path, page, null);
        }
        const ownSlot = slot ?? this.newSlot(key, overlay);
        if (slot === null) this.adoptSlot(ownSlot);
        if (slot === null || (page && path !== address)) {
            // Replaced, never pushed: the browser is in the middle of Back or Forward.
            this.host.history.replaceState(this.stateFor(ownSlot, overlay), "", this.href(path));
        }
        this.focusFor = key;
        this.scrollFor = { key, y: entry.scrollY };
        this.anchorFor = null;
        this.evict();
        this.show({ key, pageKey: entry.pageKey, path, page, overlay, from: entry.from, cause: "pop" });
    }

    private show(next: RouterLocation): void {
        this.current = next;
        for (const listener of [...this.listeners]) listener();
    }

    /** A new entry. Another tab of the page that is open joins that page and its holders. */
    private createEntry(key: number, path: string, page: PageRef | null, from: string | null): Entry {
        const open = this.current && this.entries.get(this.current.key);
        const tabs = tabbedPage(page);
        const samePage = open && tabs !== null && tabs === tabbedPage(open.page) ? open : null;
        const entry: Entry = {
            key,
            pageKey: samePage?.pageKey ?? key,
            path,
            page,
            from,
            holders: samePage?.holders ?? new Map(),
            scrollY: 0,
            lastSeen: ++this.visits,
        };
        this.entries.set(key, entry);
        this.evict(key);
        return entry;
    }

    private newId(): number {
        this.nextId += 1;
        return this.nextId;
    }

    private newSlot(key: number, overlay: string | null): number {
        const slot = this.newId();
        this.slots.set(slot, { key, overlay });
        return slot;
    }

    private stateFor(slot: number, overlay?: string | null): EntryState {
        const known = this.slots.get(slot);
        const name = overlay === undefined ? known?.overlay : overlay;
        return name ? { bd: known?.key ?? 0, slot, overlay: name } : { bd: known?.key ?? 0, slot };
    }

    /** Makes [slot] the current position. A slot from before a reload starts a new known run of history. */
    private adoptSlot(slot: number): void {
        const position = this.order.indexOf(slot);
        if (position >= 0) {
            this.index = position;
            return;
        }
        this.order = [slot];
        this.index = 0;
    }

    /** Drops the entries after the current one, which a push removes from the browser's history. */
    private truncateForward(): void {
        const dropped = this.order.splice(this.index + 1);
        for (const slot of dropped) this.forgetSlot(slot);
    }

    private forgetSlot(slot: number): void {
        const removed = this.slots.get(slot);
        this.slots.delete(slot);
        if (!removed || removed.key === this.current.key) return;
        const stillUsed = this.order.some((other) => this.slots.get(other)?.key === removed.key);
        const entry = this.entries.get(removed.key);
        if (!stillUsed && entry) this.disposeEntry(entry);
    }

    /** Keeps the holders of the most recently shown entries and disposes the rest, never those of [keep]. */
    private evict(keep: number = this.current?.key ?? -1): void {
        while (this.entries.size > MAX_CACHED_ENTRIES) {
            let oldest: Entry | null = null;
            for (const entry of this.entries.values()) {
                if (entry.key === keep || entry.key === this.current?.key) continue;
                if (!oldest || entry.lastSeen < oldest.lastSeen) oldest = entry;
            }
            if (!oldest) return;
            this.disposeEntry(oldest);
        }
    }

    private disposeEntry(entry: Entry): void {
        this.entries.delete(entry.key);
        // Another tab of the same page still needs the holders.
        if ([...this.entries.values()].some((other) => other.holders === entry.holders)) return;
        const holders = [...entry.holders.values()];
        entry.holders.clear();
        for (const holder of holders) {
            try {
                holder.dispose();
            } catch (error) {
                // One holder's failure must not keep the others alive or stop the navigation. It still surfaces.
                queueMicrotask(() => {
                    throw error;
                });
            }
        }
    }

    /** The app path of [pathname], or null when it is outside the site's base path. */
    private appPath(pathname: string): string | null {
        if (this.basePath === "/") return pathname;
        if (pathname === this.basePath.slice(0, -1)) return "/";
        if (!pathname.startsWith(this.basePath)) return null;
        return `/${pathname.slice(this.basePath.length)}`;
    }
}

/** The element id a #fragment names, or null for an empty or malformed one. */
function fragmentId(hash: string): string | null {
    const raw = hash.replace(/^#/, "");
    if (!raw) return null;
    try {
        return decodeURIComponent(raw);
    } catch {
        return null;
    }
}
