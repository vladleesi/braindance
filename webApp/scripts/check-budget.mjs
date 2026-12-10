// SPDX-License-Identifier: MPL-2.0

// Checks a production distribution against the web performance budget (items P1 to P5 of the web app plan), with no
// dependencies. Sizes are gzip at level 9, as a CDN serves them at best.
// Usage: node scripts/check-budget.mjs <dist directory>

import { existsSync, readdirSync, readFileSync, statSync } from "node:fs";
import { join, relative, resolve } from "node:path";
import { gzipSync } from "node:zlib";

const KB = 1024;
const LIMITS = {
    // P1: everything Home needs before its first content.
    initial: 500 * KB,
    initialTarget: 400 * KB,
    // P2: the Kotlin part of the bundle.
    kotlin: 350 * KB,
    // P3: each page chunk loaded later, and all CSS.
    lazyChunk: 50 * KB,
    css: 40 * KB,
    // P4: the four self-hosted Poppins weights, about 7.8 KB each.
    fontCount: 4,
    fontFile: 12 * KB,
};

const dist = resolve(process.argv[2] ?? "build/dist/web");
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

/** The distribution path of [url] from index.html, which carries the base path. */
function fromPage(url) {
    const base = html.match(/<script type="module" crossorigin src="([^"]*?)assets\//)?.[1] ?? "/";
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

// P5: no hints added by hand. Vite's own modulepreload links name only files the entry imports statically.
for (const match of html.matchAll(/<link\b[^>]*\brel="([^"]+)"[^>]*>/g)) {
    const rel = match[1] ?? "";
    if (/\b(preload|preconnect|dns-prefetch|prefetch|prerender)\b/.test(rel)) {
        failures.push(`P5: index.html has a ${rel} link: ${match[0]}`);
    }
    if (rel === "modulepreload") {
        const href = match[0].match(/href="([^"]+)"/)?.[1] ?? "";
        if (!initial.has(fromPage(href)))
            failures.push(`P5: modulepreload of a file the entry does not import: ${href}`);
    }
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
console.log(`P3 all CSS: ${kb(cssGzip)} (limit ${kb(LIMITS.css)})`);

if (initialGzip > LIMITS.initial) failures.push(`P1: initial load ${kb(initialGzip)} is over ${kb(LIMITS.initial)}`);
if (kotlinGzip > LIMITS.kotlin) failures.push(`P2: Kotlin chunk ${kb(kotlinGzip)} is over ${kb(LIMITS.kotlin)}`);
for (const chunk of lazy) {
    if (chunk.size > LIMITS.lazyChunk)
        failures.push(`P3: ${chunk.root} adds ${kb(chunk.size)}, over ${kb(LIMITS.lazyChunk)}`);
}
if (cssGzip > LIMITS.css) failures.push(`P3: CSS ${kb(cssGzip)} is over ${kb(LIMITS.css)}`);
if (!existsSync(join(dist, "assets"))) failures.push("no assets folder");

if (failures.length > 0) {
    console.error(`\nBudget failed:\n${failures.map((failure) => `- ${failure}`).join("\n")}`);
    process.exit(1);
}
console.log("\nBudget met.");
