// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { render, screen } from "@testing-library/react";
import { App } from "../App";
import type { VisitCounting } from "../analytics/visitCounting";
import { Router } from "../router/router";
import { type FakeApp, fakeApp } from "./fakes";

export const PAGE_LOAD_TIMEOUT_MS = 3000;

/**
 * Renders the whole app at [path], with the router following this window's history. [counting] is the page's visit
 * counting, which the pages' tests leave off.
 */
export async function renderApp(
    path = "/",
    fake: FakeApp = fakeApp(),
    basePath = "/",
    counting: VisitCounting | null = null,
) {
    window.history.replaceState(null, "", path);
    const router = new Router(fake.app.routes, window, basePath, fake.app.startPath ?? null);
    const app = <App app={fake.app} router={router} preferences={fake.preferences} counting={counting} />;
    const view = render(app);
    // The page's code loads lazily; the page is there once its heading is. React holds a page that loads late back for
    // about 300 ms, and a page's first draw in a fresh test worker on a busy CI runner took the rest of the usual second,
    // so this wait alone allows three. Waits for what a test does keep the usual second.
    await screen.findByRole("heading", { level: 1 }, { timeout: PAGE_LOAD_TIMEOUT_MS });
    // The heading shows before React has run the page's effects, which subscribe it to its state. A state set in that gap
    // is drawn only once they run, so on a busy CI runner a test that looked at once still saw the old page. React runs
    // them before it renders again.
    view.rerender(app);
    return { ...view, router, fake };
}

/** Waits for another page that a test opened, whose code may still load. See [PAGE_LOAD_TIMEOUT_MS]. */
export function findPage(name: string | RegExp): Promise<HTMLElement> {
    return screen.findByRole("heading", { level: 1, name }, { timeout: PAGE_LOAD_TIMEOUT_MS });
}

/** Resolves on the browser's next popstate, which jsdom fires after history.back() or forward(). */
export function nextPopState(): Promise<PopStateEvent> {
    return new Promise((resolve) => window.addEventListener("popstate", resolve, { once: true }));
}
