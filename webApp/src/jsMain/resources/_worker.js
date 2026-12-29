// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/*
 * Link previews for game, event, and giveaway pages, and the app's page for a player's list and for a public profile,
 * as a Cloudflare Pages Function in advanced mode.
 *
 * _routes.json sends only /games/*, /game/*, /events/*, /giveaway/*, /lists/*, and /u/* here. Every other address is a
 * static file and never runs this code. For those pages it serves the app's usual page with the game's or giveaway's
 * own title, description, and image in its head, so chat apps, social networks, and search engines show what a shared
 * link is about. The app itself loads from the same page as before.
 *
 * - Data comes from the public API, through the edge cache. The extracted preview is kept per data center for a day
 *   (games) or an hour (giveaways and unknown IDs), so repeated previews rarely leave the edge.
 * - The page itself is never cached here: it names the current deployment's bundle, which a later deployment replaces.
 * - The page is Home's, which links the code of Home alone. These pages open other code, so their copy of that block is
 *   emptied, and so is the Link header Pages makes from it, instead of loading Home's code for nothing.
 * - Any API failure serves the app's page with a generic preview. An address the app cannot open, or an unknown ID,
 *   gets the standalone error page with status 404.
 * - A list's page (/lists/{id}) is private, so it never asks the API anything: it is the app's page with the generic
 *   preview, no indexing, and its own address as canonical. An ID that is not a lowercase UUID, or is the nil UUID, is
 *   404.
 * - A public profile's page (/u/{handle}, with /games, /wishlist, /lists, and /lists/{id} after it) is the app's page
 *   with the generic preview and no indexing, and no canonical address, so the handle is in no tag. It never asks the
 *   API anything, so a handle never reaches a log or a cache key, and whether a profile exists cannot be learned from
 *   it. A handle that is not 3 to 30 of A-Z, a-z, 0-9, and _, or a list that is neither a lowercase UUID nor its first
 *   8 characters, is 404.
 * - Game and giveaway pages ask not to be indexed: they are for previews, while the fixed pages carry search traffic.
 *
 * The build replaces the two placeholders below. Without a backend URL, as in builds with sample data, every page gets
 * the generic preview.
 */

const BACKEND_BASE_URL = "__BACKEND_BASE_URL__";
const PUBLIC_ORIGIN = "__PUBLIC_ORIGIN__";

const SITE_NAME = "Braindance";
const META_START = "<!-- page-meta:start -->";
const META_END = "<!-- page-meta:end -->";
const PAGE_CODE_START = "<!-- page-code:start -->";
const PAGE_CODE_END = "<!-- page-code:end -->";
const HOME_FRAME_START = "<!-- home-frame:start -->";
const HOME_FRAME_END = "<!-- home-frame:end -->";
const DEFAULT_DESCRIPTION =
    "Discover popular and upcoming games, explore similar titles, and find free game giveaways in one place.";
const DEFAULT_IMAGE_PATH = "/og-image.png";

// The app opens only positive 32-bit IDs, without a trailing slash; see webPathToRoute in BrowserHistory.kt.
const MAX_ID = 2147483647;
const ROUTES = [
    { pattern: /^\/games\/([1-9][0-9]{0,9})$/, kind: "game", prefix: "games" },
    { pattern: /^\/events\/([1-9][0-9]{0,9})$/, kind: "event", prefix: "events" },
    // Game links published before the /games/ address; their canonical address is the current one.
    { pattern: /^\/game\/([1-9][0-9]{0,9})$/, kind: "game", prefix: "games" },
    { pattern: /^\/giveaway\/([1-9][0-9]{0,9})$/, kind: "giveaway", prefix: "giveaway" },
    // A player's list. The app made its ID when the list was created, so it is never looked up. It is a UUID, as
    // LibraryRules.isListId reads it.
    {
        pattern: /^\/lists\/((?!0{8}-0{4}-0{4}-0{4}-0{12}$)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})$/,
        kind: "list",
        prefix: "lists",
    },
    // A public profile, its parts, and one of its lists, by its whole ID or by the first 8 characters of it. The match
    // is the address after /u/, in the letter case it was written, and it is never looked up.
    {
        pattern: /^\/u\/([A-Za-z0-9_]{3,30}(?:\/(?:games|wishlist|lists(?:\/(?!0{8}-0{4}-0{4}-0{4}-0{12}$)[0-9a-f]{8}(?:(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})?)?))?)$/,
        kind: "user",
        prefix: "u",
    },
];

// Fixed pages that _routes.json also sends here, because "/events/*" matches "/events" itself. They are static files.
const STATIC_PAGES = new Set(["/events", "/events/"]);

const API_TIMEOUT_MS = 3000;
const DESCRIPTION_MAX_LENGTH = 200;
const TITLE_MAX_LENGTH = 120;
const GAME_TTL_SECONDS = 24 * 60 * 60;
const GIVEAWAY_TTL_SECONDS = 60 * 60;
const MISSING_TTL_SECONDS = 60 * 60;

// IGDB serves every image under one name at several sizes; the API sends thumbnails.
const IGDB_IMAGE =
    /^(?:https:)?\/\/images\.igdb\.com\/igdb\/image\/upload\/t_[a-z0-9_]+\/([A-Za-z0-9_-]+)\.(?:jpg|png|webp)$/;
const MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];

export default {
    async fetch(request, env, context) {
        if (request.method !== "GET" && request.method !== "HEAD") {
            return env.ASSETS.fetch(request);
        }
        const url = new URL(request.url);
        try {
            return await previewPage(request, url, env, context);
        } catch {
            // Whatever went wrong, the visitor still gets the app.
            return env.ASSETS.fetch(new URL("/", url));
        }
    },
};

async function previewPage(request, url, env, context) {
    if (STATIC_PAGES.has(url.pathname)) return env.ASSETS.fetch(request);

    const target = matchRoute(url.pathname);
    if (target === null) return missingPage(request, url, env, null);

    // A list and a profile are private until their owner says otherwise, so neither asks the API anything.
    const isPrivate = target.kind === "list" || target.kind === "user";
    const preview = isPrivate ? { status: "unavailable" } : await loadPreview(target, url, context);
    if (preview.status === "missing") {
        const heading = target.kind === "game" ? "Game not found" : "Giveaway not found";
        return missingPage(request, url, env, heading);
    }

    const meta = preview.status === "found" ? preview.meta : genericMeta();
    // An edition's or update's page shows its game, so search engines index the game's address instead.
    const canonicalId = target.kind === "game" ? (meta.canonicalId ?? target.id) : target.id;
    // A profile's address holds its handle, which no tag names.
    if (target.kind !== "user") meta.canonical = `${PUBLIC_ORIGIN}/${target.prefix}/${canonicalId}`;

    const shell = await env.ASSETS.fetch(new URL("/", url));
    if (!shell.ok) return shell;
    const body = request.method === "HEAD" ? null : withoutHome(withMeta(await shell.text(), renderMeta(meta)));
    return htmlResponse(body, 200, shell.headers, url);
}

// What the standalone page says for an unknown address, which a missing game or giveaway replaces with its own: the
// tab title, the h1, the lead, and the giant 404 behind the page. Those two pages keep the plain words they always had.
const NOT_FOUND_TITLE = "Page not found";
const NOT_FOUND_H1 = "<h1>This page rage-quit.</h1>";
const NOT_FOUND_LEAD =
    '<p class="lead">It was here a moment ago. Probably. The link may be broken, or the page may have moved.</p>';
const NOT_FOUND_BACKDROP = /<div class="backdrop" aria-hidden="true">.*?<\/div>\s*/s;
const MISSING_LEAD = '<p class="lead">The link may be outdated or the address may have changed.</p>';

/** The standalone error page, with status 404. A [heading] of null keeps the page as it is, for an unknown address. */
async function missingPage(request, url, env, heading) {
    // Pages gives HTML assets extensionless URLs. Fetch the template without redirecting the visitor.
    const asset = await env.ASSETS.fetch(new URL("/404", url));
    const template = request.method === "HEAD" ? null : await asset.text();
    const body =
        heading === null || template === null
            ? template
            : template
                  .replaceAll(NOT_FOUND_TITLE, heading)
                  .replace(NOT_FOUND_H1, `<h1>${heading}</h1>`)
                  .replace(NOT_FOUND_LEAD, MISSING_LEAD)
                  .replace(NOT_FOUND_BACKDROP, "");
    return htmlResponse(body, 404, asset.headers, url);
}

function htmlResponse(body, status, assetHeaders, url) {
    const headers = new Headers(assetHeaders);
    // Editing the HTML invalidates the original body's validators and length.
    headers.delete("content-length");
    headers.delete("etag");
    headers.delete("last-modified");
    // Pages turns the page's code links into this header, which would name Home's code for every other page.
    headers.delete("link");
    headers.set("content-type", "text/html; charset=utf-8");
    headers.set("cache-control", "public, max-age=0, must-revalidate");
    if (url.hostname.endsWith(".pages.dev")) headers.set("x-robots-tag", "noindex");

    return new Response(body, { status, headers });
}

/** The page kind and ID at [path], or null for an address the app cannot open. */
function matchRoute(path) {
    for (const route of ROUTES) {
        const match = route.pattern.exec(path);
        if (match) {
            if (route.kind === "list" || route.kind === "user") {
                return { kind: route.kind, prefix: route.prefix, id: match[1] };
            }
            const id = Number(match[1]);
            return id <= MAX_ID ? { kind: route.kind, prefix: route.prefix, id } : null;
        }
    }
    return null;
}

/**
 * The preview of [target]: `found` with its meta, `missing` when the API knows no such ID, or `unavailable` when it
 * could not be asked or did not answer usefully. Found and missing results are kept in this data center's cache.
 */
async function loadPreview(target, url, context) {
    if (!BACKEND_BASE_URL.startsWith("https://")) return { status: "unavailable" };
    const cache = globalThis.caches?.default;
    // A key on this site's own address, under a path no page uses; the cache is shared with the zone.
    const cacheKey = new Request(`${url.origin}/__preview-cache/${target.kind}/${target.id}`);
    const cached = cache ? await cache.match(cacheKey) : undefined;
    if (cached) return cached.json();

    const preview = await fetchPreview(target);
    if (cache && preview.status !== "unavailable") {
        const ttl =
            preview.status === "missing"
                ? MISSING_TTL_SECONDS
                : target.kind === "game"
                  ? GAME_TTL_SECONDS
                  : GIVEAWAY_TTL_SECONDS;
        const stored = new Response(JSON.stringify(preview), {
            headers: { "content-type": "application/json", "cache-control": `max-age=${ttl}` },
        });
        const write = cache.put(cacheKey, stored);
        if (context?.waitUntil) context.waitUntil(write);
        else await write;
    }
    return preview;
}

async function fetchPreview(target) {
    const apiUrl =
        target.kind === "game"
            ? `${BACKEND_BASE_URL}/v1/games/details?id=${target.id}`
            : target.kind === "event"
              ? `${BACKEND_BASE_URL}/v1/events`
              : `${BACKEND_BASE_URL}/v1/giveaways/${target.id}`;
    let response;
    try {
        response = await fetch(apiUrl, {
            // The app's own origin, so the request matches the API's public edge cache like the app's requests do.
            headers: { accept: "application/json", origin: PUBLIC_ORIGIN },
            signal: AbortSignal.timeout(API_TIMEOUT_MS),
        });
    } catch {
        return { status: "unavailable" };
    }
    if (target.kind === "giveaway" && response.status === 404) return { status: "missing" };
    if (!response.ok) return { status: "unavailable" };
    let data;
    try {
        data = await response.json();
    } catch {
        return { status: "unavailable" };
    }
    if (target.kind === "game") {
        // The API answers an unknown game with an empty list.
        if (!Array.isArray(data)) return { status: "unavailable" };
        if (data.length === 0) return { status: "missing" };
        const meta = gameMeta(data[0]);
        return meta ? { status: "found", meta } : { status: "unavailable" };
    }
    if (target.kind === "event") {
        if (!Array.isArray(data)) return { status: "unavailable" };
        const event = data.find(item => item?.id === Number(target.id));
        const name = text(event?.name, TITLE_MAX_LENGTH);
        // An event outside the current feed may still have a games list.
        if (!name) return { status: "found", meta: genericMeta() };
        return {
            status: "found",
            meta: {
                ...genericMeta(),
                title: `${name} | ${SITE_NAME}`,
                socialTitle: name,
                description: `Games featured at ${name}.`,
                image: igdbImage(event.logo?.url, "t_screenshot_big"),
            },
        };
    }
    const meta = giveawayMeta(data);
    return meta ? { status: "found", meta } : { status: "unavailable" };
}

/**
 * The preview of an API game, or null without a name. A shared edition or update keeps its own name and cover, so the
 * link card shows what was shared; only its canonical address is its game's.
 */
function gameMeta(game) {
    const name = text(game?.name, TITLE_MAX_LENGTH);
    if (!name) return null;
    // The API sends no images or text for an adult game, and a preview never shows them even if some arrive.
    const adult = game.adult === true;
    // The cover is the game's own key art; a game without one gets Braindance's share image.
    const cover = adult ? null : igdbImage(game.cover?.url, "t_cover_big_2x");
    const year = releaseYear(game.first_release_date);
    const summary = adult ? null : text(game.summary, Infinity);
    return {
        title: `${name} | ${SITE_NAME}`,
        socialTitle: name,
        description: summary
            ? truncate(summary, DESCRIPTION_MAX_LENGTH)
            : adult
              ? `${name}${year ? ` (${year})` : ""}: an adult game on ${SITE_NAME}.`
              : `${name}${year ? ` (${year})` : ""}: platforms, genres, where to buy, and similar games on ${SITE_NAME}.`,
        image: cover,
        imageAlt: cover ? `The cover of ${name}` : null,
        // Covers are portrait, which wide link cards would crop, so they get the compact card.
        largeImage: false,
        index: false,
        canonicalId: gameId(game.canonical_id),
    };
}

/** [value] when it is an ID the app opens, otherwise null. */
function gameId(value) {
    return Number.isInteger(value) && value > 0 && value <= MAX_ID ? value : null;
}

/** The preview of an API giveaway, or null without a title. */
function giveawayMeta(giveaway) {
    const title = text(giveaway?.title, TITLE_MAX_LENGTH);
    if (!title) return null;
    const worth = text(giveaway.worth, 20);
    const platforms = text(giveaway.platforms, 80);
    const ends = endDate(giveaway.end_date);
    const ended = typeof giveaway.status === "string" && giveaway.status.toLowerCase() === "expired";
    const facts = ended
        ? "This giveaway has ended."
        : `Free${worth && worth !== "N/A" ? ` (worth ${worth})` : ""}${platforms ? ` on ${platforms}` : ""}` +
          `${ends ? ` until ${ends}` : ""}.`;
    const description = text(giveaway.description, Infinity);
    const image =
        typeof giveaway.image === "string" && /^https:\/\/[^\s"'<>]+$/.test(giveaway.image) ? giveaway.image : null;
    return {
        title: `${title} | ${SITE_NAME}`,
        socialTitle: title,
        description: truncate(description ? `${facts} ${description}` : facts, DESCRIPTION_MAX_LENGTH),
        image,
        imageAlt: image ? title : null,
        largeImage: Boolean(image),
        index: false,
    };
}

function genericMeta() {
    return {
        title: SITE_NAME,
        socialTitle: SITE_NAME,
        description: DEFAULT_DESCRIPTION,
        image: null,
        imageAlt: null,
        largeImage: true,
        index: false,
    };
}

/** The head tags for [meta]; every value is escaped, since it comes from the API. */
function renderMeta(meta) {
    const image = meta.image ?? `${PUBLIC_ORIGIN}${DEFAULT_IMAGE_PATH}`;
    const imageAlt = meta.image ? meta.imageAlt : `${SITE_NAME}: Find what to play next`;
    const tags = [
        `<title>${escapeHtml(meta.title)}</title>`,
        `<meta name="description" content="${escapeHtml(meta.description)}">`,
    ];
    if (!meta.index) tags.push(`<meta name="robots" content="noindex">`);
    if (meta.canonical) tags.push(`<link rel="canonical" href="${escapeHtml(meta.canonical)}">`);
    tags.push(
        `<meta property="og:site_name" content="${SITE_NAME}">`,
        `<meta property="og:type" content="website">`,
        `<meta property="og:title" content="${escapeHtml(meta.socialTitle)}">`,
        `<meta property="og:description" content="${escapeHtml(meta.description)}">`,
    );
    if (meta.canonical) tags.push(`<meta property="og:url" content="${escapeHtml(meta.canonical)}">`);
    tags.push(`<meta property="og:image" content="${escapeHtml(image)}">`);
    if (imageAlt) tags.push(`<meta property="og:image:alt" content="${escapeHtml(imageAlt)}">`);
    const card = meta.image && !meta.largeImage ? "summary" : "summary_large_image";
    tags.push(`<meta name="twitter:card" content="${card}">`);
    return tags.map((tag) => `    ${tag}`).join("\n");
}

/** [page] with [tags] between the page-meta markers, or unchanged when it has no such block. */
function withMeta(page, tags) {
    const start = page.indexOf(META_START);
    const end = page.indexOf(META_END, start);
    if (start === -1 || end === -1) return page;
    return `${page.slice(0, start + META_START.length)}\n${tags}\n    ${page.slice(end)}`;
}

/** Home's page without what is only Home's: the links to its code and the banner it shows while loading. */
function withoutHome(page) {
    return emptied(emptied(page, PAGE_CODE_START, PAGE_CODE_END, "\n    "), HOME_FRAME_START, HOME_FRAME_END, "");
}

/** [page] with only [filler] between the markers [open] and [close], or unchanged when it has no such block. */
function emptied(page, open, close, filler) {
    const start = page.indexOf(open);
    const end = page.indexOf(close, start);
    if (start === -1 || end === -1) return page;
    return `${page.slice(0, start + open.length)}${filler}${page.slice(end)}`;
}

function escapeHtml(value) {
    return String(value)
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;")
        .replaceAll("'", "&#39;");
}

/** [value] as one line of text at most [maxLength] long, or null when it is not a non-blank string. */
function text(value, maxLength) {
    if (typeof value !== "string") return null;
    const line = value.replace(/\s+/g, " ").trim();
    if (!line) return null;
    return Number.isFinite(maxLength) ? truncate(line, maxLength) : line;
}

/** [value] cut at a word boundary to at most [maxLength] characters, ending with an ellipsis when cut. */
function truncate(value, maxLength) {
    if (value.length <= maxLength) return value;
    const cut = value.slice(0, maxLength - 1);
    const space = cut.lastIndexOf(" ");
    return `${(space > maxLength / 2 ? cut.slice(0, space) : cut).replace(/[\s,.;:]+$/, "")}…`;
}

function igdbImage(url, size) {
    if (typeof url !== "string") return null;
    const match = IGDB_IMAGE.exec(url);
    return match ? `https://images.igdb.com/igdb/image/upload/${size}/${match[1]}.jpg` : null;
}

function releaseYear(seconds) {
    if (!Number.isFinite(seconds)) return null;
    const year = new Date(seconds * 1000).getUTCFullYear();
    return Number.isFinite(year) ? year : null;
}

/** A GamerPower end date such as "2026-12-31 23:59:00" as "Dec 31, 2026", or null for "N/A" or anything else. */
function endDate(value) {
    const match = typeof value === "string" ? /^(\d{4})-(\d{2})-(\d{2})[ T]/.exec(value) : null;
    if (!match) return null;
    const month = Number(match[2]);
    const day = Number(match[3]);
    if (month < 1 || month > 12 || day < 1 || day > 31) return null;
    return `${MONTHS[month - 1]} ${day}, ${match[1]}`;
}
