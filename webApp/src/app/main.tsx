// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import "./styles/index.css";
import { createRoot } from "react-dom/client";
import { App } from "./App";
import { startOnce } from "./bridge/start";
import { Router } from "./router/router";
import { strings } from "./strings";

const root = document.getElementById("root");
if (!root) throw new Error("index.html has no #root");

try {
    // Kotlin reads and removes a sign-in return marker from the address first, before the router reads it.
    const app = startOnce();
    const router = new Router(app.routes, window, import.meta.env.BASE_URL, app.startPath ?? null);
    createRoot(root, { onCaughtError: reportCaught }).render(<App app={app} router={router} />);
} catch (error) {
    const message = document.createElement("p");
    message.className = "bd-start-failed";
    message.setAttribute("role", "alert");
    message.textContent = strings.startFailed;
    root.replaceChildren(message);
    throw error;
}

/**
 * A part of the app that failed to draw shows a message in its place. The console gets only the kind of error, since
 * its message may carry what someone typed, except in development builds.
 */
function reportCaught(error: unknown): void {
    if (import.meta.env.DEV) {
        console.error(error);
        return;
    }
    console.error(
        `Braindance: part of the page could not be drawn (${error instanceof Error ? error.name : "unknown"})`,
    );
}
