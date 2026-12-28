// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type BraindanceWeb, type PageRef, startBraindance, WebConfig } from "braindance";
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import type { Arrival } from "../analytics/arrival";
import { COOKIE_LIFE_SECONDS } from "../analytics/cookieLife";
import { type GoogleAnalytics, type PageSource, startGoogleAnalytics } from "../analytics/googleAnalytics";
import type { NavigationCause, RouterLocation } from "../router/router";

const ID = "G-E2E0000000";
const ORIGIN = "https://app.example.test";
const NOT_FOUND = { name: "NotFound", path: "/not-found" };

/** A router stand-in whose location the test moves. */
class FakePages implements PageSource {
    private listeners = new Set<() => void>();
    private current: RouterLocation = this.at(1, "/", "start");

    at(key: number, path: string, cause: NavigationCause, overlay: string | null = null): RouterLocation {
        const page = { kind: { name: path === "/" ? "Home" : path.slice(1) } } as unknown as PageRef;
        return { key, pageKey: key, path, page, overlay, from: null, cause };
    }

    getLocation = () => this.current;
    subscribe = (listener: () => void) => {
        this.listeners.add(listener);
        return () => {
            this.listeners.delete(listener);
        };
    };

    get listening() {
        return this.listeners.size;
    }

    /** Where the app is when the counter starts. */
    startAt(location: RouterLocation) {
        this.current = location;
    }

    moveTo(location: RouterLocation) {
        this.current = location;
        for (const listener of [...this.listeners]) listener();
    }
}

/** What the tag was told, each command as a plain array. */
const commands = () =>
    (window as unknown as { dataLayer: ArrayLike<unknown>[] }).dataLayer.map((it) => [...Array.from(it)]);
const events = () => commands().filter((it) => it[0] === "event");
const sets = () => commands().filter((it) => it[0] === "set");
const scripts = () => [...document.head.querySelectorAll("script")].filter((it) => it.src.includes("googletagmanager"));

describe("Google Analytics for the page", () => {
    let pages: FakePages;
    let ready = vi.fn<() => void>();
    let failed = vi.fn<() => void>();
    let started: GoogleAnalytics | undefined;
    const lookup = (page: PageRef) => ({
        name: page.kind.name,
        path: page.kind.name === "Home" ? "/" : `/${page.kind.name}`,
    });

    const start = (arrival: Arrival = { campaign: "", referrer: "" }) => {
        started = startGoogleAnalytics({
            measurementId: ID,
            pages,
            countedPage: lookup,
            arrival,
            origin: ORIGIN,
            onReady: ready,
            onFailed: failed,
        });
        return started;
    };
    const arrive = () => scripts()[0]?.onload?.(new Event("load"));

    beforeEach(() => {
        pages = new FakePages();
        ready = vi.fn<() => void>();
        failed = vi.fn<() => void>();
        delete (window as unknown as Record<string, unknown>).dataLayer;
        delete (window as unknown as Record<string, unknown>)[`ga-disable-${ID}`];
        document.title = "A list called Secret plans";
    });
    afterEach(() => {
        started?.stop();
        started = undefined;
        for (const script of scripts()) script.remove();
    });

    it("sets everything up in order before the script arrives, with every ad setting denied and nothing sent", () => {
        start();

        expect(commands()).toEqual([
            [
                "consent",
                "default",
                {
                    ad_storage: "denied",
                    ad_user_data: "denied",
                    ad_personalization: "denied",
                    analytics_storage: "denied",
                },
            ],
            [
                "set",
                {
                    send_page_view: false,
                    allow_google_signals: false,
                    allow_ad_personalization_signals: false,
                    cookie_domain: "none",
                    cookie_expires: COOKIE_LIFE_SECONDS,
                    cookie_flags: "SameSite=Lax;Secure",
                    // The open page is set from the start, so the tag never has to fall back to the raw address.
                    page_location: `${ORIGIN}/`,
                    page_title: "Home",
                    page_referrer: "",
                },
            ],
            ["js", expect.any(Date)],
            ["config", ID],
        ]);
        expect(events()).toEqual([]);
        expect(ready).not.toHaveBeenCalled();
    });

    it("sets the counted address and title before config, and sends no event before the script arrives", () => {
        document.title = "A list called Secret plans";
        start({ campaign: "utm_source=youtube", referrer: "https://www.youtube.com" });

        const order = commands().map((it) => String(it[0]));
        expect(order.indexOf("set")).toBeLessThan(order.indexOf("config"));
        const first = commands().find((it) => it[0] === "set" && (it[1] as Record<string, unknown>).page_location);
        expect(first?.[1]).toMatchObject({
            page_location: `${ORIGIN}/?utm_source=youtube`,
            page_title: "Home",
            page_referrer: "https://www.youtube.com",
        });
        expect(events(), "no event is queued for a tag that has not arrived").toEqual([]);
        expect(JSON.stringify(commands())).not.toContain("Secret plans");
    });

    it("counts the page that is open when the script arrives, not the one that was open when it was asked for", () => {
        start();
        pages.moveTo(pages.at(2, "/library", "push"));
        expect(events(), "a navigation while the script loads sends nothing").toEqual([]);

        arrive();

        expect(sets().at(-1)?.[1]).toMatchObject({ page_location: `${ORIGIN}/library`, page_title: "library" });
        expect(events()).toEqual([["event", "page_view"]]);
    });

    it("asks for the script by its path alone, with the ID, once, as a low priority file", () => {
        start();

        const [script, ...more] = scripts();
        expect(more).toEqual([]);
        expect(script?.src).toBe(`https://www.googletagmanager.com/gtag/js?id=${ID}`);
        expect(script?.async).toBe(true);
        expect(script?.getAttribute("fetchpriority")).toBe("low");
    });

    it("gives the config command no field, since a page field there would win over the later ones", () => {
        start();
        arrive();

        const config = commands().filter((it) => it[0] === "config");
        expect(config).toEqual([["config", ID]]);
    });

    it("grants analytics storage only after the script is here, and then counts the open page", () => {
        start();
        expect(commands().some((it) => it[0] === "consent" && it[1] === "update")).toBe(false);

        arrive();

        const order = commands().map((it) => (it[0] === "consent" ? `consent ${it[1]}` : String(it[0])));
        expect(order).toEqual(["consent default", "set", "js", "config", "consent update", "set", "event"]);
        expect(commands().find((it) => it[1] === "update")).toEqual([
            "consent",
            "update",
            { analytics_storage: "granted" },
        ]);
        expect(ready).toHaveBeenCalledTimes(1);
    });

    it("never grants an ad setting, and passes no account value, however many things happen", () => {
        const counting = start();
        arrive();
        pages.moveTo(pages.at(2, "/library", "push"));
        counting.event("login", [{ name: "method", value: "email" }]);

        const text = JSON.stringify(commands());
        expect(text).not.toMatch(/"ad_storage":"granted"|"ad_user_data":"granted"|"ad_personalization":"granted"/);
        expect(text).not.toMatch(/user_id|userId|email@|"id":/);
    });

    it("counts a page with its cleaned address and its name, never the tab's title", () => {
        start();
        arrive();

        expect(sets().at(-1)).toEqual(["set", { page_location: `${ORIGIN}/`, page_title: "Home", page_referrer: "" }]);
        expect(JSON.stringify(commands())).not.toContain("Secret plans");
        expect(events()).toEqual([["event", "page_view"]]);
    });

    it("counts a page that the app does not serve as NotFound at its own address", () => {
        start();
        arrive();

        pages.moveTo({ ...pages.at(2, "/no/such/page", "push"), page: null });

        expect(sets().at(-1)).toEqual([
            "set",
            { page_location: `${ORIGIN}${NOT_FOUND.path}`, page_title: NOT_FOUND.name, page_referrer: `${ORIGIN}/` },
        ]);
    });

    it("counts each page opened once: a new path, or a new entry by push, replace or Back", () => {
        start();
        arrive();
        const home = pages.getLocation();

        pages.moveTo(pages.at(2, "/a", "push"));
        pages.moveTo(pages.at(2, "/a", "push"));
        expect(events()).toHaveLength(2);

        pages.moveTo(pages.at(3, "/a", "replace"));
        pages.moveTo(pages.at(4, "/a", "pop"));
        expect(events(), "the same path in another entry by replace and pop").toHaveLength(4);

        pages.moveTo(pages.at(5, "/b", "address"));
        expect(events(), "a new path by any cause").toHaveLength(5);

        pages.moveTo(home);
        expect(events()).toHaveLength(6);
    });

    it("counts nothing for the media viewer, a repeated notification, or React drawing twice", () => {
        start();
        arrive();
        const open = pages.getLocation();

        pages.moveTo(pages.at(open.key, open.path, "overlay", "media"));
        pages.moveTo(pages.at(open.key, open.path, "overlay"));
        pages.moveTo({ ...open });
        pages.moveTo(pages.at(open.key, open.path, "start"));
        pages.moveTo(pages.at(7, open.path, "start"));

        expect(events()).toHaveLength(1);
    });

    it("sends the visit's referrer with the first page and each page's address with the next", () => {
        start({ campaign: "", referrer: "https://www.youtube.com" });
        arrive();
        expect(sets().at(-1)?.[1]).toMatchObject({ page_referrer: "https://www.youtube.com" });

        pages.moveTo(pages.at(2, "/library", "push"));
        expect(sets().at(-1)?.[1]).toMatchObject({ page_referrer: `${ORIGIN}/` });
        pages.moveTo(pages.at(3, "/library/lists", "push"));
        expect(sets().at(-1)?.[1]).toMatchObject({ page_referrer: `${ORIGIN}/library` });
    });

    it("puts the campaign on the first page view's address and on no other", () => {
        start({ campaign: "utm_source=youtube&utm_campaign=launch", referrer: "" });
        arrive();
        expect(sets().at(-1)?.[1]).toMatchObject({
            page_location: `${ORIGIN}/?utm_source=youtube&utm_campaign=launch`,
        });

        pages.moveTo(pages.at(2, "/library", "push"));
        expect(sets().at(-1)?.[1]).toMatchObject({ page_location: `${ORIGIN}/library` });
        expect(JSON.stringify(sets().slice(2))).not.toContain("utm_");
    });

    it("passes a shared event on with the parameters it names, as it was given", () => {
        const counting = start();
        arrive();

        counting.event("search", [{ name: "results", value: "10+" }]);
        counting.event("library_add", [{ name: "status", value: "wishlist" }]);
        counting.event("login", []);

        expect(events().slice(1)).toEqual([
            ["event", "search", { results: "10+" }],
            ["event", "library_add", { status: "wishlist" }],
            ["event", "login", {}],
        ]);
    });

    it("pauses at once: denied first, then disabled, and later pages and events send nothing", () => {
        const counting = start();
        arrive();
        const before = commands().length;
        // The flag is watched as it is set: "denied" must already be told by then, or the tag sends a cookieless ping.
        const flag = `ga-disable-${ID}`;
        const told: number[] = [];
        let value: unknown;
        Object.defineProperty(window, flag, {
            configurable: true,
            get: () => value,
            set: (next) => {
                told.push(commands().length - before);
                value = next;
            },
        });

        counting.pause();

        expect(commands().slice(before)).toEqual([["consent", "update", { analytics_storage: "denied" }]]);
        expect(told, "the flag is set once, after the consent update").toEqual([1]);
        expect((window as unknown as Record<string, unknown>)[flag]).toBe(true);
        expect(counting.ready).toBe(false);
        pages.moveTo(pages.at(2, "/library", "push"));
        counting.event("search", [{ name: "results", value: "1-9" }]);
        expect(commands()).toHaveLength(before + 1);
        expect(pages.listening).toBe(0);
        expect(scripts().length, "the script cannot be unloaded and stays").toBe(1);
    });

    it("resumes with the order that keeps the tag quiet: enabled, granted, then a page view of the open page", () => {
        const counting = start();
        arrive();
        pages.moveTo(pages.at(2, "/library", "push"));
        counting.pause();
        const before = commands().length;

        counting.resume();

        expect((window as unknown as Record<string, unknown>)[`ga-disable-${ID}`]).toBeUndefined();
        expect(
            commands()
                .slice(before)
                .map((it) => (it[0] === "consent" ? `consent ${it[1]}` : it[0])),
        ).toEqual(["consent update", "set", "event"]);
        expect(commands().slice(before)[0]).toEqual(["consent", "update", { analytics_storage: "granted" }]);
        expect(sets().at(-1)?.[1]).toMatchObject({ page_location: `${ORIGIN}/library`, page_title: "library" });
        expect(counting.ready).toBe(true);
        expect(ready, "the page is told it is ready once").toHaveBeenCalledTimes(1);
        pages.moveTo(pages.at(3, "/news", "push"));
        expect(events().at(-1)).toEqual(["event", "page_view"]);
        counting.event("search", [{ name: "results", value: "0" }]);
        expect(events().at(-1)).toEqual(["event", "search", { results: "0" }]);
    });

    it("pauses and resumes while the script is still loading, and grants only when it has arrived and is not paused", () => {
        const counting = start();
        counting.pause();
        expect(
            commands().some((it) => it[1] === "update"),
            "nothing was granted, so nothing is denied",
        ).toBe(false);
        arrive();
        expect(commands().some((it) => it[1] === "update")).toBe(false);
        expect(events()).toEqual([]);
        expect(ready).not.toHaveBeenCalled();

        counting.resume();

        expect(commands().filter((it) => it[1] === "update")).toEqual([
            ["consent", "update", { analytics_storage: "granted" }],
        ]);
        expect(events()).toEqual([["event", "page_view"]]);
        expect(ready).toHaveBeenCalledTimes(1);
    });

    it("stops for good: the script goes out of the page and nothing resumes it", () => {
        const counting = start();
        arrive();
        const before = commands().length;

        counting.stop();
        counting.resume();
        pages.moveTo(pages.at(2, "/library", "push"));

        expect(commands()).toHaveLength(before);
        expect(scripts()).toEqual([]);
        expect((window as unknown as Record<string, unknown>)[`ga-disable-${ID}`]).toBe(true);
    });

    it("sends nothing and grants nothing when it stops while the script is still loading", () => {
        const counting = start();
        const script = scripts()[0];

        counting.stop();
        script?.onload?.(new Event("load"));

        expect(commands().some((it) => it[1] === "update")).toBe(false);
        expect(events()).toEqual([]);
        expect(ready).not.toHaveBeenCalled();
        expect(pages.listening).toBe(0);
    });

    it("says once that the script did not load, and says nothing after it was stopped", () => {
        start();
        scripts()[0]?.onerror?.(new Event("error"));
        expect(failed).toHaveBeenCalledTimes(1);

        const second = start();
        const secondScript = scripts().at(-1);
        second.stop();
        secondScript?.onerror?.(new Event("error"));
        expect(failed).toHaveBeenCalledTimes(1);
    });
});

describe("Google Analytics with the compiled Kotlin rules", () => {
    let app: BraindanceWeb;
    const listId = "9b2e7c1a-4d5f-4a60-8b1c-2f3e4d5c6b7a";

    beforeAll(() => {
        app = startBraindance(new WebConfig("", "", false, "0.41.0", null, false));
    });

    it("counts a list and a profile without their ID and username, and a game with its public ID", () => {
        const pages = new FakePages();
        pages.startAt({
            key: 1,
            pageKey: 1,
            path: "/",
            page: app.routes.resolve("/") ?? null,
            overlay: null,
            from: null,
            cause: "start",
        });
        const counting = startGoogleAnalytics({
            measurementId: ID,
            pages,
            countedPage: (page) => app.analytics.page(page) ?? null,
            arrival: { campaign: "", referrer: "" },
            origin: ORIGIN,
            onReady: () => {},
            onFailed: () => {},
        });
        scripts()[0]?.onload?.(new Event("load"));
        const addresses: string[] = [];
        let key = 1;
        for (const path of [
            `/lists/${listId}`,
            "/u/lists",
            `/u/ann/lists/${listId}`,
            "/games/1942",
            "/library/lists",
            // The first 8 characters of a list's ID are as much a part of it as the whole ID.
            `/u/ann/lists/${listId.slice(0, 8)}`,
        ]) {
            const page = app.routes.resolve(path);
            key += 1;
            pages.moveTo({
                key,
                pageKey: key,
                path,
                page: page ?? null,
                overlay: null,
                from: null,
                cause: "push",
            });
            addresses.push((sets().at(-1)?.[1] as { page_location: string } | undefined)?.page_location ?? "none");
        }
        counting.stop();
        for (const script of scripts()) script.remove();

        expect(addresses).toEqual([
            `${ORIGIN}/lists/:id`,
            `${ORIGIN}/u/:handle`,
            `${ORIGIN}/u/:handle/lists/:id`,
            `${ORIGIN}/games/1942`,
            `${ORIGIN}/library/lists`,
            `${ORIGIN}/u/:handle/lists/:id`,
        ]);
        expect(JSON.stringify(commands())).not.toContain(listId);
        expect(JSON.stringify(commands())).not.toContain(listId.slice(0, 8));
    });
});

describe("The analytics script under Trusted Types", () => {
    const address = `https://www.googletagmanager.com/gtag/js?id=${ID}`;
    type Rules = { createScriptURL(address: string): string };
    const options = (pages: FakePages) => ({
        measurementId: ID,
        pages,
        countedPage: (page: PageRef) => ({ name: page.kind.name, path: "/" }),
        arrival: { campaign: "", referrer: "" },
        origin: ORIGIN,
        onReady: () => undefined,
        onFailed: () => undefined,
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        vi.resetModules();
        for (const script of scripts()) script.remove();
    });

    it("makes one policy, which vouches for the tag's address and for no other", async () => {
        const made: Array<{ name: string; rules: Rules }> = [];
        const vouched: string[] = [];
        vi.stubGlobal("trustedTypes", {
            createPolicy: (name: string, rules: Rules) => {
                made.push({ name, rules });
                return {
                    createScriptURL: (given: string) => {
                        vouched.push(given);
                        return rules.createScriptURL(given);
                    },
                };
            },
        });
        vi.resetModules();
        const fresh = await import("../analytics/googleAnalytics");

        fresh.startGoogleAnalytics(options(new FakePages())).stop();
        fresh.startGoogleAnalytics(options(new FakePages())).stop();

        expect(made.map((policy) => policy.name)).toEqual(["braindance-analytics"]);
        expect(vouched).toEqual([address, address]);
        const rules = made[0]?.rules as Rules;
        expect(rules.createScriptURL(address)).toBe(address);
        for (const other of [
            "https://www.googletagmanager.com/gtm.js?id=GTM-X",
            "https://www.googletagmanager.com.example.test/gtag/js?id=G-X",
            "https://example.test/gtag/js?id=G-X",
            "data:text/plain,1",
            "/gtag/js",
        ]) {
            expect(() => rules.createScriptURL(other), other).toThrow();
        }
    });

    it("takes the address as it is in a browser without Trusted Types", async () => {
        vi.stubGlobal("trustedTypes", undefined);
        vi.resetModules();
        const fresh = await import("../analytics/googleAnalytics");

        const counter = fresh.startGoogleAnalytics(options(new FakePages()));

        expect(scripts().map((script) => script.src)).toEqual([address]);
        counter.stop();
    });
});
