// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Tests for the link-preview worker in webApp/src/jsMain/resources/_worker.js.
// Run with: node --test webApp/src/edgeTest/*.test.mjs
// They load the worker as the build writes it, with its placeholders filled in, and call its fetch handler with stubs
// for the static assets, the API, and the edge cache.

import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { readFile } from "node:fs/promises";
import { afterEach, beforeEach, describe, it } from "node:test";

const PUBLIC_ORIGIN = "https://app.example.com";
const API = "https://api.example.com";
// The build's page: a policy that allows one inline script by its hash, that script, and the page code of Home between
// its markers. The worker serves this page for game, giveaway, and event pages, which open other code.
const THEME_SCRIPT = `
        {
            document.documentElement.dataset.theme = "light";
        }
    `;
const THEME_HASH = createHash("sha256").update(THEME_SCRIPT).digest("base64");
const SHELL_POLICY = `default-src 'self'; script-src 'self' 'sha256-${THEME_HASH}'; connect-src 'self' ${API}`;
const HOME_CODE_LINK = '<link rel="modulepreload" crossorigin href="/assets/HomePage-0123abcd.js">';
const PAGE_CODE_HEADER = '</assets/HomePage-0123abcd.js>; rel="modulepreload"; as="script"';
const SHELL_HEAD = `<meta http-equiv="Content-Security-Policy" content="${SHELL_POLICY}">
    <!-- page-meta:start -->
    <title>Braindance: find what to play next</title>
    <meta name="description" content="Home">
    <link rel="canonical" href="${PUBLIC_ORIGIN}/">
    <!-- page-meta:end -->
    <meta name="theme-color" content="#070A10">
    <script>${THEME_SCRIPT}</script>`;
const SHELL = `<!DOCTYPE html>
<html lang="en">
<head>
    ${SHELL_HEAD}
    <script type="module" crossorigin src="/assets/index-0123abcd.js"></script>
    <!-- page-code:start -->
    ${HOME_CODE_LINK}
    <!-- page-code:end -->
</head>
<body><div id="root"><!-- home-frame:start --><h1>Discover your next obsession.</h1><!-- home-frame:end --></div></body>
</html>`;

const source = await readFile(new URL("../jsMain/resources/_worker.js", import.meta.url), "utf8");
const notFound = (await readFile(new URL("../jsMain/resources/404.html", import.meta.url), "utf8"))
    .replace("${webBasePath}", "/");

async function loadWorker(backend = API) {
    const code = source.replaceAll("__BACKEND_BASE_URL__", backend).replaceAll("__PUBLIC_ORIGIN__", PUBLIC_ORIGIN);
    const module = await import(`data:text/javascript;base64,${Buffer.from(code).toString("base64")}`);
    return module.default;
}

let apiRequests;
let apiResponses;
let cacheEntries;
const realFetch = globalThis.fetch;

beforeEach(() => {
    apiRequests = [];
    apiResponses = new Map();
    cacheEntries = new Map();
    globalThis.fetch = async (url, init) => {
        apiRequests.push({ url: String(url), init });
        const respond = apiResponses.get(String(url));
        if (!respond) throw new TypeError("network error");
        return respond();
    };
    globalThis.caches = {
        default: {
            match: async (request) => cacheEntries.get(request.url)?.clone(),
            put: async (request, response) => void cacheEntries.set(request.url, response),
        },
    };
});

afterEach(() => {
    globalThis.fetch = realFetch;
    delete globalThis.caches;
});

function env(shell = SHELL) {
    return {
        ASSETS: {
            fetch: async (input) => {
                const url = new URL(input instanceof Request ? input.url : input);
                if (input instanceof Request && input.method === "POST") return new Response(null, { status: 405 });
                if (url.pathname === "/events") return new Response("<title>Events list</title>");
                assert.ok(url.pathname === "/" || url.pathname === "/404", "the worker serves a bundled HTML asset");
                const html = url.pathname === "/404" ? notFound : shell;
                return new Response(html, {
                    headers: {
                        "content-type": "text/html; charset=utf-8",
                        "content-length": String(html.length),
                        etag: '"static"',
                        "x-frame-options": "DENY",
                        link: PAGE_CODE_HEADER,
                    },
                });
            },
        },
    };
}

function json(body, status = 200) {
    return () => new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
}

async function open(path, { method = "GET", host = PUBLIC_ORIGIN, backend } = {}) {
    const worker = await loadWorker(backend);
    const response = await worker.fetch(new Request(`${host}${path}`, { method }), env(), { waitUntil() {} });
    return { response, html: method === "HEAD" ? "" : await response.text() };
}

const meta = (html, name) =>
    html.match(new RegExp(`<meta (?:name|property)="${name}" content="([^"]*)">`))?.[1] ?? null;
/** A missing game's or giveaway's page keeps its earlier lead and has no giant 404 or new words. */
const assertPlainMissingPage = (html) => {
    assert.match(html, /<p class="lead">The link may be outdated or the address may have changed\.<\/p>/);
    assert.doesNotMatch(html, /class="backdrop"|class="big"|>404<\/span>|rage-quit|a moment ago/);
};
const title = (html) => html.match(/<title>([^<]*)<\/title>/)?.[1] ?? null;
const canonical = (html) => html.match(/<link rel="canonical" href="([^"]*)">/)?.[1] ?? null;
const policy = (html) => html.match(/<meta http-equiv="Content-Security-Policy" content="([^"]*)">/)?.[1] ?? null;
const inlineScript = (html) => html.match(/<script>([\s\S]*?)<\/script>/)?.[1] ?? null;
const EMPTY_ROOT = '<div id="root"><!-- home-frame:start --><!-- home-frame:end --></div>';
const EMPTY_PAGE_CODE = "<!-- page-code:start -->\n    <!-- page-code:end -->";

/** What a page the worker serves for another page must keep of the build's shell, and must not take of Home's code. */
function assertShellsPolicyAndScriptWithoutHomeCode(html, response, label) {
    assert.equal(policy(html), SHELL_POLICY, `${label}: the shell's policy`);
    assert.equal(inlineScript(html), THEME_SCRIPT, `${label}: the shell's inline script, byte for byte`);
    const allowed = policy(html).match(/script-src 'self' 'sha256-([^']+)'/)?.[1];
    assert.equal(createHash("sha256").update(inlineScript(html)).digest("base64"), allowed, `${label}: its hash`);
    assert.equal(html.match(/<script\b/g).length, 2, `${label}: the inline script and the module entry only`);
    assert.ok(html.includes(EMPTY_PAGE_CODE), `${label}: an empty page-code block`);
    assert.doesNotMatch(html, /modulepreload|HomePage/, `${label}: no code of Home`);
    assert.ok(html.includes(EMPTY_ROOT), `${label}: an empty root, without Home's banner`);
    assert.equal(response.headers.get("link"), null, `${label}: no Link header for Home's code`);
}

const witcher = {
    id: 1942,
    name: "The Witcher 3: Wild Hunt",
    summary: "A story-driven open world RPG.",
    first_release_date: 1431993600,
    cover: { url: "//images.igdb.com/igdb/image/upload/t_thumb/co1wyy.jpg" },
    screenshots: [{ url: "//images.igdb.com/igdb/image/upload/t_thumb/sctj8u.jpg" }],
};

describe("game pages", () => {
    it("describe the game with its cover and keep the app's page", async () => {
        apiResponses.set(`${API}/v1/games/details?id=1942`, json([witcher]));
        const { response, html } = await open("/games/1942");

        assert.equal(response.status, 200);
        assert.equal(title(html), "The Witcher 3: Wild Hunt | Braindance");
        assert.equal(meta(html, "description"), "A story-driven open world RPG.");
        assert.equal(meta(html, "og:title"), "The Witcher 3: Wild Hunt");
        assert.equal(
            meta(html, "og:image"),
            "https://images.igdb.com/igdb/image/upload/t_cover_big_2x/co1wyy.jpg",
        );
        assert.equal(meta(html, "og:image:alt"), "The cover of The Witcher 3: Wild Hunt");
        assert.equal(meta(html, "twitter:card"), "summary");
        assert.equal(meta(html, "robots"), "noindex");
        assert.equal(canonical(html), `${PUBLIC_ORIGIN}/games/1942`);
        assert.match(html, /<script type="module" crossorigin src="\/assets\/index-0123abcd\.js"><\/script>/);
        assert.equal(html.match(/<title>/g).length, 1, "the start page's own tags are replaced");
        assert.equal(response.headers.get("x-frame-options"), "DENY");
        assert.equal(response.headers.get("etag"), null);
        assert.equal(response.headers.get("content-length"), null);
        assert.equal(response.headers.get("cache-control"), "public, max-age=0, must-revalidate");
    });

    it("ask the API's public edge cache like the app does", async () => {
        apiResponses.set(`${API}/v1/games/details?id=1942`, json([witcher]));
        await open("/games/1942");

        assert.equal(apiRequests.length, 1);
        assert.equal(apiRequests[0].init.headers.origin, PUBLIC_ORIGIN);
    });

    it("give a legacy address the current canonical address", async () => {
        apiResponses.set(`${API}/v1/games/details?id=1942`, json([witcher]));
        const { html } = await open("/game/1942");

        assert.equal(canonical(html), `${PUBLIC_ORIGIN}/games/1942`);
    });

    it("point an edition's or update's page at its game, and keep its own preview", async () => {
        const update = {
            id: 230102,
            name: "The Witcher 3: Wild Hunt - Free Next-Gen Update",
            kind: "update",
            canonical_id: 1942,
            canonical: witcher,
        };
        apiResponses.set(`${API}/v1/games/details?id=230102`, json([update]));
        const { html } = await open("/games/230102");

        assert.equal(title(html), "The Witcher 3: Wild Hunt - Free Next-Gen Update | Braindance");
        assert.equal(canonical(html), `${PUBLIC_ORIGIN}/games/1942`);
    });

    it("keep a game's own address when its canonical ID is missing or invalid", async () => {
        for (const [id, canonicalId] of [[11, undefined], [12, 0], [13, "1942"], [14, 2147483648]]) {
            apiResponses.set(
                `${API}/v1/games/details?id=${id}`,
                json([{ id, name: "Game", canonical_id: canonicalId }]),
            );
            const { html } = await open(`/games/${id}`);
            assert.equal(canonical(html), `${PUBLIC_ORIGIN}/games/${id}`, String(canonicalId));
        }
    });

    it("use Braindance's share image without a cover, and describe a game without a summary", async () => {
        apiResponses.set(
            `${API}/v1/games/details?id=7`,
            json([{ id: 7, name: "Tetris", first_release_date: 455587200, screenshots: witcher.screenshots }]),
        );
        const { html } = await open("/games/7");

        assert.equal(meta(html, "og:image"), `${PUBLIC_ORIGIN}/og-image.png`);
        assert.equal(meta(html, "og:image:alt"), "Braindance: Find what to play next");
        assert.equal(meta(html, "twitter:card"), "summary_large_image");
        assert.equal(
            meta(html, "description"),
            "Tetris (1984): platforms, genres, where to buy, and similar games on Braindance.",
        );
    });

    it("never show an adult game's cover or summary, even if the API sent them", async () => {
        apiResponses.set(
            `${API}/v1/games/details?id=901`,
            json([{ ...witcher, id: 901, name: "Sample Adult Game", summary: "Explicit text", adult: true }]),
        );
        const { html } = await open("/games/901");

        assert.equal(meta(html, "og:image"), `${PUBLIC_ORIGIN}/og-image.png`);
        assert.equal(meta(html, "description"), "Sample Adult Game (2015): an adult game on Braindance.");
        assert.ok(!html.includes("Explicit text"));
        assert.ok(!html.includes("co1wyy"));
        assert.ok(html.includes('<meta name="robots" content="noindex">'));
    });

    it("escape everything the API sends and ignore images from other hosts", async () => {
        apiResponses.set(
            `${API}/v1/games/details?id=8`,
            json([
                {
                    name: `"><script>alert(1)</script>`,
                    summary: "Fish & <b>chips</b>",
                    cover: { url: "https://evil.example/t_thumb/x.jpg" },
                },
            ]),
        );
        const { html } = await open("/games/8");

        assert.doesNotMatch(html, /<script>alert/);
        assert.equal(title(html), "&quot;&gt;&lt;script&gt;alert(1)&lt;/script&gt; | Braindance");
        assert.equal(meta(html, "description"), "Fish &amp; &lt;b&gt;chips&lt;/b&gt;");
        assert.equal(meta(html, "og:image"), `${PUBLIC_ORIGIN}/og-image.png`);
    });

    it("cut a long summary at a word", async () => {
        apiResponses.set(
            `${API}/v1/games/details?id=9`,
            json([{ name: "Long", summary: "word ".repeat(100) }]),
        );
        const { html } = await open("/games/9");
        const description = meta(html, "description");

        assert.ok(description.length <= 200);
        assert.ok(description.endsWith("word…"));
    });
});

describe("fixed pages", () => {
    it("leave the events list to the static page without asking the API", async () => {
        const { response, html } = await open("/events");

        assert.equal(response.status, 200);
        assert.equal(title(html), "Events list");
        assert.equal(apiRequests.length, 0);
    });
});

describe("list pages", () => {
    const LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b";

    it("serve the app's page for a list with a generic noindex preview and never ask the API", async () => {
        const { response, html } = await open(`/lists/${LIST}`);

        assert.equal(response.status, 200);
        assert.equal(meta(html, "robots"), "noindex");
        assert.equal(canonical(html), `${PUBLIC_ORIGIN}/lists/${LIST}`);
        assert.equal(title(html), "Braindance");
        assert.equal(apiRequests.length, 0, "a private page is never looked up");
        assert.doesNotMatch(html, /HomePage-/, "none of Home's code");
    });

    for (const path of [
        "/lists",
        "/lists/",
        "/lists/abc",
        `/lists/${LIST.toUpperCase()}`,
        "/lists/00000000-0000-0000-0000-000000000000",
        `/lists/${LIST}/`,
        `/lists/${LIST.slice(0, -1)}`,
        // A player's own list is never opened by its first 8 characters: only a public address takes them.
        `/lists/${LIST.slice(0, 8)}`,
        "/lists/00000000",
    ]) {
        it(`answer ${path} with 404 without asking the API`, async () => {
            const { response } = await open(path);

            assert.equal(response.status, 404);
            assert.equal(apiRequests.length, 0);
        });
    }
});

describe("profile pages", () => {
    const LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b";

    for (const path of [
        "/u/ann_plays",
        "/u/Ann_Plays",
        "/u/ann_plays/games",
        "/u/ann_plays/wishlist",
        "/u/ann_plays/lists",
        `/u/ann_plays/lists/${LIST}`,
        `/u/ann_plays/lists/${LIST.slice(0, 8)}`,
        "/u/ann_plays/lists/00000000",
    ]) {
        it(`serve the app's page for ${path} with a generic noindex preview and never ask the API`, async () => {
            const { response, html } = await open(path);

            assert.equal(response.status, 200);
            assert.equal(meta(html, "robots"), "noindex");
            assert.equal(canonical(html), null, "no address that names the handle");
            assert.equal(title(html), "Braindance");
            assert.equal(apiRequests.length, 0, "a profile is never looked up");
            assert.doesNotMatch(html, /ann_plays/i, "no handle anywhere in the page");
            assert.doesNotMatch(html, /HomePage-/, "none of Home's code");
        });
    }

    it("serve the first 8 characters of a list's ID exactly as the whole ID, with no part of it in the page", async () => {
        const whole = await open(`/u/ann_plays/lists/${LIST}`);
        apiRequests.length = 0;
        const short = await open(`/u/ann_plays/lists/${LIST.slice(0, 8)}`);

        assert.equal(short.response.status, 200);
        assert.equal(short.html, whole.html);
        assert.doesNotMatch(short.html, new RegExp(LIST.slice(0, 8)));
        assert.equal(short.response.headers.get("cache-control"), whole.response.headers.get("cache-control"));
        assert.equal(apiRequests.length, 0, "a short address is never looked up");
    });

    for (const path of [
        "/u",
        "/u/",
        "/u/ab",
        `/u/${"a".repeat(31)}`,
        "/u/ann-plays",
        "/u/ann%2Fplays",
        "/u/ann_plays/",
        "/u/ann_plays/other",
        "/u/ann_plays/games/extra",
        "/u/ann_plays/lists/",
        "/u/ann_plays/lists/abc",
        `/u/ann_plays/lists/${LIST.toUpperCase()}`,
        "/u/ann_plays/lists/00000000-0000-0000-0000-000000000000",
        `/u/ann_plays/games/${LIST}`,
        `/u/ann_plays/games/${LIST.slice(0, 8)}`,
        `/u/ann_plays/lists/${LIST.slice(0, 8).toUpperCase()}`,
        `/u/ann_plays/lists/${LIST.slice(0, 7)}`,
        `/u/ann_plays/lists/${LIST.slice(0, 9)}`,
        `/u/ann_plays/lists/${LIST.slice(0, 13)}`,
        `/u/ann_plays/lists/${LIST.slice(0, 8)}/`,
        `/u/ann_plays/lists/${LIST.slice(0, 8)}.`,
        `/u/ann_plays/lists/${LIST.replaceAll("-", "")}`,
        `/u/ann_plays/lists/${LIST.slice(0, 7)}g`,
    ]) {
        it(`answer ${path} with 404 without asking the API`, async () => {
            const { response } = await open(path);

            assert.equal(response.status, 404);
            assert.equal(apiRequests.length, 0);
        });
    }
});

describe("missing and invalid pages", () => {
    it("answer an unknown game with 404 and remember it", async () => {
        apiResponses.set(`${API}/v1/games/details?id=5`, json([]));
        const first = await open("/games/5");
        const second = await open("/games/5");

        assert.equal(first.response.status, 404);
        assert.equal(title(first.html), "Game not found | Braindance");
        assert.match(first.html, /<h1>Game not found<\/h1>/);
        assertPlainMissingPage(first.html);
        assert.match(first.html, /href="discover">Search games/);
        assert.doesNotMatch(first.html, /<script|<canvas/);
        assert.equal(meta(first.html, "robots"), "noindex");
        assert.equal(canonical(first.html), null);
        assert.equal(second.response.status, 404);
        assert.equal(apiRequests.length, 1, "the second preview comes from the cache");
    });

    for (const path of ["/games/0", "/games/abc", "/games/2147483648", "/games/12/", "/giveaway/-1"]) {
        it(`answer ${path} with 404 without asking the API`, async () => {
            const { response, html } = await open(path);

            assert.equal(response.status, 404);
            assert.match(html, /<h1>This page rage-quit\.<\/h1>/);
            assert.match(html, /<p class="lead">It was here a moment ago\. Probably\./);
            assert.match(html, /<div class="backdrop" aria-hidden="true"><span class="big">404<\/span><\/div>/);
            assert.equal(title(html), "Page not found | Braindance");
            assert.equal(meta(html, "robots"), "noindex");
            assert.equal(apiRequests.length, 0);
        });
    }
});

describe("unavailable data", () => {
    for (const [name, respond] of [
        ["a server error", json({ error: "boom" }, 503)],
        ["a network error", null],
        ["a body that is not JSON", () => new Response("<html>", { status: 200 })],
        ["an unexpected shape", json({ id: 1 })],
    ]) {
        it(`keep the app's page with a generic preview after ${name}, and ask again next time`, async () => {
            if (respond) apiResponses.set(`${API}/v1/games/details?id=1942`, respond);
            const first = await open("/games/1942");
            await open("/games/1942");

            assert.equal(first.response.status, 200);
            assert.equal(title(first.html), "Braindance");
            assert.equal(canonical(first.html), `${PUBLIC_ORIGIN}/games/1942`);
            assert.equal(meta(first.html, "og:image"), `${PUBLIC_ORIGIN}/og-image.png`);
            assert.equal(apiRequests.length, 2, "failures are not cached");
        });
    }

    it("never ask the API when the build has no backend", async () => {
        const { response, html } = await open("/games/1942", { backend: "" });

        assert.equal(response.status, 200);
        assert.equal(title(html), "Braindance");
        assert.equal(apiRequests.length, 0);
    });
});

describe("the app's page for game, giveaway, and event pages", () => {
    const giveawayData = { id: 3850, title: "Knightica (Epic Games) Giveaway", status: "Active" };

    for (const [name, path, respond] of [
        ["a game", "/games/1942", [`${API}/v1/games/details?id=1942`, json([witcher])]],
        ["a game after an API failure", "/games/1942", [`${API}/v1/games/details?id=1942`, json({}, 503)]],
        ["a game the API cannot be asked about", "/games/1942", null],
        ["a giveaway", "/giveaway/3850", [`${API}/v1/giveaways/3850`, json(giveawayData)]],
        ["a giveaway after an API failure", "/giveaway/3850", [`${API}/v1/giveaways/3850`, json({}, 503)]],
        ["an event", "/events/4", [`${API}/v1/events`, json([{ id: 4, name: "Sample Showcase" }])]],
        ["an event outside the feed", "/events/9", [`${API}/v1/events`, json([{ id: 4, name: "Sample Showcase" }])]],
        ["an event after an API failure", "/events/4", [`${API}/v1/events`, json({}, 503)]],
    ]) {
        it(`keep the build's policy and theme script and drop Home's page code for ${name}`, async () => {
            if (respond) apiResponses.set(...respond);
            const { response, html } = await open(path);

            assert.equal(response.status, 200);
            assertShellsPolicyAndScriptWithoutHomeCode(html, response, name);
        });
    }

    it("serve a missing page without the app's script, code, or Link header", async () => {
        apiResponses.set(`${API}/v1/games/details?id=5`, json([]));
        const { response, html } = await open("/games/5");

        assert.equal(response.status, 404);
        assert.doesNotMatch(html, /<script|modulepreload|page-code/);
        assert.equal(response.headers.get("link"), null);
    });

    it("leave a page without the page-code markers as it is", async () => {
        apiResponses.set(`${API}/v1/games/details?id=1942`, json([witcher]));
        const worker = await loadWorker();
        const unmarked = `<html><head>${SHELL_HEAD}</head><body></body></html>`;
        const response = await worker.fetch(new Request(`${PUBLIC_ORIGIN}/games/1942`), env(unmarked), {});
        const html = await response.text();

        assert.equal(title(html), "The Witcher 3: Wild Hunt | Braindance");
        assert.equal(inlineScript(html), THEME_SCRIPT);
        assert.doesNotMatch(html, /page-code/);
    });

    it("serve the raw page, with its page code, when the worker itself fails", async () => {
        globalThis.caches.default.match = async () => {
            throw new Error("the edge cache is down");
        };
        const { response, html } = await open("/games/1942");

        assert.equal(html, SHELL, "Home's page, as the host serves it");
        assert.equal(response.headers.get("link"), PAGE_CODE_HEADER);
    });
});

describe("event pages", () => {
    it("shows the event name and a canonical URL", async () => {
        apiResponses.set(`${API}/v1/events`, json([{ id: 4, name: "Sample Showcase" }]));
        const { response, html } = await open("/events/4");
        assert.equal(response.status, 200);
        assert.equal(meta(html, "og:title"), "Sample Showcase");
        assert.equal(canonical(html), `${PUBLIC_ORIGIN}/events/4`);
    });
});

describe("giveaway pages", () => {
    const giveaway = {
        id: 3850,
        title: "Knightica (Epic Games) Giveaway",
        worth: "$14.99",
        platforms: "PC, Epic Games Store",
        end_date: "2026-11-19 23:59:00",
        status: "Active",
        description: "Score Knightica for free.",
        image: "https://api.example.com/v1/giveaways/image?url=https%3A%2F%2Fwww.gamerpower.com%2Foffers%2F1b%2Fx.jpg",
    };

    it("say what is free, where, and until when", async () => {
        apiResponses.set(`${API}/v1/giveaways/3850`, json(giveaway));
        const { response, html } = await open("/giveaway/3850");

        assert.equal(response.status, 200);
        assert.equal(title(html), "Knightica (Epic Games) Giveaway | Braindance");
        assert.equal(
            meta(html, "description"),
            "Free (worth $14.99) on PC, Epic Games Store until Nov 19, 2026. Score Knightica for free.",
        );
        assert.equal(meta(html, "og:image"), giveaway.image.replaceAll("&", "&amp;"));
        assert.equal(canonical(html), `${PUBLIC_ORIGIN}/giveaway/3850`);
    });

    it("say when a giveaway has ended and leave out an unknown worth or end date", async () => {
        apiResponses.set(`${API}/v1/giveaways/1`, json({ ...giveaway, status: "Expired" }));
        apiResponses.set(`${API}/v1/giveaways/2`, json({ ...giveaway, worth: "N/A", end_date: "N/A" }));
        const ended = await open("/giveaway/1");
        const openEnded = await open("/giveaway/2");

        assert.match(meta(ended.html, "description"), /^This giveaway has ended\. /);
        assert.match(meta(openEnded.html, "description"), /^Free on PC, Epic Games Store\. /);
    });

    it("answer an unknown giveaway with 404", async () => {
        apiResponses.set(`${API}/v1/giveaways/404`, json({ error: "not found" }, 404));
        const { response, html } = await open("/giveaway/404");

        assert.equal(response.status, 404);
        assert.match(html, /<h1>Giveaway not found<\/h1>/);
        assertPlainMissingPage(html);
    });
});

describe("requests", () => {
    it("answer HEAD without a body", async () => {
        apiResponses.set(`${API}/v1/games/details?id=1942`, json([witcher]));
        const { response } = await open("/games/1942", { method: "HEAD" });

        assert.equal(response.status, 200);
        assert.equal(response.body, null);
    });

    it("leave other methods to the static site", async () => {
        const { response } = await open("/games/1942", { method: "POST" });

        assert.equal(response.status, 405);
        assert.equal(apiRequests.length, 0);
    });

    it("answer HEAD for a missing game with 404 and no body", async () => {
        apiResponses.set(`${API}/v1/games/details?id=5`, json([]));
        const { response } = await open("/games/5", { method: "HEAD" });

        assert.equal(response.status, 404);
        assert.equal(response.body, null);
    });

    it("keep the pages.dev address out of search results", async () => {
        apiResponses.set(`${API}/v1/games/details?id=1942`, json([witcher]));
        const { response } = await open("/games/1942", { host: "https://abc123.example-project.pages.dev" });

        assert.equal(response.headers.get("x-robots-tag"), "noindex");
    });

    it("leave a page without the page-meta block unchanged", async () => {
        apiResponses.set(`${API}/v1/games/details?id=1942`, json([witcher]));
        const worker = await loadWorker();
        const plain = "<html><head><title>Plain</title></head></html>";
        const response = await worker.fetch(new Request(`${PUBLIC_ORIGIN}/games/1942`), env(plain), {});

        assert.equal(await response.text(), plain);
    });
});

// Addresses every route source must read alike, shared with the core module's and the browser's tests.
const vectors = JSON.parse(await readFile(new URL("./route-vectors.json", import.meta.url), "utf8"));
const resources = new URL("../jsMain/resources/", import.meta.url);
const include = JSON.parse(await readFile(new URL("_routes.json", resources), "utf8")).include;
const redirects = (await readFile(new URL("_redirects", resources), "utf8"))
    .split("\n")
    .filter((line) => line.trim() && !line.startsWith("#"));

describe("route sources", () => {
    // Pages runs the worker for an address its include list matches; "/events/*" also matches "/events".
    const routed = (path) => include.some((glob) => path.startsWith(glob.slice(0, -1)) || path === glob.slice(0, -2));

    async function serve(path) {
        const assets = [];
        const worker = await loadWorker("");
        const response = await worker.fetch(
            new Request(`${PUBLIC_ORIGIN}${path}`),
            {
                ASSETS: {
                    fetch: async (input) => {
                        const { pathname } = new URL(input instanceof Request ? input.url : input);
                        assets.push(pathname);
                        const body = { "/": SHELL, "/404": notFound }[pathname] ?? `asset ${pathname}`;
                        return new Response(body, {
                            headers: { "content-type": "text/html; charset=utf-8", link: PAGE_CODE_HEADER },
                        });
                    },
                },
            },
            { waitUntil() {} },
        );
        return { response, html: await response.text(), assets };
    }

    it("name the same ID prefixes in _routes.json, _redirects, the worker, and the vectors", () => {
        const fromRoutes = include.map((glob) => glob.replace(/\*$/, ""));
        const fromRedirects = redirects.map((line) => line.split(/\s+/)[0].replace(/\*$/, ""));
        const fromWorker = [...source.matchAll(/pattern: \/\^\\\/([a-z]+)\\\//g)].map((match) => `/${match[1]}/`);
        // The first segment: an ID address has one more, and a profile's up to three more.
        const fromVectors = Object.keys(vectors.ids).map((path) => `/${path.split("/")[1]}/`);
        const sorted = (list) => [...new Set(list)].sort();

        assert.deepEqual(sorted(fromRedirects), sorted(fromRoutes));
        assert.deepEqual(sorted(fromWorker), sorted(fromRoutes));
        assert.deepEqual(sorted(fromVectors), sorted(fromRoutes));
    });

    for (const path of vectors.fixed.filter(routed)) {
        it(`leave the fixed page ${path} to its static file`, async () => {
            const { response, html, assets } = await serve(path);

            assert.equal(response.status, 200);
            assert.equal(html, `asset ${path}`);
            assert.deepEqual(assets, [path]);
        });
    }

    for (const [path, canonicalPath] of Object.entries(vectors.ids)) {
        it(`serve the app's page for ${path}`, async () => {
            assert.ok(routed(path), `${path} reaches the worker`);
            const { response, html, assets } = await serve(path);

            assert.equal(response.status, 200);
            assert.deepEqual(assets, ["/"]);
            // A profile's address names its handle, so the page has no canonical address to carry it.
            assert.equal(canonical(html), path.startsWith("/u/") ? null : `${PUBLIC_ORIGIN}${canonicalPath}`);
            assertShellsPolicyAndScriptWithoutHomeCode(html, response, path);
        });
    }

    for (const path of vectors.rejected.filter(routed)) {
        it(`answer ${path} with 404`, async () => {
            const { response, assets } = await serve(path);

            assert.equal(response.status, 404);
            assert.deepEqual(assets, ["/404"]);
            assert.equal(apiRequests.length, 0);
        });
    }
});
