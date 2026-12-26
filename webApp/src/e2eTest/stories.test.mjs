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

/** Stories that failed before this check existed. None are left, and the check stays so a new one is named here. */
const KNOWN_BROKEN = new Set([]);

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

    describe("the game hero's Wishlist pill", () => {
        // The longer "On wishlist" would wrap the pill to the next line, under the finger that pressed it.
        // The stories flip the pill as Kotlin does, so a real press shows it. jsdom lays nothing out, so this is the
        // browser's check: the pill and the pills before it keep their top and left, and on a phone so do the ones after.
        const PHONE_WIDTHS = [320, 360, 375, 390, 599];
        const STORIES = ["game-page-hero--not-in-library", "game-page-hero--phone"];

        async function pillsAfterPresses(page, id, width) {
            await page.send("Page.navigate", { url: `${origin}/iframe.html?id=${id}&viewMode=story` });
            await page.waitFor("!!document.querySelector('.bd-game-pill--wish')", 20_000);
            await page.evaluate("document.fonts.ready.then(() => true)");
            await sleep(300);
            const read = async () =>
                JSON.parse(
                    await page.evaluate(`JSON.stringify([...document.querySelectorAll('.bd-game-row__pills > *')].map((pill) => {
                        const box = pill.getBoundingClientRect();
                        return { text: pill.textContent.trim(), left: box.left, top: box.top, width: box.width };
                    }))`),
                );
            const states = [await read()];
            for (let press = 0; press < 2; press++) {
                await page.evaluate("document.querySelector('.bd-game-pill--wish').click()");
                await sleep(150);
                states.push(await read());
            }
            return states;
        }

        for (const [name, flags, scale] of [
            ["at the default text size", [], 1],
            ["at 200% text", ["--blink-settings=defaultFontSize=32"], 2],
        ]) {
            it(`does not move when it is pressed on a phone, ${name}`, async () => {
                const zoomed = await launchChrome(flags);
                try {
                    for (const id of STORIES) {
                        for (const width of PHONE_WIDTHS) {
                            const page = await zoomed.newPage({ width: width * scale, height: 900 });
                            try {
                                const states = await pillsAfterPresses(page, id, width);
                                const wish = states[0].findIndex((pill) => /wishlist/i.test(pill.text));
                                for (const [press, state] of states.entries()) {
                                    for (const [index, pill] of state.entries()) {
                                        const first = states[0][index];
                                        const label = `${id} at ${width}, press ${press}, "${first.text}"`;
                                        assert.equal(pill.top, first.top, `${label} keeps its row`);
                                        assert.equal(pill.left, first.left, `${label} keeps its left`);
                                        if (index === wish) assert.equal(pill.width, first.width, `${label} keeps its width`);
                                    }
                                }
                            } finally {
                                await page.close();
                            }
                        }
                    }
                } finally {
                    await zoomed.close();
                }
            });
        }

        // The width did the same from 600 px up: where a row is nearly full (672 to 688 and 772 to 792 px) the longer
        // words pushed the next pill to a new row. The widths are the ones of the default text size, and at 200% the
        // window is twice as wide, so 600 is the 1200 px window that still gets the wide layout's em breakpoints.
        const WIDE_WIDTHS = [600, 640, 672, 680, 688, 700, 772, 780, 792, 820, 900, 1000, 1200];
        const WIDE_STORIES = ["game-page-hero--not-in-library", "game-page-hero--on-wishlist"];

        for (const [name, flags, scale, widths] of [
            ["at the default text size", [], 1, WIDE_WIDTHS],
            ["at 200% text", ["--blink-settings=defaultFontSize=32"], 2, [600, 700, 800]],
        ]) {
            it(`keeps every pill on its row when it is pressed from 600 px, ${name}`, async () => {
                const zoomed = await launchChrome(flags);
                try {
                    for (const id of WIDE_STORIES) {
                        for (const width of widths) {
                            const page = await zoomed.newPage({ width: width * scale, height: 900 });
                            try {
                                const states = await pillsAfterPresses(page, id, width);
                                const wish = states[0].findIndex((pill) => /wishlist/i.test(pill.text));
                                for (const [press, state] of states.entries()) {
                                    for (const [index, pill] of state.entries()) {
                                        const first = states[0][index];
                                        const label = `${id} at ${width * scale} px, press ${press}, "${first.text}"`;
                                        assert.equal(pill.top, first.top, `${label} keeps its row`);
                                        if (index <= wish) assert.equal(pill.left, first.left, `${label} keeps its left`);
                                        if (index === wish) assert.equal(pill.width, first.width, `${label} keeps its width`);
                                    }
                                }
                            } finally {
                                await page.close();
                            }
                        }
                    }
                } finally {
                    await zoomed.close();
                }
            });
        }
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
