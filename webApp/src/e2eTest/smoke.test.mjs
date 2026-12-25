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
import { mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import http from "node:http";
import https from "node:https";
import { join } from "node:path";
import { after, before, describe, it } from "node:test";
import { fileURLToPath } from "node:url";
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
];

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
let liveOrigins = [];
let redactedOrigins = [];

/** The distribution's content security policy, which tells a fixtures build from one that names an API. */
function checkMode() {
    if (live) return checkLive();
    assert.ok(["fixtures", "offline"].includes(mode), `WEB_E2E_MODE must be fixtures, offline or live, not ${mode}`);
    const html = readFileSync(join(dist, "index.html"), "utf8");
    const policy = html.match(/<meta http-equiv="Content-Security-Policy"\s+content="([^"]*)"/)?.[1] ?? "";
    const connect = policy.split("; ").find((part) => part.startsWith("connect-src")) ?? "";
    const origins = connect.split(" ").slice(2);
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
    const apis = sources("connect-src");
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

    it("gives every page one inline script that its policy allows by hash, and no separate theme file", async () => {
        for (const path of [...pageFiles, ...Object.keys(vectors.ids)]) {
            const { text } = await get(path);
            const policy = text.match(/<meta http-equiv="Content-Security-Policy"\s+content="([^"]*)"/)?.[1] ?? "";
            const hash = policy.match(/(?:^|; )script-src 'self' 'sha256-([A-Za-z0-9+/]{43}=)'(?:;|$)/)?.[1];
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
            assert.doesNotMatch(text, /HomePage-/, `${path}: none of Home's code`);
        }
        assert.equal((await get("/.vite/manifest.json")).status, 404, "Vite's manifest is not deployed");
        assert.equal((await get("/.vite/")).status, 404, "nor its folder");
    });

    legalPages();
    themeJourney();
    developmentNoteJourney();
    pictureJourney();
    libraryGuestJourney();
    libraryGuestHeadJourney();
    if (mode === "fixtures") {
        fixtureJourneys();
        profileJourneys();
    } else {
        offlineJourneys();
        profileOfflineJourney();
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

    journey("3b. A game's key art that is too small for its band shows nowhere, and the hero closes up on Ink", async (page) => {
        await page.open(GAME);
        // The fixtures' key art is 300 px wide: neither the band nor the frame can hold it without enlarging it past 1.5.
        await page.settle("document.querySelector('.bd-game-hero__picture--none') !== null");
        assert.equal(await page.evaluate("document.querySelector('.bd-game-hero--picture')"), null);
        assert.equal(
            await page.evaluate("getComputedStyle(document.querySelector('.bd-game-hero__art')).visibility"),
            "hidden",
            "a picture that does not fit stays hidden, though its band is still measured",
        );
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
    await page.waitFor("document.readyState === 'complete' && !document.getElementById('root')?.hasChildNodes()");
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
                const image = '<img class="bd-picture-box" alt="" width="40" height="40">';
                const source = '<source media="not all" srcset="unused.png 1w" sizes="40px">';
                const rows = [image, '<picture class="bd-picture">' + source + image + '</picture>'].map((html) => {
                    const row = document.createElement('div');
                    row.style.cssText = 'display: flex; gap: 16px; position: absolute; top: 0; left: 0';
                    row.innerHTML = html + '<span>text</span>';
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
 * A journey on a fresh page. [allowedErrors] names the console errors the journey causes on purpose. When it fails,
 * its screenshot, DOM, and log are written to the artefact directory.
 */
function journey(name, body, { width = 1440, allowedErrors = null } = {}) {
    it(name, async () => {
        const page = await openPage(width, allowedErrors);
        try {
            await body(page);
            await page.checkInvariants();
        } catch (error) {
            await saveArtifacts(name, page, error);
            throw live ? new Error(redact(String(error?.stack ?? error))) : error;
        } finally {
            await page.close();
        }
    });
}

/** A page in a browser context of its own, or, with [sameContextAs], another tab of that page's context. */
async function openPage(width, allowedErrors, sameContextAs = null) {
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
        await page.settle(`!!document.querySelector('h1') && (${condition})`);
        return status;
    };
    page.reload = async () => {
        await page.send("Page.reload");
        await sleep(100);
        await page.settle("!!document.querySelector('h1')");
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
