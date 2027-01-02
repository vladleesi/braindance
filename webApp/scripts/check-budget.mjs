// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Checks a production distribution against the web performance budget (items P1 to P5 of the web app plan), with no
// dependencies. Sizes are gzip at level 9, as a CDN serves them at best.
// Usage: node scripts/check-budget.mjs <dist directory> <page file>=<page module>...
// Gradle passes the page module each page file opens (webPages in build.gradle.kts), such as
// index.html=src/app/pages/HomePage.tsx, which P5 checks the page's code links against.

import { existsSync, readdirSync, readFileSync, statSync } from "node:fs";
import { join, relative, resolve, sep } from "node:path";
import { gzipSync } from "node:zlib";

const KB = 1024;
const LIMITS = {
    // P1: everything Home needs before its first content. Raised from 500 KB to 530 KB for the 0.40.0 library, with
    // the owner's approval: after trimming, the initial load measured 521.8 KB (484.5 KB without the library), so the
    // excess of 21.8 KB was rounded up to 30 KB. Raised to 531 KB on 2026-12-20, with the owner's approval: the shared
    // editions rule in Kotlin and the header's alpha label took it from 529.9 KB to 530.2 KB. Raised to 532 KB on
    // 2026-12-21, with the owner's approval: the About, Changelog, and Roadmap routes, their links in the footer and
    // account menu, and their strings took it from 530.6 KB to 531.8 KB. Raised to 556 KB on 2026-12-22, with the
    // owner's approval: public profiles in 0.40.0 (their Kotlin models, repository, and view models) took it from
    // 531.0 KB to 551.5 KB, and the game details change needs room beside them. Raised to 557 KB on 2026-12-23, with
    // the owner's approval: signing out at once, with the pending-revoke marker that keeps a browser signed out after a
    // failed revoke and the retries that send it again, took it to 556.5 KB (569,843 bytes against the 569,344 of 556
    // KB), after about 650 bytes of savings that change no behaviour. Raised to 561 KB on 2026-12-29, with the owner's
    // approval: the import of many games, with its view model, saver and facade, took it from 547.4 KB to 561.0 KB.
    // Raised to 562 KB on 2026-12-30, with the owner's approval: the import's handling of a lost session, a retry after
    // a stop, another account and pages left open took it past 561 KB. Raised to 564 KB on 2026-12-30, with the owner's
    // approval: the import's handling of what overlaps it and of what its result can claim took it to just over 563 KB.
    // Raised to 565 KB on 2026-12-30, with the owner's approval: the import page's shared code together with the shared
    // tab head took it to 564.1 KB. Raised to 577 KB on 2026-12-30, with the owner's approval of at most 580 KB for the
    // import and the game log together: the log's shared rules, view model and facade took it to 576.2 KB. Raised to
    // 588 KB on 2026-12-31, with the owner's approval of at most 588 KB for the pasted list: its look-up, questions and
    // review in Kotlin took it to 587.0 KB. Raised to 592 KB on 2026-12-31, with the owner's approval of at most 592 KB
    // for the undo of an import: its steps, state and facade took it to 590.4 KB.
    initial: 592 * KB,
    initialTarget: 400 * KB,
    // P2: the Kotlin part of the bundle. Raised from 350 KB to 390 KB for the 0.40.0 library, with the owner's
    // approval: after trimming, the chunk measured 384.0 KB (347.7 KB without the library), so the excess of 34.0 KB was
    // rounded up to 40 KB. Raised to 414 KB on 2026-12-22, with the owner's approval: public profiles in 0.40.0 took
    // the chunk from 389.7 KB to 410.1 KB, and the game details change needs room beside them. Raised to 416 KB on
    // 2026-12-23, with the owner's approval: signing out at once, with the pending-revoke marker and its retries, took
    // it to 414.8 KB (424,715 bytes against the 423,936 of 414 KB), after about 650 bytes of savings that change no
    // behaviour. Raised to 420 KB on 2026-12-29, with the owner's approval: the import's view model, saver and facade
    // took it from 406.1 KB to 419.6 KB. Raised to 421 KB on 2026-12-30, with the owner's approval: the import's
    // checks of what the server answers and of what a review read took it to 420.4 KB. Raised to 422 KB on 2026-12-30,
    // with the owner's approval: its handling of what overlaps it and of what its result can claim took it to 421.6 KB.
    // Raised to 423 KB on 2026-12-30, with the owner's approval: taking only the overview's validator for a change,
    // reading the counts again after one and telling each batch of an import apart took it to 422.2 KB. Raised to 435 KB
    // on 2026-12-30, with the owner's approval of at most 439 KB for the import and the game log together: the log's
    // shared rules, view model and facade took it to 434.5 KB. Raised to 446 KB on 2026-12-31, with the owner's
    // approval of at most 446 KB for the pasted list: its look-up, questions and review took it to 445.3 KB. Raised to
    // 450 KB on 2026-12-31, with the owner's approval of at most 450 KB for the undo of an import: its steps, state and
    // facade took it to 448.7 KB.
    kotlin: 450 * KB,
    // P3: each page chunk loaded later, and all CSS. CSS raised from 40 KB to 42 KB on 2026-12-30, with the owner's
    // approval of at most 44 KB for the game log and what is left of the import: the log's line and editor took it to
    // 41.4 KB. Raised to 43 KB on 2026-12-31, within that approval: the questions of a file and how it was read took
    // it to 42.2 KB.
    lazyChunk: 50 * KB,
    css: 43 * KB,
    // The reader of an imported file or list, a worker the import page starts. No import() names it, so it is looked
    // for by name. Added on 2026-12-31 with the first page that starts it, when it measured 11.6 KB. Raised to 13 KB
    // on 2026-12-31: telling apart what it cannot read exactly took it to 12.4 KB. Raised to 15 KB on 2026-12-31, with
    // the owner's approval: reading the files of Backloggd, HowLongToBeat, and Grouvee by their columns took it over 13
    // KB. Raised to 16 KB on 2027-01-01, with the owner's approval: reading Playnite's file took it over 15 KB. It
    // loads only when a list or a file is read.
    worker: 16 * KB,
    // P4: the four self-hosted Poppins weights, about 7.8 KB each.
    fontCount: 4,
    fontFile: 12 * KB,
};

const dist = resolve(process.argv[2] ?? "build/dist/web");
// The name Vite gives a page module's chunk, by page file: HomePage for src/app/pages/HomePage.tsx.
const pageChunkNames = new Map(
    process.argv.slice(3).map((pair) => {
        const [file = "", module = ""] = pair.split("=");
        return [
            file,
            module
                .split("/")
                .pop()
                ?.replace(/\.tsx?$/, "") ?? "",
        ];
    }),
);
const html = readFileSync(join(dist, "index.html"), "utf8");
const failures = [];
const rows = [];

const raw = (file) => statSync(join(dist, file)).size;
const gzip = (file) => gzipSync(readFileSync(join(dist, file)), { level: 9 }).length;
const kb = (bytes) => `${(bytes / KB).toFixed(1)} KB`;

function measure(group, file) {
    const row = { group, file, raw: raw(file), gzip: gzip(file) };
    rows.push(row);
    return row;
}

// The base path, which every file the page names starts with.
const base = html.match(/<script type="module" crossorigin src="([^"]*?)assets\//)?.[1] ?? "/";

/** The distribution path of [url] from a page, which carries the base path. */
function fromPage(url) {
    return url.startsWith(base) ? url.slice(base.length) : url.replace(/^\//, "");
}

// Minified chunks quote module paths with ", ', or `.
const staticImport = /\b(?:import|export)\s*(?:[^'"`();]*?\bfrom\s*)?["'`](\.\.?\/[^"'`]+)["'`]/g;
const dynamicImport = /\bimport\(\s*["'`](\.\.?\/[^"'`]+)["'`]\s*\)/g;

function imports(file, pattern) {
    const text = readFileSync(join(dist, file), "utf8");
    const folder = file.slice(0, file.lastIndexOf("/") + 1);
    return [...text.matchAll(pattern)].map((match) => relative(dist, resolve(dist, folder, match[1] ?? "")));
}

/** [roots] and every file they import statically. */
function staticGraph(roots) {
    const seen = new Set();
    const queue = [...roots];
    while (queue.length > 0) {
        const file = queue.shift();
        if (seen.has(file)) continue;
        seen.add(file);
        if (file.endsWith(".js")) queue.push(...imports(file, staticImport));
    }
    return seen;
}

// P1: the page, its stylesheets, and the entry with everything it imports statically.
const entries = [...html.matchAll(/<script type="module" crossorigin src="([^"]+)"/g)].map((m) => fromPage(m[1]));
const styles = [...html.matchAll(/<link rel="stylesheet" crossorigin href="([^"]+)"/g)].map((m) => fromPage(m[1]));
if (entries.length !== 1) failures.push(`index.html must load one module script, found ${entries.length}`);
const initial = staticGraph([...entries, ...styles]);
let initialGzip = gzipSync(Buffer.from(html), { level: 9 }).length;
rows.push({ group: "initial", file: "index.html", raw: Buffer.byteLength(html), gzip: initialGzip });
for (const file of [...initial].sort()) initialGzip += measure("initial", file).gzip;

// P2: the Kotlin library's chunk, which Vite's configuration names "kotlin". It holds the Kotlin compiler's output only:
// @js-joda/core, the npm package kotlinx-datetime imports, has its own chunk and counts in P1 like React.
const assets = readdirSync(join(dist, "assets"));
const jodaChunks = assets.filter((name) => /^js-joda-.*\.js$/.test(name)).map((name) => `assets/${name}`);
const kotlinChunks = assets.filter((name) => /^kotlin-.*\.js$/.test(name)).map((name) => `assets/${name}`);
if (kotlinChunks.length !== 1) failures.push(`expected one Kotlin chunk, found ${kotlinChunks.length}`);
const kotlinGzip = kotlinChunks.reduce((sum, file) => sum + gzip(file), 0);

// P3: each page chunk loaded later, with what it adds beyond the initial files.
const lazyRoots = new Set();
for (const file of initial)
    if (file.endsWith(".js")) for (const target of imports(file, dynamicImport)) lazyRoots.add(target);
const lazy = [];
for (const root of [...lazyRoots].sort()) {
    const added = [...staticGraph([root])].filter((file) => !initial.has(file));
    const size = added.reduce((sum, file) => sum + gzip(file), 0);
    lazy.push({ root, added, size });
    measure("lazy", root);
}
const workers = assets.filter((name) => /^reader\.worker-.*\.js$/.test(name)).map((name) => `assets/${name}`);
if (workers.length !== 1) failures.push(`expected one reader worker, found ${workers.length}`);
const workerGzip = workers.reduce((sum, file) => sum + measure("worker", file).gzip, 0);
const cssFiles = assets.filter((name) => name.endsWith(".css")).map((name) => `assets/${name}`);
const cssGzip = cssFiles.reduce((sum, file) => sum + gzip(file), 0);

// P4: fonts are the self-hosted Poppins files, and nothing asks Google Fonts.
const fonts = assets.filter((name) => name.endsWith(".woff2"));
for (const font of fonts) measure("font", `assets/${font}`);
if (fonts.length > LIMITS.fontCount)
    failures.push(`P4: ${fonts.length} font files in assets, at most ${LIMITS.fontCount}`);
for (const font of fonts) {
    if (!/^poppins-v24-[4-7]00-/.test(font)) failures.push(`P4: unexpected font ${font}`);
    if (raw(`assets/${font}`) > LIMITS.fontFile) failures.push(`P4: ${font} is over ${kb(LIMITS.fontFile)}`);
}
for (const file of walk(dist)) {
    if (!/\.(html|js|css)$/.test(file)) continue;
    if (/fonts\.(googleapis|gstatic)\.com/.test(readFileSync(join(dist, file), "utf8"))) {
        failures.push(`P4: ${file} refers to Google Fonts`);
    }
}

// P5: no hints added by hand. Vite's own modulepreload links name only files the entry imports statically. Each fixed
// page also carries, between page-code markers right before the end of its head, a modulepreload link for its own lazy
// page chunk and then for every file that chunk imports statically beyond the entry's. Nothing else is hinted: no
// other kind of link, no CSS, no dynamic import, and no other page's code: the first link must be the chunk of the page
// module the page file opens, and sign-in and account code appears only in the sign-in page, which names it.
// A page file that is not an app page, the standalone 404 page and the legal pages, loads no app code and has no page
// code block. It is held to a stricter rule instead: no script of any kind, and no preload, modulepreload, prefetch,
// preconnect, dns-prefetch or prerender link. A page that should carry app code fails that rule by its script, so the
// exemption cannot hide a missing block.
const MARKER_START = "<!-- page-code:start -->";
const MARKER_END = "<!-- page-code:end -->";
const pageCodeLink = /^<link rel="modulepreload" crossorigin href="([^"]+)">$/;
// The pages whose own code, by chunk name, may include each sign-in chunk. Sign-in and security is a part of Settings
// that loads its own chunk when it opens, so no page names it, and Settings never names the sign-in chunks.
const AUTH_CHUNK_PAGES = {
    SignInPage: ["SignInPage"],
    SecurityPage: [],
    AuthParts: ["SignInPage"],
};
const pageCode = [];

function checkHints(name) {
    const page = readFileSync(join(dist, name), "utf8");
    const pageEntries = [...page.matchAll(/<script type="module" crossorigin src="([^"]+)"/g)].map((m) =>
        fromPage(m[1]),
    );
    const pageStyles = [...page.matchAll(/<link rel="stylesheet" crossorigin href="([^"]+)"/g)].map((m) =>
        fromPage(m[1]),
    );
    const pageInitial = staticGraph([...pageEntries, ...pageStyles]);
    const starts = page.split(MARKER_START).length - 1;
    const ends = page.split(MARKER_END).length - 1;
    const startIndex = page.indexOf(MARKER_START);
    const endIndex = page.indexOf(MARKER_END);
    const hasBlock =
        starts === 1 &&
        ends === 1 &&
        startIndex < endIndex &&
        /^\s*<\/head>/.test(page.slice(endIndex + MARKER_END.length));
    if (!hasBlock) failures.push(`P5: ${name} needs one page-code block right before the end of its head`);
    const blockLinks = hasBlock
        ? [...page.slice(startIndex + MARKER_START.length, endIndex).matchAll(/<[^>]*>/g)].map((m) => m[0])
        : [];

    for (const match of page.matchAll(/<link\b[^>]*\brel="([^"]+)"[^>]*>/g)) {
        const rel = match[1] ?? "";
        const inBlock = hasBlock && match.index > startIndex && match.index < endIndex;
        if (/\b(preload|preconnect|dns-prefetch|prefetch|prerender)\b/.test(rel)) {
            failures.push(`P5: ${name} has a ${rel} link: ${match[0]}`);
        }
        if (rel === "modulepreload" && !inBlock) {
            const href = match[0].match(/href="([^"]+)"/)?.[1] ?? "";
            if (!pageInitial.has(fromPage(href)))
                failures.push(`P5: ${name} has a modulepreload of a file the entry does not import: ${href}`);
        }
    }

    if (!hasBlock || blockLinks.length === 0) {
        if (hasBlock) failures.push(`P5: the page-code block of ${name} is empty`);
        return;
    }
    const files = [];
    for (const tag of blockLinks) {
        const href = tag.match(pageCodeLink)?.[1];
        if (href === undefined || !href.startsWith(base)) {
            failures.push(`P5: the page-code block of ${name} holds ${tag}, not a modulepreload link under ${base}`);
            continue;
        }
        files.push(href.slice(base.length));
    }
    const expectedChunk = pageChunkNames.get(name);
    if (expectedChunk === undefined) failures.push(`P5: no page module is known for ${name}`);
    for (const file of files) {
        const authChunk = file.match(/^assets\/(SignInPage|SecurityPage|AuthParts)-/)?.[1];
        if (authChunk !== undefined && !AUTH_CHUNK_PAGES[authChunk]?.includes(expectedChunk ?? "")) {
            failures.push(
                `P5: the page-code block of ${name} names ${file}, which only the sign-in and account pages may name`,
            );
        }
    }
    const [root, ...rest] = files;
    if (
        expectedChunk !== undefined &&
        !new RegExp(`^assets/${expectedChunk}-[A-Za-z0-9_-]{8,}\\.js$`).test(root ?? "")
    ) {
        failures.push(`P5: the page-code block of ${name} starts with ${root}, not the chunk of ${expectedChunk}`);
    }
    if (root === undefined || !lazyRoots.has(root)) {
        failures.push(`P5: the page-code block of ${name} starts with ${root}, which is not a lazy page chunk`);
        return;
    }
    const closure = [...staticGraph([root])].filter((file) => file.endsWith(".js") && !pageInitial.has(file));
    for (const file of rest) {
        if (!closure.includes(file))
            failures.push(`P5: the page-code block of ${name} names ${file}, which ${root} does not need`);
    }
    for (const file of closure) {
        if (!files.includes(file))
            failures.push(`P5: the page-code block of ${name} lacks ${file}, which ${root} needs`);
    }
    if (new Set(files).size !== files.length) failures.push(`P5: the page-code block of ${name} names a file twice`);
    pageCode.push({ name, files, size: files.reduce((sum, file) => sum + gzip(file), 0) });
}

const HINT_RELS = /^(?:preload|modulepreload|prefetch|preconnect|dns-prefetch|prerender)$/i;

/** A page file that loads no app code: no script at all, and no link that asks the browser to fetch ahead. */
function checkNoAppCode(name) {
    const page = readFileSync(join(dist, name), "utf8");
    if (/<script\b/i.test(page)) failures.push(`P5: ${name} loads no app code, so it must contain no script`);
    for (const [tag] of page.matchAll(/<link\b[^>]*>/gi)) {
        const rel = tag.match(/\brel\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))/i);
        const kinds = (rel?.[1] ?? rel?.[2] ?? rel?.[3] ?? "").split(/\s+/);
        if (kinds.some((kind) => HINT_RELS.test(kind))) failures.push(`P5: ${name} has a hint link: ${tag}`);
    }
}

// Every page file, in folders too: the library's pages are library/<x>.html. An app page is one that the build names a
// page module for.
for (const name of [...walk(dist)]
    .map((file) => file.split(sep).join("/"))
    .filter((file) => file.endsWith(".html"))
    .sort()) {
    if (pageChunkNames.has(name)) checkHints(name);
    else checkNoAppCode(name);
}

function* walk(folder) {
    for (const name of readdirSync(folder)) {
        const path = join(folder, name);
        if (statSync(path).isDirectory()) yield* walk(path);
        else yield relative(dist, path);
    }
}

// Report
console.log("file".padEnd(58), "raw".padStart(10), "gzip -9".padStart(10));
for (const row of rows)
    console.log(`${row.group.padEnd(8)}${row.file.padEnd(50)}`, kb(row.raw).padStart(10), kb(row.gzip).padStart(10));
console.log("");
console.log(`P1 initial load: ${kb(initialGzip)} (limit ${kb(LIMITS.initial)}, target ${kb(LIMITS.initialTarget)})`);
console.log(`P2 Kotlin chunk: ${kb(kotlinGzip)} (limit ${kb(LIMITS.kotlin)})`);
const jodaGzip = jodaChunks.reduce((sum, file) => sum + gzip(file), 0);
console.log(`   with @js-joda/core, which the Kotlin library needs: ${kb(kotlinGzip + jodaGzip)}`);
for (const chunk of lazy) {
    console.log(
        `P3 page chunk ${chunk.root}: ${kb(chunk.size)} with ${chunk.added.length} file(s) (limit ${kb(LIMITS.lazyChunk)})`,
    );
}
console.log(`P3 reader worker: ${kb(workerGzip)} (limit ${kb(LIMITS.worker)})`);
console.log(`P3 all CSS: ${kb(cssGzip)} (limit ${kb(LIMITS.css)})`);
for (const entry of pageCode) {
    console.log(`P5 page code ${entry.name}: ${kb(entry.size)} with ${entry.files.length} file(s) preloaded`);
}

if (initialGzip > LIMITS.initial) failures.push(`P1: initial load ${kb(initialGzip)} is over ${kb(LIMITS.initial)}`);
if (kotlinGzip > LIMITS.kotlin) failures.push(`P2: Kotlin chunk ${kb(kotlinGzip)} is over ${kb(LIMITS.kotlin)}`);
for (const chunk of lazy) {
    if (chunk.size > LIMITS.lazyChunk)
        failures.push(`P3: ${chunk.root} adds ${kb(chunk.size)}, over ${kb(LIMITS.lazyChunk)}`);
}
if (workerGzip > LIMITS.worker) failures.push(`P3: the worker ${kb(workerGzip)} is over ${kb(LIMITS.worker)}`);
if (cssGzip > LIMITS.css) failures.push(`P3: CSS ${kb(cssGzip)} is over ${kb(LIMITS.css)}`);
if (!existsSync(join(dist, "assets"))) failures.push("no assets folder");

if (failures.length > 0) {
    console.error(`\nBudget failed:\n${failures.map((failure) => `- ${failure}`).join("\n")}`);
    process.exit(1);
}
console.log("\nBudget met.");
