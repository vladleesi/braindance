// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Screenshots of the web app's main pages for a local, advisory comparison. Never a gate, and never committed.
// Run through Gradle on a fixtures build: ./gradlew -PAPI_FIXTURES=true :webApp:webShots
// With -PwebShotsCompare=<directory of approved captures> it lists the screens that differ, with the share of pixels
// that changed, and writes a diff image of each to build/e2e/shots/diff. Captures from one machine compare exactly;
// another machine renders text differently, so compare only with captures made on this one.
// The page's clock, time zone, language, and motion are fixed, so the same build gives the same pixels.

import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { existsSync, mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { launchChrome, sleep } from "./cdp.mjs";

const here = fileURLToPath(new URL(".", import.meta.url));
const dist = process.env.WEB_E2E_DIST ?? join(here, "../../build/dist/web");
const out = process.env.WEB_SHOTS_OUT ?? join(here, "../../build/e2e/shots");
const compareIndex = process.argv.indexOf("--compare");
const approved = compareIndex > 0 ? resolve(process.argv[compareIndex + 1] ?? "") : null;

const PAGES = {
    home: "/",
    discover: "/discover",
    popular: "/popular",
    "all-time": "/all-time",
    giveaways: "/giveaways",
    events: "/events",
    releases: "/releases",
    news: "/news",
    game: "/games/101",
    giveaway: "/giveaway/501",
    event: "/events/3",
    "sign-in": "/sign-in",
    profile: "/profile",
    // Someone else's public profile, which the sample data has with its tabs and lists.
    user: "/u/pixel_moth",
    // A guest's library: the invitation. The signed-in states need the API.
    library: "/library",
    "library-lists": "/library/lists",
    "not-found": "/games/99999",
};
const WIDTHS = [1920, 1440, 1180, 820, 600, 390, 320];
const STABLE_ATTEMPTS = 5;
const THEMES = ["dark", "light"];
// Noon on 1 December 2026, UTC: the fixture data's event times follow the page's clock.
const NOW = Date.UTC(2026, 11, 1, 12);

async function capture(path, width, theme) {
    const page = await chrome.newPage({ width, height: 900 });
    try {
        await page.send("Emulation.setEmulatedMedia", {
            features: [
                { name: "prefers-color-scheme", value: theme },
                { name: "prefers-reduced-motion", value: "reduce" },
            ],
        });
        await page.send("Emulation.setTimezoneOverride", { timezoneId: "UTC" });
        await page.send("Emulation.setLocaleOverride", { locale: "en-US" });
        await page.send("Page.addScriptToEvaluateOnNewDocument", { source: frozenClock });
        await page.send("Page.enable");
        await page.send("Page.navigate", { url: base + path });
        const ready = (condition) =>
            page.waitFor(condition).catch((error) => {
                throw new Error(`${path} at ${width} in ${theme}: ${error.message}`);
            });
        await ready("!!document.querySelector('h1') && !document.querySelector('.bd-skeleton')");
        await page.evaluate("document.fonts.ready.then(() => document.activeElement?.blur())");
        const height = Math.min(await page.evaluate("document.documentElement.scrollHeight"), 8000);
        await page.resize(width, height);
        // Lazy images load once the taller viewport shows them. Those outside it, such as the end of a shelf on a
        // phone, never load and stay empty boxes.
        await ready(`[...document.images].every((img) => {
            const box = img.getBoundingClientRect();
            const shown = box.right > 0 && box.left < innerWidth && box.bottom > 0 && box.top < innerHeight;
            return !shown || img.complete;
        })`);
        // Late layout or a settling edge can change a few pixels, so a capture counts once the next one equals it.
        let previous = null;
        for (let attempt = 0; attempt < STABLE_ATTEMPTS; attempt++) {
            await sleep(300);
            const { data } = await page.send("Page.captureScreenshot", { format: "png" });
            if (data === previous) return Buffer.from(data, "base64");
            previous = data;
        }
        console.log(`${path} at ${width} in ${theme} did not settle: kept the last capture`);
        return Buffer.from(previous, "base64");
    } finally {
        await page.close();
    }
}

// Date without arguments and Date.now() give NOW; timers and performance.now() still run.
const frozenClock = `(() => {
    const Real = Date;
    class Frozen extends Real {
        constructor(...args) { super(...(args.length ? args : [${NOW}])); }
        static now() { return ${NOW}; }
    }
    globalThis.Date = Frozen;
})();`;

/** Lists the screens that differ from the approved ones, pixel by pixel, in a canvas in Chrome. */
async function compare() {
    const page = await chrome.newPage({ width: 400, height: 400 });
    const diffDir = join(out, "diff");
    mkdirSync(diffDir, { recursive: true });
    const rows = [];
    try {
        for (const file of readdirSync(out)
            .filter((name) => name.endsWith(".png"))
            .sort()) {
            const before = join(approved, file);
            if (!existsSync(before)) {
                rows.push(`${file}: new`);
                continue;
            }
            const result = await page.evaluate(
                `(${pixelDiff})(${JSON.stringify(dataUrl(before))}, ${JSON.stringify(dataUrl(join(out, file)))})`,
            );
            if (result.changed === 0 && result.sameSize) continue;
            const share = ((100 * result.changed) / result.total).toFixed(3);
            const size = result.sameSize ? "" : `size ${result.before} -> ${result.after}, `;
            rows.push(`${file}: ${size}${share}% of pixels changed`);
            writeFileSync(join(diffDir, file), Buffer.from(result.diff.split(",")[1], "base64"));
        }
        for (const file of readdirSync(approved).filter((name) => name.endsWith(".png"))) {
            if (!existsSync(join(out, file))) rows.push(`${file}: no longer captured`);
        }
    } finally {
        await page.close();
    }
    console.log(rows.length ? `Changed against ${approved}:\n${rows.join("\n")}` : `No changes against ${approved}.`);
    if (rows.length) console.log(`Diff images: ${diffDir}`);
}

const dataUrl = (file) => `data:image/png;base64,${readFileSync(file).toString("base64")}`;

// Runs in the page: draws both images and marks every differing pixel red on a faded copy of the new one.
const pixelDiff = async (beforeUrl, afterUrl) => {
    const load = async (url) => {
        const image = new Image();
        image.src = url;
        await image.decode();
        return image;
    };
    const [a, b] = await Promise.all([load(beforeUrl), load(afterUrl)]);
    const width = Math.max(a.width, b.width);
    const height = Math.max(a.height, b.height);
    const pixels = (image) => {
        const canvas = new OffscreenCanvas(width, height);
        const context = canvas.getContext("2d");
        context.drawImage(image, 0, 0);
        return context.getImageData(0, 0, width, height).data;
    };
    const [pa, pb] = [pixels(a), pixels(b)];
    const canvas = document.createElement("canvas");
    canvas.width = width;
    canvas.height = height;
    const context = canvas.getContext("2d");
    const diff = context.createImageData(width, height);
    let changed = 0;
    for (let i = 0; i < pa.length; i += 4) {
        const same = pa[i] === pb[i] && pa[i + 1] === pb[i + 1] && pa[i + 2] === pb[i + 2] && pa[i + 3] === pb[i + 3];
        if (!same) changed++;
        diff.data.set(same ? [pb[i] / 3, pb[i + 1] / 3, pb[i + 2] / 3, 255] : [255, 0, 0, 255], i);
    }
    context.putImageData(diff, 0, 0);
    return {
        changed,
        total: width * height,
        sameSize: a.width === b.width && a.height === b.height,
        before: `${a.width}x${a.height}`,
        after: `${b.width}x${b.height}`,
        diff: canvas.toDataURL("image/png"),
    };
};

const html = readFileSync(join(dist, "index.html"), "utf8");
assert.match(html, /img-src [^;]*data:/, `${dist} is not a fixtures build: build it with -PAPI_FIXTURES=true`);

rmSync(out, { recursive: true, force: true });
mkdirSync(out, { recursive: true });
const server = spawn(process.execPath, [join(here, "serve.mjs"), dist], { stdio: ["ignore", "pipe", "inherit"] });
const base = await new Promise((done) => server.stdout.once("data", (data) => done(String(data).trim())));
// Software raster in one pass, so the edges of scrolling rows draw the same way every time.
const chrome = await launchChrome([
    "--disable-gpu",
    "--disable-partial-raster",
    "--disable-threaded-scrolling",
    "--run-all-compositor-stages-before-draw",
]);
try {
    for (const width of WIDTHS) {
        for (const theme of THEMES) {
            for (const [name, path] of Object.entries(PAGES)) {
                const file = `${name}-${width}-${theme}.png`;
                writeFileSync(join(out, file), await capture(path, width, theme));
            }
        }
    }
    console.log(`${readdirSync(out).length} screens in ${out}`);
    if (approved) await compare();
} finally {
    await chrome.close();
    server.kill();
}
