// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import "./styles/index.css";
import { createRoot } from "react-dom/client";
import { App } from "./App";
import { type Arrival, NO_ARRIVAL, readArrival } from "./analytics/arrival";
import { startVisitCounting } from "./analytics/startVisitCounting";
import { startOnce } from "./bridge/start";
import { listenForErrors, report } from "./errors/errorReports";
import { pageName, preloadPage } from "./router/pages";
import { Router } from "./router/router";
import { strings } from "./strings";

const root = document.getElementById("root");
if (!root) throw new Error("index.html has no #root");

// First, so that a failed start is reported too: the catch below rethrows, which raises the window's error event.
let router: Router | undefined;
listenForErrors(() => router?.getLocation().page?.kind.name ?? null);

// What the visit arrived with, read before the router rewrites the address and drops the query. Nothing is stored.
const entry = {
    search: window.location.search,
    referrer: document.referrer,
    origins: [
        window.location.origin,
        import.meta.env.VITE_WEB_ORIGIN,
        origin(import.meta.env.VITE_API_BASE_URL),
    ].filter((own): own is string => !!own),
};

try {
    // Kotlin reads and removes a sign-in return marker from the address first, before the router reads it.
    const app = startOnce();
    router = new Router(app.routes, window, import.meta.env.BASE_URL, app.startPath ?? null);
    // A sign-in return is not a visit that arrived from somewhere: the campaign and the referrer are gone with it.
    const arrival: Arrival =
        app.startPath != null ? NO_ARRIVAL : readArrival(entry.search, entry.referrer, entry.origins);
    // Counting starts before the first frame, so a sign-in that comes back from Google is not missed while it loads.
    const counting = startVisitCounting({ app, router, arrival });
    const view = <App app={app} router={router} counting={counting} />;
    const draw = () => createRoot(root, { onCaughtError: reportCaught }).render(view);
    // The page file of Home already shows the banner (webApp/home-frame.html). The first draw replaces it, so it waits
    // for Home's code, or the banner would give way to the loading state and come back. It must not hold this module
    // up with an await: Home's code imports from the same file and would wait for it in turn.
    const { page } = router.getLocation();
    if (root.hasChildNodes() && pageName(page) === "Home") preloadPage(page).then(draw).catch(failStart);
    else draw();
} catch (error) {
    failStart(error);
}

/** Says that the app could not start, in place of the page, and raises [error] for the reports. */
function failStart(error: unknown): never {
    const message = document.createElement("p");
    message.className = "bd-start-failed";
    message.setAttribute("role", "alert");
    message.textContent = strings.startFailed;
    document.getElementById("root")?.replaceChildren(message);
    throw error;
}

/** The origin of [address], or an empty string for none. */
function origin(address: string | undefined): string {
    try {
        return address ? new URL(address).origin : "";
    } catch {
        return "";
    }
}

/**
 * A part of the app that failed to draw shows a message in its place. The console gets only the kind of error, since
 * its message may carry what someone typed, except in development builds. It is also reported, in the shape that
 * `errors/sentry.ts` allows.
 */
function reportCaught(error: unknown): void {
    report(error);
    if (import.meta.env.DEV) {
        console.error(error);
        return;
    }
    console.error(
        `Braindance: part of the page could not be drawn (${error instanceof Error ? error.name : "unknown"})`,
    );
}
