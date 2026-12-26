// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The wiring of the account broadcast in bridge/start.ts: what turns the app's answers (the account the signed-in flag
// holds, and whether the session is still being resolved) into the posts that make the browser load cached pages again,
// and the listener that makes the browser count the page's own channel. accountBroadcast.test.ts covers the broadcast
// on its own with hand-made inputs. This file runs the real `watchAccountOf`, `startOnce` and `browserAccountChannel`,
// so a wrong mapping, a missing call or a missing listener fails here and nowhere else.
import { type BraindanceWeb, StoredAccountKind, type WebConfig } from "braindance";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { type AccountChannel, browserAccountChannel } from "../bridge/accountBroadcast";
import { startOnce, watchAccountOf } from "../bridge/start";
import { FakeObservable } from "../testing/observable";

// startOnce starts the Kotlin app, which this file replaces by a fake that it drives.
vi.mock("braindance", async (importOriginal) => ({
    ...(await importOriginal<typeof import("braindance")>()),
    startBraindance: vi.fn(),
}));

const CHANNEL_NAME = "braindance.account";

/** The two answers of the app that the broadcast reads, which the tests set by hand. */
class FakeApp {
    account: string | null | undefined = null;
    /** What the browser's signed-in flag holds, as Kotlin answers it. */
    stored: { kind: StoredAccountKind; userId: string | null } = { kind: StoredAccountKind.None, userId: null };
    drops = 0;
    readonly replacedListeners = new Set<() => void>();
    readonly session = { state: new FakeObservable({ resolving: true }) };
    readonly pageCache = {
        signedInUserId: () => this.account,
        // A session is unknown while the app has not read it, which these tests set as an account of undefined.
        sessionKnown: () => this.account !== undefined,
        onAccountReplaced: (listener: () => void) => {
            this.replacedListeners.add(listener);
            return () => this.replacedListeners.delete(listener);
        },
        // The guard that startOnce also starts reads these.
        storedAccount: () => this.stored,
        // Dropping the session leaves the page with no account, as the real one does.
        dropSession: () => {
            this.drops += 1;
            this.account = null;
        },
    };

    /** The session settles, or changes while settled, with [account] as the flag's account. */
    change(account: string | null | undefined, resolving = false) {
        this.account = account;
        this.session.state.set({ resolving });
    }

    asApp(): BraindanceWeb {
        return this as unknown as BraindanceWeb;
    }
}

class CountingChannel implements AccountChannel {
    posts = 0;
    closed = false;
    post() {
        this.posts += 1;
    }
    close() {
        this.closed = true;
    }
}

describe("The wiring of the account broadcast", () => {
    let app: FakeApp;
    let channel: CountingChannel;

    beforeEach(() => {
        app = new FakeApp();
        channel = new CountingChannel();
    });

    it("says nothing while the session is still being resolved, however the account looks", () => {
        watchAccountOf(app.asApp(), channel);

        app.change("a", true);
        app.change(null, true);
        app.change("b", true);

        expect(channel.posts).toBe(0);
    });

    it("posts once when a settled page's account is gone", () => {
        app.account = "a";
        app.session.state.set({ resolving: false });
        watchAccountOf(app.asApp(), channel);
        expect(channel.posts, "starting settled says nothing").toBe(0);

        app.change(null);

        expect(channel.posts).toBe(1);
    });

    it("posts when another account takes its place, and not when the same account's session renews", () => {
        app.account = "a";
        app.session.state.set({ resolving: false });
        watchAccountOf(app.asApp(), channel);

        app.change("a");
        app.session.state.set({ resolving: false });
        expect(channel.posts, "the same account").toBe(0);
        app.change("b");

        expect(channel.posts).toBe(1);
    });

    it("learns the account the page signed in with once the session settles, and posts when it changes after", () => {
        watchAccountOf(app.asApp(), channel);
        app.change("a", true);
        app.change("a", false);
        expect(channel.posts, "the first settled account is the page's own").toBe(0);

        app.change(null);

        expect(channel.posts).toBe(1);
    });

    it("reads an account the app does not know as a guest", () => {
        app.account = "a";
        app.session.state.set({ resolving: false });
        watchAccountOf(app.asApp(), channel);

        app.change(undefined);

        expect(channel.posts, "from an account to no account").toBe(1);
        app.change(null);
        expect(channel.posts, "undefined and null are the same guest").toBe(1);
    });

    it("stops listening and closes its channel when it is stopped", () => {
        app.account = "a";
        app.session.state.set({ resolving: false });
        const stop = watchAccountOf(app.asApp(), channel);

        stop();
        app.change(null);

        expect(channel.posts).toBe(0);
        expect(channel.closed).toBe(true);
    });
});

describe("The page's own channel", () => {
    afterEach(() => {
        vi.restoreAllMocks();
    });

    it("listens for a message, because the browser keeps a cached page that has no listener on a channel", () => {
        // The channel is the runtime's own object, whose addEventListener may live on any prototype above it.
        let owner: object | null = BroadcastChannel.prototype;
        while (owner && !Object.hasOwn(owner, "addEventListener")) {
            owner = Object.getPrototypeOf(owner);
        }
        if (!owner) throw new Error("The test runtime's BroadcastChannel cannot be listened to.");
        const original = (owner as EventTarget).addEventListener;
        const listening: string[] = [];
        vi.spyOn(owner as EventTarget, "addEventListener").mockImplementation(function (
            this: EventTarget,
            ...args: Parameters<EventTarget["addEventListener"]>
        ) {
            if (this instanceof BroadcastChannel) listening.push(args[0]);
            return original.apply(this, args);
        });

        const channel = browserAccountChannel();
        channel?.close();

        expect(channel).not.toBeNull();
        expect(listening).toContain("message");
    });
});

describe("The broadcast of a started page", () => {
    const page = globalThis as unknown as Record<symbol, unknown>;
    const started = Symbol.for("braindance.web");
    let heard: BroadcastChannel;
    let messages: unknown[];

    beforeEach(async () => {
        delete page[started];
        messages = [];
        heard = new BroadcastChannel(CHANNEL_NAME);
        heard.addEventListener("message", (event) => messages.push(event.data));
    });

    afterEach(() => {
        heard.close();
        delete page[started];
    });

    /** Gives the channel's message its turn to arrive. */
    const flush = () => new Promise((resolve) => setTimeout(resolve, 50));

    it("tells other pages when the account of the page that startOnce started changes", async () => {
        const { startBraindance } = await import("braindance");
        const app = new FakeApp();
        app.account = "a";
        app.session.state.set({ resolving: false });
        vi.mocked(startBraindance).mockReturnValue(app.asApp());

        const result = startOnce(() => ({}) as WebConfig);
        expect(result).toBe(app.asApp());
        await flush();
        expect(messages, "starting a page posts nothing").toEqual([]);

        app.change(null);
        await flush();

        expect(messages).toEqual(["account-changed"]);
    });
});

describe("An open page that hears the account change", () => {
    const page = globalThis as unknown as Record<symbol, unknown>;
    const started = Symbol.for("braindance.web");
    const flush = () => new Promise((resolve) => setTimeout(resolve, 50));
    const apps: FakeApp[] = [];
    let other: BroadcastChannel;

    /** A page that startOnce started, showing account "a" with a session that is settled. */
    async function startedPage(options: { stored?: FakeApp["stored"] } = {}) {
        const { startBraindance } = await import("braindance");
        const app = new FakeApp();
        app.account = "a";
        if (options.stored) app.stored = options.stored;
        app.session.state.set({ resolving: false });
        vi.mocked(startBraindance).mockReturnValue(app.asApp());
        apps.push(app);
        startOnce(() => ({}) as WebConfig);
        return app;
    }

    beforeEach(() => {
        delete page[started];
        other = new BroadcastChannel(CHANNEL_NAME);
        // jsdom has no navigation, so the reload does nothing. The time limit that shows the page again never runs.
        const setTimeoutBefore = window.setTimeout.bind(window);
        vi.spyOn(window, "setTimeout").mockImplementation(((action: () => void, delay?: number) =>
            delay === 10_000 ? 0 : setTimeoutBefore(action, delay)) as typeof window.setTimeout);
    });

    afterEach(() => {
        // Every page started here stays listening on the window. A guest follows a flag that names an account, and
        // ignores every signal while the flag is gone, so the pages left over are made guests of a browser with no
        // flag.
        for (const app of apps) {
            app.account = null;
            app.stored = { kind: StoredAccountKind.None, userId: null };
        }
        apps.length = 0;
        other.close();
        delete page[started];
        document.documentElement.style.removeProperty("visibility");
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
    });

    it("starts when the browser refuses to build a channel, and still leaves on a storage change", async () => {
        vi.stubGlobal(
            "BroadcastChannel",
            class {
                constructor() {
                    throw new DOMException("The operation is insecure.", "SecurityError");
                }
            },
        );
        const app = await startedPage();

        expect(page[started], "the page started").toBe(app.asApp());
        window.dispatchEvent(new StorageEvent("storage"));
        expect(app.drops, "storage is the signal where there is no channel").toBe(1);
    });

    it("leaves, hidden and with its session dropped, when another page says an account changed", async () => {
        const app = await startedPage();
        expect(document.documentElement.style.visibility).toBe("");

        other.postMessage("account-changed");
        await flush();

        expect(app.drops).toBe(1);
        expect(document.documentElement.style.visibility).toBe("hidden");
    });

    it("leaves when the storage changed in another page, with no message at all", async () => {
        const app = await startedPage();

        window.dispatchEvent(new StorageEvent("storage"));

        expect(app.drops).toBe(1);
        expect(document.documentElement.style.visibility).toBe("hidden");
    });

    it("stays when another page says an account changed and the flag still names its account", async () => {
        const app = await startedPage({ stored: { kind: StoredAccountKind.User, userId: "a" } });

        other.postMessage("account-changed");
        await flush();

        expect(app.drops).toBe(0);
        expect(document.documentElement.style.visibility).toBe("");
    });

    it("does not leave for the change it made itself, even if the flag looked different", async () => {
        const app = await startedPage();
        app.change("b");
        await flush();
        expect(app.drops, "its own post never reaches its own listener").toBe(0);

        app.change("a");
        app.stored = { kind: StoredAccountKind.User, userId: "a" };
        app.change("b");
        await flush();
        expect(app.drops).toBe(0);
        expect(document.documentElement.style.visibility).toBe("");
    });
});
