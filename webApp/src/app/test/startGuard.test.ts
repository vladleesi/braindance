// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The wiring in bridge/start.ts that turns what Kotlin answers about the session and the browser's signed-in flag into
// what the guard decides. pageCacheGuard.test.ts covers the guard on its own with the guard's own types. This file runs
// the real `guardPageCache` and `toStoredAccount` with the compiled library's real `StoredAccountKind`, so a default
// that mapped a gone flag to an unreadable one, and so showed the old account, would fail here and nowhere else.
import { StoredAccountKind } from "braindance";
import { beforeEach, describe, expect, it } from "vitest";
import { guardPageCache, toStoredAccount } from "../bridge/start";
import { FakePageCache } from "../testing/fakePageCache";

type Access = Parameters<typeof guardPageCache>[0];

/** Kotlin's answers, which the tests set by hand. `kind` is the compiled library's enum, as it crosses the bridge. */
function accessWith(options: {
    shown: string | null | undefined;
    stored: () => { kind: StoredAccountKind; userId: string | null | undefined };
}) {
    const steps: string[] = [];
    const replaced = new Set<() => void>();
    const access = {
        signedInUserId: () => options.shown,
        // Kotlin knows the session unless the test says it does not: an account of undefined stands for that.
        sessionKnown: () => options.shown !== undefined,
        onAccountReplaced: (listener: () => void) => {
            replaced.add(listener);
            return () => replaced.delete(listener);
        },
        storedAccount: options.stored,
        dropSession: () => {
            steps.push("drop");
        },
    } as unknown as Access;
    return { access, steps, replaced };
}

describe("The wiring of the page cache guard", () => {
    let cache: FakePageCache;
    let reloads: number;
    const browser = () => ({
        pageCache: cache,
        reload: () => {
            reloads += 1;
        },
    });

    beforeEach(() => {
        cache = new FakePageCache();
        reloads = 0;
    });

    /** The page signs in, goes into the cache, and comes back, as Back does after the flag changed elsewhere. */
    function backToThePage() {
        cache.leave(true);
        cache.come(true);
    }

    it("keeps the page hidden, drops the session and reloads when the flag is gone", () => {
        const { access, steps } = accessWith({
            shown: "me",
            stored: () => ({ kind: StoredAccountKind.None, userId: null }),
        });
        guardPageCache(access, browser());

        backToThePage();

        expect(cache.hidden).toBe(true);
        expect(steps).toEqual(["drop"]);
        expect(reloads).toBe(1);
    });

    it("keeps the page hidden, drops the session and reloads when the flag names another account", () => {
        const { access, steps } = accessWith({
            shown: "me",
            stored: () => ({ kind: StoredAccountKind.User, userId: "someone-else" }),
        });
        guardPageCache(access, browser());

        backToThePage();

        expect(cache.hidden).toBe(true);
        expect(steps).toEqual(["drop"]);
        expect(reloads).toBe(1);
    });

    it("treats a flag that names no account as another account", () => {
        const { access } = accessWith({
            shown: "me",
            stored: () => ({ kind: StoredAccountKind.User, userId: undefined }),
        });
        guardPageCache(access, browser());

        backToThePage();

        expect(cache.hidden).toBe(true);
        expect(reloads).toBe(1);
    });

    it("shows the page again, without a reload, when the flag still names its account", () => {
        const { access, steps } = accessWith({
            shown: "me",
            stored: () => ({ kind: StoredAccountKind.User, userId: "me" }),
        });
        guardPageCache(access, browser());

        backToThePage();

        expect(cache.hidden).toBe(false);
        expect(steps).toEqual([]);
        expect(reloads).toBe(0);
    });

    it("shows the page when storage is blocked, as a flag that cannot be read says nothing about the account", () => {
        const { access } = accessWith({
            shown: "me",
            stored: () => ({ kind: StoredAccountKind.Unreadable, userId: null }),
        });
        guardPageCache(access, browser());

        backToThePage();

        expect(cache.hidden).toBe(false);
        expect(reloads).toBe(0);
    });

    it("keeps the page hidden and reloads when Kotlin cannot answer", () => {
        const { access } = accessWith({
            shown: "me",
            stored: () => {
                throw new Error("the store failed");
            },
        });
        guardPageCache(access, browser());

        backToThePage();

        expect(cache.hidden).toBe(true);
        expect(reloads).toBe(1);
    });

    it("keeps the page hidden when the kind is one the bridge does not know", () => {
        const unknown = 99 as unknown as StoredAccountKind;
        const { access } = accessWith({ shown: "me", stored: () => ({ kind: unknown, userId: null }) });
        guardPageCache(access, browser());

        backToThePage();

        expect(cache.hidden).toBe(true);
        expect(reloads).toBe(1);
    });

    it("never hides or reloads a guest while no account is signed in", () => {
        const { access } = accessWith({ shown: null, stored: () => ({ kind: StoredAccountKind.None, userId: null }) });
        guardPageCache(access, browser());

        backToThePage();

        expect(cache.hidden).toBe(false);
        expect(cache.changes).toBe(0);
        expect(reloads).toBe(0);
    });

    it("loads a guest page again when the flag names an account, which the page then shows", () => {
        // One account per browser (D24): a guest that comes back from the cache follows a sign-in made elsewhere.
        const { access, steps } = accessWith({
            shown: null,
            stored: () => ({ kind: StoredAccountKind.User, userId: "someone" }),
        });
        guardPageCache(access, browser());

        backToThePage();

        expect(steps).toEqual(["drop"]);
        expect(reloads).toBe(1);
    });

    it("leaves when Kotlin says the account was replaced and the flag names another, and stops listening when stopped", () => {
        const { access, replaced } = accessWith({
            shown: "me",
            stored: () => ({ kind: StoredAccountKind.User, userId: "someone-else" }),
        });
        const started = guardPageCache(access, browser());
        expect(replaced.size, "the guard listens to Kotlin").toBe(1);

        for (const listener of replaced) listener();
        expect(cache.hidden).toBe(true);
        expect(reloads).toBe(1);

        started.stop();
        expect(replaced.size, "and stops when the page does").toBe(0);
        expect(cache.listening).toBe(0);
    });

    it("stays when Kotlin says the account was replaced and the flag still names it", () => {
        const { access, replaced } = accessWith({
            shown: "me",
            stored: () => ({ kind: StoredAccountKind.User, userId: "me" }),
        });
        guardPageCache(access, browser());

        for (const listener of replaced) listener();

        expect(cache.changes).toBe(0);
        expect(reloads).toBe(0);
    });

    it("never hides a page whose session Kotlin does not know yet", () => {
        const { access } = accessWith({
            shown: undefined,
            stored: () => ({ kind: StoredAccountKind.None, userId: null }),
        });
        guardPageCache(access, browser());

        backToThePage();

        expect(cache.changes).toBe(0);
        expect(reloads).toBe(0);
    });

    it("maps each kind of the library's enum to the guard's kind", () => {
        expect(toStoredAccount({ kind: StoredAccountKind.None, userId: null })).toEqual({ kind: "none" });
        expect(toStoredAccount({ kind: StoredAccountKind.User, userId: "me" })).toEqual({ kind: "user", userId: "me" });
        expect(toStoredAccount({ kind: StoredAccountKind.Unreadable, userId: null })).toEqual({ kind: "unreadable" });
    });
});
