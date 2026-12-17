// SPDX-License-Identifier: MPL-2.0

import { beforeEach, describe, expect, it } from "vitest";
import { type PageCache, PageCacheGuard, type StoredAccount } from "../bridge/pageCacheGuard";

/** The browser's back and forward cache and the page's visibility, which the tests drive by hand. */
class FakePageCache implements PageCache {
    hidden = false;
    changes = 0;
    private hideListeners: Array<(persisted: boolean) => void> = [];
    private showListeners: Array<(persisted: boolean) => void> = [];
    private resumeListeners: Array<() => void> = [];
    private delayed: Array<() => void> = [];

    get listening() {
        return this.hideListeners.length + this.showListeners.length + this.resumeListeners.length;
    }

    listen(handlers: Parameters<PageCache["listen"]>[0]) {
        this.hideListeners.push(handlers.onHide);
        this.showListeners.push(handlers.onShow);
        this.resumeListeners.push(handlers.onResume);
        return () => {
            this.hideListeners = this.hideListeners.filter((it) => it !== handlers.onHide);
            this.showListeners = this.showListeners.filter((it) => it !== handlers.onShow);
            this.resumeListeners = this.resumeListeners.filter((it) => it !== handlers.onResume);
        };
    }

    setHidden(hidden: boolean) {
        this.hidden = hidden;
        this.changes += 1;
    }

    later(_delayMs: number, action: () => void) {
        this.delayed.push(action);
    }

    leave(persisted: boolean) {
        for (const listener of [...this.hideListeners]) listener(persisted);
    }

    come(persisted: boolean) {
        for (const listener of [...this.showListeners]) listener(persisted);
    }

    resume() {
        for (const listener of [...this.resumeListeners]) listener();
    }

    timePasses() {
        const due = this.delayed;
        this.delayed = [];
        for (const action of due) action();
    }
}

const none: StoredAccount = { kind: "none" };
const user = (userId: string): StoredAccount => ({ kind: "user", userId });
const unreadable: StoredAccount = { kind: "unreadable" };

describe("The page cache guard", () => {
    let steps: string[];
    let cache: FakePageCache;

    beforeEach(() => {
        steps = [];
        cache = new FakePageCache();
    });

    function guard(
        account: string | null,
        stored: StoredAccount | (() => StoredAccount),
        overrides: { dropSession?: () => void; reload?: () => void } = {},
    ) {
        return new PageCacheGuard({
            signedInUserId: () => account,
            storedAccount: typeof stored === "function" ? stored : () => stored,
            dropSession: overrides.dropSession ?? (() => steps.push(`drop (hidden=${cache.hidden})`)),
            reload: overrides.reload ?? (() => steps.push(`reload (hidden=${cache.hidden})`)),
            pageCache: cache,
        }).start();
    }

    it("hides a page going into the cache only when an account is signed in and the page is kept", () => {
        guard("ann", user("ann"));
        cache.leave(false);
        expect(cache.hidden, "a page that is not kept is left alone").toBe(false);
        cache.leave(true);
        expect(cache.hidden, "a kept page of a signed-in account is hidden as it leaves").toBe(true);
    });

    it("never hides or touches a guest or an unknown page, whatever the flag says", () => {
        // Kotlin answers null for both: nobody signed in, and a session that is not known yet.
        guard(null, user("bob"));
        cache.leave(true);
        cache.come(true);
        cache.resume();
        expect(cache.changes, "the page is never hidden or shown by the guard").toBe(0);
        expect(steps, "nothing is dropped or reloaded").toEqual([]);
    });

    it("shows the same page again when the flag still names its account", () => {
        guard("ann", user("ann"));
        cache.leave(true);
        cache.come(true);
        expect(cache.hidden).toBe(false);
        expect(steps, "Back stays instant").toEqual([]);
    });

    it("shows a page whose storage is blocked again too", () => {
        guard("ann", unreadable);
        cache.leave(true);
        cache.come(true);
        expect(cache.hidden).toBe(false);
        expect(steps).toEqual([]);
    });

    it("keeps a page whose account is gone hidden until the reload replaces it", () => {
        guard("ann", none);
        cache.leave(true);
        cache.come(true);
        expect(cache.hidden, "the page is not shown again by the guard").toBe(true);
        expect(steps.filter((step) => step.startsWith("reload"))).toHaveLength(1);
        cache.leave(false);
        cache.come(true);
        expect(cache.hidden).toBe(true);
    });

    it("hides and reloads a page whose flag names another account", () => {
        guard("ann", user("bob"));
        cache.leave(true);
        cache.come(true);
        expect(cache.hidden).toBe(true);
        expect(steps).toHaveLength(2);
    });

    it("drops the session from memory before the page is loaded again, and while it is hidden", () => {
        guard("ann", none);
        cache.leave(true);
        cache.come(true);
        expect(steps).toEqual(["drop (hidden=true)", "reload (hidden=true)"]);
    });

    it("never leaves a page hidden that is shown without being restored", () => {
        guard("ann", user("ann"));
        cache.leave(true);
        cache.come(false);
        expect(cache.hidden, "a pageshow that is not from the cache shows the page").toBe(false);
    });

    it("still loads the page again and keeps it hidden when the session cannot be dropped", () => {
        guard("ann", none, {
            dropSession: () => {
                throw new Error("an end listener failed");
            },
        });
        cache.leave(true);
        cache.come(true);
        expect(cache.hidden, "a page whose account is gone stays hidden when dropping its session fails").toBe(true);
        expect(steps, "the reload is tried all the same").toEqual(["reload (hidden=true)"]);
    });

    it("leaves the time limit to show the page when the reload fails", () => {
        guard("ann", none, {
            reload: () => {
                throw new Error("the page cannot be loaded again");
            },
        });
        cache.leave(true);
        cache.come(true);
        expect(cache.hidden, "the page stays hidden when the reload fails").toBe(true);
        expect(steps).toEqual(["drop (hidden=true)"]);
        cache.timePasses();
        expect(cache.hidden, "the time limit shows it, so it does not stay blank").toBe(false);
    });

    it("fails closed on an error while reading the flag of a page the guard hid", () => {
        guard("ann", () => {
            throw new Error("storage went away");
        });
        cache.leave(true);
        cache.come(true);
        expect(cache.hidden, "a page that cannot be verified stays hidden").toBe(true);
        expect(steps, "and takes the account-gone path").toEqual(["drop (hidden=true)", "reload (hidden=true)"]);
        cache.timePasses();
        expect(cache.hidden, "only the time limit shows it, so it does not stay blank").toBe(false);
    });

    it("fails closed on an error while reading the session of a page the guard hid", () => {
        let broken = false;
        new PageCacheGuard({
            signedInUserId: () => {
                if (broken) throw new Error("the session cannot be read");
                return "ann";
            },
            storedAccount: () => user("ann"),
            dropSession: () => steps.push("drop"),
            reload: () => steps.push("reload"),
            pageCache: cache,
        }).start();
        cache.leave(true);
        broken = true;
        cache.come(true);
        expect(cache.hidden, "a page whose session cannot be read stays hidden").toBe(true);
        expect(steps).toEqual(["drop", "reload"]);
    });

    it("fails closed when a hidden page becomes visible and the check fails", () => {
        guard("ann", () => {
            throw new Error("storage went away");
        });
        cache.leave(true);
        cache.resume();
        expect(cache.hidden).toBe(true);
        expect(steps).toEqual(["drop (hidden=true)", "reload (hidden=true)"]);
    });

    it("leaves alone a page the guard did not hide when a check fails", () => {
        new PageCacheGuard({
            signedInUserId: () => {
                throw new Error("the session cannot be read");
            },
            storedAccount: () => {
                throw new Error("no flag");
            },
            dropSession: () => steps.push("drop"),
            reload: () => steps.push("reload"),
            pageCache: cache,
        }).start();
        cache.come(true);
        cache.resume();
        expect(cache.changes, "a page that was never hidden is neither hidden nor shown by the guard").toBe(0);
        expect(steps, "and is neither dropped nor reloaded").toEqual([]);
    });

    it("shows a hidden page that got no pageshow when it becomes visible and its account matches", () => {
        guard("ann", user("ann"));
        cache.leave(true);
        expect(cache.hidden).toBe(true);
        cache.resume();
        expect(cache.hidden, "a browser that sent no pageshow must not leave the page blank").toBe(false);
        expect(steps).toEqual([]);
    });

    it("loads a hidden page that got no pageshow again when it becomes visible and its account is gone", () => {
        guard("ann", none);
        cache.leave(true);
        cache.resume();
        expect(cache.hidden).toBe(true);
        expect(steps).toEqual(["drop (hidden=true)", "reload (hidden=true)"]);
    });

    it("does not start a reload again that is already pending when the page becomes visible", () => {
        guard("ann", none);
        cache.leave(true);
        cache.come(true);
        cache.resume();
        cache.resume();
        cache.come(true);
        expect(steps, "one drop and one reload in all").toHaveLength(2);
        expect(cache.hidden).toBe(true);
    });

    it("leaves a page the guard did not hide alone when it becomes visible", () => {
        guard("ann", none);
        cache.resume();
        expect(cache.changes).toBe(0);
        expect(steps, "a page that was never hidden is not checked here").toEqual([]);
    });

    it("shows a page after a while when the reload never replaces it", () => {
        guard("ann", none);
        cache.leave(true);
        cache.come(true);
        expect(cache.hidden).toBe(true);
        cache.timePasses();
        expect(cache.hidden, "the page was shown again when the reload did not come").toBe(false);
    });

    it("shows a page it hid and stops every listener when it is stopped", () => {
        const stop = guard("ann", user("ann"));
        cache.leave(true);
        stop();
        expect(cache.hidden).toBe(false);
        expect(cache.listening, "no listener of any kind is left").toBe(0);
    });
});
