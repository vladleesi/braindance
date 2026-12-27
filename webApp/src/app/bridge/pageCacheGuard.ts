// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * Keeps a page from showing an account that is no longer signed in. A page shows the account it started with, in
 * memory, while the browser's signed-in flag is shared by every page of the origin and may change at any time. Two
 * kinds of page can be out of date: a page the browser restores from its back and forward cache, exactly as it was
 * left, and a page that stayed open while the account changed in another tab or window.
 *
 * **A restored page.** Chrome paints the restored page before any of its code runs, so reloading alone leaves the old
 * account on screen until the new document paints. A page that goes into the cache while an account is signed in is
 * therefore hidden as it leaves. When it comes back, it is shown again if the flag still names that account. If the
 * flag is gone or names another account, it stays hidden while the session is dropped from memory, so no request
 * leaves with the old token, and the page is loaded again. A reload leaves no account state behind, which clearing
 * holder by holder could miss, such as an open dialog's text or the router's cached pages.
 *
 * Hiding the page does not decide what is painted first. Chrome shows the last frame it kept, and a style change made
 * in `pagehide` reaches that frame only if one is drawn before the page is frozen, which a probe showed it is not: the
 * old account's page was on screen for about two frames. `accountBroadcast.ts` closes that gap, by sending the pages
 * in the cache a message when the account changes, which makes Chrome load them again. This guard covers the rest:
 * the browsers that restore the page anyway, and a change that sent no message.
 *
 * **An open page.** When the account changes in another tab, the page leaves the same way a restored page does: it is
 * hidden, drops its session and loads again, as a guest or as the new account. Three signals tell it to look, because
 * no one of them is enough. The message of `accountBroadcast.ts` comes first, and is the only one where the browser's
 * storage is blocked. A probe of Chrome with the tabs in separate processes found the message arriving before the flag
 * it announces in about 1 of 40 deliveries, so the page also looks when the browser says another page changed its
 * storage, which is sent only once the change can be read. A tab the browser froze while the change happened hears
 * neither, so the page looks again when it becomes visible or takes focus. A page compares the account it shows with
 * the flag and leaves only when they differ:
 *
 * - A page whose session is not known yet never leaves: it is still starting.
 * - A guest page leaves only when the flag names an account, which it then shows (one account per browser: every tab
 *   follows a sign-in made in another). A flag that is gone, or cannot be read, changes nothing for a guest.
 * - A flag that is gone, or names another account, makes a signed-in page leave.
 * - A flag that cannot be read makes the page leave after a message, which says an account changed and not whether it
 *   was this page's own. The other two signals say nothing, so a page whose storage is blocked is not reloaded each
 *   time it takes focus.
 * - An error while reading either answer makes the page leave.
 * - A page that is already leaving ignores every signal, so one change is one reload.
 *
 * A fourth signal comes from Kotlin and not from the browser: the session manager tells the page, synchronously and
 * before it publishes anything, that its account was replaced under it. That is a refresh the cookie answered for
 * another account, a flag that named another account when the page was about to refresh, sign in, or sign out, and a
 * command refused for that reason. The page leaves at once unless the flag, read back, still names the account that was
 * replaced: a page whose storage cannot be written must not be reloaded in a loop, so it stays signed out instead.
 *
 * The page that made the change never hears its own message, and its account already matches the flag it wrote. Text
 * typed on a page that leaves is not kept: it belongs to the account that ended, and must not reach the next one.
 *
 * A reload that is pending is cancelled when the page moves through its history, which is what the Security page does
 * when its session ends: it leaves by going back. A page that is leaving therefore loads again when it is traversed,
 * and only then.
 *
 * A guest page, a page whose session is not known yet, and a browser whose storage is blocked are never hidden on the
 * way into the cache, so Back stays instant. A guest page the browser restores may therefore paint for a moment before
 * it loads again, which shows no account. A browser that sends no `pageshow` after it kept the page,
 * which WebKit may do when a tab or app is switched, would leave the page hidden. The same check therefore runs when
 * the page becomes visible or takes focus while the guard has it hidden. Nothing leaves the page hidden for good. A
 * page whose account is still signed in is shown on any show or resume. A page the guard hid fails closed: when its
 * account is gone, or cannot be read or compared, it stays hidden, whatever goes wrong while dropping the session or
 * reloading, until the reload replaces it or {@link RELOAD_GRACE_MS} pass.
 *
 * This is security code. Kotlin owns the session and the signed-in flag and only answers questions about them
 * (`PageCacheAccess`), and this module decides and hides. Change it only with its tests.
 */

/** What the browser's signed-in flag holds. A flag that cannot be read is not the same as one that is gone. */
export type StoredAccount = { kind: "none" } | { kind: "user"; userId: string } | { kind: "unreadable" };

/** The page's life in the back and forward cache, and its visibility. */
export interface PageCache {
    /**
     * Tells [handlers] when the page is hidden and shown, each with whether the page goes to or comes from the cache,
     * and when it becomes visible or takes focus again, which a browser that sends no `pageshow` after it kept the page
     * may be the only sign of. Also when another page of this origin changed the browser's storage, which may be the
     * signed-in flag, and when this page moved through its history without leaving the document. The last two carry
     * nothing. Returns what stops listening.
     */
    listen(handlers: {
        onHide: (persisted: boolean) => void;
        onShow: (persisted: boolean) => void;
        onResume: () => void;
        onStorageChange: () => void;
        onTraverse: () => void;
    }): () => void;
    /** Hides or shows everything on the page. */
    setHidden(hidden: boolean): void;
    /** Runs [action] once after [delayMs]. */
    later(delayMs: number, action: () => void): void;
}

export interface PageCacheGuardDeps {
    /** The signed-in account's ID, or null for a guest or a session that is not known yet. */
    signedInUserId: () => string | null;
    /** Whether the session has been read, so a page with no account is a guest and not one that is still starting. */
    sessionKnown: () => boolean;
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
            onStorageChange: () => this.recheck(),
            onTraverse: () => this.reloadAgain(),
        });
        return () => {
            stop();
            this.reveal();
        };
    }

    /**
     * Another page of this origin said that an account changed. This page leaves if the flag no longer names the
     * account it shows. The message says only that something changed, so a flag that cannot be read counts as changed.
     */
    accountChanged() {
        this.leaveIf(() => this.openAccountIsGone(true));
    }

    /**
     * Kotlin says this page's account was replaced under it, before the new state is published. The page leaves and
     * loads again as the account the browser now holds, unless the flag still names the replaced account, which means
     * the flag cannot be corrected and a reload would only come back here.
     */
    accountReplaced() {
        this.leaveIf(() => {
            const shown = this.deps.signedInUserId();
            const stored = this.deps.storedAccount();
            if (stored.kind === "user") return stored.userId !== shown;
            return shown !== null;
        });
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
     * leave it hidden, so a page the guard hid is checked here the same way. A page that stayed open is looked at too,
     * because a tab the browser froze meanwhile heard no message. A reload already on its way is left alone.
     */
    private pageResumed() {
        if (this.reloadPending) return;
        if (this.hidden) this.check();
        else this.recheck();
    }

    /** The browser's storage changed in another page, which may be the flag. Nothing says what changed. */
    private recheck() {
        this.leaveIf(() => this.openAccountIsGone(false));
    }

    /**
     * Fails closed: an error while reading the session or the flag counts as the account being gone. A page that is
     * already leaving is not asked again, so a message, a storage change and a resume for one change are one reload.
     */
    private leaveIf(gone: () => boolean) {
        if (this.reloadPending) return;
        let isGone: boolean;
        try {
            isGone = gone();
        } catch (error) {
            this.deps.note?.("A page that was open could not be checked", error);
            isGone = true;
        }
        if (isGone) this.leave();
    }

    /**
     * Whether the flag no longer names the account an open page shows. A page that shows none has nothing to protect.
     * [signalled] is whether a message said that an account changed, which makes a flag that cannot be read a change.
     */
    private openAccountIsGone(signalled: boolean): boolean {
        const shown = this.deps.signedInUserId();
        if (shown === null) return this.guestFollowsAccount();
        const stored = this.deps.storedAccount();
        switch (stored.kind) {
            case "unreadable":
                return signalled;
            case "user":
                return stored.userId !== shown;
            default:
                return true;
        }
    }

    /** The page moved through its history. That cancels a reload under way, so a page that is leaving asks again. */
    private reloadAgain() {
        if (this.reloadPending) this.attempt("A page that was leaving could not be loaded again", this.deps.reload);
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
        if (shown === null) return this.guestFollowsAccount();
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

    /**
     * A guest page whose session is known follows a sign-in made in another tab: the flag names an account that this
     * page does not show. A page still starting, and a flag that is gone or cannot be read, change nothing.
     */
    private guestFollowsAccount(): boolean {
        if (!this.deps.sessionKnown()) return false;
        return this.deps.storedAccount().kind === "user";
    }

    private reveal() {
        if (!this.hidden) return;
        this.hidden = false;
        this.deps.pageCache.setHidden(false);
    }
}
