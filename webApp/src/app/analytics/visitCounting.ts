// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { EventParameter, PageRef } from "braindance";
import { createContext, createElement, type ReactNode, useContext, useMemo, useSyncExternalStore } from "react";
import { Cell, type Preferences, type Store } from "../bridge/preferences";
import { report } from "../errors/errorReports";
import type { readArrival, VisitEntry } from "./arrival";
import type { GoogleAnalytics, GoogleAnalyticsOptions, PageSource } from "./googleAnalytics";
import { removeGoogleCookies } from "./googleCookies";

/**
 * Whether the page counts visits, and what the person was asked. Nothing from Google loads, and nothing is stored but
 * the answer, until someone presses Allow. The answer is kept by `bridge/preferences.ts`, and what it means (yes, no,
 * for how long, under which version of the text) is the shared Kotlin code's. This module holds the page's states.
 *
 * Off: the build has no measurement ID, or the browser cannot keep an answer. Asking: no answer that still holds.
 * Denied: No thanks. Starting: Allow, and the script is on its way. Counting. Failed: Allow, but the script did not
 * load. Stopped: withdrawn after Starting, Counting or Failed. An Allow after that counts again at once, under a new
 * visitor number, since the old one was deleted with its cookie.
 */
export type CountingPhase = "asking" | "denied" | "starting" | "counting" | "failed" | "stopped";

/** What the box shows: the first question, or the saved answer after "Cookie settings" was pressed. */
export type BoxMode = "ask" | "settings";

export interface VisitCountingView {
    readonly phase: CountingPhase;
    /** What the box shows now, or null for no box. */
    readonly box: BoxMode | null;
    /** The saved answer, or null when there is none that still holds. */
    readonly answer: { readonly isAllowed: boolean; readonly on: string } | null;
    /** How many times "Cookie settings" was pressed, so a box that is open already can take the focus again. */
    readonly requests: number;
}

/** What the page's counting offers to the box and the two links that open it. */
export interface VisitCounting {
    readonly view: Store<VisitCountingView>;
    /** Saves the answer. The first answer in a page starts or stops counting at once. */
    choose(isAllowed: boolean): void;
    /** Opens the box with the saved answer. [opener] is the control that asked, which gets the focus back. */
    ask(opener: HTMLElement | null): void;
    /** Closes the box that [ask] opened. */
    close(): void;
    /** The control that opened the box, while it is open. */
    readonly opener: HTMLElement | null;
}

/** The most events held while the script loads. A sign-in that returns from Google reports before it is here. */
export const MAX_HELD_EVENTS = 20;

export interface VisitCountingParts {
    measurementId: string;
    analytics: {
        isAllowed(storedChoice: string | null): boolean | null | undefined;
        choiceToStore(isAllowed: boolean): string;
        answeredOn(storedChoice: string | null): string | null | undefined;
        start(listener: (name: string, parameters: EventParameter[]) => void): void;
        stop(): void;
        page(page: PageRef): { readonly name: string; readonly path: string } | null | undefined;
    };
    choice: Preferences["analyticsChoice"];
    pages: PageSource;
    entry: VisitEntry;
    origin: string;
    /** Loads Google's part when the page has finished loading. A test brings its own. */
    load?: () => Promise<{
        startGoogleAnalytics(options: GoogleAnalyticsOptions): GoogleAnalytics;
        readArrival: typeof readArrival;
    }>;
}

/** The page's counting, or null when counting is off: no ID in the build, or an answer could not be kept. */
export function createVisitCounting(parts: VisitCountingParts): VisitCounting | null {
    const { measurementId, analytics, choice } = parts;
    if (!measurementId || !choice.readable) return null;
    let phase: CountingPhase = "asking";
    let reopened = false;
    let requests = 0;
    let opener: HTMLElement | null = null;
    let held: Array<[string, EventParameter[]]> = [];
    // Google's part, once it was started, which is when its script was asked for. Null before that and after a failure.
    let counting: GoogleAnalytics | null = null;
    // Grows at every start and at every stop before Google's part started, so a chunk that arrives late is ignored.
    let run = 0;

    const allowed = () => analytics.isAllowed(choice.state.get()) ?? null;
    const compute = (): VisitCountingView => {
        const word = choice.state.get();
        const isAllowed = allowed();
        const on = analytics.answeredOn(word) ?? null;
        const answer = isAllowed !== null && on !== null ? { isAllowed, on } : null;
        // Without an answer the question is the box, however it was opened.
        const box = answer === null ? "ask" : reopened ? "settings" : null;
        return { phase, box, answer, requests };
    };
    const view = new Cell(compute());
    const refresh = () => view.set(compute());

    const forward = (name: string, parameters: EventParameter[]) => {
        try {
            // Events wait until the script is here and the first page is counted, since before that the tag has no
            // address of the page to send them with. They are never handed to the tag early.
            if (phase === "counting" && counting) counting.event(name, parameters);
            else if (held.length < MAX_HELD_EVENTS) held.push([name, parameters]);
        } catch (error) {
            // Google's code takes over parts of the page and must never change the result of a sign-in, a save or a search.
            report(error);
        }
    };

    const start = () => {
        phase = "starting";
        const mine = ++run;
        // Open at once, before anything renders: a sign-in that comes back from Google reports before the script is here.
        analytics.start(forward);
        const begin = () => {
            if (mine !== run) return;
            const load = parts.load ?? (() => import("./googleAnalytics"));
            load().then(
                (google) => {
                    if (mine !== run) return;
                    counting = google.startGoogleAnalytics({
                        measurementId,
                        pages: parts.pages,
                        countedPage: (page) => analytics.page(page) ?? null,
                        arrival: google.readArrival(parts.entry),
                        origin: parts.origin,
                        onReady: () => {
                            if (mine !== run || phase !== "starting") return;
                            phase = "counting";
                            const waiting = held;
                            held = [];
                            for (const [name, parameters] of waiting) forward(name, parameters);
                            refresh();
                        },
                        onFailed: () => fail(mine),
                    });
                },
                () => fail(mine),
            );
        };
        if (document.readyState === "complete") begin();
        else window.addEventListener("load", begin, { once: true });
    };

    /**
     * The script or its chunk did not load: counting stays off, and the events held are dropped. When it was withdrawn
     * while the script was on its way, the phase stays Stopped, and the next Allow asks for the script again.
     */
    const fail = (mine: number) => {
        if (mine !== run || (phase !== "starting" && phase !== "stopped")) return;
        run += 1;
        held = [];
        counting?.stop();
        counting = null;
        if (phase === "stopped") return;
        analytics.stop();
        phase = "failed";
        refresh();
    };

    /**
     * Stops in one step: nothing is counted from here on, held events are dropped, and Google's cookies are removed. What
     * Google's script collected in the few seconds before may still leave, which the privacy page says. Google's part,
     * once started, is only paused, since its script cannot be unloaded, and a later Allow resumes it. Before it
     * started there is nothing to pause, and what was on its way is ignored.
     */
    const stop = () => {
        analytics.stop();
        held = [];
        if (counting) counting.pause();
        else run += 1;
        (window as unknown as Record<string, boolean>)[`ga-disable-${measurementId}`] = true;
        removeGoogleCookies(measurementId);
        phase = "stopped";
    };

    /** An Allow after a withdrawal in the same page: Google's part counts again, or starts if it never did. */
    const resume = () => {
        if (!counting) return start();
        analytics.start(forward);
        counting.resume();
        phase = counting.ready ? "counting" : "starting";
    };

    const reconcile = () => {
        const isAllowed = allowed();
        const running = phase === "starting" || phase === "counting" || phase === "failed";
        if (isAllowed === true) {
            if (phase === "asking" || phase === "denied") start();
            else if (phase === "stopped") resume();
        } else if (running) {
            stop();
        } else if (isAllowed === false) {
            if (phase === "asking") phase = "denied";
        } else if (phase === "denied") {
            phase = "asking";
            removeGoogleCookies(measurementId);
        }
        refresh();
    };

    // The page loads with the answer that holds today. Without a valid one, or after a no, Google's cookies are removed.
    const first = allowed();
    if (first === true) start();
    else {
        phase = first === false ? "denied" : "asking";
        removeGoogleCookies(measurementId);
    }
    refresh();
    choice.state.subscribe(reconcile);

    return {
        view,
        choose(isAllowed) {
            reopened = false;
            choice.remember(analytics.choiceToStore(isAllowed));
            // An unchanged word raises no change, so the answer settles here as well.
            reconcile();
        },
        ask(from) {
            opener = from;
            reopened = true;
            requests += 1;
            refresh();
        },
        close() {
            reopened = false;
            refresh();
        },
        get opener() {
            return opener;
        },
    };
}

const VisitCountingContext = createContext<VisitCounting | null>(null);

export function VisitCountingProvider({ counting, children }: { counting: VisitCounting | null; children: ReactNode }) {
    return createElement(VisitCountingContext.Provider, { value: counting }, children);
}

/** The page's counting, or null when counting is off, and then neither the box nor its two links are drawn. */
export function useVisitCounting(): { counting: VisitCounting; view: VisitCountingView } | null {
    const counting = useContext(VisitCountingContext);
    const subscribe = useMemo(
        () => (counting ? (listener: () => void) => counting.view.subscribe(listener) : NEVER),
        [counting],
    );
    const read = useMemo(() => (counting ? () => counting.view.get() : NOTHING), [counting]);
    const view = useSyncExternalStore(subscribe, read);
    return counting && view ? { counting, view } : null;
}

const NEVER = () => () => {};
const NOTHING = (): VisitCountingView | null => null;
