// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { PageRef } from "braindance";
import type { RouterLocation } from "../router/router";
import type { Arrival } from "./arrival";
import { COOKIE_LIFE_SECONDS } from "./cookieLife";

// Loaded with this module, so the list of campaign words is not in the first download.
export { readArrival } from "./arrival";

/**
 * Google Analytics for the page, loaded only after someone pressed Allow and never in a build without a measurement
 * ID. It owns the order of `gtag` commands, the script, and the rules for when a page counts. Which events exist, and
 * when sign-in, search and the library report them, is the shared Kotlin code's. This module passes on what it is given.
 */

const SCRIPT_ADDRESS = "https://www.googletagmanager.com/gtag/js";

/**
 * The part of the Trusted Types API this module uses. TypeScript's DOM library has no types for it. A policy answers
 * with a TrustedScriptURL, which a script's `src` takes as it takes a string, so the answer is typed as one.
 */
interface ScriptUrlPolicy {
    createScriptURL(address: string): string;
}

interface TrustedTypesGlobal {
    trustedTypes?: {
        createPolicy(name: string, rules: ScriptUrlPolicy): ScriptUrlPolicy;
    };
}

/**
 * The only page code that sets a script's address, so the page's Trusted Types report has nothing of ours to name. It
 * vouches for the tag's one address and refuses any other. A browser without Trusted Types has no policy and takes the
 * address as it is.
 */
const scriptPolicy = (globalThis as TrustedTypesGlobal).trustedTypes?.createPolicy("braindance-analytics", {
    createScriptURL(address) {
        if (!address.startsWith(`${SCRIPT_ADDRESS}?id=`)) throw new TypeError("Not the analytics script");
        return address;
    },
});

/** What the counter needs of the router: where the app is, and a way to hear that it moved. */
export interface PageSource {
    getLocation(): RouterLocation;
    subscribe(listener: () => void): () => void;
}

export interface GoogleAnalyticsOptions {
    measurementId: string;
    pages: PageSource;
    /** How a page is counted: its name and its address without a username or a list's ID, or null for none. */
    countedPage: (page: PageRef) => { readonly name: string; readonly path: string } | null;
    arrival: Arrival;
    /** This site's origin, which every counted address starts with. */
    origin: string;
    /** The script is here and the first page has been counted: events may pass now. */
    onReady: () => void;
    /** The script did not load. */
    onFailed: () => void;
}

export interface GoogleAnalytics {
    /** Reports one shared event with the parameters it names. Nothing is sent while paused. */
    event(name: string, parameters: ReadonlyArray<{ readonly name: string; readonly value: string }>): void;
    /** Whether the script is here and counting: loaded, and not paused. */
    readonly ready: boolean;
    /**
     * Counts nothing from now on: the tag is told that analytics storage is denied, and then `ga-disable` is set. The
     * script stays in the page, since it cannot be unloaded, and is silent.
     */
    pause(): void;
    /** Counts again after [pause], with a page view of the page that is open. */
    resume(): void;
    /** Counts nothing from now on, for good: also takes the script out of the page. */
    stop(): void;
}

interface GtagWindow {
    dataLayer: unknown[];
    gtag: (...command: unknown[]) => void;
    [disabled: `ga-disable-${string}`]: boolean;
}

/**
 * Starts counting. Every ad setting is denied from the first command and stays so, no account value is passed, and the
 * page's address and title are set by this module, from the first command on, so the tag never falls back to the
 * browser's own address and title, which can hold a list's or a profile's name: the address is the site's origin and
 * the counted path, and the title is the page's name. The first page view waits for the script, then grants analytics
 * storage, then counts the page that is open.
 */
export function startGoogleAnalytics(options: GoogleAnalyticsOptions): GoogleAnalytics {
    const { measurementId, pages, countedPage, arrival, origin } = options;
    const target = window as unknown as GtagWindow;
    const disabled = `ga-disable-${measurementId}` as const;
    delete target[disabled];
    target.dataLayer = [];
    // The tag reads the `arguments` object of each command, and an array does not do.
    target.gtag = function gtag() {
        // biome-ignore lint/complexity/noArguments: Google's tag needs the arguments object itself.
        target.dataLayer.push(arguments);
    };
    const { gtag } = target;
    let stopped = false;
    let paused = false;
    let loaded = false;
    let granted = false;
    let announced = false;
    let last: { key: number; path: string } | null = null;
    // Whether a page was ever counted: the campaign belongs to the first page view of the visit and to no other.
    let counted = false;
    let previousAddress = arrival.referrer;
    let unsubscribe = () => {};

    const addressOf = (path: string) => origin + path;

    /** How the page that is open is counted: its address and title, with the campaign on the first view only. */
    const fieldsOfOpenPage = (first: boolean) => {
        const location = pages.getLocation();
        const counted = (location.page && countedPage(location.page)) || { name: "NotFound", path: "/not-found" };
        const campaign = first && arrival.campaign ? `?${arrival.campaign}` : "";
        return {
            location,
            counted,
            fields: {
                page_location: addressOf(counted.path) + campaign,
                page_title: counted.name,
                page_referrer: previousAddress,
            },
        };
    };

    const countPage = () => {
        const location = pages.getLocation();
        const moved = last === null || location.path !== last.path;
        const opened =
            last !== null && location.key !== last.key && ["push", "replace", "pop"].includes(location.cause);
        if (!moved && !opened) return;
        const { counted: page, fields } = fieldsOfOpenPage(!counted);
        last = { key: location.key, path: location.path };
        counted = true;
        gtag("set", fields);
        gtag("event", "page_view");
        previousAddress = addressOf(page.path);
    };

    /** The script is here and nothing is paused: grant analytics storage, then count the page that is open. */
    const activate = () => {
        gtag("consent", "update", { analytics_storage: "granted" });
        granted = true;
        // After a pause the open page counts again, though it is the one that was counted last.
        last = null;
        countPage();
        unsubscribe = pages.subscribe(() => {
            if (!stopped && !paused) countPage();
        });
        if (!announced) {
            announced = true;
            options.onReady();
        }
    };

    // Everything is denied until the tag is here, and the ad settings never change.
    gtag("consent", "default", {
        ad_storage: "denied",
        ad_user_data: "denied",
        ad_personalization: "denied",
        analytics_storage: "denied",
    });
    gtag("set", {
        send_page_view: false,
        allow_google_signals: false,
        allow_ad_personalization_signals: false,
        // Host-only cookies, so the browser never sends them to the API's subdomain.
        cookie_domain: "none",
        cookie_expires: COOKIE_LIFE_SECONDS,
        cookie_flags: "SameSite=Lax;Secure",
        // The open page, so that whatever the tag sends first has the counted address and title and never the raw ones.
        ...fieldsOfOpenPage(true).fields,
    });
    gtag("js", new Date());
    // Without this nothing is sent. It carries no page field: one here would win over the `set` commands.
    gtag("config", measurementId);

    const script = document.createElement("script");
    script.async = true;
    script.setAttribute("fetchpriority", "low");
    const address = `${SCRIPT_ADDRESS}?id=${encodeURIComponent(measurementId)}`;
    script.src = scriptPolicy ? scriptPolicy.createScriptURL(address) : address;
    script.onload = () => {
        if (stopped) return;
        loaded = true;
        if (!paused) activate();
    };
    script.onerror = () => {
        if (!stopped) options.onFailed();
    };
    document.head.append(script);

    return {
        event(name, parameters) {
            if (stopped || paused || !loaded) return;
            gtag("event", name, Object.fromEntries(parameters.map((it) => [it.name, it.value])));
        },
        get ready() {
            return loaded && !paused && !stopped;
        },
        pause() {
            if (stopped || paused) return;
            paused = true;
            unsubscribe();
            // Denied first, then disabled: the other order lets the tag send a cookieless ping for the next event.
            if (granted) gtag("consent", "update", { analytics_storage: "denied" });
            granted = false;
            target[disabled] = true;
        },
        resume() {
            if (stopped || !paused) return;
            paused = false;
            delete target[disabled];
            if (loaded) activate();
        },
        stop() {
            if (stopped) return;
            stopped = true;
            unsubscribe();
            target[disabled] = true;
            script.remove();
        },
    };
}
