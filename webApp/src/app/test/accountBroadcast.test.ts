// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { type AccountChannel, browserAccountChannel, watchAccount } from "../bridge/accountBroadcast";
import { FakeObservable } from "../testing/observable";

class FakeChannel implements AccountChannel {
    posts = 0;
    closed = false;
    post() {
        this.posts += 1;
    }
    close() {
        this.closed = true;
    }
}

describe("The account broadcast", () => {
    let session: FakeObservable<number>;
    let account: string | null;
    let settled: boolean;
    let channel: FakeChannel;

    /** The session changes to a new state, which the listeners read the account and its readiness from. */
    function change(next: { account: string | null; settled?: boolean }) {
        account = next.account;
        settled = next.settled ?? true;
        session.set(session.get() + 1);
    }

    function watch(): () => void {
        return watchAccount({
            accountId: () => account,
            settled: () => settled,
            onSessionChange: (listener) => session.subscribe(listener),
            channel,
        });
    }

    beforeEach(() => {
        session = new FakeObservable(0);
        account = null;
        settled = false;
        channel = new FakeChannel();
    });

    it("says nothing while the page starts, however its session resolves", () => {
        watch();
        change({ account: null, settled: false });
        change({ account: "a", settled: true });
        expect(channel.posts).toBe(0);
    });

    it("says nothing when the session changes but the account does not", () => {
        settled = true;
        account = "a";
        watch();
        change({ account: "a" });
        change({ account: "a" });
        expect(channel.posts).toBe(0);
    });

    it("says it when the account is gone", () => {
        settled = true;
        account = "a";
        watch();
        change({ account: null });
        expect(channel.posts).toBe(1);
    });

    it("says it when another account takes its place", () => {
        settled = true;
        account = "a";
        watch();
        change({ account: "b" });
        expect(channel.posts).toBe(1);
    });

    it("says it when a guest page signs in", () => {
        settled = true;
        account = null;
        watch();
        change({ account: "a" });
        expect(channel.posts).toBe(1);
    });

    it("says it once for each change", () => {
        settled = true;
        account = "a";
        watch();
        change({ account: null });
        change({ account: null });
        change({ account: "b" });
        expect(channel.posts).toBe(2);
    });

    it("stops listening and closes the channel when stopped", () => {
        settled = true;
        account = "a";
        const stop = watch();
        stop();
        change({ account: null });
        expect(channel.posts).toBe(0);
        expect(channel.closed).toBe(true);
        expect(session.listenerCount).toBe(0);
    });

    it("does nothing where the browser has no channel", () => {
        settled = true;
        account = "a";
        const stop = watchAccount({
            accountId: () => account,
            settled: () => settled,
            onSessionChange: (listener) => session.subscribe(listener),
            channel: null,
        });
        change({ account: null });
        expect(session.subscriptions).toBe(0);
        stop();
    });
});

describe("The browser's account channel", () => {
    it("sends a message with no account in it to another page of the origin", async () => {
        const mine = browserAccountChannel();
        if (mine === null) throw new Error("The test browser has no BroadcastChannel.");
        const heard = new Promise<unknown>((resolve) => {
            const other = new BroadcastChannel("braindance.account");
            other.addEventListener("message", (event) => {
                other.close();
                resolve(event.data);
            });
        });
        mine.post();
        const data = await heard;
        mine.close();
        expect(data).toBe("account-changed");
    });
});

describe("The browser's account channel, for the page that hears it", () => {
    const flush = () => new Promise((resolve) => setTimeout(resolve, 50));
    let other: BroadcastChannel;

    beforeEach(() => {
        other = new BroadcastChannel("braindance.account");
    });

    afterEach(() => {
        other.close();
        vi.restoreAllMocks();
    });

    it("calls onHeard once for a message from another channel object, and never for its own post", async () => {
        let heard = 0;
        const mine = browserAccountChannel(() => {
            heard += 1;
        });
        if (mine === null) throw new Error("The test browser has no BroadcastChannel.");

        mine.post();
        await flush();
        expect(heard, "a channel object never hears its own post").toBe(0);

        other.postMessage("account-changed");
        await flush();
        mine.close();
        expect(heard).toBe(1);
    });

    it("passes nothing of the message on", async () => {
        const args: unknown[][] = [];
        const mine = browserAccountChannel((...rest: unknown[]) => {
            args.push(rest);
        });
        other.postMessage({ account: "ann", token: "never read" });
        await flush();
        mine?.close();
        expect(args).toEqual([[]]);
    });

    it("is null, and the page can start, when the browser refuses to build a channel", () => {
        // Firefox throws a SecurityError for a channel when cookies and site data are blocked.
        vi.stubGlobal(
            "BroadcastChannel",
            class {
                constructor() {
                    throw new DOMException("The operation is insecure.", "SecurityError");
                }
            },
        );
        try {
            expect(browserAccountChannel()).toBeNull();
        } finally {
            vi.unstubAllGlobals();
        }
    });
});
