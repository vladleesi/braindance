// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { beforeEach, describe, expect, it } from "vitest";
import { PageCacheGuard, type StoredAccount } from "../bridge/pageCacheGuard";
import { FakePageCache } from "../testing/fakePageCache";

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
        overrides: { dropSession?: () => void; reload?: () => void; known?: boolean } = {},
    ) {
        return new PageCacheGuard({
            signedInUserId: () => account,
            sessionKnown: () => overrides.known ?? true,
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

    it("never hides or touches a page whose session is not known yet, whatever the flag says", () => {
        guard(null, user("bob"), { known: false });
        cache.leave(true);
        cache.come(true);
        cache.resume();
        expect(cache.changes, "the page is never hidden or shown by the guard").toBe(0);
        expect(steps, "nothing is dropped or reloaded").toEqual([]);
    });

    it("never hides a guest page on the way into the cache, so Back stays instant", () => {
        guard(null, none);
        cache.leave(true);
        cache.come(true);
        expect(cache.changes).toBe(0);
        expect(steps).toEqual([]);
    });

    it("loads a restored guest page again when the flag names an account, which it then shows", () => {
        // A guest page is not hidden on its way in, so the guard has nothing to hide, and the page loads again.
        guard(null, user("bob"));
        cache.leave(true);
        cache.come(true);
        expect(steps).toEqual(["drop (hidden=true)", "reload (hidden=true)"]);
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
            sessionKnown: () => true,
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

    it("leaves alone a page the guard did not hide when a check of a restored page fails", () => {
        new PageCacheGuard({
            signedInUserId: () => {
                throw new Error("the session cannot be read");
            },
            sessionKnown: () => true,
            storedAccount: () => {
                throw new Error("no flag");
            },
            dropSession: () => steps.push("drop"),
            reload: () => steps.push("reload"),
            pageCache: cache,
        }).start();
        cache.come(true);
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

    it("leaves a page the guard did not hide alone when it becomes visible and its account is still the flag's", () => {
        guard("ann", user("ann"));
        cache.resume();
        expect(cache.changes).toBe(0);
        expect(steps, "a page whose account the flag still names is not touched").toEqual([]);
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

/** A page that stays open while the account changes in another tab. Kotlin drops the session, so the page shows none. */
describe("The page cache guard for a page that stays open", () => {
    let steps: string[];
    let notes: unknown[];
    let cache: FakePageCache;
    let shown: string | null;
    let flag: StoredAccount | (() => StoredAccount);
    let stopGuard: () => void;

    beforeEach(() => {
        steps = [];
        notes = [];
        cache = new FakePageCache();
    });

    function page(
        account: string | null,
        stored: StoredAccount | (() => StoredAccount),
        options: { dropFails?: boolean; known?: boolean } = {},
    ) {
        shown = account;
        flag = stored;
        const guard = new PageCacheGuard({
            signedInUserId: () => shown,
            sessionKnown: () => options.known ?? true,
            storedAccount: () => (typeof flag === "function" ? flag() : flag),
            dropSession: () => {
                steps.push(`drop (hidden=${cache.hidden})`);
                if (options.dropFails) throw new Error("an end listener failed");
                shown = null;
            },
            reload: () => steps.push(`reload (hidden=${cache.hidden})`),
            pageCache: cache,
            note: (_what, error) => notes.push(error),
        });
        stopGuard = guard.start();
        return guard;
    }

    const reloads = () => steps.filter((step) => step.startsWith("reload")).length;

    it("hides the page, then drops the session, then loads it again, when a message finds the flag gone", () => {
        const guard = page("ann", none);
        guard.accountChanged();
        expect(steps, "in this order, and all while the page is hidden").toEqual([
            "drop (hidden=true)",
            "reload (hidden=true)",
        ]);
        expect(cache.hidden, "the page stays hidden until the reload replaces it").toBe(true);
    });

    it("leaves when a message finds the flag naming another account", () => {
        const guard = page("ann", user("bob"));
        guard.accountChanged();
        expect(steps).toEqual(["drop (hidden=true)", "reload (hidden=true)"]);
        expect(cache.hidden).toBe(true);
    });

    it("does nothing when a message finds the flag still naming the page's account", () => {
        const guard = page("ann", user("ann"));
        guard.accountChanged();
        expect(cache.changes, "the page is never hidden or shown").toBe(0);
        expect(steps).toEqual([]);
    });

    it("never leaves a page whose session is not known yet, whatever the flag names, on any signal", () => {
        const guard = page(null, user("bob"), { known: false });
        guard.accountChanged();
        cache.storageChanges();
        cache.resume();
        expect(cache.changes).toBe(0);
        expect(steps).toEqual([]);
    });

    it("makes a guest page follow a sign-in made in another tab, on every signal", () => {
        // One account per browser (D24): a guest page that stays open shows the account the browser holds.
        for (const signal of ["message", "storage", "resume"] as const) {
            steps = [];
            cache = new FakePageCache();
            const guard = page(null, user("bob"));
            if (signal === "message") guard.accountChanged();
            else if (signal === "storage") cache.storageChanges();
            else cache.resume();
            expect(steps, signal).toEqual(["drop (hidden=true)", "reload (hidden=true)"]);
        }
    });

    it("leaves a guest page alone when the flag is gone or cannot be read", () => {
        for (const stored of [none, unreadable]) {
            steps = [];
            cache = new FakePageCache();
            const guard = page(null, stored);
            guard.accountChanged();
            cache.storageChanges();
            cache.resume();
            expect(steps).toEqual([]);
            expect(cache.changes).toBe(0);
        }
    });

    it("leaves after a message when the flag cannot be read, because the message says an account changed", () => {
        const guard = page("ann", unreadable);
        guard.accountChanged();
        expect(steps).toEqual(["drop (hidden=true)", "reload (hidden=true)"]);
    });

    it("does nothing when the flag cannot be read and only the storage changed or the page became visible", () => {
        page("ann", unreadable);
        cache.storageChanges();
        cache.resume();
        expect(cache.changes, "a page whose storage is blocked is not reloaded on every focus").toBe(0);
        expect(steps).toEqual([]);
    });

    it("leaves when the storage changed and the flag is gone, and when it names another account", () => {
        page("ann", none);
        cache.storageChanges();
        expect(steps).toEqual(["drop (hidden=true)", "reload (hidden=true)"]);

        steps = [];
        page("ann", user("bob"));
        cache.storageChanges();
        expect(reloads()).toBe(1);
    });

    it("does nothing when the storage changed and the flag still names the page's account", () => {
        page("ann", user("ann"));
        cache.storageChanges();
        expect(cache.changes).toBe(0);
        expect(steps).toEqual([]);
    });

    it("looks again when the page becomes visible while open, and leaves only when the flag differs", () => {
        page("ann", user("bob"));
        cache.resume();
        expect(steps).toEqual(["drop (hidden=true)", "reload (hidden=true)"]);

        steps = [];
        cache = new FakePageCache();
        page("ann", user("ann"));
        cache.resume();
        expect(cache.changes).toBe(0);
        expect(steps).toEqual([]);
    });

    it("fails closed when the flag cannot be read at all, and notes the error", () => {
        const failure = new Error("storage went away");
        const guard = page("ann", () => {
            throw failure;
        });
        guard.accountChanged();
        expect(steps).toEqual(["drop (hidden=true)", "reload (hidden=true)"]);
        expect(notes).toEqual([failure]);
    });

    it("fails closed on a storage change or a resume that cannot be checked", () => {
        page("ann", () => {
            throw new Error("storage went away");
        });
        cache.storageChanges();
        expect(steps).toEqual(["drop (hidden=true)", "reload (hidden=true)"]);

        steps = [];
        cache = new FakePageCache();
        page("ann", () => {
            throw new Error("storage went away");
        });
        cache.resume();
        expect(reloads()).toBe(1);
    });

    it("makes one drop and one reload of a message, a storage change and a second message for one change", () => {
        const guard = page("ann", none);
        guard.accountChanged();
        cache.storageChanges();
        guard.accountChanged();
        cache.resume();
        expect(steps.filter((step) => step.startsWith("drop"))).toHaveLength(1);
        expect(reloads()).toBe(1);
    });

    it("does not start a second reload for the same change even when the session could not be dropped", () => {
        // The page still shows its account, so only the pending reload keeps the later signals from leaving again.
        const guard = page("ann", none, { dropFails: true });
        guard.accountChanged();
        cache.storageChanges();
        cache.resume();
        guard.accountChanged();
        expect(steps.filter((step) => step.startsWith("drop"))).toHaveLength(1);
        expect(reloads()).toBe(1);
    });

    it("loads the page again when its history moves while it is leaving, and only then", () => {
        const guard = page("ann", user("ann"));
        cache.traverse();
        expect(steps, "a page that is not leaving ignores a traversal").toEqual([]);

        flag = none;
        guard.accountChanged();
        expect(reloads()).toBe(1);
        // The Security page leaves through the history when its session ends, which cancels the reload under way.
        cache.traverse();
        expect(reloads(), "the reload is asked for again").toBe(2);
        cache.traverse();
        expect(reloads()).toBe(3);

        cache.timePasses();
        cache.traverse();
        expect(reloads(), "after the time limit the page is not leaving, and a traversal does nothing").toBe(3);
    });

    it("shows the page again after the time limit, and a later message finds no account to change", () => {
        const guard = page("ann", none);
        guard.accountChanged();
        expect(cache.hidden).toBe(true);
        cache.timePasses();
        expect(cache.hidden, "the page is shown again, as a guest").toBe(false);

        steps = [];
        guard.accountChanged();
        cache.storageChanges();
        expect(steps, "the session was dropped, so the page shows no account any more").toEqual([]);
    });

    it("leaves at once when Kotlin says the account was replaced and the flag names another account", () => {
        const guard = page("ann", user("bob"));
        guard.accountReplaced();
        expect(steps).toEqual(["drop (hidden=true)", "reload (hidden=true)"]);
    });

    it("leaves when the account was replaced and the flag is gone, as a page that was signed in", () => {
        const guard = page("ann", none);
        guard.accountReplaced();
        expect(reloads()).toBe(1);
    });

    it("stays when the account was replaced but the flag still names it, so a page that cannot fix the flag is not reloaded in a loop", () => {
        const guard = page("ann", user("ann"));
        guard.accountReplaced();
        expect(steps).toEqual([]);
        expect(cache.changes).toBe(0);
    });

    it("leaves a guest page when the replaced account's flag names a new one, and stays when nothing names an account", () => {
        const follows = page(null, user("bob"));
        follows.accountReplaced();
        expect(reloads()).toBe(1);

        steps = [];
        cache = new FakePageCache();
        const stays = page(null, none);
        stays.accountReplaced();
        expect(steps).toEqual([]);
    });

    it("fails closed when the account was replaced and the flag cannot be read", () => {
        const guard = page("ann", () => {
            throw new Error("storage went away");
        });
        guard.accountReplaced();
        expect(reloads()).toBe(1);
    });

    it("stops listening for every signal when it is stopped, the storage and the traversal ones included", () => {
        page("ann", none);
        expect(cache.listening).toBe(5);
        stopGuard();
        expect(cache.listening).toBe(0);
    });
});
