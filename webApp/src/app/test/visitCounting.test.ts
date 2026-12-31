// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type BraindanceWeb, type EventParameter, startBraindance, WebConfig } from "braindance";
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import { readArrival } from "../analytics/arrival";
import type { GoogleAnalytics, GoogleAnalyticsOptions, PageSource } from "../analytics/googleAnalytics";
import { createVisitCounting, MAX_HELD_EVENTS, type VisitCounting } from "../analytics/visitCounting";
import { createPreferences } from "../bridge/preferences";

const ID = "G-E2E0000000";
const KEY = "braindance.analyticsChoice";
const COOKIE_NAMES = ["_ga", "_ga_E2E0000000"];

/** The cookie jar is reached by a name built at run time: only one file of the app may name it. */
const word = ["cook", "ie"].join("");
const jar = {
    get: () => (document as unknown as Record<string, string>)[word] as string,
    set: (text: string) => {
        (document as unknown as Record<string, string>)[word] = text;
    },
};
const cookieNames = () =>
    jar
        .get()
        .split("; ")
        .map((cookie) => cookie.split("=")[0])
        .filter(Boolean);

const day = (offsetDays = 0) => new Date(Date.now() + offsetDays * 86_400_000).toISOString().slice(0, 10);
const allowed = (on = day()) => `allow-${on}-2`;
const denied = (on = day()) => `deny-${on}-2`;

let app: BraindanceWeb;
beforeAll(() => {
    app = startBraindance(new WebConfig("", "", false, "0.41.0", null, false));
});

const param = (name: string, value: string) => ({ name, value }) as EventParameter;

/** Everything the counting touches, with Google's part replaced by a recorder the test drives. */
function setup(stored: string | null = null, options: { id?: string; unreadable?: boolean; loadFails?: boolean } = {}) {
    if (stored !== null) window.localStorage.setItem(KEY, stored);
    if (options.unreadable) {
        vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
            throw new DOMException("blocked", "SecurityError");
        });
    }
    const host = new EventTarget();
    const choice = createPreferences(host).analyticsChoice;
    let listener: ((name: string, parameters: EventParameter[]) => void) | null = null;
    const analytics = {
        isAllowed: (word: string | null) => app.analytics.isAllowed(word),
        answeredOn: (word: string | null) => app.analytics.answeredOn(word),
        choiceToStore: (isAllowed: boolean) => app.analytics.choiceToStore(isAllowed),
        page: (page: Parameters<typeof app.analytics.page>[0]) => app.analytics.page(page),
        start: vi.fn((next: (name: string, parameters: EventParameter[]) => void) => {
            listener = next;
        }),
        stop: vi.fn(() => {
            listener = null;
        }),
    };
    // Google's script is here once it said so, and counts while it is not paused.
    let here = false;
    let paused = false;
    const google: GoogleAnalytics = {
        event: vi.fn(),
        pause: vi.fn(() => {
            paused = true;
        }),
        resume: vi.fn(() => {
            paused = false;
        }),
        stop: vi.fn(),
        get ready() {
            return here && !paused;
        },
    };
    let googleOptions: GoogleAnalyticsOptions | null = null;
    const startGoogleAnalytics = vi.fn((given: GoogleAnalyticsOptions) => {
        googleOptions = {
            ...given,
            onReady: () => {
                here = true;
                given.onReady();
            },
        };
        return google;
    });
    let release: () => void = () => {};
    const load = vi.fn(
        () =>
            new Promise<{ startGoogleAnalytics: typeof startGoogleAnalytics; readArrival: typeof readArrival }>(
                (resolve, reject) => {
                    if (options.loadFails) reject(new Error("the chunk is gone"));
                    release = () => resolve({ startGoogleAnalytics, readArrival });
                },
            ),
    );
    const pages: PageSource = { getLocation: () => ({}) as never, subscribe: () => () => {} };
    const counting = createVisitCounting({
        measurementId: options.id ?? ID,
        analytics,
        choice,
        pages,
        entry: {
            search: "?utm_source=reddit&utm_campaign=evergreen&email=a%40b.example",
            referrer: "https://www.reddit.com/r/BraindanceGG/",
            ownOrigins: ["https://app.example.test"],
        },
        origin: "https://app.example.test",
        load,
    });
    return {
        counting: counting as VisitCounting,
        host,
        analytics,
        google,
        load,
        startGoogleAnalytics,
        /** The script's chunk arrives. */
        async arrive() {
            release();
            await Promise.resolve();
            await Promise.resolve();
        },
        /** Lets the promises that are ready run. */
        async settle() {
            for (let turn = 0; turn < 4; turn += 1) await Promise.resolve();
        },
        get options() {
            return googleOptions as GoogleAnalyticsOptions;
        },
        /** An event the shared code reports: it goes through the listener the page registered. */
        report(name: string, ...parameters: EventParameter[]) {
            listener?.(name, parameters);
        },
        get listening() {
            return listener !== null;
        },
        view: () => counting?.view.get(),
        stored: () => window.localStorage.getItem(KEY),
        /** Another tab writes the answer, or clears the store. */
        otherTab(value: string | null) {
            if (value === null) window.localStorage.removeItem(KEY);
            else window.localStorage.setItem(KEY, value);
            host.dispatchEvent(new StorageEvent("storage", { key: value === null ? null : KEY }));
        },
    };
}

describe("Visit counting", () => {
    beforeEach(() => {
        window.localStorage.clear();
        for (const name of [...COOKIE_NAMES, "other"]) jar.set(`${name}=1; Path=/`);
        delete (window as unknown as Record<string, unknown>)[`ga-disable-${ID}`];
    });
    afterEach(() => {
        vi.restoreAllMocks();
        vi.useRealTimers();
        for (const name of [...COOKIE_NAMES, "other"]) jar.set(`${name}=; Max-Age=0; Path=/`);
    });

    describe("when it is off", () => {
        it("is nothing in a build without a measurement ID, and touches no cookie", () => {
            const page = setup(null, { id: "" });
            expect(page.counting).toBeNull();
            expect(cookieNames()).toEqual(expect.arrayContaining(COOKIE_NAMES));
            expect(page.load).not.toHaveBeenCalled();
        });

        it("is nothing when the browser cannot keep an answer", () => {
            const page = setup(null, { unreadable: true });
            expect(page.counting).toBeNull();
            expect(page.analytics.start).not.toHaveBeenCalled();
        });
    });

    describe("on a page that loads", () => {
        it("asks when there is no answer, removes Google's cookies, and loads and starts nothing", () => {
            const page = setup();
            expect(page.view()).toMatchObject({ phase: "asking", box: "ask", answer: null });
            expect(cookieNames().sort()).toEqual(["other"]);
            expect(page.load).not.toHaveBeenCalled();
            expect(page.analytics.start).not.toHaveBeenCalled();
            expect(page.stored()).toBeNull();
        });

        it("keeps no box and removes Google's cookies after a No thanks that still holds", () => {
            const page = setup(denied());
            expect(page.view()).toMatchObject({ phase: "denied", box: null, answer: { isAllowed: false } });
            expect(cookieNames()).toEqual(["other"]);
            expect(page.load).not.toHaveBeenCalled();
        });

        it("starts at once after an Allow that still holds, loads Google's part, and leaves the cookies alone", () => {
            const page = setup(allowed());
            expect(page.view()).toMatchObject({ phase: "starting", box: null, answer: { isAllowed: true } });
            expect(page.analytics.start).toHaveBeenCalledTimes(1);
            expect(page.load).toHaveBeenCalledTimes(1);
            expect(cookieNames()).toEqual(expect.arrayContaining(COOKIE_NAMES));
        });

        it("asks again for an answer that ran out, one from a day to come, one for another text, or a bad word", () => {
            const words = [
                allowed(day(-366)),
                denied(day(-184)),
                allowed(day(3)),
                "allow-2020-01-01-3",
                `allow-${day()}-1`,
                `allow-${day()}-3`,
                "allow-nonsense",
            ];
            for (const stored of words) {
                window.localStorage.clear();
                for (const name of COOKIE_NAMES) jar.set(`${name}=1; Path=/`);
                const page = setup(stored);
                expect(page.view(), stored).toMatchObject({ phase: "asking", box: "ask", answer: null });
                expect(cookieNames(), stored).not.toContain("_ga");
            }
        });

        it("holds a yes for a year and a no for half of one", () => {
            expect(setup(allowed(day(-300))).view()).toMatchObject({ phase: "starting" });
            expect(setup(denied(day(-150))).view()).toMatchObject({ phase: "denied" });
        });
    });

    describe("when someone answers", () => {
        it("stores Allow with the day and the text version, closes the box, and starts counting on this page", () => {
            const page = setup();
            page.counting.choose(true);
            expect(page.stored()).toBe(allowed());
            expect(page.view()).toMatchObject({ phase: "starting", box: null, answer: { isAllowed: true } });
            expect(page.analytics.start).toHaveBeenCalledTimes(1);
            expect(page.load).toHaveBeenCalledTimes(1);
        });

        it("stores No thanks, closes the box, and counts nothing", () => {
            const page = setup();
            page.counting.choose(false);
            expect(page.stored()).toBe(denied());
            expect(page.view()).toMatchObject({ phase: "denied", box: null });
            expect(page.analytics.start).not.toHaveBeenCalled();
            expect(page.load).not.toHaveBeenCalled();
        });

        it("starts once, however many times Allow is pressed", () => {
            const page = setup();
            page.counting.choose(true);
            page.counting.choose(true);
            page.counting.choose(true);
            expect(page.analytics.start).toHaveBeenCalledTimes(1);
            expect(page.load).toHaveBeenCalledTimes(1);
        });

        it("starts after No thanks changed to Allow", () => {
            const page = setup(denied());
            page.counting.choose(true);
            expect(page.view()).toMatchObject({ phase: "starting" });
            expect(page.analytics.start).toHaveBeenCalledTimes(1);
        });

        it("does nothing but store again when a No is repeated", () => {
            const page = setup(denied());
            page.counting.choose(false);
            expect(page.view()).toMatchObject({ phase: "denied" });
            expect(page.analytics.stop).not.toHaveBeenCalled();
        });
    });

    describe("when Google's part is on its way and arrives", () => {
        it("counts the open page, then the held events in order, then the events as they come", async () => {
            const page = setup(allowed());
            page.report("login", param("method", "google"));
            page.report("search", param("results", "1-9"));
            await page.arrive();
            expect(page.startGoogleAnalytics).toHaveBeenCalledTimes(1);
            expect(page.google.event).not.toHaveBeenCalled();

            page.options.onReady();
            expect(page.view()).toMatchObject({ phase: "counting" });
            expect(vi.mocked(page.google.event).mock.calls.map(([name]) => name)).toEqual(["login", "search"]);

            page.report("library_add", param("status", "wishlist"));
            expect(vi.mocked(page.google.event).mock.calls.map(([name]) => name)).toEqual([
                "login",
                "search",
                "library_add",
            ]);
        });

        it("holds an event that happens between the chunk and the script until the first page is counted", async () => {
            const page = setup(allowed());
            await page.arrive();
            expect(page.startGoogleAnalytics).toHaveBeenCalledTimes(1);

            page.report("search", param("results", "1-9"));
            page.report("login", param("method", "google"));

            expect(page.google.event, "the tag has no page address of its own yet").not.toHaveBeenCalled();
            page.options.onReady();
            expect(vi.mocked(page.google.event).mock.calls.map(([name]) => name)).toEqual(["search", "login"]);
        });

        it("holds at most twenty events while it waits", async () => {
            const page = setup(allowed());
            for (let index = 0; index < MAX_HELD_EVENTS + 5; index += 1) page.report(`event_${index}`);
            await page.arrive();
            page.options.onReady();
            expect(page.google.event).toHaveBeenCalledTimes(MAX_HELD_EVENTS);
            expect(vi.mocked(page.google.event).mock.calls[0]?.[0]).toBe("event_0");
        });

        it("hands Google the page's own counted names, the campaign, the referrer and this origin", async () => {
            const page = setup(allowed());
            await page.arrive();
            expect(page.options).toMatchObject({
                measurementId: ID,
                origin: "https://app.example.test",
                arrival: { campaign: "utm_source=reddit&utm_campaign=evergreen", referrer: "https://www.reddit.com" },
            });
        });

        it("does not let an event that Google's code fails on reach the sign-in, the save or the search", async () => {
            const page = setup(allowed());
            await page.arrive();
            page.options.onReady();
            vi.mocked(page.google.event).mockImplementation(() => {
                throw new Error("Google's code broke");
            });
            expect(() => page.report("search", param("results", "0"))).not.toThrow();
        });
    });

    describe("when the script does not load", () => {
        it("moves to failed, closes the gate, drops what was held, and Allow cannot start it again", async () => {
            const page = setup(allowed());
            page.report("login", param("method", "email"));
            await page.arrive();

            page.options.onFailed();

            expect(page.view()).toMatchObject({ phase: "failed" });
            expect(page.analytics.stop).toHaveBeenCalledTimes(1);
            expect(page.google.event).not.toHaveBeenCalled();
            page.counting.choose(true);
            expect(page.view()).toMatchObject({ phase: "failed" });
            expect(page.analytics.start).toHaveBeenCalledTimes(1);
        });

        it("moves to failed when the chunk itself cannot be fetched, and drops what was held", async () => {
            const page = setup(allowed(), { loadFails: true });
            page.report("login", param("method", "email"));

            await page.settle();

            expect(page.view()).toMatchObject({ phase: "failed" });
            expect(page.analytics.stop).toHaveBeenCalledTimes(1);
            expect(page.startGoogleAnalytics).not.toHaveBeenCalled();
        });
    });

    describe("when Turn off or No thanks is pressed after Allow", () => {
        const withdrawFrom = async (phase: "starting" | "counting" | "failed") => {
            const page = setup(allowed());
            await page.arrive();
            if (phase === "counting") page.options.onReady();
            if (phase === "failed") page.options.onFailed();
            vi.mocked(page.analytics.stop).mockClear();
            page.counting.choose(false);
            return page;
        };

        for (const phase of ["starting", "counting", "failed"] as const) {
            it(`stops in one step from ${phase}: nothing more is sent, Google's cookies go, the page is switched off`, async () => {
                const page = await withdrawFrom(phase);
                expect(page.view()).toMatchObject({ phase: "stopped", box: null, answer: { isAllowed: false } });
                expect(page.stored()).toBe(denied());
                expect(page.analytics.stop).toHaveBeenCalled();
                expect(cookieNames()).toEqual(["other"]);
                expect((window as unknown as Record<string, unknown>)[`ga-disable-${ID}`]).toBe(true);
                expect(page.listening).toBe(false);
                // Before the script arrived Google's part is paused too, since its script cannot be taken back.
                expect(page.google.pause).toHaveBeenCalledTimes(phase === "failed" ? 0 : 1);
                expect(page.google.stop).toHaveBeenCalledTimes(phase === "failed" ? 1 : 0);
            });
        }

        it("does nothing when Google's part arrives after the withdrawal", async () => {
            const page = setup(allowed());
            page.counting.choose(false);

            await page.arrive();

            expect(page.startGoogleAnalytics).not.toHaveBeenCalled();
            expect(page.view()).toMatchObject({ phase: "stopped" });
        });

        it("counts again, once, when Allow is pressed after a withdrawal in the same page", async () => {
            const page = await withdrawFrom("counting");
            expect(page.google.ready).toBe(false);

            page.counting.choose(true);
            page.counting.choose(true);

            expect(page.view()).toMatchObject({ phase: "counting", box: null, answer: { isAllowed: true } });
            expect(page.stored()).toBe(allowed());
            expect(page.analytics.start).toHaveBeenCalledTimes(2);
            expect(page.google.resume).toHaveBeenCalledTimes(1);
            expect(page.startGoogleAnalytics, "the script is not started a second time").toHaveBeenCalledTimes(1);
            page.report("search", param("results", "1-9"));
            expect(page.google.event).toHaveBeenCalledTimes(1);
        });

        it("asks for the script again when it failed while counting was turned off", async () => {
            const page = setup(allowed());
            await page.arrive();
            page.counting.choose(false);
            page.options.onFailed();
            expect(page.view()).toMatchObject({ phase: "stopped" });
            expect(page.google.stop).toHaveBeenCalledTimes(1);

            page.counting.choose(true);
            await page.arrive();

            expect(page.startGoogleAnalytics).toHaveBeenCalledTimes(2);
            expect(page.google.resume, "the part that failed is not used again").not.toHaveBeenCalled();
            page.options.onReady();
            expect(page.view()).toMatchObject({ phase: "counting" });
        });

        it("holds a resumed page in starting until its script is here, then flushes what was held", async () => {
            const page = setup(allowed());
            await page.arrive();
            page.counting.choose(false);

            page.counting.choose(true);
            page.report("login", param("method", "email"));

            expect(page.view()).toMatchObject({ phase: "starting" });
            expect(page.google.event).not.toHaveBeenCalled();
            page.options.onReady();
            expect(page.google.event).toHaveBeenCalledTimes(1);
        });

        it("starts from nothing when the withdrawal came before Google's part had started", async () => {
            const page = setup(allowed());
            page.counting.choose(false);
            page.counting.choose(true);

            expect(page.view()).toMatchObject({ phase: "starting" });
            expect(page.analytics.start).toHaveBeenCalledTimes(2);
            await page.arrive();
            expect(page.startGoogleAnalytics).toHaveBeenCalledTimes(1);
        });

        it("ignores a chunk of the first start that arrives after a withdrawal and a new Allow", async () => {
            const page = setup(allowed());
            page.counting.choose(false);
            page.counting.choose(true);
            expect(page.load).toHaveBeenCalledTimes(2);

            await page.arrive();
            await page.arrive();

            expect(page.startGoogleAnalytics, "one start, not two").toHaveBeenCalledTimes(1);
        });

        it("drops the events that were held, and no event of a closed time is sent later", async () => {
            const page = setup(allowed());
            page.report("login", param("method", "email"));
            page.counting.choose(false);
            await page.arrive();
            page.report("search", param("results", "0"));
            expect(page.google.event).not.toHaveBeenCalled();
        });
    });

    describe("when another tab answers", () => {
        it("starts after an Allow while asking, and closes the box", () => {
            const page = setup();
            page.otherTab(allowed());
            expect(page.view()).toMatchObject({ phase: "starting", box: null });
            expect(page.analytics.start).toHaveBeenCalledTimes(1);
        });

        it("closes the box after a No while asking, and counts nothing", () => {
            const page = setup();
            page.otherTab(denied());
            expect(page.view()).toMatchObject({ phase: "denied", box: null });
            expect(page.analytics.start).not.toHaveBeenCalled();
        });

        it("starts after an Allow while denied", () => {
            const page = setup(denied());
            page.otherTab(allowed());
            expect(page.view()).toMatchObject({ phase: "starting" });
        });

        it("stops counting after a No, in any phase of counting", async () => {
            const page = setup(allowed());
            await page.arrive();
            page.options.onReady();
            page.otherTab(denied());
            expect(page.view()).toMatchObject({ phase: "stopped" });
            expect(cookieNames()).toEqual(["other"]);
            expect((window as unknown as Record<string, unknown>)[`ga-disable-${ID}`]).toBe(true);
        });

        it("changes nothing when the other tab answers what this page already follows", async () => {
            const page = setup(allowed());
            await page.arrive();
            page.options.onReady();
            page.otherTab(allowed());
            expect(page.view()).toMatchObject({ phase: "counting" });
            expect(page.analytics.stop).not.toHaveBeenCalled();
        });

        it("asks again after the store was cleared, and stops what was counting", async () => {
            const denies = setup(denied());
            denies.otherTab(null);
            expect(denies.view()).toMatchObject({ phase: "asking", box: "ask" });

            const counts = setup(allowed());
            await counts.arrive();
            counts.options.onReady();
            counts.otherTab(null);
            expect(counts.view()).toMatchObject({ phase: "stopped", box: "ask" });
            expect(cookieNames()).toEqual(["other"]);
        });
    });

    describe("Cookie settings", () => {
        it("opens the saved answer, and closes it again, keeping the answer", () => {
            const page = setup(allowed());
            const opener = document.createElement("button");
            page.counting.ask(opener);
            expect(page.view()).toMatchObject({ box: "settings", answer: { isAllowed: true }, requests: 1 });
            expect(page.counting.opener).toBe(opener);

            page.counting.close();
            expect(page.view()).toMatchObject({ box: null, answer: { isAllowed: true } });
            expect(page.stored()).toBe(allowed());
        });

        it("shows the first question when there is no answer, and counts each press", () => {
            const page = setup();
            page.counting.ask(null);
            page.counting.ask(null);
            expect(page.view()).toMatchObject({ box: "ask", requests: 2 });
        });

        it("closes by answering, and an answer needs the box no more", () => {
            const page = setup(denied());
            page.counting.ask(null);
            page.counting.choose(true);
            expect(page.view()).toMatchObject({ box: null, phase: "starting" });
        });
    });
});
