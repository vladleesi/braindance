// SPDX-License-Identifier: MPL-2.0

import { type BraindanceWeb, StoredAccountKind, startBraindance, WebConfig } from "braindance";
import { browserPageCache } from "./browserPageCache";
import { PageCacheGuard, type StoredAccount } from "./pageCacheGuard";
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
    guardPageCache(app);
    // Reads the stored look now, so it is ready when the first page draws, and removes what nothing reads any more.
    pagePreferences();
    return app;
}

/**
 * Hides a page the browser restores from its back and forward cache when its account is gone, and loads it again. Kotlin
 * answers what the session and the browser's signed-in flag say, and drops the session from memory. The guard decides.
 * It starts once per page, with the app, and so does not start twice when the development server runs this module again.
 */
function guardPageCache(app: BraindanceWeb): void {
    new PageCacheGuard({
        signedInUserId: () => app.pageCache.signedInUserId() ?? null,
        storedAccount: () => toStoredAccount(app.pageCache.storedAccount()),
        dropSession: () => app.pageCache.dropSession(),
        reload: () => window.location.reload(),
        pageCache: browserPageCache,
        note: (what, error) => {
            // The class of the error, never its message, which may carry what the person typed.
            if (import.meta.env.DEV) console.warn(what, error instanceof Error ? error.name : "unknown");
        },
    }).start();
}

function toStoredAccount(stored: { kind: StoredAccountKind; userId: string | null | undefined }): StoredAccount {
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
