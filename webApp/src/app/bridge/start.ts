// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type BraindanceWeb, StoredAccountKind, startBraindance, WebConfig } from "braindance";
import { type AccountChannel, browserAccountChannel, watchAccount } from "./accountBroadcast";
import { browserPageCache } from "./browserPageCache";
import { type PageCache, PageCacheGuard, type StoredAccount } from "./pageCacheGuard";
import { pagePreferences } from "./preferences";

const started = Symbol.for("braindance.web");

/** The settings the build gives the app. Kotlin checks them and refuses to start with invalid ones. */
export function buildConfig(): WebConfig {
    const env = import.meta.env;
    return new WebConfig(
        env.VITE_API_BASE_URL ?? "",
        env.VITE_WEB_ORIGIN ?? "",
        env.VITE_STAGING === "true",
        env.VITE_APP_VERSION ?? "",
        env.VITE_SOURCE_COMMIT ? env.VITE_SOURCE_COMMIT : null,
        env.DEV,
    );
}

/**
 * Starts the Kotlin app once per page. Its graph keeps page-wide singletons, so a second start would share the first
 * one's HTTP client. The development server can run this module again after an edit, so the started app is kept on
 * the page itself rather than in this module.
 */
export function startOnce(config: () => WebConfig = buildConfig): BraindanceWeb {
    const page = globalThis as unknown as Record<symbol, BraindanceWeb | undefined>;
    const existing = page[started];
    if (existing) return existing;
    const app = startBraindance(config());
    page[started] = app;
    // The same moment as the start itself, so a page that is hidden at once is already watched.
    const guard = guardPageCache(app.pageCache);
    // The other pages of this origin are told when this page's account changes. A page in the browser's cache loads
    // again when Back brings it back, and an open page leaves when the account it shows is no longer the signed-in one.
    watchAccountOf(
        app,
        browserAccountChannel(() => guard.accountChanged()),
    );
    // Reads the stored look now, so it is ready when the first page draws, and removes what nothing reads any more.
    pagePreferences();
    return app;
}

/**
 * Tells the other pages of this origin when this page's account changes, once its session is known. The page's account
 * is what Kotlin says the signed-in flag holds, the same answer the guard below reads, and the session is settled when
 * it is no longer being resolved. The channel is a parameter so that a test can hear what is posted.
 */
export function watchAccountOf(
    app: Pick<BraindanceWeb, "pageCache" | "session">,
    channel: AccountChannel | null = browserAccountChannel(),
): () => void {
    return watchAccount({
        accountId: () => app.pageCache.signedInUserId() ?? null,
        settled: () => !app.session.state.get().resolving,
        onSessionChange: (listener) => app.session.state.subscribe(listener),
        channel,
    });
}

/** What starting the guard gives back: the way to stop it, and the way for the channel to say an account changed. */
export interface StartedGuard {
    stop: () => void;
    accountChanged: () => void;
}

/**
 * Hides a page whose account is gone, and loads it again. That is a page the browser restores from its back and forward
 * cache, and a page that stayed open while the account changed in another tab. Kotlin answers what the session and the
 * browser's signed-in flag say, and drops the session from memory. The guard decides. It starts once per page, with the
 * app, and so does not start twice when the development server runs this module again. The browser's cache and its
 * reload are parameters so that a test can run this wiring, the part that turns Kotlin's answers into the guard's,
 * against a page cache it controls.
 */
export function guardPageCache(
    access: BraindanceWeb["pageCache"],
    browser: { pageCache: PageCache; reload: () => void } = {
        pageCache: browserPageCache,
        reload: () => window.location.reload(),
    },
): StartedGuard {
    const guard = new PageCacheGuard({
        signedInUserId: () => access.signedInUserId() ?? null,
        sessionKnown: () => access.sessionKnown(),
        storedAccount: () => toStoredAccount(access.storedAccount()),
        dropSession: () => access.dropSession(),
        reload: browser.reload,
        pageCache: browser.pageCache,
        note: (what, error) => {
            // The class of the error, never its message, which may carry what the person typed.
            if (import.meta.env.DEV) console.warn(what, error instanceof Error ? error.name : "unknown");
        },
    });
    // Kotlin tells the guard when this page's account was replaced under it, before the new state is published.
    const stopListening = access.onAccountReplaced(() => guard.accountReplaced());
    const stop = guard.start();
    return {
        stop: () => {
            stopListening();
            stop();
        },
        accountChanged: () => guard.accountChanged(),
    };
}

/** What Kotlin says the flag holds, as the guard reads it. Anything but a user or an unreadable flag counts as gone. */
export function toStoredAccount(stored: { kind: StoredAccountKind; userId: string | null | undefined }): StoredAccount {
    switch (stored.kind) {
        case StoredAccountKind.User:
            // A flag that names no account matches no account, so a page that shows one is treated as gone.
            return { kind: "user", userId: stored.userId ?? "" };
        case StoredAccountKind.Unreadable:
            return { kind: "unreadable" };
        default:
            return { kind: "none" };
    }
}
