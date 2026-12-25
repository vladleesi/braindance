// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Opens every story of the built Storybook in headless Chrome and fails on any that shows Storybook's error panel, so a
// story that cannot render, such as one that lacks what its component reads from the app, fails the build and is not
// found by someone opening it. Run: WEB_STORYBOOK_DIR=<build/storybook> node --test src/e2eTest/stories.test.mjs
// Stories that already failed before this check existed are named in KNOWN_BROKEN. The check fails when one of them
// starts to render, so the list shrinks and never hides a new failure.

import assert from "node:assert/strict";
import { existsSync, readFileSync } from "node:fs";
import http from "node:http";
import { extname, join, normalize } from "node:path";
import { after, before, describe, it } from "node:test";
import { fileURLToPath } from "node:url";
import { launchChrome, sleep } from "./cdp.mjs";

const here = fileURLToPath(new URL(".", import.meta.url));
const root = process.env.WEB_STORYBOOK_DIR ?? join(here, "../../build/storybook");

/** The home hero's stories draw with a routes table that has no `about`, and its loading story reads the router. */
const KNOWN_BROKEN = new Set([
    "home-hero--desktop",
    "home-hero--phone",
    "home-hero--without-giveaways",
    "home-hero--loading",
]);

/** How long a story is watched after Storybook says it has rendered, and how many pages watch at once. */
const SETTLE_MS = 1000;
const PAGES = 4;

/** Records uncaught errors and unhandled rejections of the story's page for the check to read. */
const LATE_ERRORS = `
    window.__lateErrors = [];
    window.addEventListener('error', (event) => window.__lateErrors.push(String(event.message).slice(0, 160)));
    window.addEventListener('unhandledrejection', (event) =>
        window.__lateErrors.push(String(event.reason?.message ?? event.reason).slice(0, 160)));
`;

const TYPES = {
    ".html": "text/html",
    ".js": "text/javascript",
    ".mjs": "text/javascript",
    ".css": "text/css",
    ".json": "application/json",
    ".svg": "image/svg+xml",
    ".woff2": "font/woff2",
    ".png": "image/png",
};

let server;
let origin;
let chrome;
let ids;

describe("every story renders", () => {
    before(async () => {
        assert.ok(existsSync(join(root, "index.json")), `Build Storybook first: ${root} has no index.json`);
        const index = JSON.parse(readFileSync(join(root, "index.json"), "utf8"));
        ids = Object.values(index.entries)
            .filter((entry) => entry.type === "story")
            .map((entry) => entry.id);
        server = http.createServer((request, response) => {
            const path = normalize(decodeURIComponent(new URL(request.url ?? "/", "http://localhost").pathname));
            const file = join(root, path.endsWith("/") ? `${path}index.html` : path);
            if (!file.startsWith(root) || !existsSync(file)) {
                response.writeHead(404).end();
                return;
            }
            response.writeHead(200, { "content-type": TYPES[extname(file)] ?? "application/octet-stream" });
            response.end(readFileSync(file));
        });
        await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
        origin = `http://localhost:${server.address().port}`;
        chrome = await launchChrome();
    });

    after(async () => {
        await chrome?.close();
        server?.close();
    });

    it("shows no error panel for any story, but the ones named as already broken", async () => {
        assert.ok(ids.length > 50, `the index lists ${ids.length} stories`);
        const failed = [];
        const stillBroken = [];
        const queue = [...ids];
        // Each story is given time to finish after it looks ready, since an effect that fails later shows the panel or
        // throws then. A few pages share the wait, so the whole check costs about what one short wait per story would.
        const worker = async () => {
            const page = await chrome.newPage();
            try {
                // Errors that no handler caught, from the moment a story's page starts: they say a story broke even
                // when it keeps its panel closed.
                await page.send("Page.enable");
                await page.send("Page.addScriptToEvaluateOnNewDocument", { source: LATE_ERRORS });
                for (let id = queue.shift(); id !== undefined; id = queue.shift()) {
                    const message = await openStory(page, id);
                    if (message && KNOWN_BROKEN.has(id)) stillBroken.push(id);
                    else if (message) failed.push(`${id}: ${message}`);
                }
            } finally {
                await page.close();
            }
        };
        await Promise.all(Array.from({ length: PAGES }, worker));
        assert.deepEqual(failed.sort(), [], "these stories fail to render");
        const fixed = [...KNOWN_BROKEN].filter((id) => !stillBroken.includes(id));
        assert.deepEqual(fixed, [], "these stories render now: take them out of KNOWN_BROKEN");
    });
});

/** Opens a story and returns what is wrong with it, or an empty string once it has had time to settle. */
async function openStory(page, id) {
    await page.send("Page.navigate", { url: `${origin}/iframe.html?id=${id}&viewMode=story` });
    await page.waitFor(
        "document.body.classList.contains('sb-show-main') || document.body.classList.contains('sb-show-errordisplay')",
        20_000,
    );
    // Storybook says when its render and play function are over ("finished"). Then a wait for what an effect starts,
    // such as a request, a timer, or a state change after it, which fails later than the render does.
    await page
        .waitFor(
            `['finished', 'completed', 'errored', 'aborted'].includes(window.__STORYBOOK_PREVIEW__?.currentRender?.phase ?? 'finished')`,
            10_000,
        )
        .catch(() => {});
    await sleep(SETTLE_MS);
    const panel = await page.evaluate(
        `document.body.classList.contains('sb-show-errordisplay') ? (document.querySelector('#error-message')?.textContent ?? 'error') : ''`,
    );
    if (panel) return panel.trim().split("\n")[0];
    const late = await page.evaluate(`(window.__lateErrors ?? []).join(' | ')`);
    return late ? `an error was thrown after the story rendered: ${late}` : "";
}
