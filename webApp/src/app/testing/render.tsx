// SPDX-License-Identifier: MPL-2.0

import { render, screen } from "@testing-library/react";
import { App } from "../App";
import { Router } from "../router/router";
import { type FakeApp, fakeApp } from "./fakes";

/** Renders the whole app at [path], with the router following this window's history. */
export async function renderApp(path = "/", fake: FakeApp = fakeApp(), basePath = "/") {
    window.history.replaceState(null, "", path);
    const router = new Router(fake.app.routes, window, basePath, fake.app.startPath ?? null);
    const view = render(<App app={fake.app} router={router} preferences={fake.preferences} />);
    // The page's code loads lazily; the page is there once its heading is.
    await screen.findByRole("heading", { level: 1 });
    return { ...view, router, fake };
}

/** Resolves on the browser's next popstate, which jsdom fires after history.back() or forward(). */
export function nextPopState(): Promise<PopStateEvent> {
    return new Promise((resolve) => window.addEventListener("popstate", resolve, { once: true }));
}
