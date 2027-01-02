// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The browser smoke test: loads a built web distribution in headless Chrome and walks its main journeys.
// Run through Gradle, which builds the distribution and passes the mode:
//   ./gradlew :webApp:webE2e                       offline: a production-form build whose API cannot be reached
//   ./gradlew -PAPI_FIXTURES=true :webApp:webE2e   fixtures: a build with the app's sample data
// Or directly: WEB_E2E_MODE=<fixtures|offline> WEB_E2E_DIST=<dir> node --test webApp/src/e2eTest/smoke.test.mjs
// The live mode walks a deployed staging site instead (./gradlew :webApp:webE2eLive): WEB_E2E_BASE_URL names it, and
// WEB_E2E_ACCESS_ID and WEB_E2E_ACCESS_SECRET its Cloudflare Access service token, which is added to the site's own
// requests and nothing else. It reaches only the site and the hosts the served page's policy names, sends nothing but
// GET requests, never signs in, and redacts the site, the API and the token from its output and artefacts.
// The theme journey loads Home with every file of the app blocked and checks that the inline theme script alone applies
// the stored theme under the page's own policy. A route-vector test checks that every page's one inline script matches
// the hash its policy allows. Every fixed page names the lazy page code it needs, and a direct load requests no other
// script.
// After every navigation each journey checks the page: no policy violation, uncaught exception or console error,
// only expected status codes, one h1, a language, alt text, named links and buttons, and no sideways scrolling. No
// request leaves this computer (see cdp.mjs), and any request to a host the mode does not allow fails the run. A
// failed journey leaves a screenshot, the DOM and its log in WEB_E2E_ARTIFACTS (default webApp/build/e2e).

import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { createHash } from "node:crypto";
import { mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import http from "node:http";
import https from "node:https";
import { join } from "node:path";
import { after, before, describe, it } from "node:test";
import { fileURLToPath } from "node:url";
import { findProblems, readContract } from "./analyticsCheck.mjs";
import { launchChrome, sleep } from "./cdp.mjs";

const here = fileURLToPath(new URL(".", import.meta.url));
const mode = process.env.WEB_E2E_MODE;
const dist = process.env.WEB_E2E_DIST ?? join(here, "../../build/dist/web");
const artifacts = join(process.env.WEB_E2E_ARTIFACTS ?? join(here, "../../build/e2e"), mode ?? "unknown");
const vectors = JSON.parse(readFileSync(join(here, "../edgeTest/route-vectors.json"), "utf8"));
// Every page file the site serves: the fixed addresses and the earlier ones the app rewrites to their replacements.
const pageFiles = [...vectors.fixed, ...Object.keys(vectors.legacy)];

// Records from the fixture data (core/src/apiFixtures): a game with videos, a giveaway, and an event.
const GAME = "/games/101";
const FIELD = "header input[type=search]";
const HOME_HEADING = "Discover your next obsession.";
// The only keys the app may keep in browser storage.
const STORAGE_KEYS = [
    "braindance.theme",
    "braindance.signedIn",
    "braindance.passkeys",
    "braindance.returnTo",
    "braindance.signOutPending",
    "braindance.changelogSeen",
    "braindance.developmentNoteHidden",
    "braindance.libraryView",
    "braindance.analyticsChoice",
];
const CHOICE_KEY = "braindance.analyticsChoice";

// The privacy policy, the services list, and the terms are folders of static files, and every account email loads the
// logo. They load nothing from the app, so their policy allows only the site's own images and stylesheet.
const LEGAL_PAGES = {
    "/privacy/": "Privacy Policy | Braindance",
    "/privacy/services/": "Services I use | Braindance",
    "/terms/": "Terms of Use | Braindance",
};
const LEGAL_POLICY = "default-src 'none'; img-src 'self'; style-src 'self'; base-uri 'self'; form-action 'none'";
const EMAIL_LOGO = "/email/braindance-wordmark.png";
const EMAIL_LOGO_SHA256 = "b0184bc43bc7977abb864d12b26fd8216087ba91f1d52464cdde07e3fe77e0cf";

// Home's banner is a section with game links too, but it is not a shelf.
const SHELF = "main section:not(.bd-hero)";
const SHELVES_WITH_CARDS = `[...document.querySelectorAll('${SHELF}')]
    .filter((s) => s.querySelector('a[href^="/games/"], a[href^="/giveaway/"], a[href^="/events/"]')).length`;
const LOAD_MORE = `[...document.querySelectorAll('main button')].some((b) => b.textContent.trim() === 'Load more')`;
const TRY_AGAIN_COUNT = `[...document.querySelectorAll('main button')]
    .filter((b) => b.textContent.trim() === 'Try again').length`;
// A page the app itself drew. Home's page file has a heading before any code arrives, under an empty bar of its own, and
// an error or a press that early finds no app to take it.
const APP_DRAWN = "!!document.querySelector('h1') && !document.querySelector('.bd-home-frame__bar')";
// What the browser logs when the API cannot be reached.
const API_FAILURE = /Failed to load resource: net::ERR_/;
// The live mode waits longer for real data, and searches once for a fixed word.
const live = mode === "live";
const LIVE_WAIT = 30_000;
const LIVE_SEARCH_WORD = "zelda";

let server;
let chrome;
let base;
let apiOrigin = null;
const requestedHosts = new Map();
// Live mode only: the service token's headers, the hosts the served policy allows, and the origins to redact with
// what replaces them: the site, its public address in the page's canonical link, and the API.
let access = {};
let policyHosts = [];
// What the build counts and reports with, read from the distribution: the measurement ID and the Sentry host, or null.
let reporting = { id: null, sentryHost: null };
// Read when the journeys are registered, since which of them exist depends on it.
if (!live && (mode === "fixtures" || mode === "offline")) reporting = readReporting();
// Every event the running journey would have sent to Google, from all its tabs, and what docs/analytics.md allows.
let sentEvents = [];
let tabs = 0;
const analyticsContract = readContract();
let liveOrigins = [];
let redactedOrigins = [];

/**
 * Whether a connect-src origin belongs to visit counting or error reports, which the build adds beside the API: Google
 * Analytics' two hosts, by exact text, and a Sentry project's EU ingest host. Never the API.
 */
function isReportingHost(origin) {
    return (
        origin === "https://www.google-analytics.com" ||
        origin === "https://region1.google-analytics.com" ||
        /^https:\/\/o[0-9]+\.ingest\.de\.sentry\.io$/.test(origin)
    );
}

/**
 * What the build counts visits and reports errors with. The policy names Google's script only in a build with a
 * measurement ID and a Sentry host only in one with a DSN, and the ID itself is in the page's own code.
 */
function readReporting() {
    const html = readFileSync(join(dist, "index.html"), "utf8");
    const policy = html.match(/<meta http-equiv="Content-Security-Policy"\s+content="([^"]*)"/)?.[1] ?? "";
    const connect = policy.split("; ").find((part) => part.startsWith("connect-src")) ?? "";
    const sentryOrigin = connect
        .split(" ")
        .slice(2)
        .find((origin) => /^https:\/\/o[0-9]+\.ingest\.de\.sentry\.io$/.test(origin));
    let id = null;
    if (/script-src [^;]*https:\/\/www\.googletagmanager\.com\/gtag\/js/.test(policy)) {
        const entry = html.match(/<script type="module" crossorigin src="\/(assets\/[^"]+\.js)"/)?.[1];
        id = readFileSync(join(dist, entry ?? ""), "utf8").match(/["'`](G-[A-Z0-9]{4,20})["'`]/)?.[1] ?? null;
        assert.ok(id, "a build that allows Google's script has a measurement ID in the page's code");
    }
    return { id, sentryHost: sentryOrigin ? new URL(sentryOrigin).host : null };
}

/** The distribution's content security policy, which tells a fixtures build from one that names an API. */
function checkMode() {
    if (live) return checkLive();
    assert.ok(["fixtures", "offline"].includes(mode), `WEB_E2E_MODE must be fixtures, offline or live, not ${mode}`);
    const html = readFileSync(join(dist, "index.html"), "utf8");
    const policy = html.match(/<meta http-equiv="Content-Security-Policy"\s+content="([^"]*)"/)?.[1] ?? "";
    const connect = policy.split("; ").find((part) => part.startsWith("connect-src")) ?? "";
    const origins = connect
        .split(" ")
        .slice(2)
        .filter((origin) => !isReportingHost(origin));
    const fixtures = /img-src [^;]*data:/.test(policy) && origins.length === 0;
    if (mode === "fixtures") {
        assert.ok(fixtures, `${dist} is not a fixtures build: build it with -PAPI_FIXTURES=true and no API URL`);
    } else {
        assert.ok(!fixtures && origins.length <= 1, `${dist} is a fixtures build: build it without API_FIXTURES`);
        apiOrigin = origins[0] ?? null;
    }
}

/** The live mode's site and token, from the environment. Messages name neither. */
function checkLive() {
    let url = null;
    try {
        url = new URL(process.env.WEB_E2E_BASE_URL ?? "");
    } catch {}
    const local = url?.protocol === "http:" && (url.hostname === "localhost" || url.hostname.endsWith(".localhost"));
    assert.ok(
        url &&
            (url.protocol === "https:" || local) &&
            url.pathname === "/" &&
            !url.search &&
            !url.hash &&
            !url.username,
        "WEB_E2E_BASE_URL must be an https:// origin, or http:// on a .localhost name for the self-test",
    );
    base = url.origin;
    const id = process.env.WEB_E2E_ACCESS_ID ?? "";
    const secret = process.env.WEB_E2E_ACCESS_SECRET ?? "";
    assert.ok(Boolean(id) === Boolean(secret), "Set both WEB_E2E_ACCESS_ID and WEB_E2E_ACCESS_SECRET, or neither");
    access = id ? { "CF-Access-Client-Id": id, "CF-Access-Client-Secret": secret } : {};
    liveOrigins = [base];
    redactedOrigins = [[base, "site.invalid"]];
}

/** Reads the served page's policy: the API is the origin connect-src names, and img-src adds the image hosts. */
async function readLivePolicy() {
    const page = await get("/");
    assert.equal(page.status, 200, "the site's page");
    const policy = page.text.match(/<meta http-equiv="Content-Security-Policy"\s+content="([^"]*)"/)?.[1] ?? "";
    const sources = (name) =>
        (policy.split(";").find((part) => part.trim().startsWith(`${name} `)) ?? "")
            .trim()
            .split(/\s+/)
            .slice(1)
            .filter((source) => /^https?:\/\/[^/*]+$/.test(source));
    const apis = sources("connect-src").filter((origin) => !isReportingHost(origin));
    apiOrigin = apis[0] ?? null;
    liveOrigins = [base, ...apis];
    const canonical = page.text.match(/<link rel="canonical" href="(https?:\/\/[^/"]+)/)?.[1];
    redactedOrigins = [
        [base, "site.invalid"],
        ...(canonical ? [[canonical, "site.invalid"]] : []),
        ...apis.map((origin) => [origin, "api.invalid"]),
    ];
    policyHosts = [...new Set([...apis, ...sources("img-src")].map((source) => new URL(source).host))];
}

async function startServer() {
    server = spawn(process.execPath, [join(here, "serve.mjs"), dist], { stdio: ["ignore", "pipe", "inherit"] });
    base = await new Promise((resolve, reject) => {
        server.stdout.once("data", (data) => resolve(String(data).trim()));
        server.once("exit", (code) => reject(new Error(`The test server stopped (${code})`)));
    });
}

describe(`web app in ${mode} mode`, () => {
    before(async () => {
        checkMode();
        rmSync(artifacts, { recursive: true, force: true });
        if (live) {
            await redacting(readLivePolicy)();
            const hosts = [base, ...liveOrigins, ...policyHosts.map((host) => `http://${host}`)];
            chrome = await launchChrome([], {
                reachableHosts: [...new Set(hosts.map((url) => new URL(url).hostname))],
            });
            return;
        }
        await startServer();
        chrome = await launchChrome();
    });

    after(async () => {
        await chrome?.close();
        server?.kill();
        const counts = [...requestedHosts].map(([host, count]) =>
            host === new URL(base ?? "http://localhost").host
                ? `${count} to this site`
                : live
                  ? `${count} to ${liveHostName(host)}`
                  : `${count} to ${host === apiHost() ? "the API (refused)" : "a host the test refused"}`,
        );
        console.log(`Requests: ${counts.join(", ") || "none"}.`);
    });

    if (live) {
        liveJourneys();
        return;
    }

    it("answers every route vector and serves the site's files", async () => {
        for (const path of pageFiles) assert.equal((await get(path)).status, 200, path);
        for (const path of Object.keys(vectors.ids)) assert.equal((await get(path)).status, 200, path);
        for (const path of vectors.rejected) assert.equal((await get(path)).status, 404, path);
        // A connect that started before Settings returns to /account with a marker in the query. The edge must serve
        // the page itself, since a redirect that dropped the query would lose the result before the app reads it once.
        for (const path of ["/account?linked=google", "/account?link_error=identity_in_use"]) {
            assert.equal((await get(path)).status, 200, `${path} is answered, not redirected`);
        }
        await assertRedirected();
        const titles = new Set();
        for (const path of pageFiles) titles.add((await get(path)).text.match(/<title>([^<]*)<\/title>/)?.[1]);
        assert.equal(titles.size, pageFiles.length, "every fixed page file has its own title");
        for (const path of ["/sitemap.xml", "/robots.txt", "/.well-known/assetlinks.json", "/404.html"]) {
            assert.equal((await get(path)).status, 200, path);
        }
        for (const path of ["/_worker.js", "/_headers", "/_routes.json", "/_redirects"]) {
            assert.equal((await get(path)).status, 404, `${path} stays private`);
        }
    });

    it("serves the import's reader with a policy that lets it load and send nothing", { skip: live }, async () => {
        const worker = readdirSync(join(dist, "assets")).find((name) => /^reader\.worker-.*\.js$/.test(name));
        const response = await fetch(`${base}/assets/${worker}`);
        assert.equal(response.status, 200);
        assert.match(response.headers.get("content-security-policy") ?? "", /default-src 'none'/);
    });

    it("gives every page one inline script that its policy allows by hash, and no separate theme file", async () => {
        for (const path of [...pageFiles, ...Object.keys(vectors.ids)]) {
            const { text } = await get(path);
            const policy = text.match(/<meta http-equiv="Content-Security-Policy"\s+content="([^"]*)"/)?.[1] ?? "";
            // Google's measurement script is allowed by its path alone, and only in a build with a measurement ID.
            const hash = policy.match(
                /(?:^|; )script-src 'self' 'sha256-([A-Za-z0-9+/]{43}=)'(?: https:\/\/www\.googletagmanager\.com\/gtag\/js)?(?:;|$)/,
            )?.[1];
            assert.ok(hash, `${path}: the policy allows 'self' and one hash for scripts`);
            assert.doesNotMatch(policy, /unsafe-|nonce-|strict-dynamic/, `${path}: nothing else loosens scripts`);
            const inlineScripts = [...text.matchAll(/<script>([\s\S]*?)<\/script>/g)].map((match) => match[1]);
            assert.equal(inlineScripts.length, 1, `${path}: one inline script`);
            assert.equal(text.match(/<script\b/g).length, 2, `${path}: the inline script and the module entry only`);
            const scriptText = (inlineScripts[0] ?? "").replace(/\r\n?/g, "\n");
            assert.equal(createHash("sha256").update(scriptText).digest("base64"), hash, `${path}: the script's hash`);
            assert.ok(!text.includes("/theme.js"), `${path} names no separate theme file`);
        }
        assert.equal((await get("/theme.js")).status, 404, "there is no theme file");
    });

    it("names each fixed page's own code, none on ID pages, and deploys no build manifest", async () => {
        const block = /<!-- page-code:start -->([\s\S]*?)<!-- page-code:end -->\s*<\/head>/;
        const codeLink = /<link rel="modulepreload" crossorigin href="(\/assets\/[^"]+\.js)">/g;
        const links = (text) => [...text.matchAll(codeLink)];
        for (const path of pageFiles) {
            const { text } = await get(path);
            assert.equal(text.split("<!-- page-code:start -->").length, 2, `${path}: one block`);
            const inBlock = links(text.match(block)?.[1] ?? "").map((match) => match[1]);
            assert.ok(inBlock.length > 0, `${path}: a block right before the end of the head, with links`);
            assert.equal(text.match(block)?.[1]?.match(/<link /g)?.length, inBlock.length, `${path}: only such links`);
            // Only Home's own page file carries the banner it shows before the code arrives.
            const hasBanner = /<div id="root"><!-- home-frame:start --><div/.test(text);
            assert.equal(hasBanner, path === "/", `${path}: Home's banner`);
            for (const file of inBlock) assert.equal((await get(file)).status, 200, `${path}: ${file} exists`);
            const names = (name) => inBlock.some((file) => file.includes(`/${name}-`));
            assert.equal(names("SignInPage"), path === "/sign-in", `${path}: SignInPage`);
            assert.equal(names("SettingsPage"), path.startsWith("/settings") || path === "/profile" || path === "/account");
            // Sign-in and security loads its own chunk when it opens, so no page file names its code.
            assert.equal(names("AuthParts"), path === "/sign-in", `${path}: AuthParts`);
            if (path !== "/sign-in") {
                assert.doesNotMatch(text, /SignInPage-|SecurityPage-|AuthParts-/, `${path} carries no sign-in code`);
            }
        }
        for (const path of Object.keys(vectors.ids)) {
            const { text } = await get(path);
            assert.ok(text.includes("<!-- page-code:start -->\n    <!-- page-code:end -->"), `${path}: an empty block`);
            assert.doesNotMatch(text, /HomePage-|obsession/, `${path}: none of Home's code, nor its banner`);
        }
        assert.equal((await get("/.vite/manifest.json")).status, 404, "Vite's manifest is not deployed");
        assert.equal((await get("/.vite/")).status, 404, "nor its folder");
    });

    legalPages();
    countingJourneys();
    errorReportJourneys();
    themeJourney();
    readyMadeBannerJourney();
    developmentNoteJourney();
    pictureJourney();
    trustedTypesJourney();
    libraryGuestJourney();
    tabHeadJourney();
    backBarHeadJourney();
    libraryGuestHeadJourney();
    if (mode === "fixtures") {
        fixtureJourneys();
        profileJourneys();
    } else {
        offlineJourneys();
        profileOfflineJourney();
        signUpJourneys();
    }
});

/** The legal pages and the email logo: their answers, their policy, and how they look under it. */
function legalPages() {
    it("serves the legal pages as folders, with their stylesheet, no script, and the unchanged email logo", async () => {
        const answer = async (path) => {
            const response = await fetch(base + path, { redirect: "manual" });
            return { response, bytes: Buffer.from(await response.arrayBuffer()) };
        };
        for (const [path, pageTitle] of Object.entries(LEGAL_PAGES)) {
            const { response, bytes } = await answer(path);
            const text = bytes.toString("utf8");
            assert.equal(response.status, 200, path);
            assert.match(response.headers.get("content-type") ?? "", /^text\/html/, `${path} is HTML`);
            assert.equal(text.match(/<title>([^<]*)<\/title>/)?.[1], pageTitle, `${path}: its title`);
            const policies = [...text.matchAll(/<meta http-equiv="Content-Security-Policy"\s+content="([^"]*)"/g)];
            assert.deepEqual(
                policies.map((match) => match[1]),
                [LEGAL_POLICY],
                `${path}: one policy, the one that allows no script`,
            );
            for (const token of ["<script", "<style", " style=", "<link rel=\"modulepreload\""]) {
                assert.ok(!text.includes(token), `${path} has no ${token}`);
            }
            assert.ok(text.includes('<link rel="stylesheet" href="/legal.css">'), `${path} names its stylesheet`);
            const canonical = text.match(/<link rel="canonical" href="([^"]*)">/)?.[1];
            const robots = text.match(/<meta name="robots" content="([^"]*)">/)?.[1];
            if (path === "/privacy/services/") {
                assert.equal(robots, "noindex", "the services list asks not to be indexed");
                assert.equal(canonical, undefined, "and has no canonical link");
            } else {
                assert.equal(robots, "index, follow", `${path}: indexable`);
                assert.equal(canonical, `https://braindancegg.com${path}`, `${path}: its canonical link`);
            }
            // Every address the page names on this site answers, so no icon, image, or link is broken.
            for (const [, address] of text.matchAll(/(?:href|src)="(\/[^"]*)"/g)) {
                const target = address.replace(/[?#].*$/, "");
                assert.equal((await answer(target)).response.status, 200, `${path} names ${address}`);
            }
            // Pages sends the address without its slash to the one with it, keeping the query.
            const bare = await answer(`${path.slice(0, -1)}?x=1`);
            assert.equal(bare.response.status, 308, `${path} without its slash`);
            assert.equal(new URL(bare.response.headers.get("location") ?? "", base).pathname, path);
            assert.equal(new URL(bare.response.headers.get("location") ?? "", base).search, "?x=1");
            // And its index.html to the folder's address, so the page has one address.
            const indexFile = await answer(`${path}index.html?x=1`);
            assert.equal(indexFile.response.status, 308, `${path}index.html`);
            assert.equal(new URL(indexFile.response.headers.get("location") ?? "", base).pathname, path);
            assert.equal(new URL(indexFile.response.headers.get("location") ?? "", base).search, "?x=1");
        }
        const stylesheet = await answer("/legal.css");
        assert.equal(stylesheet.response.status, 200);
        assert.match(stylesheet.response.headers.get("content-type") ?? "", /^text\/css/);
        const logo = await answer(EMAIL_LOGO);
        assert.equal(logo.response.status, 200);
        assert.equal(logo.response.headers.get("content-type"), "image/png");
        assert.equal(createHash("sha256").update(logo.bytes).digest("hex"), EMAIL_LOGO_SHA256, "the logo's bytes");
        const sitemap = (await get("/sitemap.xml")).text;
        const robotsFile = (await get("/robots.txt")).text;
        assert.doesNotMatch(sitemap + robotsFile, /privacy\/services/, "the services list is never advertised");
        assert.doesNotMatch(sitemap, /lastmod/, "the sitemap carries no dates");
    });

    for (const [path, pageTitle] of Object.entries(LEGAL_PAGES)) {
        for (const width of [1440, 390]) {
            journey(
                `LG. ${path} opens at ${width} px with its own styles, under a policy that allows no script`,
                async (page) => {
                    await page.open(path);
                    assert.equal(await page.evaluate("document.title"), pageTitle);
                    // The dark page colour comes from legal.css, so a blocked stylesheet shows here.
                    assert.equal(
                        await page.evaluate("getComputedStyle(document.body).backgroundColor"),
                        "rgb(10, 13, 20)",
                    );
                    assert.equal(await page.evaluate("document.querySelector('header img').naturalWidth > 0"), true);
                    assert.equal(
                        await page.evaluate("document.querySelector('footer a.home')?.getAttribute('href')"),
                        "/",
                    );
                    assert.equal(page.scripts.length, 0, "no script file is requested");
                },
                { width },
            );
        }
    }
}

/**
 * Public profiles on the sample data: pages, tabs that page, a list inside the profile, and the states of a failure.
 */
function profileJourneys() {
    const cards = "document.querySelectorAll('main .bd-lib-grid a[href^=\"/games/\"]').length";
    const click = (selector) => `document.querySelector(${q(selector)}).click()`;
    journey("U1. A public profile shows its header, tabs, shelves, and lists, and is noindex with no handle in a tag", async (page) => {
        await page.open("/u/pixel_moth", "document.querySelector('h1')?.textContent === 'Pixel Moth'");
        const state = await page.state();
        assert.equal(state.title, "Pixel Moth on Braindance | Braindance");
        const tabs = await page.evaluate(
            "[...document.querySelectorAll('nav[aria-label=\"Profile sections\"] a')].map((a) => a.textContent.trim() + '|' + (a.getAttribute('aria-current') ?? ''))",
        );
        assert.deepEqual(tabs, ["Overview|page", "Games60|", "Wishlist14|", "Lists3|"]);
        assert.equal(await page.evaluate("document.querySelectorAll('main h2').length >= 4"), true);
        assert.equal(await page.evaluate("document.querySelector('meta[name=robots]')?.content"), "noindex");
        assert.equal(await page.evaluate("document.querySelector('link[rel=canonical]')"), null);
        assert.doesNotMatch(await page.evaluate("document.head.innerHTML"), /pixel_moth/i);
        // WebUser and WebMUser: a shelf's heading text ends 23px (computer) or 20px (phone) above the covers, and the
        // Previous and Next buttons are 44px round.
        const gap = await page.evaluate(
            "(() => { const h = [...document.querySelectorAll('main h2')].find((e) => /Playing now/.test(e.textContent)); const r = document.createRange(); r.selectNodeContents(h); const cover = h.closest('section').querySelector('.bd-shelf__item'); return Math.round(cover.getBoundingClientRect().top - r.getBoundingClientRect().bottom); })()",
        );
        assert.ok(gap >= 22 && gap <= 24, `the heading is ${gap}px above the covers`);
        const sizes = await page.evaluate(
            "[...document.querySelectorAll('main .bd-scroll-buttons button')].map((b) => b.getBoundingClientRect()).filter((r) => r.width > 0).map((r) => Math.round(r.width) + 'x' + Math.round(r.height))",
        );
        assert.ok(sizes.every((size) => size === "44x44"), `shelf buttons are ${sizes}`);
    });

    journey(
        "U7. On a phone a shelf's heading ends 20px above its covers and the profile draws no shelf arrows",
        async (page) => {
            await page.open("/u/pixel_moth", "document.querySelector('main .bd-shelf__item') !== null");
            const gap = await page.evaluate(
                "(() => { const h = [...document.querySelectorAll('main h2')].find((e) => /Playing now/.test(e.textContent)); const r = document.createRange(); r.selectNodeContents(h); const cover = h.closest('section').querySelector('.bd-shelf__item'); return Math.round(cover.getBoundingClientRect().top - r.getBoundingClientRect().bottom); })()",
            );
            assert.ok(gap >= 19 && gap <= 21, `the heading is ${gap}px above the covers`);
            assert.equal(
                await page.evaluate(
                    "[...document.querySelectorAll('main .bd-scroll-buttons button')].every((b) => b.getBoundingClientRect().width === 0)",
                ),
                true,
            );
        },
        { width: 390 },
    );

    journey(
        "U8. On a phone someone else's list has its title and Share in the toolbar and the games in a grid",
        async (page) => {
            await page.open("/u/pixel_moth/lists/3f2a1c4e-8b7d-4e21-9a55-0c1d2e3f4a51", "document.querySelector('.bd-page-bar') !== null");
            assert.equal(await page.evaluate("document.querySelectorAll('button[aria-label^=Share]').length"), 1);
            assert.equal(await page.evaluate("document.querySelectorAll('.bd-page-bar button[aria-label^=Share]').length"), 1);
            assert.equal(await page.evaluate("document.querySelectorAll('.bd-lib-grid__item').length > 0"), true);
        },
        { width: 390 },
    );

    journey(
        "U9. A list opens by the first 8 characters of its ID as by the whole ID, with the same requests, keeps the address it was opened by, and shares the short link",
        async (page) => {
            const whole = "/u/pixel_moth/lists/3f2a1c4e-8b7d-4e21-9a55-0c1d2e3f4a51";
            const short = "/u/pixel_moth/lists/3f2a1c4e";
            const ready = "document.querySelector('main h1')?.textContent.includes('Cozy weekends') === true";
            const requestsOf = async (path) => {
                const before = page.requests.length;
                await page.open(path, ready);
                // The page writes the profile's own letter case of the username, as it does for a whole ID.
                assert.equal(
                    (await page.evaluate("location.pathname")).toLowerCase(),
                    path,
                    "the address stays as it was opened",
                );
                return page.requests.slice(before);
            };
            const old = await requestsOf(whole);
            const now = await requestsOf(short);
            // The sample data is answered in the page, so what leaves it is the same, and nothing is new.
            assert.deepEqual(now, old, "a short address asks for what a whole one asks for");
            assert.equal(
                await page.evaluate("document.querySelector('meta[name=robots]')?.content"),
                "noindex",
                "a short address is not indexed",
            );
            assert.equal(await page.evaluate("document.querySelector('link[rel=canonical]')"), null, "and has no canonical");
            assert.equal(await page.evaluate("document.querySelectorAll('.bd-lib-grid__item, main li').length > 0"), true);

            // Share gives the short link: no share sheet, and a clipboard that keeps what it was given.
            await page.evaluate(`(() => {
                Object.defineProperty(navigator, 'share', { configurable: true, value: undefined });
                Object.defineProperty(navigator, 'clipboard', {
                    configurable: true,
                    value: { writeText: (text) => { window.__copied = text; return Promise.resolve(); } },
                });
            })()`);
            await page.evaluate("document.querySelector('main button[aria-label^=Share]').click()");
            await page.clickButton("Copy link");
            await page.settle("typeof window.__copied === 'string'");
            assert.equal(new URL(await page.evaluate("window.__copied")).pathname.toLowerCase(), short);
            assert.equal((await page.evaluate("location.pathname")).toLowerCase(), short, "sharing leaves the address alone");

            // A list the API does not have by that start is the one page for everything that is not there.
            await page.open("/u/pixel_moth/lists/12345678", "document.querySelector('main') !== null");
            await page.settle("!!document.querySelector('main')?.textContent.match(/not available|private|doesn/i)");
        },
        { width: 1440 },
    );

    journey("U2. The Games tab pages 50 at a time, filters by status, and counts what it shows", async (page) => {
        await page.open("/u/pixel_moth/games", `${cards} > 0`);
        assert.equal(await page.evaluate(cards), 50);
        assert.match(await page.evaluate("document.querySelector('main .bd-more__count').textContent"), /Showing 50 of 60/);
        await page.evaluate(click("main .bd-more__button"));
        await page.settle(`${cards} === 60`);
        assert.match(await page.evaluate("document.querySelector('main .bd-more__count').textContent"), /Showing 60 of 60/);
        await page.evaluate(
            "[...document.querySelectorAll('main [role=radiogroup] input')].find((input) => input.value === 'Playing').click()",
        );
        await page.settle("document.querySelector('main .bd-more__count')?.textContent.includes('of 10')");
        assert.equal(await page.evaluate(cards), 10);
    });

    journey(
        "U2b. A profile's tab changes only what is under the tabs, and a tab shown again is there at once",
        async (page) => {
            await page.open("/u/pixel_moth", "document.querySelector('main .bd-shelf__item') !== null");
            const tab = (name) => `[...document.querySelectorAll('.bd-user__tab-link')].find((link) => link.textContent.startsWith('${name}'))`;
            await page.evaluate("window.scrollTo(0, 60)");
            // Marks the header, and notes any moment it is not on the page.
            await page.evaluate(`(() => {
                const header = document.querySelector('.bd-user__header');
                window.headerGone = 0;
                new MutationObserver(() => { if (!header.isConnected) window.headerGone += 1; })
                    .observe(document.querySelector('main'), { childList: true, subtree: true });
            })()`);
            const y = await page.evaluate("window.scrollY");
            await page.evaluate(`(() => { const link = ${tab("Games")}; link.focus(); link.click(); })()`);
            await page.settle(`${cards} === 50`);
            await page.evaluate(`${tab("Wishlist")}.click()`);
            await page.settle("location.pathname.endsWith('/wishlist') && document.querySelector('main .bd-lib-grid__item a') !== null");
            // The games are still there: they show in the same frame, with no placeholders.
            assert.equal(
                await page.evaluate(`(async () => {
                    ${tab("Games")}.click();
                    await new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done)));
                    return document.querySelectorAll('main .bd-lib-grid__item a').length;
                })()`),
                50,
            );
            assert.equal(await page.evaluate("window.scrollY"), y, "the page stays where it was");
            assert.equal(await page.evaluate("window.headerGone"), 0, "the header never leaves the page");
        },
    );

    journey("U3. A list opens as a page of its own, and Back returns to the profile's lists", async (page) => {
        await page.open("/u/pixel_moth/lists", "document.querySelectorAll('main .bd-user-list').length === 3");
        await page.evaluate(click("main .bd-user-list"));
        await page.settle("location.pathname.toLowerCase().startsWith('/u/pixel_moth/lists/')");
        await page.settle("document.querySelector('h1')?.textContent === 'Cozy weekends'");
        assert.equal(await page.evaluate("document.querySelectorAll('h1').length"), 1);
        // No profile header or tabs around it, and the trail leads back to the profile.
        assert.equal(await page.evaluate("document.querySelector('nav[aria-label=\"Profile sections\"]')"), null);
        assert.equal(await page.evaluate("document.querySelector('nav[aria-label=\"Breadcrumb\"] a')?.getAttribute('href')?.toLowerCase()"), "/u/pixel_moth");
        assert.match(await page.evaluate("document.querySelector('main .bd-ulp__read-only').textContent"), /Only Pixel Moth can change/);
        await page.back("location.pathname.toLowerCase() === '/u/pixel_moth/lists'");
    });

    journey("U4. A profile that is off, unknown, or partly off answers without naming anything", async (page) => {
        await page.open("/u/nobody_here", "document.querySelector('h1')?.textContent === 'This page is not available'");
        assert.doesNotMatch(await page.evaluate("document.body.innerText"), /nobody_here/);
        await page.open("/u/quiet_owl", "document.querySelector('h1')?.textContent === 'Quiet_Owl'");
        const tabs = await page.evaluate(
            "[...document.querySelectorAll('nav[aria-label=\"Profile sections\"] a')].map((a) => a.textContent.trim())",
        );
        assert.deepEqual(tabs, ["Overview", "Lists0"], "no Games or Wishlist tab when they are off");
    }, { allowedErrors: null });

    journey("U5. A rate limit and a busy server each say so with Try again, and never look private", async (page) => {
        await page.open("/u/busy_bee", "!!document.querySelector('main .bd-notice')");
        assert.match(await page.evaluate("document.querySelector('main .bd-notice').textContent"), /Too many requests|Try again/);
        assert.equal(await page.evaluate("[...document.querySelectorAll('main button')].some((b) => b.textContent.trim() === 'Try again')"), true);
        assert.doesNotMatch(await page.evaluate("document.body.innerText"), /not available/);
    }, { allowedErrors: /429|503|Failed to load resource/ });

    journey("U6. Profiles are out of the sitemap, and the earlier addresses do not claim /u", async (page) => {
        await page.open("/");
        const sitemap = (await get("/sitemap.xml")).text;
        assert.doesNotMatch(sitemap, /\/u\//);
    });
}

/** With no API, a profile keeps its shell and offers Try again. */
function profileOfflineJourney() {
    journey("U1. A profile keeps its shell and offers Try again when the API cannot be reached", async (page) => {
        await page.open("/u/pixel_moth", "[...document.querySelectorAll('main button')].some((b) => b.textContent.trim() === 'Try again')");
        assert.ok((await page.state()).header);
    }, { allowedErrors: API_FAILURE });
}

function fixtureJourneys() {
    journey("1. Home shows five shelves with cards, in order", async (page) => {
        await page.open("/", `${SHELVES_WITH_CARDS} === 5`);
        const titles = await page.evaluate(
            `[...document.querySelectorAll('${SHELF} h2')].map((h) => h.textContent.trim())`,
        );
        // The banner shows three covers: two from Popular and one from Most anticipated.
        assert.equal(await page.evaluate(`document.querySelectorAll('main .bd-hero__cover').length`), 3);
        assert.deepEqual(titles, [
            "Popular right now",
            "Releasing this week",
            "Most anticipated",
            "Latest giveaways",
            "Gaming events",
            "On the way",
        ]);
    });

    journey(
        "2. A card opens its game, with its title and focus on the heading, and Back returns Home",
        async (page) => {
            await page.open("/");
            const href = await page.evaluate(
                `document.querySelector('${SHELF} a[href^="/games/"]').getAttribute('href')`,
            );
            await page.evaluate(`document.querySelector('${SHELF} a[href="${href}"]').click()`);
            await page.settle(
                `location.pathname === "${href}" && document.querySelector('h1')?.textContent !== ${q(HOME_HEADING)}`,
            );
            const game = await page.state();
            assert.ok(game.h1, "the game has a heading");
            assert.equal(game.title, `${game.h1} | Braindance`);
            assert.equal(game.focus, "H1");
            await page.back(
                `location.pathname === "/" && document.querySelector('h1')?.textContent === ${q(HOME_HEADING)}`,
            );
            assert.equal(await page.evaluate(SHELVES_WITH_CARDS), 5);
        },
    );

    journey("3. Game addresses load directly, and the earlier address is rewritten in place", async (page) => {
        await page.open(GAME);
        const name = (await page.state()).h1;
        const entries = await page.historyLength();
        await page.open("/game/101", `location.pathname === "${GAME}"`);
        assert.equal((await page.state()).h1, name);
        assert.equal(await page.historyLength(), entries + 1, "the earlier address leaves no entry of its own");
    });

    journey("3b. A game's key art that is too small for its band shows nowhere, and the hero closes up", async (page) => {
        await page.open(GAME);
        // The fixtures' key art is 300 px wide: a computer's band would enlarge it more than 2 times.
        await page.settle("document.querySelector('.bd-game-hero__picture--none') !== null");
        assert.equal(await page.evaluate("document.querySelector('.bd-game-page--picture')"), null);
        assert.equal(
            await page.evaluate("getComputedStyle(document.querySelector('.bd-game-hero__art')).visibility"),
            "hidden",
            "a picture that does not fit stays hidden, though its band is still measured",
        );
    });

    journey("3c. From 1360 px the side column starts beside a game's title, and under the hero below that", async (page) => {
        const edges = async () => {
            const read = `(() => {
                const box = (selector) => document.querySelector(selector).getBoundingClientRect();
                const [side, main, trail] = [box(".bd-detail-aside"), box(".bd-detail-main"), box(".bd-breadcrumb")];
                const [hero, footer] = [box(".bd-game-hero"), box("footer")];
                return JSON.stringify({ level: side.top - trail.top, width: side.width, gap: side.left - main.right,
                    column: main.width, clear: footer.top - side.bottom, underHero: side.top - hero.bottom });
            })()`;
            return JSON.parse(await page.evaluate(read));
        };
        await page.open(GAME);
        await page.settle("document.querySelector('.bd-game-hero__picture--none') !== null");
        for (const width of [1360, 1440, 1920]) {
            await page.resize(width);
            const wide = await edges();
            assert.deepEqual([wide.level, wide.width, wide.column], [0, 284, 964], `${width}`);
            // At 1360 px the room the page keeps for a scrollbar comes out of the gap.
            assert.equal(wide.gap, width === 1360 ? 17 : 32, `${width}: the gap`);
            assert.ok(wide.clear > 0, `${width}: the column ends above the footer`);
        }
        await page.resize(1359);
        assert.ok((await edges()).underHero > 0, "under the hero");
    });

    journey(
        "4. The media viewer has its own history entry, Back and Escape close it, and YouTube loads only on play",
        async (page) => {
            await page.open(GAME);
            const entries = await page.historyLength();
            const open = async () => {
                await page.clickButton("Open full screen");
                await page.settle("!!document.querySelector('[role=dialog]')");
            };
            await open();
            assert.equal(await page.historyLength(), entries + 1);
            assert.equal(await page.evaluate("document.querySelectorAll('iframe').length"), 0, "no player before play");
            await page.key("Escape");
            await page.settle(`!document.querySelector('[role=dialog]') && location.pathname === "${GAME}"`);
            await open();
            await page.back(`!document.querySelector('[role=dialog]') && location.pathname === "${GAME}"`);
            await open();
            page.allowHost("www.youtube-nocookie.com");
            await page.evaluate("document.querySelector('[role=dialog] .bd-play').click()");
            await page.settle("!!document.querySelector('[role=dialog] iframe')");
            const src = await page.evaluate("document.querySelector('[role=dialog] iframe').getAttribute('src')");
            assert.match(src, /^https:\/\/www\.youtube-nocookie\.com\/embed\//);
        },
        { allowedErrors: /youtube-nocookie\.com/ },
    );

    journey(
        "4a. On a phone a screenshot in the viewer zooms with two fingers and a double tap, moves, and shows whole again",
        async (page) => {
            await page.open(GAME);
            await page.evaluate("document.querySelector('.bd-media-thumbs__list button[aria-label^=Screenshot]').click()");
            await page.settle("!!document.querySelector('.bd-media-preview[aria-label*=Screenshot]')");
            const dimmed = await page.evaluate(
                "[...document.querySelectorAll('.bd-thumb, .bd-thumb *')].filter((it) => getComputedStyle(it).opacity !== '1').length",
            );
            assert.equal(dimmed, 0, "a thumbnail that is not selected looks unavailable");
            await page.evaluate("document.querySelector('.bd-media-preview').click()");
            await page.settle("!!document.querySelector('[role=dialog] .bd-viewer__picture img')?.naturalWidth");
            const place = () =>
                page.evaluate(`(() => {
                    const box = (it) => { const r = document.querySelector(it).getBoundingClientRect(); return { x: r.left, y: r.top, width: r.width, height: r.height }; };
                    return { frame: box('.bd-viewer__media'), picture: box('.bd-viewer__picture'), page: visualViewport.scale };
                })()`);
            const whole = await place();
            assert.equal(whole.picture.width, whole.frame.width, "the whole picture is as wide as its frame");
            const x = whole.frame.x + whole.frame.width / 2;
            const y = whole.frame.y + whole.frame.height / 2;
            const touch = (type, ...points) =>
                page.send("Input.dispatchTouchEvent", {
                    type,
                    touchPoints: points.map(([dx, dy], id) => ({ x: x + dx, y: y + dy, id })),
                });
            await touch("touchStart", [-40, 0], [40, 0]);
            for (const apart of [60, 80, 100, 120]) await touch("touchMove", [-apart, 0], [apart, 0]);
            await touch("touchEnd");
            const pinched = await place();
            const times = pinched.picture.width / whole.picture.width;
            assert.ok(Math.abs(times - 3) < 0.02, `three times as wide, not ${times}`);
            assert.equal(pinched.page, 1, "the page itself is not zoomed");
            await touch("touchStart", [0, 0]);
            await touch("touchMove", [60, 0]);
            await touch("touchMove", [120, 0]);
            await touch("touchEnd");
            const moved = await place();
            assert.ok(Math.abs(moved.picture.x - pinched.picture.x - 120) < 2, "it follows one finger");
            const doubleTap = async () => {
                for (let tap = 0; tap < 2; tap += 1) {
                    await touch("touchStart", [0, 0]);
                    await touch("touchEnd");
                }
            };
            const widthIs = (width) =>
                page.settle(`document.querySelector('.bd-viewer__picture').getBoundingClientRect().width === ${width}`);
            await doubleTap();
            await widthIs(whole.picture.width);
            await doubleTap();
            await widthIs(whole.picture.width * 2.5);
            await page.key("Escape");
            await page.settle("!document.querySelector('[role=dialog]')");
        },
        { width: 390 },
    );

    journey(
        "4b. On a phone the bottom bar stays in view on every page, over nothing at the page's end, and leads to search from a game",
        async (page) => {
            const barAt = (at) =>
                page.evaluate(`(async () => {
                    scrollTo(0, ${at}); await new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done)));
                    const bar = document.querySelector('.bd-bottom-nav').getBoundingClientRect();
                    const last = Math.max(...[...document.querySelectorAll('main *')].map((it) => it.getBoundingClientRect())
                        .filter((r) => r.width > 0 && r.height > 0).map((r) => r.bottom));
                    return { bottom: Math.round(innerHeight - bar.bottom), over: Math.round(last - bar.top) };
                })()`);
            await page.open("/giveaways");
            const giveaway = await page.evaluate("document.querySelector('main a[href^=\"/giveaway/\"]').getAttribute('href')");
            const pages = [GAME, "/events/101", giveaway, "/u/pixel_moth", "/settings", "/about", "/changelog"];
            for (const path of pages) {
                await page.open(path);
                await page.settle("!!document.querySelector('main h1')");
                assert.equal((await barAt(0)).bottom, 0, `${path}: at the top of the page`);
                const end = await barAt("document.documentElement.scrollHeight");
                assert.equal(end.bottom, 0, `${path}: at its end`);
                assert.ok(end.over <= 0, `${path}: the bar covers ${end.over}px of the page's end`);
                assert.equal(await page.evaluate("!!document.querySelector('.bd-bottom-nav [aria-current]')"), false, path);
            }
            await page.open(GAME);
            await page.evaluate("document.querySelector('.bd-bottom-nav a[href=\"/discover\"]').click()");
            await page.settle("location.pathname === '/discover' && !!document.querySelector('main input[type=search]')");
        },
        { width: 390 },
    );

    journey(
        "4c. On a phone a sheet covers the bottom bar, stands on the screen's edge, and gives the bar back",
        async (page) => {
            await page.open("/changelog");
            const under = () =>
                page.evaluate(`(() => {
                    const bar = document.querySelector('.bd-bottom-nav'); const r = bar.getBoundingClientRect();
                    return [0.1, 0.3, 0.5, 0.7, 0.9].filter((x) => bar.contains(document.elementFromPoint(r.left + r.width * x, r.top + 20))).length;
                })()`);
            assert.equal(await under(), 5, "the bar can be pressed");
            await page.evaluate("document.querySelector('main button[aria-haspopup=dialog]').click()");
            await page.settle("!!document.querySelector('[role=dialog]')");
            await sleep(400);
            assert.equal(await under(), 0, "the bar cannot be pressed through the sheet");
            const edges = await page.evaluate(`(() => {
                const sheet = document.querySelector('[role=dialog]').getBoundingClientRect();
                const scrim = document.querySelector('.bd-modal__scrim').getBoundingClientRect();
                return { sheet: Math.round(innerHeight - sheet.bottom), scrim: [scrim.top, Math.round(innerHeight - scrim.bottom)],
                    inert: !!document.querySelector('.bd-bottom-nav').closest('[inert]') };
            })()`);
            assert.deepEqual(edges, { sheet: 0, scrim: [0, 0], inert: true });
            await page.key("Escape");
            await page.settle("!document.querySelector('[role=dialog]')");
            assert.equal(await under(), 5, "the bar is as it was");
        },
        { width: 390 },
    );

    journey("5. Header search shows results on Discover, loads more, and has an empty state", async (page) => {
        const results = `document.querySelectorAll('main a[href^="/games/"]').length`;
        await page.open("/");
        await page.type("header input[type=search]", "sample");
        await page.key("Enter");
        await page.settle(
            `location.pathname === "/discover" && document.querySelector('main').innerText.includes("sample")`,
        );
        await page.settle(`${LOAD_MORE} && ${results} > 0`);
        const first = await page.evaluate(results);
        await page.clickButton("Load more");
        await page.settle(`${results} > ${first}`);
        await page.evaluate("document.querySelector('header input[type=search]').select()");
        await page.type("header input[type=search]", "zzzzzz");
        await page.key("Enter");
        await page.settle("document.querySelector('main').innerText.includes('No games found')");
    });

    for (const width of [1440, 820]) {
        journey(
            `5a. Typing in the header's search leaves a scrolled page where it is, at ${width} px`,
            async (page) => {
                await page.open("/", `${SHELVES_WITH_CARDS} === 5`);
                await page.evaluate("scrollTo(0, 400)");
                const button = `document.querySelector('header button[aria-label="Search games"]')`;
                await page.evaluate(`${button} ? ${button}.click() : document.querySelector('${FIELD}').focus()`);
                await page.settle(`document.activeElement?.matches('${FIELD}')`);
                // Letters one at a time: a browser scrolls to the field again with every key.
                for (const letter of "samp") {
                    await page.send("Input.dispatchKeyEvent", { type: "keyDown", key: letter, text: letter });
                    await page.send("Input.dispatchKeyEvent", { type: "keyUp", key: letter });
                }
                await page.settle(`document.querySelector('${FIELD}').value === "samp"`);
                assert.equal(await page.evaluate("scrollY"), 400);
            },
            { width },
        );
    }

    journey(
        "5b. At 820 px search is a round button that opens the field, and Back returns to the results with it open",
        async (page) => {
            const results = `document.querySelectorAll('main a[href^="/games/"]').length`;
            const field = "header input[type=search]";
            await page.open("/", `${SHELVES_WITH_CARDS} === 5`);
            assert.equal(await page.evaluate(`document.querySelector('${field}')`), null, "closed: no field");
            assert.equal(await page.evaluate(`document.querySelectorAll('header nav a').length`), 5, "all five links");
            await page.evaluate(`document.querySelector('header button[aria-label="Search games"]').click()`);
            await page.settle(`document.activeElement?.matches('${field}')`);
            assert.equal(await page.evaluate(`document.querySelector('header nav')`), null, "open: the links give way");
            await page.type(field, "sample");
            await page.key("Enter");
            await page.settle(`location.pathname === "/discover" && ${results} > 0`);
            const game = await page.evaluate(`document.querySelector('main a[href^="/games/"]').getAttribute('href')`);
            await page.evaluate(`document.querySelector('main a[href="${game}"]').click()`);
            await page.settle(`location.pathname === "${game}"`);
            // The game's page shows no results, so the field is put away.
            assert.equal(await page.evaluate(`document.querySelector('${field}')`), null);
            await page.back(`location.pathname === "/discover" && document.querySelector('${field}')?.value === "sample"`);
        },
        { width: 820 },
    );

    journey("5c. The way back and Clear search return to Discover's title, empty field, no new entry", async (page) => {
        const field = "header input[type=search]";
        const onDiscover = `location.pathname === "/discover" && document.activeElement?.matches('h1')
            && document.activeElement.textContent === "Discover" && document.querySelector('${field}').value === ""`;
        await page.open("/");
        await page.type(field, "zzzzzz");
        await page.key("Enter");
        await page.settle("document.querySelector('main').innerText.includes('No games found')");
        const entries = await page.historyLength();
        // The panel's own button, not the X of the header's field, which keeps focus in the field.
        await page.evaluate(
            `[...document.querySelectorAll('main .bd-panel button')].find((b) => b.textContent.trim() === "Clear search").click()`,
        );
        await page.settle(onDiscover);
        assert.equal(await page.historyLength(), entries, "Clear search adds no entry");
        await page.type(field, "sample");
        await page.key("Enter");
        await page.settle(
            `document.querySelector('main .bd-count') && document.querySelectorAll('main a[href^="/games/"]').length > 0`,
        );
        assert.match(await page.evaluate("document.querySelector('main .bd-count').textContent"), / games$/);
        const before = await page.historyLength();
        // A press moves focus to the link first, as a mouse or Tab does, so the field is no longer being typed in.
        await page.evaluate(`(() => {
            const link = document.querySelector('main nav[aria-label="Breadcrumb"] a');
            link.focus();
            link.click();
        })()`);
        await page.settle(onDiscover);
        assert.equal(await page.historyLength(), before, "the way back adds no entry");
    });

    journey("6. A full list, a giveaway and an event open from their lists", async (page) => {
        await page.open("/popular", `document.querySelectorAll('main a[href^="/games/"]').length > 0`);
        for (const [list, prefix] of [
            ["/giveaways", "/giveaway/"],
            ["/events", "/events/"],
        ]) {
            await page.open(list);
            const href = await page.evaluate(
                `document.querySelector('main a[href^="${prefix}"]').getAttribute('href')`,
            );
            await page.evaluate(`document.querySelector('main a[href="${href}"]').click()`);
            await page.settle(`location.pathname === "${href}" && document.activeElement?.tagName === "H1"`);
        }
    });

    journey(
        "6c. At 820 px the full lists draw four covers or two cards in a row, with the way back above the title",
        async (page) => {
            const columns = `getComputedStyle(document.querySelector('main .bd-grid')).gridTemplateColumns.split(' ').length`;
            await page.open("/popular", `document.querySelectorAll('main a[href^="/games/"]').length > 0`);
            assert.equal(await page.evaluate(columns), 4, "four covers");
            assert.equal(await page.evaluate(`document.querySelector('main nav[aria-label="Breadcrumb"] a')?.textContent`), "Home");
            await page.open("/giveaways", `document.querySelectorAll('main a[href^="/giveaway/"]').length > 0`);
            assert.equal(await page.evaluate(columns), 2, "two giveaways");
            await page.open("/events", `document.querySelectorAll('main a[href^="/events/"]').length > 0`);
            assert.equal(await page.evaluate(columns), 2, "two events");
        },
        { width: 820 },
    );

    journey("6b. Discover shows the top games and Popular of all time, which opens as a list that loads more", async (page) => {
        const gameLinkCount = `document.querySelectorAll('main a[href^="/games/"]').length`;
        await page.open("/discover", `${SHELVES_WITH_CARDS} === 2`);
        const titles = await page.evaluate(
            `[...document.querySelectorAll('main h2')].map((h) => h.textContent.trim())`,
        );
        // The year in the top games' title is the current one, which the fixtures take from the clock.
        assert.deepEqual(
            titles.slice(0, 2).map((title) => title.replace(/\d{4}$/, "YYYY")),
            ["Top games of YYYY", "Popular of all time"],
        );
        assert.equal(
            await page.evaluate(`document.querySelectorAll('main section:first-of-type .bd-tag--rank').length`),
            10,
        );
        assert.equal(await page.evaluate(`document.querySelectorAll('a[aria-label^="See all Top games"]').length`), 0);
        await page.evaluate(`document.querySelector('a[aria-label="See all Popular of all time"]').click()`);
        await page.settle(
            `location.pathname === "/all-time" && document.querySelector('h1')?.textContent === "Popular of all time" && ${gameLinkCount} > 0`,
        );
        assert.equal(await page.evaluate(`document.querySelectorAll('main .bd-tag--rank').length`), 0);
        const firstCount = await page.evaluate(gameLinkCount);
        await page.settle(LOAD_MORE);
        await page.clickButton("Load more");
        await page.settle(`${gameLinkCount} > ${firstCount}`);
        // A direct load of the address, as a reload or a shared link does.
        await page.open("/all-time", `${gameLinkCount} > 0`);
    });

    journey("6d. Links lists eight places, and offers Open Braindance only under 600 px", async (page) => {
        const rows = "document.querySelectorAll('main .bd-links__list > li > a')";
        for (const [width, button] of [
            [320, 1],
            [599, 1],
            [600, 0],
            [1440, 0],
        ]) {
            await page.resize(width);
            await page.open("/links", `${rows}.length === 8`);
            assert.equal(
                await page.evaluate(
                    "[...document.querySelectorAll('main a')].filter((a) => a.textContent.trim() === 'Open Braindance').length",
                ),
                button,
                `${width}: the button`,
            );
            assert.equal(await page.evaluate("document.title"), "Links | Braindance");
            assert.equal(
                await page.evaluate(`[...${rows}].filter((a) => a.target === '_blank' && a.rel === 'noopener noreferrer').length`),
                7,
                `${width}: seven services open in a new tab`,
            );
            assert.equal(await page.evaluate(`[...${rows}].at(-1).getAttribute('href').startsWith('mailto:')`), true);
        }
    });

    journey("6e. About shows the channel's newest video beside the channel card, and under its button on a phone", async (page) => {
        const still = "document.querySelector('.bd-youtube__still')";
        const loaded = `${still} !== null && ${still}.querySelector('img')?.complete === true && ${still}.querySelector('img').naturalWidth > 0`;
        // The page draws without the video. It is asked for once the card is within a window's height of the window.
        const cardTop = "document.querySelector('.bd-youtube').getBoundingClientRect().top + scrollY";
        const goToCard = "document.querySelector('.bd-youtube').scrollIntoView({ block: 'center' })";
        const boxes = `(() => {
            const box = (selector) => {
                const rect = document.querySelector(selector).getBoundingClientRect();
                return { left: rect.left, right: rect.right, top: rect.top, bottom: rect.bottom, width: rect.width, height: rect.height };
            };
            const card = getComputedStyle(document.querySelector('.bd-youtube'));
            return {
                still: box('.bd-youtube__still'),
                main: box('.bd-youtube__main'),
                actions: box('.bd-youtube__actions'),
                caption: box('.bd-youtube__caption'),
                padding: card.paddingLeft,
                rowGap: card.rowGap,
                columnGap: card.columnGap,
            };
        })()`;
        await page.resize(1440);
        await page.open("/about", "document.querySelector('.bd-youtube__actions') !== null");
        assert.ok(
            (await page.evaluate(cardTop)) > 2 * (await page.evaluate("innerHeight")),
            "the card is further down than a window and its margin, so the video is not asked for at once",
        );
        await sleep(500);
        assert.equal(await page.evaluate(`${still}`), null, "no video before the card is near");
        await page.evaluate(goToCard);
        await page.settle(loaded);
        const link = await page.evaluate(`(() => { const a = ${still}; return { href: a.href, target: a.target, rel: a.rel, kind: a.dataset.linkKind, alt: a.querySelector('img').alt }; })()`);
        assert.equal(link.href, "https://www.youtube.com/watch?v=fxchannel01");
        assert.equal(link.target, "_blank");
        assert.equal(link.rel, "noopener noreferrer");
        assert.equal(link.kind, "youtube");
        assert.equal(link.alt, "Latest video: Sample channel video: a roundup");
        assert.equal(await page.evaluate("document.querySelector('.bd-youtube__caption').textContent"), "Latest video · Sample channel video: a roundup");
        const wide = await page.evaluate(boxes);
        assert.deepEqual([wide.still.width, wide.still.height], [400, 225], "1440: the picture is 400 by 225");
        assert.ok(wide.still.left >= wide.main.right, "1440: the picture is beside the text, not under it");
        assert.ok(wide.still.top < wide.main.bottom && wide.still.bottom > wide.main.top, "1440: they share a row");
        assert.ok(wide.caption.top >= wide.still.bottom, "1440: the line is under the picture");
        assert.deepEqual([wide.padding, wide.rowGap, wide.columnGap], ["32px", "32px", "56px"]);

        for (const width of [390, 320]) {
            await page.resize(width);
            await page.open("/about", "document.querySelector('.bd-youtube__actions') !== null");
            await page.evaluate(goToCard);
            await page.settle(loaded);
            const narrow = await page.evaluate(boxes);
            assert.ok(narrow.still.top >= narrow.actions.bottom, `${width}: the picture is under the button`);
            assert.ok(Math.abs(narrow.still.width / narrow.still.height - 16 / 9) < 0.02, `${width}: it is 16 to 9`);
            assert.deepEqual([narrow.padding, narrow.rowGap], ["20px", "20px"]);
            // The picture fills the card: the window less the 15 px the page keeps for a scrollbar, the page's 16 px and
            // the card's 20 px on each side.
            const room = width - 15 - 2 * (16 + 20);
            assert.deepEqual([narrow.still.width, Math.round(narrow.still.height)], [room, Math.round((room * 9) / 16)], `${width}: the picture fills the card`);
            assert.ok(narrow.still.left >= 0 && narrow.still.right <= width, `${width}: the picture stays on the screen`);
        }
    });

    journey("6c. Releasing this week opens the Releases page from Home", async (page) => {
        await page.open("/", `${SHELVES_WITH_CARDS} === 5`);
        await page.evaluate(`document.querySelector('a[aria-label="See all Releasing this week"]').click()`);
        await page.settle(`location.pathname === "/releases"`);
    });

    journey("7. The theme choice survives a reload, and storage holds only the app's keys", async (page) => {
        // A guest's Settings has the theme, and nothing else of Settings.
        await page.open("/settings", `!!document.querySelector('.bd-theme-card')`);
        const other = (await page.evaluate("document.documentElement.dataset.theme")) === "light" ? "Dark" : "Light";
        await page.evaluate(
            `[...document.querySelectorAll('.bd-theme-card')].find((l) => l.textContent.trim() === "${other}").click()`,
        );
        await page.settle(`document.documentElement.dataset.theme === "${other.toLowerCase()}"`);
        await page.reload();
        assert.equal(await page.evaluate("document.documentElement.dataset.theme"), other.toLowerCase());
        const keys = await page.evaluate("[...Object.keys(localStorage), ...Object.keys(sessionStorage)]");
        assert.deepEqual(
            keys.filter((key) => !STORAGE_KEYS.includes(key)),
            [],
        );
    });

    journey("8. Unknown addresses get the static 404, and an unknown ID the app's not-found page", async (page) => {
        for (const path of ["/nope", "/games/0"]) {
            assert.equal(await page.open(path, undefined, 404), 404, path);
            assert.equal(await page.evaluate("document.getElementById('root')"), null, "the static page");
            assert.equal((await page.state()).h1, "This page rage-quit.", `${path} says what the app's page says`);
        }
        await page.open("/games/99999");
        const state = await page.state();
        assert.ok(state.header && state.h1 === "This page rage-quit.", JSON.stringify(state));
    });

    journey(
        "9. A page whose code cannot load offers Try again in the shell, which loads it once it can",
        async (page) => {
            await page.open("/");
            await page.send("Network.setBlockedURLs", { urls: ["*/assets/*.js"] });
            await page.evaluate(
                `[...document.querySelectorAll('header a')].find((a) => a.textContent.trim() === "News").click()`,
            );
            await page.settle(
                "[...document.querySelectorAll('main button')].some((b) => b.textContent.trim() === 'Try again')",
            );
            assert.ok((await page.state()).header, "the header stays");
            await page.send("Network.setBlockedURLs", { urls: [] });
            await page.clickButton("Try again");
            await page.settle(`location.pathname === "/news" && document.querySelector('h1')?.textContent === "News"`);
        },
        { allowedErrors: /ERR_BLOCKED_BY_CLIENT|could not be drawn|Failed to fetch dynamically imported module/ },
    );

    journey("10. Sign-in ties an invalid address to its field, focuses it, and sends nothing", async (page) => {
        await signInWithInvalidAddress(page);
    });

    journey(
        "11. At 390 wide, Home and a game fit the screen",
        async (page) => {
            await page.open("/", `${SHELVES_WITH_CARDS} === 5`);
            await page.open(GAME);
        },
        { width: 390 },
    );

    journey(
        "12. A fixed page whose preloaded code failed to load offers Try again and shows once it loads",
        async (page) => {
            await page.send("Network.setBlockedURLs", { urls: ["*/NewsPage-*"] });
            await page.send("Page.navigate", { url: `${base}/news` });
            await page.settle(
                "[...document.querySelectorAll('main button')].some((b) => b.textContent.trim() === 'Try again')",
            );
            assert.ok((await page.state()).header, "the header stays");
            await page.send("Network.setBlockedURLs", { urls: [] });
            await page.clickButton("Try again");
            await page.settle(`location.pathname === "/news" && document.querySelector('h1')?.textContent === "News"`);
        },
        { allowedErrors: /ERR_BLOCKED_BY_CLIENT|could not be drawn|Failed to fetch dynamically imported module/ },
    );

    journey(
        "13. The earlier Profile and Account addresses are rewritten in place, and a connect marker is taken at once",
        async (page) => {
            await page.open("/profile", `location.pathname === "/settings"`);
            const length = await page.evaluate("history.length");
            // A connect that started before Settings returns to /account with its result in the query. The app reads
            // the marker at startup, removes it, and then writes the new address over the entry, never beside it.
            await page.open("/account?linked=google", `location.pathname === "/settings"`);
            assert.equal(await page.evaluate("location.search"), "", "the marker is gone from the address");
            assert.equal(await page.evaluate("history.length"), length + 1, "one entry for the visit, none for the rewrite");
            // The browser's own Back (DevTools' navigateToHistoryEntry), not a script's. No entry holds /account.
            const { entries, currentIndex } = await page.send("Page.getNavigationHistory");
            assert.ok(
                entries.every((entry) => !entry.url.includes("/account")),
                `no entry holds /account: ${entries.map((entry) => entry.url).join(" ")}`,
            );
            const previous = entries[currentIndex - 1];
            assert.ok(previous, "the visit has an entry before it");
            await page.send("Page.navigateToHistoryEntry", { entryId: previous.id });
            await page.settle(`location.pathname === "/settings" && !!document.querySelector('h1')`);
        },
        { allowedErrors: API_FAILURE },
    );
}

/** What the page's inline theme script does for each stored value and system scheme, without any other script. */
const THEME_CASES = [
    {
        name: "a stored light theme on a dark system",
        stored: { "braindance.theme": "light" },
        system: "dark",
        light: true,
    },
    {
        name: "the earlier light key alone, on a dark system",
        stored: { "braindance.lightTheme": "true" },
        system: "dark",
        light: true,
    },
    {
        name: "the earlier dark key alone, on a light system",
        stored: { "braindance.lightTheme": "false" },
        system: "light",
        light: false,
    },
    {
        name: "'system' wins over the earlier key, on a light system",
        stored: { "braindance.theme": "system", "braindance.lightTheme": "false" },
        system: "light",
        light: true,
    },
    {
        name: "a stored dark theme on a light system",
        stored: { "braindance.theme": "dark" },
        system: "light",
        light: false,
    },
    { name: "nothing stored, on a dark system", stored: {}, system: "dark", light: false },
    { name: "nothing stored, on a light system", stored: {}, system: "light", light: true },
];

/**
 * Loads "/" with the stored values and system scheme of [themeCase] and every file in assets/ blocked, so only the
 * page's inline script can have set the theme, and checks what it set and that its policy did not refuse it.
 */
async function checkThemeCase(page, themeCase) {
    await page.send("Network.setBlockedURLs", { urls: [] });
    await page.open("/");
    await page.evaluate(
        `localStorage.clear();
        for (const [key, value] of Object.entries(${q(themeCase.stored)})) localStorage.setItem(key, value);`,
    );
    await page.send("Emulation.setEmulatedMedia", {
        features: [{ name: "prefers-color-scheme", value: themeCase.system }],
    });
    await page.send("Network.setBlockedURLs", { urls: ["*/assets/*"] });
    await page.send("Page.navigate", { url: `${base}/` });
    // The page file's own banner is still there, so the app has not drawn.
    await page.waitFor("document.readyState === 'complete' && !!document.querySelector('.bd-home-frame__bar')");
    const seen = await page.evaluate(`({
        theme: document.documentElement.dataset.theme ?? null,
        color: document.querySelector('meta[name="theme-color"]').content,
        violations: window.__violations,
    })`);
    assert.deepEqual(seen.violations, [], `${themeCase.name}: the policy refused something`);
    assert.deepEqual(
        { theme: seen.theme, color: seen.color },
        themeCase.light ? { theme: "light", color: "#FFFFFF" } : { theme: null, color: "#070A10" },
        themeCase.name,
    );
}

/** Runs [themeCases], then lets the app start again, so the page ends in a state the invariants can check. */
async function checkThemeCases(page, themeCases) {
    for (const themeCase of themeCases) await checkThemeCase(page, themeCase);
    await page.send("Network.setBlockedURLs", { urls: [] });
    await page.send("Emulation.setEmulatedMedia", { features: [] });
    await page.evaluate("localStorage.clear()");
    await page.open("/");
}

/**
 * The picture around a cover must add no box of its own. Fixture builds have no cover with a compact list, so the
 * app's stylesheet is tried on the same markup in a flex row, as the game's hero is, next to a plain image.
 */
function pictureJourney() {
    journey(
        "P. A cover's picture lays out its image as a plain image lays out, in a flex row too",
        async (page) => {
            await page.open("/");
            const [plain, wrapped] = await page.evaluate(`(() => {
                // Built with DOM calls: the page may refuse markup text under Trusted Types.
                const image = () => {
                    const img = document.createElement('img');
                    img.className = 'bd-picture-box';
                    img.alt = '';
                    img.width = 40;
                    img.height = 40;
                    return img;
                };
                const picture = () => {
                    const wrapper = document.createElement('picture');
                    wrapper.className = 'bd-picture';
                    const source = document.createElement('source');
                    source.media = 'not all';
                    source.srcset = 'unused.png 1w';
                    source.sizes = '40px';
                    wrapper.append(source, image());
                    return wrapper;
                };
                const rows = [image, picture].map((make) => {
                    const row = document.createElement('div');
                    row.style.cssText = 'display: flex; gap: 16px; position: absolute; top: 0; left: 0';
                    const label = document.createElement('span');
                    label.textContent = 'text';
                    row.append(make(), label);
                    document.body.append(row);
                    const rect = row.querySelector('img').getBoundingClientRect();
                    const text = row.querySelector('span').getBoundingClientRect();
                    row.remove();
                    return [rect.x, rect.y, rect.width, rect.height, text.x];
                });
                return rows;
            })()`);
            assert.deepEqual(wrapped, plain, "the wrapped image and its neighbour sit where the plain ones do");
        },
        { allowedErrors: mode === "offline" ? API_FAILURE : null },
    );
}

/**
 * Trusted Types are reported and not enforced. The page is served with the report-only header, and a place that hands
 * text to `innerHTML` is recorded as a violation and still works. Every other journey fails on a violation, so this one
 * is what shows that a missing header cannot pass as clean.
 */
function trustedTypesJourney() {
    journey(
        "T. Trusted Types are reported, so a violation is recorded, and nothing is blocked",
        async (page) => {
            await page.open("/");
            const served = await fetch(base + "/");
            assert.equal(served.headers.get("content-security-policy-report-only"), "require-trusted-types-for 'script'");
            const text = await page.evaluate(`(() => {
                const probe = document.createElement('div');
                probe.innerHTML = '<b>shown anyway</b>';
                return probe.textContent;
            })()`);
            assert.equal(text, "shown anyway", "the assignment is not blocked");
            await page.waitFor("window.__violations.some((violation) => violation.startsWith('require-trusted-types-for'))");
            // The violation was the point of this journey, so the invariants that follow must not count it.
            await page.evaluate("window.__violations = []");
        },
        { allowedErrors: mode === "offline" ? API_FAILURE : null },
    );
}

/**
 * The development note on Home, in both builds: it shows while Home loads or cannot load, closes with focus on the
 * heading, is not drawn at all on the next load, and the only thing kept is a word of the app's own.
 */
function developmentNoteJourney() {
    const NOTE = `document.querySelector("main aside[aria-label='Development status']")`;
    journey(
        "N. The development note closes, stays closed after a reload without a frame of it, and keeps one known key",
        async (page) => {
            await page.open("/", `!!${NOTE}`);
            await page.clickButton("Hide this note");
            await page.settle(`!${NOTE}`);
            assert.equal((await page.state()).focus, "H1");
            assert.equal(await page.evaluate(`localStorage.getItem("braindance.developmentNoteHidden")`), "android-alpha");
            // A probe from the first moment of the next load. React builds a subtree away from the page and then inserts
            // its root, so a note that was drawn and removed again would pass through one of these two calls.
            await page.send("Page.addScriptToEvaluateOnNewDocument", {
                source: `window.__noteDrawn = false;
                    for (const method of ['insertBefore', 'appendChild']) {
                        const original = Node.prototype[method];
                        Node.prototype[method] = function (node, ...rest) {
                            if (node instanceof Element && (node.matches('aside') || node.querySelector('aside'))) window.__noteDrawn = true;
                            return original.call(this, node, ...rest);
                        };
                    }`,
            });
            await page.reload();
            await page.settle(`!!document.querySelector('main h1')`);
            assert.equal(await page.evaluate(NOTE), null, "still closed");
            assert.equal(await page.evaluate("window.__noteDrawn"), false, "and never drawn");
            const keys = await page.evaluate("[...Object.keys(localStorage), ...Object.keys(sessionStorage)]");
            assert.deepEqual(
                keys.filter((key) => !STORAGE_KEYS.includes(key)),
                [],
            );
        },
        { allowedErrors: mode === "offline" ? API_FAILURE : null },
    );
}

/** The theme journey, in both builds: the app's own scripts are blocked, and the page still paints the theme. */
function themeJourney() {
    journey(
        "T. The stored theme is applied by the page itself, before any file of the app loads",
        (page) => checkThemeCases(page, THEME_CASES),
        // The blocked files are the point. Offline, the app's own start between the cases also finds no API.
        { allowedErrors: mode === "offline" ? API_FAILURE : /ERR_BLOCKED_BY_CLIENT/ },
    );
}

/**
 * Home's page file shows its banner before the app's code arrives, and hides it for an unfinished sign-in, which
 * returns to the same address. Without Home's own chunk the banner gives way to the page's error.
 */
function readyMadeBannerJourney() {
    journey(
        "T2. Home's banner needs no code, never shows on an unfinished sign-in, and gives way to a failed page",
        async (page) => {
            const seen = "document.querySelector('.bd-hero h1')?.checkVisibility({ visibilityProperty: true }) ?? null";
            const load = async (path, blocked) => {
                await page.send("Network.setBlockedURLs", { urls: blocked });
                await page.send("Page.navigate", { url: base + path });
                await sleep(100);
                await page.waitFor("document.readyState === 'complete'");
            };
            const scripts = ["*/assets/*.js"];
            await load("/?utm_source=youtube", scripts);
            assert.equal(await page.evaluate(seen), true, "a plain visit sees the banner");
            for (const query of ["auth_error=account_exists", "mfa_required=1&mfa_methods=totp"]) {
                await load(`/?${query}`, scripts);
                assert.equal(await page.evaluate(seen), false, query);
            }
            await load("/?auth_error=account_exists", []);
            await page.settle("location.pathname === '/sign-in' && !!document.querySelector('main h1')");
            assert.equal(
                await page.evaluate("document.querySelector('h1').checkVisibility({ visibilityProperty: true })"),
                true,
                "Sign in itself shows",
            );
            await load("/", ["*/assets/HomePage-*.js"]);
            await page.settle("!!document.querySelector('[role=alert]') && !document.querySelector('.bd-hero')");
        },
        // The blocked files are the point. Offline, the API's failures add their own.
        { allowedErrors: /Failed to load resource: net::ERR_|could not be drawn|dynamically imported module/ },
    );
}

function offlineJourneys() {
    journey(
        "1. Home keeps its shell, and each shelf offers Try again",
        async (page) => {
            await page.open("/");
            await page.settle(`${TRY_AGAIN_COUNT} >= 5`);
            assert.ok((await page.state()).header);
        },
        { allowedErrors: API_FAILURE },
    );

    journey(
        "1b. Discover keeps its shell, and both of its shelves offer Try again",
        async (page) => {
            await page.open("/discover");
            await page.settle(`${TRY_AGAIN_COUNT} >= 2`);
            assert.ok((await page.state()).header);
        },
        { allowedErrors: API_FAILURE },
    );

    journey(
        "1c. About keeps the channel card as it is, with no video and no error, when the API cannot be reached",
        async (page) => {
            await page.open("/about", "document.querySelector('.bd-youtube__actions') !== null");
            await sleep(500);
            assert.equal(await page.evaluate("document.querySelector('.bd-youtube__latest')"), null);
            assert.deepEqual(
                await page.evaluate("[...document.querySelectorAll('.bd-youtube a')].map((a) => a.textContent.trim().replace(/ \\(.*\\)$/, ''))"),
                ["Watch on YouTube"],
            );
        },
        { allowedErrors: API_FAILURE },
    );

    journey(
        "2. A game shows the error page with the header",
        async (page) => {
            await page.open(
                "/games/1",
                "[...document.querySelectorAll('main button')].some((b) => b.textContent.trim() === 'Try again')",
            );
            assert.ok((await page.state()).header);
        },
        { allowedErrors: API_FAILURE },
    );

    journey(
        "3. Sign-in refuses an invalid address without asking the API",
        async (page) => {
            await signInWithInvalidAddress(page);
        },
        { allowedErrors: API_FAILURE },
    );

    journey(
        "4. Every fixed page opens with its own title and requests only the code its page names, at 1440 and 390 wide",
        async (page) => {
            for (const width of [1440, 390]) {
                await page.resize(width);
                for (const path of pageFiles) {
                    await page.open(path);
                    await loadsOnlyTheCodeItsPageNames(width, path);
                }
            }
        },
        { allowedErrors: API_FAILURE },
    );

    journey(
        "5. A page showing an account loads again when another tab signs out, and the tab that signed out does not",
        async (first) => {
            // Two tabs of one browser context share storage. The flag alone makes a page that account's page, and its
            // refresh fails as the network being down, not as the session being refused, so the session stays.
            const FLAG = "braindance.signedIn";
            const setFlag = (value) => `localStorage.setItem(${q(FLAG)}, ${q(value)})`;
            const second = await openPage(1440, API_FAILURE, first);
            try {
                await first.open("/");
                await first.evaluate(setFlag("e2e-ann"));
                await first.open("/library");
                await openAccountMenu(first);
                await first.settle(menuHasButton("Sign out"));
                await second.open("/");
                await openAccountMenu(second);
                await second.settle(menuHasButton("Sign out"));
                const marked = (page, name) => page.evaluate(`window.__tab = ${q(name)}`);
                await marked(first, "first");
                await marked(second, "second");
                // The harness step must still hold right before the action it prepares.
                for (const page of [first, second]) {
                    assert.equal(await page.evaluate(`localStorage.getItem(${q(FLAG)})`), "e2e-ann", "the flag holds");
                }
                const loadsOf = (page) => page.evaluate("performance.getEntriesByType('navigation')[0].type");
                const stays = async (page, name, why) => {
                    await sleep(1200);
                    assert.equal(await page.evaluate("window.__tab"), name, why);
                };

                // Another key in the shared storage is none of the page's business: the flag still names its account.
                await second.evaluate(`localStorage.setItem("braindance.theme", "light")`);
                await stays(first, "first", "a storage change that leaves the flag alone");

                await clickInMenu(second, "Sign out");
                // The sign-out forgot the session, offline too. Whether a "Signed out" note shows depends on the build.
                await second.waitFor(`localStorage.getItem(${q(FLAG)}) === null`);
                await first.waitFor("window.__tab === undefined", 15_000);
                await first.settle("!!document.querySelector('h1')");
                assert.equal(await loadsOf(first), "reload", "the page that stayed open loaded again");
                await openAccountMenu(first);
                await first.settle(
                    `[...document.querySelectorAll('.bd-menu a')].some((a) => a.textContent.trim() === "Sign in")`,
                );
                assert.equal(await second.evaluate("window.__tab"), "second", "the tab that signed out stays as it is");
                assert.notEqual(await loadsOf(second), "reload", "and did not load again");

                // One account per browser: a guest page follows an account that signs in elsewhere, and shows it.
                await marked(first, "guest");
                await second.evaluate(setFlag("e2e-bob"));
                await first.waitFor("window.__tab === undefined", 15_000);
                await first.settle("!!document.querySelector('h1')");
                assert.equal(await loadsOf(first), "reload", "a guest page loaded again for the account that signed in");
                await openAccountMenu(first);
                await first.settle(menuHasButton("Sign out"));

                // A page that shows an account loads again as a guest when the flag is gone. The page loaded for bob
                // carries no mark yet, so mark it first: the wait is then for this document to be replaced, and not
                // already true, which would let the checks below run on the old page while it reloads.
                await marked(first, "bob's page");
                await second.evaluate(`localStorage.removeItem(${q(FLAG)})`);
                await first.waitFor("window.__tab === undefined", 15_000);
                await first.settle("!!document.querySelector('h1')");
                assert.equal(await loadsOf(first), "reload", "the account's page loaded again as a guest");
                // A guest page whose flag is gone stays: there is no account to follow.
                await marked(first, "guest again");
                await second.evaluate(`localStorage.setItem("braindance.theme", "light")`);
                await stays(first, "guest again", "a guest page ignores a storage change that leaves the flag gone");

                // A sign-in screen opened while an account is signed in leaves for Home, in place of itself.
                await second.evaluate(setFlag("e2e-bob"));
                await first.waitFor("window.__tab === undefined", 15_000);
                await first.settle("!!document.querySelector('h1')");
                await first.open("/sign-in");
                await first.waitFor("location.pathname === '/'", 15_000);
                assert.equal(await first.evaluate("location.pathname"), "/", "the sign-in screen left for Home");

                // Once it shows bob, a change to anyone else makes it leave.
                await first.open("/");
                await openAccountMenu(first);
                await first.settle(menuHasButton("Sign out"));
                assert.equal(await first.evaluate(`localStorage.getItem(${q(FLAG)})`), "e2e-bob", "the flag holds");
                await marked(first, "bob's");
                await second.evaluate(setFlag("e2e-cy"));
                await first.waitFor("window.__tab === undefined", 15_000);
                await first.settle("!!document.querySelector('h1')");
                assert.equal(await loadsOf(first), "reload");
            } finally {
                await second.close();
            }
        },
        { allowedErrors: API_FAILURE },
    );
}

/** Types into the sign-up form's fields: the address on the first step, then the username and the password. */
async function fillSignUp(page, username) {
    await page.open("/sign-in");
    await page.type("main input[type=email]", "ann@example.com");
    await page.clickButton("Continue");
    await page.settle("!!document.querySelector('main input[autocomplete=\"current-password\"]')");
    await page.clickButton("New here? Create an account");
    await page.settle("!!document.querySelector('main input[autocomplete=\"nickname\"]')");
    await page.type("main input[autocomplete=nickname]", username);
    await page.type("main input[autocomplete=new-password]", "a long enough passphrase");
}

/** Sends the code step's six digits. */
async function confirmCode(page) {
    await page.settle("!!document.querySelector('main input[autocomplete=\"one-time-code\"]')");
    await page.type("main input[autocomplete=one-time-code]", "123456");
    await page.clickButton("Confirm");
}

/**
 * Signing up with email, through the real page against the stubbed API (offline builds only: a fixtures build has no
 * address to stub, since its answers come from inside the page).
 */
function signUpJourneys() {
    // A taken name is a 409 the console reports, and everything the stub does not answer fails like a lost connection.
    const options = { allowedErrors: /Failed to load resource/ };
    // Without an address to answer for, the page's requests have nowhere to go. The build is known only when the run
    // starts, so a build with no API (and a fixtures build) skips these journeys then.
    const signUpJourney = (name, body, settings) =>
        journey(name, async (page) => (apiHost() ? body(page) : undefined), settings);
    const menuText = "document.querySelector('.bd-menu')?.textContent ?? ''";

    // Only a browser lays the sheet out, and its message once came to lie behind the buttons under it.
    signUpJourney("GL1. On a phone the message of a refused save of a game's log shows with the buttons", async (page) => {
        await stubSignUpApi(page, { library: true });
        await fillSignUp(page, "ann_plays");
        await page.clickButton("Create account");
        await confirmCode(page);
        await page.waitFor("location.pathname === '/'", 15_000);
        await page.resize(390, 664);
        // In the app, without a load: the stubbed session would not outlive one.
        await page.evaluate(
            `history.pushState(null, "", "/games/${LOGGED_GAME}"); dispatchEvent(new PopStateEvent("popstate"))`,
        );
        await page.settle("!!document.querySelector('.bd-log-line')");
        await page.evaluate("document.querySelector('.bd-log-line').click()");
        await page.settle("!!document.querySelector('.bd-log__verdict')");
        await page.evaluate("document.querySelector('.bd-log__verdict').click()");
        await page.clickButton("Save");
        await page.waitFor("!!document.querySelector('.bd-log__problem')", 30_000);
        const inSight = `(() => {
            const message = document.querySelector(".bd-log__problem");
            const box = message.getBoundingClientRect();
            const at = document.elementFromPoint(box.left + box.width / 2, box.top + box.height / 2);
            return box.top >= 0 && box.bottom <= innerHeight && message.contains(at);
        })()`;
        for (const scrolled of ["0", "99999"]) {
            await page.evaluate(`document.querySelector(".bd-log").scrollTo(0, ${scrolled})`);
            assert.equal(await page.evaluate(inSight), true, `scrolled to ${scrolled}`);
        }
    }, options);

    // Only a browser starts the worker, under the policies the files are served with.
    signUpJourney("IM1. A pasted list is read by its worker, and the page's policy refuses nothing", async (page) => {
        await stubSignUpApi(page, { library: true });
        await fillSignUp(page, "ann_plays");
        await page.clickButton("Create account");
        await confirmCode(page);
        await page.waitFor("location.pathname === '/'", 15_000);
        await page.evaluate(`history.pushState(null, "", "/library/import"); dispatchEvent(new PopStateEvent("popstate"))`);
        await page.settle("!!document.querySelector('.bd-import-way')");
        const picked = "[...document.querySelectorAll('.bd-import-way')].find((w) => w.textContent.startsWith('Discs'))";
        await page.evaluate(`${picked}.click()`);
        const paste = "[...document.querySelectorAll('main button')].find((b) => b.textContent.startsWith('Paste a list'))";
        await page.settle(`!!${paste}`);
        await page.evaluate(`${paste}.click()`);
        await page.settle("!!document.querySelector('.bd-import-titles')");
        await page.evaluate("document.querySelector('.bd-import-titles').focus()");
        await page.send("Input.insertText", { text: "Crimson Citadel\nSilent Orbit" });
        await page.clickButton("Continue");
        await page.waitFor("!!document.querySelector('.bd-import-choice')", 30_000);
        const seen = await page.evaluate(`({
            heading: document.querySelector("main h1, main h2").textContent,
            violations: window.__violations,
        })`);
        assert.equal(seen.heading, "Where do these 2 games go?");
        assert.deepEqual(seen.violations, []);
    }, options);

    // The same for a file, which the worker reads from the file itself and not from text the page holds.
    signUpJourney("IM2. A chosen file is read by its worker, and the page's policy refuses nothing", async (page) => {
        await stubSignUpApi(page, { library: true });
        await fillSignUp(page, "ann_plays");
        await page.clickButton("Create account");
        await confirmCode(page);
        await page.waitFor("location.pathname === '/'", 15_000);
        await page.evaluate(`history.pushState(null, "", "/library/import"); dispatchEvent(new PopStateEvent("popstate"))`);
        await page.settle("!!document.querySelector('.bd-import-way')");
        await page.evaluate("[...document.querySelectorAll('.bd-import-way')].at(-1).click()");
        await page.settle("!!document.querySelector('input[type=file]')");
        await page.evaluate(`(() => {
            const input = document.querySelector('input[type=file]');
            const chosen = new DataTransfer();
            chosen.items.add(new File(['title,rating\\nCrimson Citadel,4\\nSilent Orbit,5\\n'], 'games.csv'));
            input.files = chosen.files;
            input.dispatchEvent(new Event('change', { bubbles: true }));
        })()`);
        await page.waitFor("!!document.querySelector('.bd-import-read')", 30_000);
        const seen = await page.evaluate(`({
            questions: [...document.querySelectorAll('main legend')].length,
            file: document.querySelector('.bd-import-summary__title').textContent,
            violations: window.__violations,
        })`);
        assert.equal(seen.file, "games.csv");
        assert.equal(seen.questions, 2, "where the games go, and what a score of 5 is out of");
        assert.deepEqual(seen.violations, []);
    }, options);

    // The page and the shared code together: what was looked at before must not be what is saved.
    signUpJourney("IM3. Picked games are saved as picked, after a look at a pasted list", async (page) => {
        await stubSignUpApi(page, { library: true, picking: true });
        await fillSignUp(page, "ann_plays");
        await page.clickButton("Create account");
        await confirmCode(page);
        await page.waitFor("location.pathname === '/'", 15_000);
        await page.evaluate(`history.pushState(null, "", "/library/import"); dispatchEvent(new PopStateEvent("popstate"))`);
        await page.settle("!!document.querySelector('.bd-import-way')");
        const named = (selector, start) =>
            `[...document.querySelectorAll('${selector}')].find((e) => e.textContent.trim().startsWith('${start}'))`;
        const press = async (selector, start) => {
            await page.settle(`!!${named(selector, start)}`);
            await page.evaluate(`${named(selector, start)}.click()`);
        };
        const answer = async () => {
            await press("main label", "Backlog");
            await press("main button", "Continue");
        };
        const review = "document.querySelector('main h1, main h2')?.textContent.startsWith('Ready to import')";

        await press(".bd-import-way", "Discs");
        await press("main label", "Crimson Citadel");
        await press("main button", "Continue");
        await press("main button", "Back");
        await press("main button", "Paste a list");
        await page.settle("!!document.querySelector('.bd-import-titles')");
        await page.evaluate("document.querySelector('.bd-import-titles').focus()");
        await page.send("Input.insertText", { text: "Silent Orbit\nGhost Harbor" });
        await press("main button", "Continue");
        await answer();
        await page.settle(review, 30_000);
        // Back through the questions and the text to the picker.
        const picker = named("main label", "Crimson Citadel");
        for (let step = 0; step < 4 && !(await page.evaluate(`!!${picker}`)); step += 1) {
            await press("main button", "Back");
        }
        await press("main button", "Continue");
        await answer();
        await page.settle(review);
        await press("main button", "Import ");
        await page.settle("!!document.querySelector('.bd-import-card')");

        const saves = page.api.filter((call) => call.path === "/v1/me/library/imports/games" && call.body);
        const sent = JSON.parse(saves[0].body);
        assert.equal(sent.source, "picks");
        assert.equal(sent.mode, "fill");
        assert.deepEqual(sent.games, [{ igdb_game_id: 1, status: "backlog" }]);
    }, options);

    // Writing over is a file's choice: what comes after the file neither shows it nor sends it.
    for (const [number, later, failCheck] of [
        ["IM4", "a pasted list", false],
        ["IM5", "a pasted list", true],
        ["IM6", "picked games", true],
    ]) {
        const unchecked = failCheck ? " that the library could not check" : "";
        const name = `${number}. After a file set to write over, ${later}${unchecked} writes over nothing`;
        signUpJourney(name, async (page) => {
            await stubSignUpApi(page, { library: true, picking: true });
            // The first title of a file or list is this game, and it is in the collection.
            page.owned = [8];
            await fillSignUp(page, "ann_plays");
            await page.clickButton("Create account");
            await confirmCode(page);
            await page.waitFor("location.pathname === '/'", 15_000);
            await page.evaluate(`history.pushState(null, "", "/library/import"); dispatchEvent(new PopStateEvent("popstate"))`);
            await page.settle("!!document.querySelector('.bd-import-way')");
            const named = (selector, start) =>
                `[...document.querySelectorAll('${selector}')].find((e) => e.textContent.trim().startsWith('${start}'))`;
            const press = async (selector, start) => {
                await page.settle(`!!${named(selector, start)}`, 30_000);
                await page.evaluate(`${named(selector, start)}.click()`);
            };
            const answer = async () => {
                await press("main label", "Backlog");
                await press("main button", "Continue");
            };
            const said = "document.querySelector('main').textContent";
            const review = "document.querySelector('main h1, main h2')?.textContent.startsWith('Ready to import')";

            await page.evaluate("[...document.querySelectorAll('.bd-import-way')].at(-1).click()");
            await page.settle("!!document.querySelector('input[type=file]')");
            await page.evaluate(`(() => {
                const input = document.querySelector('input[type=file]');
                const chosen = new DataTransfer();
                chosen.items.add(new File(['title,hours\\nCrimson Citadel,4\\nSilent Orbit,5\\n'], 'games.csv'));
                input.files = chosen.files;
                input.dispatchEvent(new Event('change', { bubbles: true }));
            })()`);
            await answer();
            await page.settle(review, 30_000);
            await press(".bd-import-fact button", "Change");
            await press("main label", "Replace it with the file");
            await page.settle(`${said}.includes('gets the file’s data')`);
            for (let step = 0; step < 5 && !(await page.evaluate("!!document.querySelector('.bd-import-way')")); step += 1) {
                await page.evaluate("history.back()");
                await page.settle();
            }

            page.failCheck = failCheck;
            await press(".bd-import-way", "Discs");
            if (later === "picked games") {
                await press("main label", "Crimson Citadel");
                await press("main button", "Continue");
            } else {
                await press("main button", "Paste a list");
                await page.settle("!!document.querySelector('.bd-import-titles')");
                await page.evaluate("document.querySelector('.bd-import-titles').focus()");
                await page.send("Input.insertText", { text: "Crimson Citadel\nSilent Orbit" });
                await press("main button", "Continue");
            }
            await answer();
            await page.settle(review, 30_000);
            // A library that answers as busy is asked again for a while, and Import waits for it.
            await page.settle(`!${said}.includes('Checking your library')`, 30_000);
            const shown = await page.evaluate(said);
            assert.ok(!shown.includes("gets the file’s data"), shown);
            assert.equal(shown.includes("1 game. It stays as it is."), !failCheck, shown);
            await press("main button", "Import ");
            await page.settle("!!document.querySelector('.bd-import-card')");

            const saves = page.api.filter((call) => call.path === "/v1/me/library/imports/games" && call.body);
            const sent = JSON.parse(saves[0].body);
            assert.equal(sent.mode, "fill");
            assert.equal(sent.source, later === "picked games" ? "picks" : "paste");
            const games = sent.games.map((game) => game.igdb_game_id);
            assert.deepEqual(games, later === "picked games" ? [1] : failCheck ? [8, 9] : [9]);
        }, options);
    }

    signUpJourney("S1. A sign-up sends the code, then claims the username, and the menu shows it without a reload", async (page) => {
        await stubSignUpApi(page);
        await fillSignUp(page, "ann_plays");
        await page.evaluate("window.__tab = 'signup'");
        await page.clickButton("Create account");
        await confirmCode(page);
        await page.waitFor("location.pathname === '/'", 15_000);
        await openAccountMenu(page);
        await page.settle(`(${menuText}).includes('ann_plays')`);

        assert.equal(await page.evaluate("window.__tab"), "signup", "the page did not load again");
        // Every request that changes anything, in order. The page reads the profile afterwards for its own menu.
        assert.deepEqual(
            page.api.filter((call) => call.method !== "GET").map((call) => `${call.method} ${call.path}`),
            ["POST /v1/auth/email/sign-up", "POST /v1/auth/email/verify", "PATCH /v1/me/profile"],
        );
        const [start, verify, claim] = page.api.filter((call) => call.method !== "GET");
        const { sign_up_key: signUpKey, ...account } = JSON.parse(start.body);
        assert.deepEqual(account, { email: "ann@example.com", password: "a long enough passphrase" });
        assert.match(signUpKey, /^[A-Za-z0-9_-]{43}$/);
        assert.equal(JSON.parse(verify.body).sign_up_key, signUpKey, "the code goes with the key of its own start");
        assert.equal(claim.body, '{"handle":"ann_plays"}');
        assert.equal(claim.token, true, "the claim carries the new account's token");
        assert.equal(start.token, false);
        assert.ok(page.api.every((call) => !call.url.includes("ann_plays")), "the username is in no address");
        assert.ok(!page.log.some((line) => line.includes("ann_plays")), "nor in the page's own requests");
        assert.ok(!(await page.evaluate("location.href")).includes("ann_plays"));
        const stored = await page.evaluate("JSON.stringify([localStorage, sessionStorage, document.cookie])");
        assert.ok(!stored.includes("ann_plays"), "nor in storage or a cookie");
        assert.ok(!stored.includes(signUpKey), "the sign-up key is kept in memory only");
        assert.ok(page.api.every((call) => !call.url.includes(signUpKey)), "and is in no address");
    }, options);

    signUpJourney("S2. A taken name leaves the account on Choose a username, and the next name is saved", async (page) => {
        await stubSignUpApi(page, { taken: ["ann_plays"] });
        await fillSignUp(page, "ann_plays");
        await page.clickButton("Create account");
        await confirmCode(page);
        await page.settle("document.querySelector('main h1')?.textContent === 'Choose a username'");

        const step = await page.evaluate(`(() => {
            const input = document.querySelector('main input[autocomplete=nickname]');
            const described = (input.getAttribute('aria-describedby') ?? '').split(' ')
                .map((id) => document.getElementById(id)?.textContent ?? '').join(' ');
            return { value: input.value, focused: document.activeElement === input, described,
                invalid: input.getAttribute('aria-invalid'), intro: document.querySelector('main .bd-auth__text')?.textContent };
        })()`);
        assert.equal(step.value, "ann_plays");
        assert.ok(step.focused, "the field has focus");
        assert.equal(step.invalid, "true");
        assert.ok(step.described.includes("That username isn't available. Try another."), step.described);
        assert.ok(step.intro.startsWith("Your account is ready."), step.intro);

        await page.evaluate("document.querySelector('main input[autocomplete=nickname]').select()");
        await page.send("Input.insertText", { text: "ann_plays_2" });
        await page.clickButton("Save");
        await page.waitFor("location.pathname === '/'", 15_000);
        await openAccountMenu(page);
        await page.settle(`(${menuText}).includes('ann_plays_2')`);
        const profile = page.api.filter((call) => call.path === "/v1/me/profile").map((call) => `${call.method} ${call.body ?? ""}`);
        assert.deepEqual(profile.slice(0, 3), ['PATCH {"handle":"ann_plays"}', "GET ", 'PATCH {"handle":"ann_plays_2"}']);
        assert.ok(profile.slice(3).every((call) => call.startsWith("GET")), "after the second name only reads follow");
    }, options);

    const edit = "document.querySelector('button[aria-label=\"Edit list\"]')";
    const dialog = "document.querySelector('[role=dialog]')";
    /** Signs up against the stub, and opens the list by the links of the app, so the page never loads again. */
    const openList = async (page) => {
        await stubSignUpApi(page, { library: true });
        await fillSignUp(page, "ann_plays");
        await page.clickButton("Create account");
        await confirmCode(page);
        await page.waitFor("location.pathname === '/'", 15_000);
        const link = (path) => `document.querySelector('a[href="${path}"]')`;
        for (const path of ["/library", "/library/lists", `/lists/${LIST_E2E}`]) {
            await page.settle(`!!${link(path)}`);
            await page.evaluate(`${link(path)}.click()`);
        }
        await page.settle(`!!${edit}`);
    };
    const patchesOf = (page) => page.api.filter((call) => call.method === "PATCH" && call.path === `/v1/me/lists/${LIST_E2E}`);

    signUpJourney("E1. Editing a list keeps the form open until the server answers, and keeps what was typed when it fails", async (page) => {
        await openList(page);
        const typeName = async (text) => {
            await page.evaluate(`${dialog}.querySelector('input').select()`);
            await page.send("Input.insertText", { text });
        };
        const buttonText = (name) =>
            `[...${dialog}.querySelectorAll('button')].some((button) => button.textContent.trim() === ${JSON.stringify(name)})`;
        await page.evaluate(`${edit}.click()`);
        await page.settle(`!!${dialog}`);

        // The save waits for the server: the form stays open, says so, and keeps the text read-only.
        let release;
        page.holdPatch = new Promise((resolve) => {
            release = resolve;
        });
        await typeName("Friday night");
        await page.clickButton("Save");
        await page.settle(buttonText("Saving\u2026"));
        assert.equal(await page.evaluate(`${dialog}.querySelector('input').readOnly`), true);
        assert.equal(await page.evaluate(`${dialog}.querySelector('input').value`), "Friday night");
        const sent = () => page.api.filter((call) => call.method === "PATCH" && call.path === `/v1/me/lists/${LIST_E2E}`);
        assert.deepEqual(sent().map((call) => [call.body, call.ifMatch]), [['{"name":"Friday night"}', '"1"']]);
        assert.equal(await page.evaluate(`!!${dialog}`), true, "still open");
        release();
        page.holdPatch = null;
        await page.settle(`!${dialog}`);
        await page.settle("document.querySelector('main h1')?.textContent.includes('Friday night')");

        // A refusal keeps the form and the text, says why, and the next Save sends again with the version it read.
        page.refusePatch = true;
        await page.evaluate(`${edit}.click()`);
        await page.settle(`!!${dialog}`);
        await typeName("Saturday night");
        await page.clickButton("Save");
        await page.settle(`!!${dialog}.querySelector('[role=alert]')`);
        assert.equal(
            await page.evaluate(`${dialog}.querySelector('[role=alert]').textContent`),
            "Too many changes at once. Try again in a moment.",
        );
        assert.equal(await page.evaluate(`${dialog}.querySelector('input').value`), "Saturday night");
        await page.clickButton("Save");
        await page.settle(`!${dialog}`);
        await page.settle("document.querySelector('main h1')?.textContent.includes('Saturday night')");
        assert.deepEqual(sent().map((call) => [call.body, call.ifMatch]).slice(1), [
            ['{"name":"Saturday night"}', '"2"'],
            ['{"name":"Saturday night"}', '"2"'],
        ]);
    }, options);

    signUpJourney("E2. A publish without an answer, then private: a read settles the page, and private is sent twice", async (page) => {
        await openList(page);
        const tag = "document.querySelector('.bd-lib-privacy')?.textContent.trim()";
        await page.evaluate(`${edit}.click()`);
        await page.settle(`!!${dialog}`);

        // Nothing reaches the list and nothing is answered, so the form cannot tell whether the list is public.
        page.losePatch = 99;
        await page.evaluate(`${dialog}.querySelector('[role=switch]').click()`);
        await page.clickButton("Save");
        await page.waitFor(`!!${dialog}.querySelector('[role=alert]')`, 40_000);
        assert.equal(
            await page.evaluate(`${dialog}.querySelector('[role=alert]').textContent`),
            "We can't tell if this was saved. Check your connection, then save again.",
        );
        // The overview read that follows the lost answer says private, which settles the page.
        await page.settle(`${tag} === 'Private'`);
        page.losePatch = 0;

        // The switch goes back to private. The list is still private at the version the publish named, so the server
        // takes the choice as no change, and the choice is sent once more a little later.
        await page.evaluate(`${dialog}.querySelector('[role=switch]').click()`);
        await page.clickButton("Save");
        await page.settle(`!${dialog}`);
        const answered = Date.now();
        const unpublished = () => patchesOf(page).filter((call) => call.body === '{"public":false}');
        assert.equal(unpublished().length, 1, "the first private choice");
        // The lost publish lands late, after the first private choice was answered.
        page.other({ public: true });
        const deadline = answered + 15_000;
        while (unpublished().length < 2 && Date.now() < deadline) await sleep(200);
        assert.equal(unpublished().length, 2, "the repeat");
        assert.ok(Date.now() - answered >= 4_000, "after about five seconds");
        assert.ok(unpublished().every((call) => call.ifMatch === null), "neither names a version");
        await page.settle(`${tag} === 'Private'`);
    }, options);

    signUpJourney("E3. The edit form, with a long text it must wrap, fits and scrolls at every size, in both themes, and at 200% text", async (page) => {
        await openList(page);
        const words = "Some longer words here ".repeat(13).slice(0, 299);
        const address = `From https://www.example.test/${"a".repeat(260)}`.slice(0, 299);
        const sizes = [[1440, 900, 100], [390, 844, 100], [375, 667, 100], [320, 568, 100], [844, 390, 100], [320, 568, 200], [375, 667, 200]];
        let round = 0;
        for (const scheme of ["light", "dark"]) {
            await page.send("Emulation.setEmulatedMedia", { features: [{ name: "prefers-color-scheme", value: scheme }] });
            for (const [width, height, size] of sizes) {
                round += 1;
                await page.resize(width, height);
                await page.evaluate(`document.documentElement.style.fontSize = '${size}%'`);
                await page.settle(`!!${edit}`);
                await page.evaluate(`${edit}.click()`);
                await page.settle(`!!${dialog}`);
                await page.evaluate(`${dialog}.querySelector('input').select()`);
                await page.send("Input.insertText", { text: "Saturday night" });
                // Another device changed the list: a name without a break, and a description of 299 characters.
                page.other({ name: `Name${round}${"N".repeat(55)}`, description: round % 2 ? address : words });
                await page.clickButton("Save");
                await page.settle(`!!${dialog}.querySelector('[role=alert]')`);
                await sleep(300);
                const where = `${scheme}-${width}x${height}-${size}`;
                const shoot = async (what) => {
                    const shot = await page.send("Page.captureScreenshot", { format: "png" });
                    mkdirSync(join(artifacts, "list-form"), { recursive: true });
                    writeFileSync(join(artifacts, "list-form", `${where}-${what}.png`), Buffer.from(shot.data, "base64"));
                };
                await shoot("top");
                const measured = await page.evaluate(`(() => {
                    const box = ${dialog};
                    const panel = box.getBoundingClientRect();
                    const inside = (el) => { const r = el.getBoundingClientRect(); return r.top >= -0.5 && r.bottom <= innerHeight + 0.5 && r.left >= -0.5 && r.right <= innerWidth + 0.5; };
                    box.scrollTop = box.scrollHeight;
                    const buttons = [...box.querySelectorAll('.bd-list-form__actions button')];
                    const reach = buttons.map((b) => b.textContent.trim() + ':' + inside(b));
                    // Focus brings a button that is out of view into it.
                    box.scrollTop = 0;
                    const save = buttons.find((b) => b.textContent.trim() === 'Save');
                    save.focus();
                    return {
                        panelInside: panel.top >= -0.5 && panel.bottom <= innerHeight + 0.5,
                        sideways: box.scrollWidth - box.clientWidth,
                        pageSideways: document.documentElement.scrollWidth - innerWidth,
                        reach,
                        saveInside: inside(save),
                        scrolls: box.scrollHeight > box.clientHeight,
                    };
                })()`);
                await shoot("save-focused");
                assert.equal(measured.panelInside, true, `${where}: the dialog is inside the window`);
                assert.ok(measured.sideways <= 0, `${where}: the dialog scrolls sideways by ${measured.sideways}`);
                assert.ok(measured.pageSideways <= 0, `${where}: the page scrolls sideways`);
                assert.deepEqual(measured.reach, ["Delete list:true", "Cancel:true", "Save:true"], `${where}: every button can be reached`);
                assert.equal(measured.saveInside, true, `${where}: focus puts Save in view`);
                await page.evaluate(`${dialog}.querySelector('.bd-list-form__actions button:nth-child(2)').click()`);
                await page.settle(`!${dialog}`);
            }
        }
        await page.send("Emulation.setEmulatedMedia", { features: [] });
        await page.evaluate("document.documentElement.style.fontSize = ''");
    }, options);

    signUpJourney("S3. Not now on Choose a username leaves signed in, and Back never returns to the form", async (page) => {
        await stubSignUpApi(page, { taken: ["ann_plays"] });
        await fillSignUp(page, "ann_plays");
        await page.clickButton("Create account");
        await confirmCode(page);
        await page.settle("document.querySelector('main h1')?.textContent === 'Choose a username'");

        await page.clickButton("Not now");
        await page.waitFor("location.pathname === '/'", 15_000);
        await openAccountMenu(page);
        await page.settle(menuHasButton("Sign out"));
        assert.equal(page.api.filter((call) => call.method === "PATCH").length, 1, "no second change");
    }, options);

    signUpJourney("S4. Browser Back on Choose a username leaves the page and the person stays signed in", async (page) => {
        await stubSignUpApi(page, { taken: ["ann_plays"] });
        await page.open("/discover", "true");
        await fillSignUp(page, "ann_plays");
        await page.clickButton("Create account");
        await confirmCode(page);
        await page.settle("document.querySelector('main h1')?.textContent === 'Choose a username'");

        await page.evaluate("history.back()");
        await page.settle("location.pathname !== '/sign-in' && !!document.querySelector('h1')");
        assert.notEqual(await page.evaluate("location.pathname"), "/sign-in");
        assert.equal(await page.evaluate("localStorage.getItem('braindance.signedIn')"), "e2e-ann");
    }, options);

    signUpJourney("S5. A refused username keeps the typed password, masked, and the next press works at once", async (page) => {
        await stubSignUpApi(page);
        await fillSignUp(page, "ab");
        await page.clickButton("Create account");
        await page.settle("document.querySelector('main input[autocomplete=nickname]').getAttribute('aria-invalid') === 'true'");
        const kept = await page.evaluate(`(() => {
            const password = document.querySelector('main input[autocomplete=new-password]');
            const username = document.querySelector('main input[autocomplete=nickname]');
            return { value: password.value, type: password.type, focused: document.activeElement === username,
                message: document.getElementById(username.getAttribute('aria-describedby').split(' ').pop()).textContent };
        })()`);
        assert.equal(kept.value, "a long enough passphrase");
        assert.equal(kept.type, "password");
        assert.ok(kept.focused, "focus goes to the username");
        assert.equal(kept.message, "Use 3 to 30 letters, numbers, or underscores.");
        assert.equal(page.api.length, 0, "nothing was sent");

        await page.evaluate("document.querySelector('main input[autocomplete=nickname]').select()");
        await page.send("Input.insertText", { text: "ann_plays" });
        await page.settle("document.querySelector('main input[autocomplete=nickname]').getAttribute('aria-invalid') === null");
        await page.clickButton("Create account");
        await page.settle("!!document.querySelector('main input[autocomplete=\"one-time-code\"]')");
        assert.deepEqual(page.api.map((call) => call.path), ["/v1/auth/email/sign-up"]);
    }, options);

    signUpJourney("S6. The sign-up form and the username step fit at 320 and 390 px and at 200% text, in both themes", async (page) => {
        await stubSignUpApi(page, { taken: ["ann_plays"] });
        for (const theme of ["light", "dark"]) {
            await page.open("/");
            await page.evaluate(`localStorage.setItem('braindance.theme', ${q(theme)})`);
            for (const [width, height, size] of [[320, 568, 100], [390, 844, 100], [320, 568, 200], [390, 844, 200]]) {
                await page.resize(width, height);
                await fillSignUp(page, "ann_plays");
                await page.evaluate(`document.documentElement.style.fontSize = '${size}%'`);
                await sleep(300);
                const fit = async (what) => {
                    await page.checkInvariants();
                    // A picture of each, kept with the run's other files for a person to look at.
                    const shot = await page.send("Page.captureScreenshot", { format: "png" });
                    mkdirSync(join(artifacts, "signup"), { recursive: true });
                    writeFileSync(
                        join(artifacts, "signup", `${theme}-${width}-${size}-${what.replaceAll(" ", "-")}.png`),
                        Buffer.from(shot.data, "base64"),
                    );
                    assert.equal(
                        await page.evaluate("(() => { scrollTo(200, scrollY); const moved = scrollX; scrollTo(0, scrollY); return moved; })()"),
                        0,
                        `${theme} ${width}x${height} at ${size}%: ${what} scrolls sideways`,
                    );
                    const outside = await page.evaluate(`[...document.querySelectorAll('main input, main button')]
                        .filter((el) => { const r = el.getBoundingClientRect(); return r.right > innerWidth + 0.5 || r.left < -0.5; })
                        .map((el) => el.outerHTML.slice(0, 60))`);
                    assert.deepEqual(outside, [], `${theme} ${width}x${height} at ${size}%: ${what} reaches outside the window`);
                    const over = await page.evaluate(`(() => {
                        const sign = document.createRange();
                        sign.selectNodeContents(document.querySelector('main .bd-field__prefix'));
                        const input = document.querySelector('main .bd-field__input--prefixed');
                        // The border's width from the style: Chrome's clientLeft of a text field already holds its padding.
                        const { borderLeftWidth, paddingLeft } = getComputedStyle(input);
                        const text = input.getBoundingClientRect().left + parseFloat(borderLeftWidth) + parseFloat(paddingLeft);
                        return sign.getBoundingClientRect().right - text;
                    })()`);
                    assert.ok(over <= 0, `${theme} ${width}x${height} at ${size}%: in ${what} the @ covers the username by ${over} px`);
                };
                await fit("the form");
                await page.evaluate("document.documentElement.style.fontSize = ''");
                await page.clickButton("Create account");
                await confirmCode(page);
                await page.settle("document.querySelector('main h1')?.textContent === 'Choose a username'");
                await page.evaluate(`document.documentElement.style.fontSize = '${size}%'`);
                await sleep(300);
                await fit("the username step");
                await page.evaluate("localStorage.removeItem('braindance.signedIn')");
                await page.send("Network.clearBrowserCookies");
            }
        }
    }, options);

    if (reporting.id) {
        signUpJourney("S7. A sign-up is counted once, as sign_up, and no hit holds the username", async (page) => {
            await stubReporting(page);
            await stubSignUpApi(page);
            const hasBox = "!!document.querySelector('[role=dialog][aria-labelledby]')";
            await page.open("/", hasBox);
            await page.clickButton("Allow analytics");
            await until(() => page.hits.length >= 1, "the first page view");
            await fillSignUp(page, "ann_plays");
            await page.clickButton("Create account");
            await confirmCode(page);
            await page.waitFor("location.pathname === '/'", 15_000);
            await sleep(500);
            const everything = JSON.stringify(page.hits);
            assert.ok(!everything.includes("ann_plays"), "no username in any hit");
            assert.ok(page.hits.every((hit) => !hit.dl.includes("ann_plays") && !hit.dt.includes("ann_plays")));
            const signUps = page.hits.filter((hit) => hit.en === "sign_up");
            assert.equal(signUps.length, 1, JSON.stringify(page.hits.map((hit) => hit.en)));
            assert.deepEqual(signUps[0].ep, { method: "email" });
        }, { unanswered: true, allowedErrors: API_FAILURE });
    }
}

/** Opens the header's account menu. */
function openAccountMenu(page) {
    return page.evaluate(`(() => {
        const button = document.querySelector('button[aria-label="Account"]');
        if (button.getAttribute('aria-expanded') !== 'true') button.click();
    })()`);
}

/** Whether the account menu has a button named [label]. */
const menuHasButton = (label) =>
    `[...document.querySelectorAll('.bd-menu button')].some((b) => b.textContent.trim() === ${q(label)})`;

/** Presses the button named [label] in the open account menu. */
function clickInMenu(page, label) {
    return page.evaluate(`(() => {
        const button = [...document.querySelectorAll('.bd-menu button')]
            .find((b) => b.textContent.trim() === ${q(label)});
        if (!button) throw new Error('No menu button ' + ${q(label)});
        button.click();
    })()`);
}

/**
 * The live mode's journeys on a deployed staging site with real data: read-only, without signing in. The ID vectors are
 * left out because their status depends on the data, and an empty giveaway list is valid.
 */
function liveJourneys() {
    it(
        "L1. Fixed addresses answer 200, a page's trailing slash redirects, and rejected ones 404",
        redacting(async () => {
            for (const path of pageFiles) assert.equal((await get(path)).status, 200, path);
            for (const path of vectors.rejected) assert.equal((await get(path)).status, 404, path);
            await assertRedirected();
        }),
    );

    journey("L2. Home keeps its shell and shows a shelf with cards", async (page) => {
        await page.open("/");
        await page.settle(`${SHELVES_WITH_CARDS} >= 1`, LIVE_WAIT);
        assert.ok((await page.state()).header);
    });

    journey("L3. The first game card opens its page with a heading and title", async (page) => {
        await page.open("/");
        await page.settle(`!!document.querySelector('${SHELF} a[href^="/games/"]')`, LIVE_WAIT);
        const href = await page.evaluate(
            `document.querySelector('${SHELF} a[href^="/games/"]').getAttribute('href')`,
        );
        await page.evaluate(`document.querySelector('${SHELF} a[href="${href}"]').click()`);
        await page.settle(
            `(() => {
                const heading = document.querySelector('h1')?.textContent;
                return location.pathname === ${q(href)} && !!heading && heading !== ${q(HOME_HEADING)}
                    && document.title === heading + " | Braindance";
            })()`,
            LIVE_WAIT,
        );
    });

    journey("L4. The giveaways list opens, and its first item when there is one", async (page) => {
        await page.open("/giveaways");
        await page.settle(
            `!!document.querySelector('main a[href^="/giveaway/"]') || !!document.querySelector('main .bd-notice')`,
            LIVE_WAIT,
        );
        assert.equal(await page.evaluate("document.querySelectorAll('main [role=alert]').length"), 0, "the list loads");
        const href = await page.evaluate(
            `document.querySelector('main a[href^="/giveaway/"]')?.getAttribute('href') ?? null`,
        );
        if (href === null) return;
        await page.evaluate(`document.querySelector('main a[href="${href}"]').click()`);
        await page.settle(`location.pathname === ${q(href)} && document.activeElement?.tagName === "H1"`, LIVE_WAIT);
    });

    journey("L5. A search ends in results or the empty state, never the error state", async (page) => {
        const results = `document.querySelectorAll('main a[href^="/games/"]').length`;
        await page.open("/");
        await page.type("header input[type=search]", LIVE_SEARCH_WORD);
        await page.key("Enter");
        await page.settle(
            `location.pathname === "/discover" && (${results} > 0
                || document.querySelector('main').innerText.includes('No games found')
                || !!document.querySelector('main [role=alert]'))`,
            LIVE_WAIT,
        );
        assert.equal(await page.evaluate("document.querySelectorAll('main [role=alert]').length"), 0, "no error");
    });

    journey("L6. Sign-in refuses an invalid address and sends nothing", async (page) => {
        await signInWithInvalidAddress(page);
    });

    journey("L7. An unknown address gets the static 404", async (page) => {
        const path = "/deploy-journey-check";
        assert.equal(await page.open(path, undefined, 404), 404, path);
        assert.equal(await page.evaluate("document.getElementById('root')"), null, "the static page");
    });

    // The deployed policy and page must agree: a hash the deployment's policy does not allow would leave every
    // visitor's first paint in the wrong theme.
    journey(
        "L8. The stored theme is applied by the page itself, before any file of the app loads",
        (page) => checkThemeCases(page, THEME_CASES.slice(0, 1)),
        { allowedErrors: /ERR_BLOCKED_BY_CLIENT/ },
    );
}

/** The scripts [path]'s HTML, as the server sends it, names: its entry and its links to its own page code. */
async function scriptsNamedBy(path) {
    const { text } = await get(path);
    const reference = /<(?:script|link)\b[^>]*\b(?:src|href)="(\/assets\/[^"]+\.js)"/g;
    return [...text.matchAll(reference)].map((match) => match[1]);
}

/**
 * Loads [path] directly in a page of its own, whose cache is empty, and checks that every script it requested before
 * it settled is one the page's HTML, as the server sends it, names: its entry or a link to its own page code. A page
 * that sends the visitor elsewhere, as Account does without a sign-in, opens that page next, and its HTML counts too.
 */
async function loadsOnlyTheCodeItsPageNames(width, path) {
    const named = new Set(await scriptsNamedBy(path));
    const fresh = await openPage(width, API_FAILURE);
    try {
        await fresh.open(path);
        const shown = await fresh.evaluate("location.pathname");
        if (shown !== path) for (const script of await scriptsNamedBy(shown)) named.add(script);
        const unnamed = fresh.scripts.filter((script) => !named.has(script));
        assert.deepEqual(unnamed, [], `${path} at ${width}: scripts its page does not name`);
        assert.ok(fresh.scripts.length >= named.size, `${path} at ${width}: its named code loaded`);
        await fresh.checkInvariants();
    } finally {
        await fresh.close();
    }
}

async function signInWithInvalidAddress(page) {
    await page.open("/sign-in");
    await page.type("main input[type=email]", "not-an-address");
    const before = page.requests.length;
    await page.clickButton("Continue");
    await page.settle("document.querySelector('main input[type=email]').getAttribute('aria-invalid') === 'true'");
    const field = await page.evaluate(`(() => {
        const input = document.querySelector('main input[type=email]');
        const described = (input.getAttribute('aria-describedby') ?? '')
            .split(' ')
            .map((id) => document.getElementById(id)?.textContent ?? '');
        return { focused: document.activeElement === input, described: described.join(' ').trim() };
    })()`);
    assert.ok(field.focused, "the field has focus");
    assert.ok(field.described, "the field is described by the problem");
    assert.deepEqual(page.requests.slice(before), [], "nothing was sent");
}

/** A guest at any library address sees the invitation, sends no request, and the page stores no library data. */
function libraryGuestJourney() {
    journey("G1. A guest at every library address sees the invitation, and nothing is requested or stored", async (page) => {
        const list = "/lists/4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b";
        for (const path of ["/library", "/library/playing", "/library/wishlist", "/library/lists", list]) {
            const before = page.requests.length;
            await page.open(path);
            await page.settle(
                "[...document.querySelectorAll('main h2')].some((h) => h.textContent.trim() === 'Sign in to start your library')",
            );
            const state = await page.state();
            assert.ok(state.header, `${path}: the shell`);
            assert.equal(
                await page.evaluate("document.querySelector('main a[href=\"/sign-in\"]')?.textContent.trim()"),
                "Sign in",
                path,
            );
            assert.equal(
                await page.evaluate("document.querySelector('meta[name=robots]')?.content"),
                "noindex",
                `${path}: noindex`,
            );
            assert.deepEqual(
                page.requests.slice(before).filter((host) => host === "API"),
                [],
                `${path}: no API request`,
            );
        }
        const keys = await page.evaluate("[...Object.keys(localStorage), ...Object.keys(sessionStorage)]");
        assert.deepEqual(
            keys.filter((key) => !STORAGE_KEYS.includes(key)),
            [],
        );
        // The list's page names its own address, on the site's public origin, and no preview of its content.
        assert.ok(
            (await page.evaluate("document.querySelector('link[rel=canonical]')?.href")).endsWith(list),
            "the list's canonical address",
        );
    });
}

/** The titles of the main tabs stand in one place, so the word does not jump when the player goes from tab to tab. */
function tabHeadJourney() {
    for (const width of [320, 360, 390, 700, 1280]) {
        journey(
            `G1c. The main tabs have their title in the same place at ${width} px`,
            async (page) => {
                const places = {};
                for (const path of ["/discover", "/releases", "/news", "/library"]) {
                    await page.open(path);
                    await page.settle("!!document.querySelector('main h1')");
                    places[path] = await page.evaluate(`(() => {
                        const words = document.createRange();
                        words.selectNodeContents(document.querySelector("main h1"));
                        const { left, top } = words.getBoundingClientRect();
                        const button = document.querySelector("main .bd-page-bar > .bd-avatar")?.getBoundingClientRect();
                        const round = (number) => Math.round(number * 10) / 10;
                        return [left, top, button?.top ?? 0, button?.right ?? 0].map(round).join(" / ");
                    })()`);
                }
                assert.equal(new Set(Object.values(places)).size, 1, JSON.stringify(places));
            },
            { width, allowedErrors: mode === "offline" ? API_FAILURE : null },
        );
    }
}

/** On a phone the running head of a page with a way back stands under its top bar, and as far on each of them. */
function backBarHeadJourney() {
    journey(
        "G1d. At 390 px the running head stands as far under the bar on the import page as on Settings",
        async (page) => {
            const under = {};
            for (const path of ["/settings/appearance", "/library/import"]) {
                await page.open(path);
                await page.settle("!!document.querySelector('main .bd-page-bar') && !!document.querySelector('main .bd-running-head')");
                under[path] = await page.evaluate(`Math.round(
                    document.querySelector("main .bd-running-head").getBoundingClientRect().top
                    - document.querySelector("main .bd-page-bar").getBoundingClientRect().bottom)`);
            }
            assert.deepEqual(under, { "/settings/appearance": 8, "/library/import": 8 });
        },
        { width: 390, allowedErrors: mode === "offline" ? API_FAILURE : null },
    );
}

/** A guest's Library opens with its kicker above the page's one h1 and fits the window, on a tablet and on a phone. */
function libraryGuestHeadJourney() {
    for (const width of [820, 390]) {
        journey(
            `G1b. A guest's Library has its kicker and one h1, and fits the window, at ${width} px`,
            async (page) => {
                await page.open("/library");
                await page.settle("!!document.querySelector('main h1')");
                const head = JSON.parse(
                    await page.evaluate(`JSON.stringify({
                        kicker: document.querySelector('main .bd-running-head__strap')?.textContent,
                        headings: [...document.querySelectorAll('main h1')].map((h) => h.textContent.trim()),
                        fits: document.documentElement.scrollWidth <= document.documentElement.clientWidth,
                        phone: !!document.querySelector('main .bd-page-bar'),
                        kickerFirst: !document.querySelector('main .bd-page-bar')
                            || !!(document.querySelector('main .bd-running-head').compareDocumentPosition(
                                document.querySelector('main .bd-page-bar')) & Node.DOCUMENT_POSITION_FOLLOWING),
                    })`),
                );
                assert.equal(head.kicker, "Your collection and lists");
                assert.deepEqual(head.headings, ["Library"]);
                assert.equal(head.phone, width < 600, "only a phone has the bar");
                assert.ok(head.kickerFirst, "the kicker is above the bar");
                assert.ok(head.fits, "no sideways scroll");
            },
            { width },
        );
    }
}

const q = (value) => JSON.stringify(value);
/** What the live mode's request summary calls a host, which it never names. */
const liveHostName = (host) =>
    host === apiHost() ? "the API" : policyHosts.includes(host) ? "an image host" : "a host the test refused";
const apiHost = () => (apiOrigin ? new URL(apiOrigin).host : null);

async function get(path) {
    if (live) return liveGet(base + path);
    const response = await fetch(base + path, { redirect: "manual" });
    return { status: response.status, location: response.headers.get("location"), text: await response.text() };
}

/** Pages answers a page's address with a trailing slash with a 308 to the address without it, on the same site. */
async function assertRedirected() {
    for (const [path, target] of Object.entries(vectors.redirected)) {
        const answer = await get(path);
        assert.equal(answer.status, 308, path);
        const location = new URL(answer.location ?? "", base + path);
        assert.equal(location.origin + location.pathname + location.search, new URL(target, base).href, path);
    }
}

/**
 * A GET to the live site with the service token, which only the site receives. A .localhost name (the self-test)
 * resolves to this computer without asking DNS.
 */
function liveGet(url) {
    const target = new URL(url);
    assert.equal(target.origin, base, "the token goes only to the site");
    const local = target.hostname === "localhost" || target.hostname.endsWith(".localhost");
    const lookup = (hostname, options, callback) =>
        options.all ? callback(null, [{ address: "127.0.0.1", family: 4 }]) : callback(null, "127.0.0.1", 4);
    const client = target.protocol === "https:" ? https : http;
    return new Promise((resolve, reject) => {
        const request = client.get(
            target,
            { headers: { ...access, "User-Agent": "braindance-e2e" }, timeout: 30_000, ...(local ? { lookup } : {}) },
            (response) => {
                const chunks = [];
                response.on("data", (chunk) => chunks.push(chunk));
                response.on("end", () =>
                    resolve({
                        status: response.statusCode,
                        location: response.headers.location ?? null,
                        text: Buffer.concat(chunks).toString("utf8"),
                    }),
                );
                response.on("error", reject);
            },
        );
        request.on("timeout", () => request.destroy(new Error("The site did not answer in time")));
        request.on("error", reject);
    });
}

/** [body], with the site, the API and the token taken out of any error it throws, since CI prints the message. */
function redacting(body) {
    return async (...args) => {
        try {
            return await body(...args);
        } catch (error) {
            throw new Error(redact(String(error?.stack ?? error)));
        }
    };
}

/**
 * The box that asks whether visits may be counted, and the counting that follows: with Google's script and its hits
 * answered here. A build without a measurement ID has neither the box nor its link.
 */
function countingJourneys() {
    const dialog = "document.querySelector('[role=dialog][aria-labelledby]')";
    const hasBox = `!!${dialog}`;
    const footerLink = `[...document.querySelectorAll('footer button')].some((b) => b.textContent.trim() === 'Cookie settings')`;
    const jar = "document.cookie.split('; ').map((c) => c.split('=')[0])";
    const gtagCookies = () => ["_ga", `_ga_${reporting.id?.slice(2)}`];
    // A visitor with no answer yet. The offline build has no API to answer the pages.
    const ask = { unanswered: true, allowedErrors: mode === "offline" ? API_FAILURE : null };

    if (live) return;
    if (!reporting.id) {
        journey("V0. A build without a measurement ID has no box, no link, and no Google script", async (page) => {
            await page.open("/");
            await sleep(2000);
            assert.equal(await page.evaluate(hasBox), false);
            assert.equal(await page.evaluate(footerLink), false);
            assert.equal(await page.evaluate("typeof window.gtag + typeof window.dataLayer"), "undefinedundefined");
            assert.ok(!page.scripts.some((script) => /googleAnalytics-|CookieBox-/.test(script)), page.scripts.join());
        }, ask);
        return;
    }

    journey("V1. A visitor with no answer is asked, and nothing from Google loads, is stored, or is sent", async (page) => {
        await stubReporting(page);
        for (const path of ["/", "/discover", "/news", "/about"]) {
            await page.open(path, hasBox);
            assert.equal(await page.evaluate(`${dialog}.getAttribute('aria-modal')`), "false", path);
            assert.equal(await page.evaluate("typeof window.gtag + typeof window.dataLayer"), "undefinedundefined", path);
            assert.deepEqual(await page.evaluate(`${jar}.filter((name) => name.startsWith('_ga'))`), [], path);
            // The box holds the screen's one BD: every other is hidden, and the box's own is drawn.
            assert.equal(
                await page.evaluate(
                    "[...document.querySelectorAll('.bd-mascot')].filter((m) => !m.closest('.bd-cookie') && getComputedStyle(m).visibility !== 'hidden').length",
                ),
                0,
                `${path}: no other BD shows while the box asks`,
            );
            assert.equal(await page.evaluate(`!!${dialog}.querySelector('.bd-mascot')`), true, `${path}: the box's BD`);
        }
        // The box lies above the header and under the toasts, and nothing names Google before a yes.
        const layers = await page.evaluate(
            `[${dialog}, document.querySelector('.bd-header'), document.querySelector('.bd-toast-region')].map((el) => Number(getComputedStyle(el).zIndex))`,
        );
        assert.ok(layers[1] < layers[0] && layers[0] < layers[2], `the box is above the header and under toasts: ${layers}`);
        assert.deepEqual(
            await page.evaluate(
                "[...document.querySelectorAll('link[rel=preconnect], link[rel=dns-prefetch], link[rel=prefetch], link[rel=preload], link[rel=modulepreload]')].map((l) => l.href).filter((h) => /google|sentry|gstatic|doubleclick/.test(h))",
            ),
            [],
            "no hint to the browser names Google or Sentry",
        );
        assert.equal(page.scriptRequests, 0, "Google's script was never asked for");
        assert.deepEqual(page.hits, []);
        assert.equal(page.requests.filter((host) => host === "elsewhere").length, 0, "no request to another host");
        assert.equal(await page.evaluate(`localStorage.getItem(${q(CHOICE_KEY)})`), null, "nothing is stored unanswered");
        // The box does not take the focus, and leaving it alone changes nothing.
        assert.equal(await page.evaluate(`${dialog}.contains(document.activeElement)`), false);
        await page.key("Escape");
        assert.equal(await page.evaluate(hasBox), true);
    }, ask);

    journey("V1b. The box comes after the first content: Home's heading is on the page before the box's chunk is asked for", async (page) => {
        await stubReporting(page);
        await page.open("/", hasBox);
        const order = page.log.filter((line) => /request \/assets\/(HomePage|CookieBox)-/.test(line)).map((line) => line.match(/(HomePage|CookieBox)/)[1]);
        assert.deepEqual([...new Set(order)], ["HomePage", "CookieBox"]);
        for (const path of ["/", "/discover", "/settings"]) {
            assert.ok(!(await get(path)).text.includes("CookieBox"), `${path} names no code of the box, so it is not in the first load`);
        }
    }, ask);

    if (mode === "fixtures") {
        journey("V2. Allow counts the page that is open with its campaign, then each search by how many results, never the words", async (page) => {
            await stubReporting(page);
            await page.open("/?utm_source=youtube&utm_campaign=launch&email=a%40b.example&gclid=zzz#x", hasBox);
            await page.evaluate("document.querySelector('main a[href^=\"/games/\"]').click()");
            await page.settle("location.pathname.startsWith('/games/')");
            assert.deepEqual(page.hits, []);
            const game = await page.evaluate("location.pathname");

            await page.clickButton("Allow analytics");
            await until(() => page.hits.length >= 1, "the first page view");

            const [first] = page.hits;
            assert.equal(first.en, "page_view");
            assert.equal(first.dl, `${base}${game}?utm_source=youtube&utm_campaign=launch`, "the address, the campaign, and nothing else");
            assert.equal(first.dt, "Game");
            assert.equal(first.dr, "");
            assert.equal(page.scriptRequests, 1, "Google's script was asked for once");
            assert.equal(await page.evaluate(`localStorage.getItem(${q(CHOICE_KEY)})`), `allow-${new Date().toISOString().slice(0, 10)}-2`);
            assert.deepEqual(await page.evaluate(jar).then((names) => names.filter((n) => n.startsWith("_ga")).sort()), gtagCookies().sort());
            assert.equal(await page.evaluate(hasBox), false, "the box is gone and the page was not reloaded");
            assert.ok(await page.evaluate("typeof window.gtag === 'function'"));

            await page.type("header input[type=search]", "zelda breath");
            await until(() => page.hits.some((hit) => hit.en === "search"), "the search event");
            const search = page.hits.find((hit) => hit.en === "search");
            assert.match(search.ep.results, /^(0|1-9|10\+)$/);
            const everything = JSON.stringify(page.hits);
            for (const forbidden of ["zelda", "breath", "gclid", "zzz", "a%40b", "a@b.example", "email="]) {
                assert.ok(!everything.includes(forbidden), `no hit holds ${forbidden}`);
            }
            assert.ok(page.hits.every((hit) => hit.dl.startsWith(base)), "every address is this site's");
        }, ask);

        journey("V3. A list and a profile are counted without their ID or username", async (page) => {
            await stubReporting(page);
            await page.open("/discover", hasBox);
            await page.clickButton("Allow analytics");
            await until(() => page.hits.length >= 1, "the first page view");
            const goto = async (path) => {
                await page.evaluate(`(() => {
                    const link = document.createElement('a');
                    link.id = 'go';
                    link.href = ${q(path)};
                    link.textContent = 'go';
                    document.body.append(link);
                    document.getElementById('go').click();
                })()`);
                await page.settle(`location.pathname.toLowerCase() === ${q(path.toLowerCase())} && !!document.querySelector('h1')`);
            };
            const list = "/lists/3f2a1c4e-8b7d-4e21-9a55-0c1d2e3f4a51";
            await goto("/u/pixel_moth");
            await goto("/u/pixel_moth/lists/3f2a1c4e-8b7d-4e21-9a55-0c1d2e3f4a51");
            await goto("/u/pixel_moth/lists/3f2a1c4e");
            await goto(list);
            await until(() => page.hits.length >= 5, "the five page views");
            const everything = JSON.stringify(page.hits);
            assert.ok(!/pixel_moth/i.test(everything), "no username");
            assert.ok(!everything.includes("3f2a1c4e"), "no list ID");
            assert.deepEqual(page.hits.map((hit) => new URL(hit.dl).pathname).slice(1), ["/u/:handle", "/u/:handle/lists/:id", "/u/:handle/lists/:id", "/lists/:id"]);
        }, ask);

        journey("V15. A copied link, a giveaway claim and a Discord press are each sent once, with only their allowed words, and none before a yes", async (page) => {
            await stubReporting(page);
            await page.open("/giveaways", `document.querySelectorAll('main a[href^="/giveaway/"]').length > 0`);
            const giveaway = await page.evaluate(`document.querySelector('main a[href^="/giveaway/"]').getAttribute('href')`);
            await page.open(giveaway, `${hasBox} && !!document.querySelector('main a[data-link-kind="giveaway"]')`);
            // No share sheet and a clipboard that takes the link, as on a computer without them. Nothing leaves this
            // page: each link's own navigation is cancelled after the page's listeners have run, which are first.
            const prepare = () =>
                page.evaluate(`(() => {
                    Object.defineProperty(navigator, 'share', { configurable: true, value: undefined });
                    Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText: () => Promise.resolve() } });
                    const stop = (event) => { if (event.target.closest?.('a[href]')) event.preventDefault(); };
                    window.addEventListener('click', stop);
                    window.addEventListener('auxclick', stop);
                })()`);
            await prepare();
            const copied = "document.querySelector('.bd-toast')?.textContent.includes('Link copied')";
            const pressAll = async () => {
                await page.clickButton("Share this giveaway");
                await page.clickButton("Copy link");
                await page.settle(copied);
                await page.evaluate("document.querySelector('main a[data-link-kind=\"giveaway\"]').click()");
                await page.evaluate("document.querySelector('footer a[href^=\"https://discord.gg/\"]').click()");
            };

            await pressAll();
            await sleep(600);
            assert.deepEqual(page.hits, [], "nothing is sent before a yes");
            assert.equal(page.scriptRequests, 0);

            await page.clickButton("Allow analytics");
            await until(() => page.hits.length >= 1, "the first page view");
            const aux = (button, selector) =>
                page.evaluate(`document.querySelector(${q(selector)}).dispatchEvent(new MouseEvent('auxclick', { bubbles: true, cancelable: true, button: ${button} }))`);
            // None of these is a link that left: the right button, a legal page, a credit, and a link inside the app.
            await aux(2, "footer a[href^=\"https://discord.gg/\"]");
            await page.evaluate("document.querySelector('footer a[href$=\"/privacy/\"]').click()");
            await page.evaluate("document.querySelector('footer a[href^=\"https://www.igdb.com\"]').click()");
            await page.evaluate("document.querySelector('header a[href=\"/\"]').click()");
            await sleep(600);
            const events = () => page.hits.filter((hit) => hit.en !== "page_view");
            assert.deepEqual(events(), [], "a right click, a legal page, a credit and a link inside the app report nothing");

            await page.open(giveaway, "!!document.querySelector('main a[data-link-kind=\"giveaway\"]')");
            await until(() => page.hits.length >= 1, "the first page view after the reload");
            page.hits.length = 0;
            await prepare();
            await pressAll();
            await until(() => events().length >= 3, "the three events");
            await sleep(600);
            assert.deepEqual(
                events().map((hit) => [hit.en, hit.ep]),
                [
                    ["share", { content_type: "giveaway", method: "copy" }],
                    ["open_link", { destination: "giveaway" }],
                    ["open_link", { destination: "discord" }],
                ],
                "each once, with nothing but its allowed words",
            );
            const everything = JSON.stringify(page.hits);
            for (const forbidden of ["discord.gg", "XawnYAVdzj", "https://"]) {
                assert.ok(!everything.replaceAll(base, "").includes(forbidden), `no hit holds ${forbidden}`);
            }
        }, ask);
    } else {
        journey("V2. Allow counts the open page with its campaign and nothing else from the address", async (page) => {
            await stubReporting(page);
            await page.open("/?utm_source=youtube&email=a%40b.example&gclid=zzz#x", hasBox);
            assert.deepEqual(page.hits, []);

            await page.clickButton("Allow analytics");
            await until(() => page.hits.length >= 1, "the first page view");

            const [first] = page.hits;
            assert.equal(first.en, "page_view");
            assert.equal(first.dl, `${base}/?utm_source=youtube`);
            assert.equal(first.dt, "Home");
            assert.equal(page.scriptRequests, 1);
            assert.ok(!JSON.stringify(page.hits).includes("gclid"));
        }, ask);
    }

    journey("V2b. The campaign is counted first and then leaves the address, once, without a second page view", async (page) => {
        await stubReporting(page, { holdScript: true });
        const query = "?utm_source=reddit&utm_medium=social&utm_campaign=evergreen&utm_content=sidebar";
        const address = "location.pathname + location.search + location.hash";
        await page.open(`/about${query}&x=1#faq`, hasBox);
        assert.equal(await page.evaluate(address), `/about${query}&x=1#faq`, "it stays while the box asks");
        const before = await page.evaluate("[history.length, JSON.stringify(history.state)]");
        await page.clickButton("Allow analytics");
        await until(() => page.scriptRequests === 1, "the script's request");
        assert.equal(await page.evaluate(address), `/about${query}&x=1#faq`, "it stays while the script is on its way");
        page.releaseScript();
        await page.settle(`${address} === "/about?x=1#faq"`);
        await until(() => page.hits.length >= 1, "the first page view");
        await sleep(600);
        const views = () => page.hits.filter((hit) => hit.en === "page_view");
        assert.deepEqual(views().map((hit) => hit.dl), [`${base}/about${query}`], "counted once, with the whole campaign");
        assert.deepEqual(await page.evaluate("[history.length, JSON.stringify(history.state)]"), before, "the same history entry");

        // A reload with the answer kept counts the page as usual, without the campaign it no longer has.
        page.hits.length = 0;
        await page.reload();
        await until(() => page.scriptRequests === 2, "the script's request after the reload");
        page.releaseScript();
        await until(() => views().length >= 1, "the page view after the reload");
        assert.equal(views()[0].dl, `${base}/about`);

        // A link opened later by someone who allowed it already.
        page.hits.length = 0;
        await page.open(`/links${query}`, "!!document.querySelector('h1')");
        await until(() => page.scriptRequests === 3, "the script's request of the second link");
        page.releaseScript();
        await page.settle(`${address} === "/links"`);
        await until(() => views().length >= 1, "the page view of the second link");
        await sleep(300);
        assert.deepEqual(views().map((hit) => hit.dl), [`${base}/links${query}`]);
    }, ask);

    journey("V2c. No thanks takes the campaign out of the address at once, and nothing is sent", async (page) => {
        await stubReporting(page);
        const address = "location.pathname + location.search + location.hash";
        await page.open("/links?utm_source=reddit&utm_campaign=evergreen", hasBox);
        // The link that skips to the content adds an entry of the same page, and Back returns to the first one.
        await page.evaluate("document.querySelector('a[href=\"#main\"]').click()");
        await page.settle("location.hash === '#main'");
        await page.clickButton("No thanks");
        await page.settle(`${address} === "/links#main"`);
        await page.evaluate("history.back()");
        await page.settle(`${address} === "/links"`);
        assert.deepEqual(page.hits, []);
        assert.equal(page.scriptRequests, 0);
    }, ask);

    if (mode === "fixtures") {
        journey("V10. An event while Google's script is still on its way is sent with the counted address and title", async (page) => {
            await stubReporting(page, { holdScript: true });
            const list = "/u/pixel_moth/lists/3f2a1c4e-8b7d-4e21-9a55-0c1d2e3f4a51";
            await page.open(`${list}?email=a%40b.example&gclid=zzz`, hasBox);
            await page.clickButton("Allow analytics");
            await until(() => page.scriptRequests === 1, "the script's request");

            // The chunk of ours is here, the script is not: a search is answered meanwhile.
            await page.type("header input[type=search]", "zelda");
            await page.key("Enter");
            await page.settle("location.pathname === '/discover'");
            await sleep(1500);
            assert.deepEqual(page.hits, [], "nothing is sent before the script answers");
            page.releaseScript();
            await until(() => page.hits.some((hit) => hit.en === "search"), "the search event");
            await sleep(300);

            assert.deepEqual(
                page.hits.map((hit) => hit.en),
                ["page_view", "search"],
                "the page is counted first",
            );
            for (const hit of page.hits) {
                assert.equal(hit.granted, true, `${hit.en} left with analytics storage granted`);
                assert.equal(hit.dl, `${base}/discover`, `${hit.en}: the counted address, never the raw one`);
                assert.equal(hit.dt, "Discover", `${hit.en}: the page's name, never the tab's title`);
            }
            const everything = JSON.stringify(page.hits);
            for (const forbidden of ["email", "gclid", "zzz", "pixel_moth", "3f2a1c4e", "zelda"]) {
                assert.ok(!everything.includes(forbidden), `no hit holds ${forbidden}`);
            }
        }, ask);
    }

    journey("V4. Turn off from the footer removes Google's cookies, keeps the sign-in one, stops the counting, and holds on reload", async (page) => {
        await stubReporting(page);
        await page.open("/", hasBox);
        await page.clickButton("Allow analytics");
        await until(() => page.hits.length >= 1, "the first page view");
        await page.evaluate("document.cookie = 'braindance_session=1; Path=/'");
        const before = page.hits.length;

        await page.clickButton("Cookie settings");
        await page.settle(hasBox);
        assert.equal(await page.evaluate(`document.activeElement === ${dialog}`), true, "the saved answer takes the focus");
        await page.clickButton("Turn off");
        await page.settle(`!${dialog}`);

        assert.deepEqual(await page.evaluate(`${jar}.sort()`), ["braindance_session"]);
        assert.equal(await page.evaluate("window['ga-disable-" + reporting.id + "']"), true);
        // Later pages, searching and a reload send nothing more.
        await page.evaluate("document.querySelector('header a[href=\"/discover\"]').click()");
        await page.settle("location.pathname === '/discover'");
        await page.type("header input[type=search]", "doom");
        await sleep(1200);
        assert.equal(page.hits.length, before, "nothing after turning off");
        await page.reload();
        await sleep(1500);
        assert.equal(await page.evaluate(hasBox), false, "a reload asks for nothing");
        assert.equal(page.scriptRequests, 1, "and does not ask for the script again");
        assert.equal(page.hits.length, before);
        assert.deepEqual(await page.evaluate(`${jar}.sort()`), ["braindance_session"]);
    }, ask);

    journey("V11. Allow after turning off in the same page counts again, with new cookies and nothing sent in between", async (page) => {
        await stubReporting(page);
        await page.open("/", hasBox);
        await page.clickButton("Allow analytics");
        await until(() => page.hits.length >= 1, "the first page view");
        await page.clickButton("Cookie settings");
        await page.settle(hasBox);
        await page.clickButton("Turn off");
        await page.settle(`!${dialog}`);
        assert.deepEqual(await page.evaluate(`${jar}.filter((name) => name.startsWith('_ga'))`), []);
        const quiet = page.hits.length;
        await page.evaluate("document.querySelector('header a[href=\"/discover\"]').click()");
        await page.settle("location.pathname === '/discover'");
        await sleep(800);
        assert.equal(page.hits.length, quiet, "nothing is sent while it is off");

        await page.clickButton("Cookie settings");
        await page.settle(hasBox);
        await page.clickButton("Allow analytics");
        await page.settle(`!${dialog}`);
        await until(() => page.hits.length > quiet, "the page view after Allow");

        assert.equal(page.hits.length, quiet + 1);
        const resumed = page.hits.at(-1);
        assert.equal(resumed.en, "page_view");
        assert.equal(resumed.dl, `${base}/discover`);
        assert.equal(resumed.granted, true);
        assert.deepEqual(
            await page.evaluate(`${jar}.filter((name) => name.startsWith('_ga')).sort()`),
            gtagCookies().sort(),
            "both cookies are back",
        );
        assert.equal(await page.evaluate("window['ga-disable-" + reporting.id + "']"), undefined);
        assert.equal(page.scriptRequests, 1, "the script was not asked for again");
        assert.ok(await page.evaluate("document.querySelector('.bd-toast')?.textContent.includes('Analytics is on')"));
    }, ask);

    journey("V4b. On a phone Settings has the Cookie settings row, and Turn off there does the same", async (page) => {
        await stubReporting(page);
        await page.open("/settings", hasBox);
        await page.clickButton("Allow analytics");
        await until(() => page.hits.length >= 1, "the first page view");
        await page.clickButton("Cookie settings");
        await page.settle(hasBox);
        await page.clickButton("Turn off");
        await page.settle(`!${dialog}`);
        assert.deepEqual(await page.evaluate(`${jar}.filter((name) => name.startsWith('_ga'))`), []);
    }, { ...ask, width: 390 });

    journey("V5. An answer in one tab holds in the other without a reload", async (page) => {
        await stubReporting(page);
        await page.open("/", hasBox);
        const other = await openPage(1440, ask.allowedErrors, page, true);
        try {
            await stubReporting(other);
            await other.open("/", hasBox);
            await other.clickButton("Allow analytics");
            await until(() => other.hits.length >= 1, "the other tab's first page view");
            await page.settle(`!${dialog}`);
            await until(() => page.scriptRequests === 1, "this tab asking for the script");
            await until(() => page.hits.length >= 1, "this tab counting");

            await other.clickButton("Cookie settings");
            await other.settle(hasBox);
            await other.clickButton("Turn off");
            await other.settle(`!${dialog}`);
            await sleep(500);
            assert.equal(await page.evaluate("window['ga-disable-" + reporting.id + "']"), true, "this tab stopped too");
        } finally {
            await other.close();
        }
    }, ask);

    journey("V6. A script that cannot load leaves the page working, quiet, and not counting", async (page) => {
        await stubReporting(page, { scriptFails: true });
        await page.open("/", hasBox);
        await page.clickButton("Allow analytics");
        await until(() => page.scriptRequests >= 1, "the script's request");
        await sleep(500);
        await page.open("/discover");
        assert.deepEqual(page.hits, []);
        assert.equal(await page.evaluate("document.querySelectorAll('main h1').length"), 1);
        assert.equal(page.scriptRequests, 2, "a second load asks again, since the answer was Allow");
    }, { ...ask, allowedErrors: mode === "offline" ? /Failed to load resource|ERR_/ : /Failed to load resource|ERR_FAILED/ });

    journey("V7. Answering No thanks sends and stores nothing for Google, and the box is not asked again on a reload", async (page) => {
        await stubReporting(page);
        await page.open("/", hasBox);
        await page.clickButton("No thanks");
        await page.settle(`!${dialog}`);
        assert.equal(await page.evaluate(`localStorage.getItem(${q(CHOICE_KEY)})`), `deny-${new Date().toISOString().slice(0, 10)}-2`);
        await page.reload();
        await sleep(1500);
        assert.equal(await page.evaluate(hasBox), false);
        assert.equal(page.scriptRequests, 0);
        assert.deepEqual(page.hits, []);
    }, ask);

    journey("V12. At 200% text the two answers never overlap and stay inside the box, at 320, 390 and 1440 px", async (page) => {
        for (const [width, height] of [[320, 568], [390, 844], [1440, 900]]) {
            await page.resize(width, height);
            await page.open("/", hasBox);
            await page.evaluate("document.documentElement.style.fontSize = '200%'");
            await sleep(500);
            const answers = await page.evaluate(
                `[...${dialog}.querySelectorAll('.bd-cookie__buttons .bd-button')].map((b) => { const r = b.getBoundingClientRect(); return { text: b.textContent.trim(), left: r.left, right: r.right, top: r.top, bottom: r.bottom }; })`,
            );
            const frame = await page.evaluate(`(() => { const r = ${dialog}.getBoundingClientRect(); return { left: r.left, right: r.right }; })()`);
            const [no, yes] = answers;
            assert.deepEqual(answers.map((a) => a.text), ["No thanks", "Allow analytics"], `${width}: No thanks first`);
            const apart = no.right <= yes.left + 0.5 || no.bottom <= yes.top + 0.5;
            assert.ok(apart, `${width}: the answers overlap: ${JSON.stringify(answers)}`);
            for (const answer of answers) {
                assert.ok(answer.left >= frame.left - 0.5 && answer.right <= frame.right + 0.5, `${width}: ${answer.text} is inside the box`);
            }
            // Tried, not computed: where a scrollbar takes room, the root's two widths can differ on a page that fits.
            assert.equal(await page.evaluate("(() => { scrollTo(200, scrollY); const moved = scrollX; scrollTo(0, scrollY); return moved; })()"), 0, `${width}: no sideways scroll`);
            // Side by side while both fit with their words on one line each, stacked with No thanks first when not: at
            // 320 px with 200% text the two cannot share a row.
            const sameRow = Math.abs(no.top - yes.top) < 1;
            if (width === 320) assert.equal(sameRow, false, "at 320 px and 200% text the answers stack");
        }
    }, ask);

    journey("V14. In a short window or with large text the question is read before the answers, and both answers can be reached", async (page) => {
        // 320 by 256 is what a 1280 px wide window at 400% zoom gives the page, and 640 by 360 is one at 200%.
        for (const [width, height, size] of [[320, 256, 100], [320, 568, 200], [390, 844, 200], [640, 360, 100]]) {
            const at = `${width}x${height} at ${size}%`;
            await page.resize(width, height);
            await page.open("/", hasBox);
            await page.evaluate(`document.documentElement.style.fontSize = '${size}%'`);
            await sleep(500);
            // How much of an element can be seen inside the box, its scrolling part and the window.
            const seen = (selector) => page.evaluate(`(() => {
                const box = ${dialog}; const target = box.querySelector('${selector}'); const r = target.getBoundingClientRect();
                let top = Math.max(r.top, 0); let bottom = Math.min(r.bottom, innerHeight);
                for (let it = target.parentElement; it && box.contains(it); it = it.parentElement) {
                    if (getComputedStyle(it).overflowY === 'visible') continue;
                    const frame = it.getBoundingClientRect(); top = Math.max(top, frame.top); bottom = Math.min(bottom, frame.bottom);
                }
                return Math.max(0, bottom - top) / r.height;
            })()`);
            assert.ok((await seen(".bd-cookie__title")) > 0.95, `${at}: the question is not readable`);
            // With the wheel over the text, as a person scrolls: first the text's own scroll, then the box's.
            const over = await page.evaluate(`(() => { const r = ${dialog}.getBoundingClientRect(); return { x: r.left + r.width / 2, y: r.top + 60 }; })()`);
            const answers = [":first-child", ":last-child"].map((it) => `.bd-cookie__buttons .bd-button${it}`);
            const reached = new Set();
            for (let turn = 0; turn < 12 && reached.size < answers.length; turn += 1) {
                for (const answer of answers) if ((await seen(answer)) > 0.95) reached.add(answer);
                await page.send("Input.dispatchMouseEvent", { type: "mouseWheel", ...over, deltaX: 0, deltaY: 90 });
                await sleep(250);
            }
            for (const answer of answers) assert.ok(reached.has(answer), `${at}: ${answer} cannot be reached with the wheel`);
        }
    }, ask);

    journey("V13. On a phone a toast sits 8 px above the open box, and the box does not move under it", async (page) => {
        await stubReporting(page);
        await page.open("/", hasBox);
        await sleep(500);
        await page.evaluate("[...document.querySelectorAll('button')].find((b) => /notif/i.test(b.getAttribute('aria-label') ?? '')).click()");
        await page.settle("!!document.querySelector('.bd-toast')");
        await sleep(300);
        const gap = await page.evaluate(`Math.round(${dialog}.getBoundingClientRect().top - document.querySelector('.bd-toast').getBoundingClientRect().bottom)`);
        assert.equal(gap, 8, `the toast is ${gap}px above the box`);
    }, { ...ask, width: 390 });

    journey("V9. The first question shows on a page without a tab bar and clears the bar on one with it, on a phone", async (page) => {
        await stubReporting(page);
        await page.open("/", hasBox);
        await sleep(400); // The box rises 8px for 0.2 s when it appears.
        const bar = await page.evaluate(`(() => { const box = ${dialog}.getBoundingClientRect(); const nav = document.querySelector('nav.bd-bottom-nav, .bd-bottom-nav').getBoundingClientRect(); return Math.round(nav.top - box.bottom); })()`);
        assert.equal(bar, 12, `the box is ${bar}px above the tab bar`);
        await page.open("/links", hasBox);
        await sleep(400);
        const edge = await page.evaluate(`Math.round(innerHeight - ${dialog}.getBoundingClientRect().bottom)`);
        assert.equal(edge, 12, `the box is ${edge}px above the edge`);
    }, { ...ask, width: 390 });
}

/** Error reports: none from a page without an error, one per error with nothing in it that names a person. */
function errorReportJourneys() {
    if (live || !reporting.sentryHost) return;
    // The offline build has no API to answer the pages.
    const quiet = { allowedErrors: mode === "offline" ? API_FAILURE : null };
    const report = (message, stack = true) => `(() => {
        const error = new TypeError(${q(message)});
        ${stack ? `error.stack = 'TypeError: ' + error.message + '\\n    at render (' + location.origin + '/assets/index-abc123.js:10:20)';` : ""}
        window.dispatchEvent(new ErrorEvent('error', { error, message: 'x' }));
    })()`;

    journey("V8. An error is reported once without its address, query or typed words, and a page without one never asks for the reporter", async (page) => {
        await stubReporting(page);
        await page.open("/discover");
        await sleep(1000);
        assert.deepEqual(page.reports, []);
        assert.ok(!page.scripts.some((script) => /\/sentry-/.test(script)), "no reporter chunk without an error");

        await page.evaluate(report(`Failed to fetch ${base}/v1/games/search?q=zelda&email=a@b.example`));
        await until(() => page.reports.length >= 1, "the report");

        assert.equal(page.reports.length, 1);
        assert.ok(page.scripts.some((script) => /\/sentry-/.test(script)));
        const body = page.reports[0].body;
        // The frames name the site's own files, which is what a report is for. The page's address is never in it.
        for (const forbidden of ["zelda", "a@b.example", "/v1/games", "?q=", "/discover", "breadcrumbs", "\"user\"", "\"request\""]) {
            assert.ok(!body.includes(forbidden), `the report holds ${forbidden}`);
        }
        assert.match(body, /"type":"TypeError"/);
        assert.match(body, /"environment":"(staging|production)"/);
        assert.match(body, /"release":"braindance-web@/);
        assert.match(body, /"tags":\{"page":"Discover"/);
    }, quiet);

    journey("V8b. At most five reports leave one page load", async (page) => {
        await stubReporting(page);
        await page.open("/");
        for (let index = 0; index < 8; index += 1) await page.evaluate(report(`bad ${index}`));
        await until(() => page.reports.length >= 5, "five reports");
        await sleep(800);
        assert.equal(page.reports.length, 5);
    }, quiet);

    journey("V8d. An error with no frame of the site's own sends nothing, loads nothing and uses none of the five", async (page) => {
        await stubReporting(page);
        await page.open("/");
        for (let index = 0; index < 8; index += 1) await page.evaluate(report(`not ours ${index}`, false));
        await sleep(1000);
        assert.deepEqual(page.reports, []);
        assert.ok(!page.scripts.some((script) => /\/sentry-/.test(script)), "no reporter chunk for errors that are not ours");
        for (let index = 0; index < 5; index += 1) await page.evaluate(report(`ours ${index}`));
        await until(() => page.reports.length >= 5, "five reports of the site's own errors");
        await sleep(500);
        assert.equal(page.reports.length, 5);
    }, quiet);

    journey("V8c. Reports do not depend on the answer about counting, and store nothing", async (page) => {
        await stubReporting(page);
        await page.open("/", "!!document.querySelector('[role=dialog]')");
        const before = await page.evaluate("JSON.stringify([localStorage, sessionStorage, document.cookie])");
        await page.evaluate(report("while unanswered"));
        await until(() => page.reports.length >= 1, "a report with no answer given");
        assert.equal(await page.evaluate("JSON.stringify([localStorage, sessionStorage, document.cookie])"), before);
    }, { ...quiet, unanswered: true });
}

/**
 * A journey on a fresh page. [allowedErrors] names the console errors the journey causes on purpose. When it fails,
 * its screenshot, DOM, and log are written to the artefact directory.
 */
function journey(name, body, { width = 1440, allowedErrors = null, unanswered = false } = {}) {
    it(name, async () => {
        sentEvents = [];
        const page = await openPage(width, allowedErrors, null, unanswered);
        try {
            await body(page);
            await page.checkInvariants();
            assert.deepEqual(findProblems(sentEvents, analyticsContract, base), [], "every event follows docs/analytics.md");
        } catch (error) {
            await saveArtifacts(name, page, error);
            throw live ? new Error(redact(String(error?.stack ?? error))) : error;
        } finally {
            await page.close();
        }
    });
}

/** A page in a browser context of its own, or, with [sameContextAs], another tab of that page's context. */
async function openPage(width, allowedErrors, sameContextAs = null, unanswered = false) {
    const page = await chrome.newPage({ width, height: 900, sameContextAs });
    const siteHost = new URL(base).host;
    const allowedHosts = new Set([siteHost, apiHost(), ...policyHosts].filter(Boolean));
    const log = [];
    let problems = [];
    let expectedStatus = new Map();
    page.requests = [];
    // The site's scripts the page asked for, by path, in the order of the requests.
    page.scripts = [];
    page.allowHost = (host) => allowedHosts.add(host);

    page.on(({ method, params }) => {
        if (method === "Network.requestWillBeSent") {
            const url = new URL(params.request.url);
            if (!url.protocol.startsWith("http")) return;
            requestedHosts.set(url.host, (requestedHosts.get(url.host) ?? 0) + 1);
            if (live && params.request.method !== "GET") {
                problems.push(`a ${params.request.method} request, which the live mode never sends`);
            }
            if (url.host !== siteHost) page.requests.push(url.host === apiHost() ? "API" : "elsewhere");
            else if (/^\/assets\/.*\.js$/.test(url.pathname)) page.scripts.push(url.pathname);
            log.push(
                `request ${url.host === siteHost ? url.pathname : url.host === apiHost() ? "<API>" : "<other host>"}`,
            );
            if (!allowedHosts.has(url.host))
                problems.push(`a request to a host this mode does not allow (${url.protocol})`);
        } else if (method === "Network.responseReceived") {
            const url = new URL(params.response.url);
            if (url.host !== siteHost) return;
            const expected = expectedStatus.get(url.pathname) ?? 200;
            log.push(`response ${params.response.status} ${url.pathname}`);
            if (params.response.status !== expected)
                problems.push(`status ${params.response.status} for ${url.pathname}`);
        } else if (method === "Runtime.exceptionThrown") {
            const text = params.exceptionDetails.exception?.description ?? params.exceptionDetails.text;
            log.push(`exception ${text}`);
            problems.push(`uncaught ${text.split("\n")[0]}`);
        } else if (method === "Runtime.consoleAPICalled" || method === "Log.entryAdded") {
            const level = params.type ?? params.entry.level;
            const text = params.entry?.text ?? params.args.map((arg) => arg.value ?? arg.description ?? "").join(" ");
            const url = params.entry?.url ?? "";
            const local = !url || new URL(url).host === siteHost;
            log.push(`console ${level}: ${text} ${local ? url : "<API or other host>"}`.trim());
            const expectedLoad =
                /status of 404/.test(text) && expectedStatus.get(new URL(url || base).pathname) === 404;
            if (level === "error" && !expectedLoad && !allowedErrors?.test(`${text} ${url}`)) {
                problems.push(`console error: ${text.slice(0, 200)}`);
            }
        }
    });
    if (live && Object.keys(access).length) {
        // The service token joins the site's own requests here, never as a header for every request, so the API and
        // the image hosts never receive it.
        page.on(({ method, params }) => {
            if (method !== "Fetch.requestPaused") return;
            const own = new URL(params.request.url).origin === base;
            const headers = own
                ? Object.entries({ ...params.request.headers, ...access }).map(([name, value]) => ({ name, value }))
                : undefined;
            page.send("Fetch.continueRequest", { requestId: params.requestId, ...(headers ? { headers } : {}) }).catch(
                () => {},
            );
        });
        await page.send("Fetch.enable", { patterns: [{ urlPattern: `${base}/*`, requestStage: "Request" }] });
    }
    for (const domain of ["Page", "Runtime", "Log", "Network"]) await page.send(`${domain}.enable`);
    if (!unanswered) {
        // Every journey but the ones about the question starts with a No thanks that holds, as a returning visitor
        // has, so the box never stands over the page that a journey looks at.
        await page.send("Page.addScriptToEvaluateOnNewDocument", {
            source: `try { if (localStorage.getItem(${q(CHOICE_KEY)}) === null)
                localStorage.setItem(${q(CHOICE_KEY)}, 'deny-' + new Date().toISOString().slice(0, 10) + '-2'); } catch {}`,
        });
    }
    await page.send("Emulation.setFocusEmulationEnabled", { enabled: true });
    await page.send("Page.addScriptToEvaluateOnNewDocument", {
        source: `window.__violations = [];
            document.addEventListener('securitypolicyviolation', (e) =>
                window.__violations.push(e.violatedDirective + ' ' + e.blockedURI));`,
    });

    /** Waits for [condition], then checks the page's invariants. */
    page.settle = async (condition = "true", timeout = 10_000) => {
        await page.waitFor(condition, timeout).catch((error) => {
            // What went wrong on the way usually explains the wait.
            throw new Error([error.message, ...problems].join("\n"));
        });
        await sleep(150);
        await page.checkInvariants();
    };
    page.open = async (path, condition = "true", status = 200) => {
        expectedStatus = new Map([[new URL(path, base).pathname, status]]);
        await page.send("Page.navigate", { url: base + path });
        await page.settle(`${APP_DRAWN} && (${condition})`);
        return status;
    };
    page.reload = async () => {
        await page.send("Page.reload");
        await sleep(100);
        await page.settle(APP_DRAWN);
    };
    page.back = async (condition) => {
        await page.evaluate("history.back()");
        await page.settle(condition);
    };
    page.historyLength = async () => (await page.send("Page.getNavigationHistory")).entries.length;
    page.state = () =>
        page.evaluate(`({
            h1: document.querySelector('h1')?.textContent ?? null,
            title: document.title,
            focus: document.activeElement?.tagName ?? null,
            header: !!document.querySelector('header'),
        })`);
    page.clickButton = (label) =>
        page.evaluate(`(() => {
            const button = [...document.querySelectorAll('button')]
                .find((b) => b.textContent.trim() === ${q(label)} || b.getAttribute('aria-label') === ${q(label)});
            if (!button) throw new Error('No button ' + ${q(label)});
            button.click();
        })()`);
    page.type = async (selector, text) => {
        await page.evaluate(`document.querySelector(${q(selector)}).focus()`);
        await page.send("Input.insertText", { text });
    };
    page.key = async (key) => {
        const codes = { Enter: 13, Escape: 27 };
        const text = key === "Enter" ? { text: "\r" } : {};
        await page.send("Input.dispatchKeyEvent", {
            type: "keyDown",
            key,
            code: key,
            windowsVirtualKeyCode: codes[key],
            ...text,
        });
        await page.send("Input.dispatchKeyEvent", { type: "keyUp", key, code: key, windowsVirtualKeyCode: codes[key] });
    };
    page.checkInvariants = async () => {
        const found = await page.evaluate(PAGE_INVARIANTS);
        const all = [...problems, ...found];
        problems = [];
        assert.deepEqual(all, [], `on ${await page.evaluate("location.pathname")}`);
    };
    page.log = log;
    return page;
}

/**
 * Answers the hosts that visit counting and error reports use from this computer, so nothing leaves it and the
 * journeys can see what would have. Google's script is a stub that does what the real one does for the page: it reads
 * the commands from `dataLayer`, writes its two cookies once analytics storage is granted, and sends a hit for each
 * event, never after `ga-disable-<ID>`. Every hit and every report is kept in `page.hits` and `page.reports`.
 */
async function stubReporting(page, { scriptFails = false, holdScript = false } = {}) {
    page.hits = [];
    const tab = ++tabs;
    page.reports = [];
    page.scriptRequests = 0;
    // With [holdScript], Google's script is answered only when the journey says so, as a slow connection would.
    let held = [];
    page.releaseScript = () => {
        for (const release of held) release();
        held = [];
    };
    const hosts = ["www.googletagmanager.com", "www.google-analytics.com", "region1.google-analytics.com"];
    if (reporting.sentryHost) hosts.push(reporting.sentryHost);
    for (const host of hosts) page.allowHost(host);
    page.on(({ method, params }) => {
        if (method !== "Fetch.requestPaused") return;
        const url = new URL(params.request.url);
        // Another stub may answer the API's own requests.
        if (!hosts.includes(url.host)) return;
        const fulfill = (status, headers, body = "") =>
            page
                .send("Fetch.fulfillRequest", {
                    requestId: params.requestId,
                    responseCode: status,
                    responseHeaders: Object.entries(headers).map(([name, value]) => ({ name, value })),
                    body: Buffer.from(body).toString("base64"),
                })
                .catch(() => {});
        if (url.host === "www.googletagmanager.com") {
            page.scriptRequests += 1;
            if (scriptFails) page.send("Fetch.failRequest", { requestId: params.requestId, errorReason: "Failed" }).catch(() => {});
            else if (holdScript) held.push(() => fulfill(200, { "content-type": "application/javascript" }, GTAG_STUB));
            else fulfill(200, { "content-type": "application/javascript" }, GTAG_STUB);
        } else if (url.host === reporting.sentryHost) {
            page.reports.push({ url: url.href, body: params.request.postData ?? "" });
            fulfill(200, { "content-type": "application/json", "access-control-allow-origin": "*" }, "{}");
        } else {
            const hit = JSON.parse(params.request.postData ?? "{}");
            page.hits.push(hit);
            sentEvents.push({
                name: hit.en,
                parameters: { ...hit.ep, page_location: hit.dl, page_title: hit.dt, page_referrer: hit.dr },
                at: Date.now(),
                tab,
            });
            fulfill(204, {});
        }
    });
    await interceptHosts(page, hosts);
}

/** Pauses the page's requests to [hosts], on top of those other stubs took, so each stub keeps its own. */
async function interceptHosts(page, hosts) {
    page.intercepted = [...new Set([...(page.intercepted ?? []), ...hosts])];
    await page.send("Fetch.enable", {
        patterns: page.intercepted.map((host) => ({ urlPattern: `https://${host}/*`, requestStage: "Request" })),
    });
}

/**
 * The sign-up routes of the API, answered from this computer with the headers a browser needs to accept them: the
 * preflight of a request that carries JSON, and the page's origin with credentials. The answers follow the contract:
 * the start says a code was sent, the verify signs in a new account, and the profile takes a username once. A name in
 * [taken] answers 409 `handle_taken`, [failFirstClaim] makes the first change fail as a lost connection would, and
 * everything else the API would answer fails like a connection that cannot be made. Every request is kept in
 * `page.api`, with its body and whether it carried a token.
 */
async function stubSignUpApi(page, { taken = [], failFirstClaim = false, library = false, picking = false } = {}) {
    page.api = [];
    // The library of one list, for the journeys that edit it: its version grows with each change, a PATCH waits for
    // `page.holdPatch` (a promise) when there is one, `page.refusePatch` makes the next PATCH a 429, and `page.losePatch`
    // counts the PATCHes that never reach the list and get no answer. `page.other` changes the list as another device
    // does, or as a request that was lost on its way and lands late.
    const list = { name: "Co-op nights", description: "Games for Friday", public: false, version: 1 };
    const held = () => [list.name, list.description, list.public].join("\u0000");
    page.other = (change) => {
        Object.assign(list, change);
        list.version += 1;
    };
    const listJson = () => ({
        id: LIST_E2E,
        name: list.name,
        description: list.description,
        game_count: 0,
        public: list.public,
        deleted: false,
        version: list.version,
        created_at: "2026-12-01T00:00:00Z",
        updated_at: "2026-12-01T00:00:00Z",
    });
    let handle = null;
    let claims = 0;
    const origin = new URL(base).origin;
    const json = (status, body) => ({ status, body: JSON.stringify(body), type: "application/json" });
    const own = () => ({
        handle,
        display_name: null,
        bio: null,
        public_profile: false,
        show_games: false,
        show_wishlist: false,
        hidden: false,
    });
    const answer = (request) => {
        const path = new URL(request.url).pathname;
        const body = request.postData ? JSON.parse(request.postData) : null;
        if (path === "/v1/auth/email/sign-up") return json(200, { status: "sent", expires_in: 600 });
        if (path === "/v1/auth/email/verify") {
            return json(200, {
                access_token: "e2e-token",
                expires_in: 900,
                session_id: "s",
                user_id: "e2e-ann",
                new_user: true,
            });
        }
        if (path === "/v1/me/profile" && request.method === "PATCH") {
            claims += 1;
            if (failFirstClaim && claims === 1) return null;
            if (taken.includes(body.handle)) {
                return json(409, { error: { code: "handle_taken", message: "m", request_id: "r" } });
            }
            handle = body.handle;
            return json(200, own());
        }
        if (path === "/v1/me/profile") return json(200, own());
        if (path === "/v1/me") {
            return json(200, {
                id: "e2e-ann",
                display_name: null,
                profile_name: null,
                handle,
                created_at: "2026-12-01T00:00:00Z",
                identities: [],
                second_factors: { authenticator_app: false, recovery_codes_left: 0, passkeys: 0 },
            });
        }
        if (path === "/v1/me/sessions" || path === "/v1/me/passkeys") return json(200, []);
        if (library && path === "/v1/me/library/imports") {
            const limits = { rows_per_request: 100, rows_per_day: 10000, imports_per_day: 50 };
            return json(200, {
                now: "2026-12-01T00:00:00Z",
                open: true,
                limits: { ...limits, match_ids_per_request: 100, match_titles_per_request: 50 },
                sources: { steam: { available: false, connected: false } },
                recent: [],
            });
        }
        // A picker with one popular game, a server that finds every title, and one that takes no save.
        if (picking && path === "/v1/games/all-time") return json(200, [{ id: 1, name: "Crimson Citadel" }]);
        // `page.owned` are the games of the collection, and `page.failCheck` makes the look into the library fail.
        if (picking && path === "/v1/me/library/standings") {
            if (page.failCheck) return json(503, { error: { code: "library_busy", message: "m", request_id: "r" } });
            const owned = (page.owned ?? []).map((id) => ({ igdb_game_id: id, status: "completed" }));
            return json(200, { games: owned });
        }
        if (picking && path === "/v1/me/library/imports/match") {
            const found = (row, at) => ({ result: "matched", games: [{ id: 8 + at, name: row.title }] });
            return json(200, { results: body.rows.map(found) });
        }
        if (picking && path === "/v1/me/library/imports/games") {
            return json(400, { error: { code: "invalid_parameter", message: "m", request_id: "r" } });
        }
        if (library && path === "/v1/me/library/overview") {
            return json(200, {
                collection: { total: 0, playing: 0, completed: 0, backlog: 0, paused: 0, dropped: 0 },
                wishlist: 0,
                lists: [{ ...listJson(), covers: [] }],
                limits: { games: 5000, lists: 50, games_per_list: 500, list_games_total: 5000 },
            });
        }
        if (library && path === `/v1/me/lists/${LIST_E2E}/games`) {
            return json(200, { list: listJson(), items: [], total: 0, next_cursor: null });
        }
        // One game of the collection, whose log opens and whose save the server cannot take.
        if (library && path === "/v1/games/details") return json(200, [{ id: LOGGED_GAME, name: "Crimson Citadel" }]);
        if (library && path === `/v1/me/games/${LOGGED_GAME}`) {
            const entry = { status: "backlog", added_at: "2026-12-01T00:00:00Z", version: 1 };
            return json(200, { entry, list_ids: [] });
        }
        if (library && path === `/v1/me/library/${LOGGED_GAME}`) {
            if (request.method === "PATCH") {
                return json(503, { error: { code: "unavailable", message: "m", request_id: "r" } });
            }
            return json(200, {
                igdb_game_id: LOGGED_GAME,
                status: "backlog",
                removed: false,
                version: 1,
                added_at: "2026-12-01T00:00:00Z",
                updated_at: "2026-12-01T00:00:00Z",
            });
        }
        if (library && path === `/v1/me/lists/${LIST_E2E}` && request.method === "PATCH") {
            if (page.losePatch > 0) {
                page.losePatch -= 1;
                return null;
            }
            if (page.refusePatch) {
                page.refusePatch = false;
                return json(429, { error: { code: "rate_limited", message: "m", request_id: "r" } });
            }
            // A private choice has no version to name. Every other change must find the version it read.
            if ("public" in body && Object.keys(body).length === 1 && body.public === false) {
                // Nothing to name.
            } else if (request.headers["If-Match"] !== `"${list.version}"`) {
                return json(412, { error: { code: "precondition_failed", message: "m", request_id: "r" } });
            }
            const before = held();
            if ("name" in body) list.name = body.name;
            if ("description" in body) list.description = body.description;
            if ("public" in body) list.public = body.public;
            if (held() !== before) list.version += 1;
            return { ...json(200, listJson()), wait: page.holdPatch ?? null };
        }
        return null;
    };
    page.on(({ method, params }) => {
        if (method !== "Fetch.requestPaused") return;
        const url = new URL(params.request.url);
        if (url.host !== apiHost()) return;
        const request = params.request;
        const cors = [
            { name: "access-control-allow-origin", value: origin },
            { name: "access-control-allow-credentials", value: "true" },
            { name: "vary", value: "Origin" },
        ];
        if (request.method === "OPTIONS") {
            page.send("Fetch.fulfillRequest", {
                requestId: params.requestId,
                responseCode: 204,
                responseHeaders: [
                    ...cors,
                    { name: "access-control-allow-methods", value: request.headers["Access-Control-Request-Method"] ?? "*" },
                    { name: "access-control-allow-headers", value: request.headers["Access-Control-Request-Headers"] ?? "" },
                ],
            }).catch(() => {});
            return;
        }
        page.api.push({
            method: request.method,
            path: url.pathname,
            body: request.postData ?? null,
            token: Object.keys(request.headers).some((name) => name.toLowerCase() === "authorization"),
            ifMatch: request.headers["If-Match"] ?? null,
            url: request.url,
        });
        const reply = answer(request);
        if (!reply) {
            page.send("Fetch.failRequest", { requestId: params.requestId, errorReason: "Failed" }).catch(() => {});
            return;
        }
        const respond = () =>
            page.send("Fetch.fulfillRequest", {
                requestId: params.requestId,
                responseCode: reply.status,
                responseHeaders: [...cors, { name: "content-type", value: reply.type }],
                body: Buffer.from(reply.body).toString("base64"),
            }).catch(() => {});
        if (reply.wait) reply.wait.then(respond);
        else respond();
    });
    await interceptHosts(page, [apiHost()]);
}

const LIST_E2E = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b";
/** The game whose log the stubbed API serves. */
const LOGGED_GAME = 14;

const GTAG_STUB = `(() => {
    // Like Google's tag in what matters here: it works through the commands in order, sends an event whenever it is
    // not disabled, even before analytics storage is granted, and fills in the browser's own address, title and
    // referrer when no command gave them. Cookies are written once analytics storage is granted.
    const id = new URL(document.currentScript.src).searchParams.get("id");
    const state = {};
    let granted = false;
    const cookies = ["_ga", "_ga_" + id.slice(2)];
    const process = (command) => {
        const [name, ...rest] = command;
        if (name === "consent" && rest[0] === "update") {
            granted = rest[1].analytics_storage === "granted";
            if (granted) for (const cookie of cookies) document.cookie = cookie + "=GA1.1.1; Max-Age=34128000; Path=/; SameSite=Lax";
        } else if (name === "set") Object.assign(state, rest[0]);
        else if (name === "event" && window["ga-disable-" + id] !== true) {
            fetch("https://www.google-analytics.com/g/collect?v=2&tid=" + id, {
                method: "POST",
                mode: "no-cors",
                body: JSON.stringify({
                    en: rest[0],
                    ep: rest[1] ?? {},
                    dl: state.page_location ?? location.href,
                    dt: state.page_title ?? document.title,
                    dr: state.page_referrer ?? document.referrer,
                    granted,
                }),
            });
        }
    };
    const layer = window.dataLayer;
    for (const command of layer) process(Array.from(command));
    const push = layer.push.bind(layer);
    layer.push = (...commands) => {
        for (const command of commands) process(Array.from(command));
        return push(...commands);
    };
})();`;

/** Waits until [condition] holds, which runs in this process, since the hits and reports are kept here. */
async function until(condition, what, timeout = 10_000) {
    const end = Date.now() + timeout;
    while (!condition()) {
        assert.ok(Date.now() < end, `Timed out waiting for ${what}`);
        await sleep(50);
    }
}

// The page's own checks, as a list of problems.
const PAGE_INVARIANTS = `(() => {
    const problems = [];
    const visible = (el) => el.getClientRects().length > 0 && !el.closest('[aria-hidden="true"], [inert]');
    const name = (el) => (el.getAttribute('aria-label')
        || (el.getAttribute('aria-labelledby') ?? '').split(' ')
            .map((id) => document.getElementById(id)?.textContent ?? '').join(' ')
        || el.textContent
        || el.getAttribute('title')
        || [...el.querySelectorAll('img[alt]')].map((img) => img.alt).join(' ')).trim();
    const headings = document.querySelectorAll('h1').length;
    if (headings !== 1) problems.push(headings + ' h1 elements');
    if (!document.documentElement.lang) problems.push('no html lang');
    for (const img of document.images) {
        if (!img.hasAttribute('alt')) problems.push('img without alt: ' + img.outerHTML.slice(0, 100));
    }
    for (const el of document.querySelectorAll('a[href], button')) {
        if (visible(el) && !name(el)) problems.push('no accessible name: ' + el.outerHTML.slice(0, 100));
    }
    const overflow = document.documentElement.scrollWidth - document.documentElement.clientWidth;
    if (overflow > 0) problems.push('scrolls sideways by ' + overflow + ' px');
    for (const violation of window.__violations ?? []) problems.push('policy violation: ' + violation);
    return problems;
})()`;

// CI builds the page with its deployment's API address, which stays out of uploaded artefacts. The live mode also takes
// out the site's address and the service token.
const redact = (text) =>
    live ? redactLive(text) : apiOrigin ? text.replaceAll(apiOrigin, "https://api.invalid") : text;

function redactLive(text) {
    let out = text;
    for (const value of Object.values(access)) out = out.replaceAll(value, "<redacted>");
    const names = redactedOrigins.flatMap(([origin, stand]) => {
        const url = new URL(origin);
        return [
            [origin, `https://${stand}`],
            [url.host, stand],
            [url.hostname, stand],
        ];
    });
    for (const [value, replacement] of names) out = out.replaceAll(value, replacement);
    return out;
}

async function saveArtifacts(name, page, error) {
    const dir = join(artifacts, name.replace(/[^A-Za-z0-9]+/g, "-").replace(/-$/, ""));
    mkdirSync(dir, { recursive: true });
    try {
        const { data } = await page.send("Page.captureScreenshot", { format: "png" });
        writeFileSync(join(dir, "screenshot.png"), Buffer.from(data, "base64"));
        writeFileSync(join(dir, "dom.html"), redact(await page.evaluate("document.documentElement.outerHTML")));
    } catch (captureError) {
        page.log.push(`artefacts incomplete: ${captureError.message}`);
    }
    writeFileSync(join(dir, "log.txt"), redact(`${error.stack ?? error}\n\n${page.log.join("\n")}\n`));
    console.log(`Artefacts of the failed journey: ${dir}`);
}
