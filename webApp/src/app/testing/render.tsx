// SPDX-License-Identifier: MPL-2.0

import { render, screen } from "@testing-library/react";
import { App } from "../App";
import { Router } from "../router/router";
import { type FakeApp, fakeApp } from "./fakes";

export const PAGE_LOAD_TIMEOUT_MS = 3000;

/** Renders the whole app at [path], with the router following this window's history. */
export async function renderApp(path = "/", fake: FakeApp = fakeApp(), basePath = "/") {
    window.history.replaceState(null, "", path);
    const router = new Router(fake.app.routes, window, basePath, fake.app.startPath ?? null);
    const view = render(<App app={fake.app} router={router} preferences={fake.preferences} />);
    // The page's code loads lazily; the page is there once its heading is. React holds a page that loads late back for
    // about 300 ms, and a page's first draw in a fresh test worker on a busy CI runner took the rest of the usual second,
    // so this wait alone allows three. Waits for what a test does keep the usual second.
    await screen.findByRole("heading", { level: 1 }, { timeout: PAGE_LOAD_TIMEOUT_MS });
    return { ...view, router, fake };
}

/** Resolves on the browser's next popstate, which jsdom fires after history.back() or forward(). */
export function nextPopState(): Promise<PopStateEvent> {
    return new Promise((resolve) => window.addEventListener("popstate", resolve, { once: true }));
}
