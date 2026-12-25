// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Serves a built web distribution on localhost the way Cloudflare Pages does, for the browser smoke test.
// Usage: node serve.mjs <distribution directory> [port]. Prints the address it serves once it listens.
// - Addresses that _routes.json sends to the edge worker are answered by the distribution's own _worker.js.
// - Other addresses get their file, the page file of an extensionless address, a folder's index.html at the folder's
//   address with a trailing slash, or 404.html with status 404. A page's address with a trailing slash is redirected
//   with 308 to the address without it, and a folder's address without one, or its index.html, to the address with
//   the slash, keeping the query.
// - Responses carry the headers that _headers names for them. Pages' own files (_headers, _worker.js, ...) are not
//   served.
// The worker never reaches its API from here: this process answers every outgoing request with a network error.

import { readFileSync, statSync } from "node:fs";
import http from "node:http";
import { extname, join, resolve, sep } from "node:path";

globalThis.fetch = async () => {
    throw new TypeError("The test server makes no requests");
};

const dist = resolve(process.argv[2] ?? "");
const port = Number(process.argv[3] ?? 0);
const types = {
    ".html": "text/html; charset=utf-8",
    ".js": "text/javascript",
    ".css": "text/css",
    ".json": "application/json",
    ".svg": "image/svg+xml",
    ".png": "image/png",
    ".ico": "image/x-icon",
    ".woff2": "font/woff2",
    ".txt": "text/plain; charset=utf-8",
    ".xml": "application/xml",
};
const pagesFiles = new Set(["/_headers", "/_redirects", "/_routes.json", "/_worker.js"]);

const include = JSON.parse(readFileSync(join(dist, "_routes.json"), "utf8")).include;
const routedToWorker = (path) =>
    include.some((glob) =>
        glob.endsWith("/*") ? path.startsWith(glob.slice(0, -1)) || path === glob.slice(0, -2) : path === glob,
    );
const workerSource = readFileSync(join(dist, "_worker.js"), "utf8");
const worker = (await import(`data:text/javascript;base64,${Buffer.from(workerSource).toString("base64")}`)).default;

/** The `_headers` rules for paths on this site, as [pattern, headers] pairs. Rules for other hosts are left out. */
const headerRules = readFileSync(join(dist, "_headers"), "utf8")
    .split("\n")
    .reduce((rules, line) => {
        const pattern = line
            .trim()
            .replace(/[.+?^${}()|[\]\\]/g, "\\$&")
            .replaceAll("*", ".*");
        if (line.startsWith("/")) rules.push([new RegExp(`^${pattern}$`), []]);
        else if (line.startsWith("http")) rules.push([null, []]);
        else if (/^\s+\S/.test(line) && rules.length)
            rules.at(-1)[1].push(
                line
                    .trim()
                    .split(/:\s*(.*)/s)
                    .slice(0, 2),
            );
        return rules;
    }, [])
    .filter(([pattern]) => pattern);

function file(path) {
    const full = resolve(dist, `.${path}`);
    if (!full.startsWith(dist + sep)) return null;
    try {
        return statSync(full).isFile() ? full : null;
    } catch {
        return null;
    }
}

/**
 * A static asset, as Pages serves it: the file, the page file of an extensionless address, or the 404 page. A null
 * path, one that cannot be decoded, is not found.
 */
function asset(path) {
    const found =
        path === null || pagesFiles.has(path)
            ? null
            : path === "/"
              ? file("/index.html")
              : path.endsWith("/")
                ? file(`${path}index.html`)
                : (file(path) ?? file(`${path}.html`));
    const status = found ? 200 : 404;
    const body = readFileSync(found ?? join(dist, "404.html"));
    const headers = new Headers({ "content-type": types[extname(found ?? "404.html")] ?? "application/octet-stream" });
    for (const [pattern, values] of headerRules) {
        if (pattern.test(path)) for (const [name, value] of values) headers.set(name, value);
    }
    return new Response(body, { status, headers });
}

/**
 * Pages' redirect of a page's address with a trailing slash, such as /discover/, to the address without it, and of a
 * folder's address without one, such as /privacy, to the address with it, or null. A folder's own index.html is served
 * at its slash address and its own address is sent there, as Pages does.
 */
function slashRedirect(path, search) {
    if (path === "/") return null;
    // Pages also sends a folder's index.html, such as /privacy/index.html, to the folder's address.
    if (path !== "/index.html" && path.endsWith("/index.html") && file(path)) {
        const folder = path.slice(0, -"index.html".length);
        return new Response(null, { status: 308, headers: { location: `${folder}${search}` } });
    }
    if (!path.endsWith("/")) {
        if (pagesFiles.has(path) || file(path) || file(`${path}.html`) || !file(`${path}/index.html`)) return null;
        return new Response(null, { status: 308, headers: { location: `${path}/${search}` } });
    }
    if (pagesFiles.has(path.slice(0, -1))) return null;
    if (file(`${path}index.html`) || !file(`${path.slice(0, -1)}.html`)) return null;
    return new Response(null, { status: 308, headers: { location: `${path.slice(0, -1)}${search}` } });
}

const env = {
    ASSETS: {
        fetch: async (input) => asset(new URL(input instanceof Request ? input.url : input).pathname),
    },
};

const server = http.createServer(async (request, response) => {
    const url = new URL(request.url, `http://${request.headers.host}`);
    let path;
    try {
        path = decodeURIComponent(url.pathname);
    } catch {
        path = null;
    }
    const answer =
        path === null
            ? asset(null)
            : routedToWorker(url.pathname)
              ? await worker.fetch(new Request(url, { method: request.method }), env, { waitUntil() {} })
              : (slashRedirect(path, url.search) ?? asset(path));
    response.writeHead(answer.status, Object.fromEntries(answer.headers));
    response.end(request.method === "HEAD" ? undefined : Buffer.from(await answer.arrayBuffer()));
});
server.listen(port, "127.0.0.1", () => console.log(`http://localhost:${server.address().port}`));
