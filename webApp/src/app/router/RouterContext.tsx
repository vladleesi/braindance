// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { createContext, type ReactNode, useContext, useEffect, useRef, useSyncExternalStore } from "react";
import type { Disposable, Router, RouterLocation } from "./router";

const RouterContext = createContext<Router | null>(null);
const EntryContext = createContext<number | null>(null);

export function RouterProvider({ router, children }: { router: Router; children: ReactNode }) {
    return <RouterContext.Provider value={router}>{children}</RouterContext.Provider>;
}

/** Marks what is rendered for one history entry, so its holders belong to that entry. */
export function EntryProvider({ entryKey, children }: { entryKey: number; children: ReactNode }) {
    return <EntryContext.Provider value={entryKey}>{children}</EntryContext.Provider>;
}

export function useRouter(): Router {
    const router = useContext(RouterContext);
    if (!router) throw new Error("useRouter needs a RouterProvider");
    return router;
}

/** Where the app is, kept current across navigations, Back, and Forward. */
export function useLocation(): RouterLocation {
    const router = useRouter();
    return useSyncExternalStore(router.subscribe, router.getLocation, router.getLocation);
}

export function useEntryKey(): number {
    const key = useContext(EntryContext);
    if (key === null) throw new Error("useEntryKey needs an EntryProvider");
    return key;
}

/**
 * The page's holder [name], made by [create] once per history entry and disposed by the router when the entry leaves
 * its cache. Back to the entry returns the same holder with its loaded state, so nothing loads again.
 */
export function usePageHolder<T extends Disposable>(name: string, create: () => T): T {
    const router = useRouter();
    const key = useEntryKey();
    return router.holder(key, name, create);
}

/** The overlay open over this page, such as the media viewer, with ways to open and close it through history. */
export function useOverlay(): { overlay: string | null; open: (name: string) => void; close: () => void } {
    const router = useRouter();
    const { overlay } = useLocation();
    return { overlay, open: (name) => router.openOverlay(name), close: () => router.closeOverlay() };
}

/** Makes the browser's Back call [onClose] while the calling dialog or sheet is on screen, in place of leaving the page. */
export function useCloseOnBack(onClose: () => void): void {
    const router = useRouter();
    const close = useRef(onClose);
    close.current = onClose;
    useEffect(() => router.holdDialog(() => close.current()), [router]);
}
