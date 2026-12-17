// SPDX-License-Identifier: MPL-2.0

/**
 * Keeps a page the browser restores from its back and forward cache from showing an account that is no longer signed
 * in. A restored page is exactly as it was left, including the account's library and details in memory, while the
 * browser's signed-in flag may have changed since, such as by signing out on another page and pressing Back.
 *
 * Chrome paints the restored page before any of its code runs, so reloading alone leaves the old account on screen
 * until the new document paints. A page that goes into the cache while an account is signed in is therefore hidden as
 * it leaves. When it comes back, it is shown again if the flag still names that account. If the flag is gone or names
 * another account, it stays hidden while the session is dropped from memory, so no request leaves with the old token,
 * and the page is loaded again. A reload leaves no account state behind, which clearing holder by holder could miss.
 *
 * A guest page, a page whose session is not known yet, and a browser whose storage is blocked are never hidden or
 * reloaded, so Back stays instant. A browser that sends no `pageshow` after it kept the page, which WebKit may do when
 * a tab or app is switched, would leave the page hidden. The same check therefore runs when the page becomes visible or
 * takes focus while the guard has it hidden. Nothing leaves the page hidden for good. A page whose account is still
 * signed in is shown on any show or resume. A page the guard hid fails closed: when its account is gone, or cannot be
 * read or compared, it stays hidden, whatever goes wrong while dropping the session or reloading, until the reload
 * replaces it or {@link RELOAD_GRACE_MS} pass.
 *
 * This is security code. Kotlin owns the session and the signed-in flag and only answers questions about them
 * (`PageCacheAccess`); this module decides and hides. Change it only with its tests.
 */

/** What the browser's signed-in flag holds. A flag that cannot be read is not the same as one that is gone. */
export type StoredAccount = { kind: "none" } | { kind: "user"; userId: string } | { kind: "unreadable" };

/** The page's life in the back and forward cache, and its visibility. */
export interface PageCache {
    /**
     * Tells [handlers] when the page is hidden and shown, each with whether the page goes to or comes from the cache,
     * and when it becomes visible or takes focus again, which a browser that sends no `pageshow` after it kept the page
     * may be the only sign of. Returns what stops listening.
     */
    listen(handlers: {
        onHide: (persisted: boolean) => void;
        onShow: (persisted: boolean) => void;
        onResume: () => void;
    }): () => void;
    /** Hides or shows everything on the page. */
    setHidden(hidden: boolean): void;
    /** Runs [action] once after [delayMs]. */
    later(delayMs: number, action: () => void): void;
}

export interface PageCacheGuardDeps {
    /** The signed-in account's ID, or null for a guest or a session that is not known yet. */
    signedInUserId: () => string | null;
    /** What the browser's flag says. May throw. */
    storedAccount: () => StoredAccount;
    /** Forgets the session in memory only. May throw. */
    dropSession: () => void;
    /** Loads the page again from the server. May throw. */
    reload: () => void;
    pageCache: PageCache;
    /** Where a failure is noted, with the class of the error and never its message. */
    note?: (what: string, error: unknown) => void;
}

/** The page is shown again after this long even if its reload never came, so it never stays blank for good. */
export const RELOAD_GRACE_MS = 10_000;

export class PageCacheGuard {
    private hidden = false;

    /** The page's account is gone and the page was told to load again. Nothing checks it a second time meanwhile. */
    private reloadPending = false;

    constructor(private readonly deps: PageCacheGuardDeps) {}

    /** Starts watching the page. Returns what stops it, and shows the page if it was left hidden. */
    start(): () => void {
        const stop = this.deps.pageCache.listen({
            onHide: (persisted) => this.pageHidden(persisted),
            onShow: (persisted) => this.pageShown(persisted),
            onResume: () => this.pageResumed(),
        });
        return () => {
            stop();
            this.reveal();
        };
    }

    private pageHidden(persisted: boolean) {
        if (!persisted || this.deps.signedInUserId() === null) return;
        this.hidden = true;
        this.deps.pageCache.setHidden(true);
    }

    private pageShown(persisted: boolean) {
        if (persisted && !this.reloadPending) {
            this.check();
        } else if (!persisted) {
            this.reveal();
        }
    }

    /**
     * The page is visible or focused again. A browser that kept the page without sending a `pageshow` afterwards would
     * leave it hidden, so a page the guard hid is checked here the same way. A reload already on its way is left alone.
     */
    private pageResumed() {
        if (this.hidden && !this.reloadPending) this.check();
    }

    /**
     * Fails closed: a page the guard hid, whose account cannot be read or compared, is treated as gone. A page the
     * guard did not hide has nothing to protect, so an error there changes nothing.
     */
    private check() {
        let gone: boolean;
        try {
            gone = this.accountIsGone();
        } catch (error) {
            this.deps.note?.("A page restored from the cache could not be checked", error);
            gone = this.hidden;
        }
        if (gone) this.leave();
        else this.reveal();
    }

    /**
     * Fails closed: the page stays hidden whatever goes wrong, and the reload is tried even when dropping the session
     * failed. Only the time limit shows the page again, and only because a page that never reloads must not stay blank.
     */
    private leave() {
        this.reloadPending = true;
        this.hidden = true;
        this.deps.pageCache.setHidden(true);
        this.attempt("The session of a page restored from the cache could not be dropped", this.deps.dropSession);
        this.attempt("A page restored from the cache could not be loaded again", this.deps.reload);
        this.deps.pageCache.later(RELOAD_GRACE_MS, () => {
            this.reloadPending = false;
            this.reveal();
        });
    }

    private attempt(failure: string, step: () => void) {
        try {
            step();
        } catch (error) {
            this.deps.note?.(failure, error);
        }
    }

    private accountIsGone(): boolean {
        const shown = this.deps.signedInUserId();
        if (shown === null) return false;
        const stored = this.deps.storedAccount();
        switch (stored.kind) {
            case "unreadable":
                return false;
            case "user":
                return stored.userId !== shown;
            default:
                return true;
        }
    }

    private reveal() {
        if (!this.hidden) return;
        this.hidden = false;
        this.deps.pageCache.setHidden(false);
    }
}
