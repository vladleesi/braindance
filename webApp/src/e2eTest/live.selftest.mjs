// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Proves the live mode of smoke.test.mjs on this computer alone. Three local servers stand in for the deployed site
// (site.localhost, which refuses any request without the service token, as Cloudflare Access does), its API
// (localhost, since the app accepts plain HTTP only there), and a host the page's policy never names (other.localhost).
// The site is a copy of the production distribution whose API address points at the local API, served by serve.mjs
// behind a proxy that records what reaches it. Nothing leaves this computer.
// Run: WEB_E2E_DIST=<a production distribution> node --test webApp/src/e2eTest/live.selftest.mjs

import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { cpSync, mkdtempSync, readdirSync, readFileSync, rmSync, statSync, writeFileSync } from "node:fs";
import http from "node:http";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { after, before, describe, it } from "node:test";
import { fileURLToPath } from "node:url";

const here = fileURLToPath(new URL(".", import.meta.url));
const source = process.env.WEB_E2E_DIST ?? join(here, "../../build/dist/web");
const ACCESS = { id: "selftest-access-id.access", secret: "selftest-access-secret-value" };
const work = mkdtempSync(join(tmpdir(), "braindance-live-selftest-"));
const dist = join(work, "dist");

/** A server on 127.0.0.1 that records every request and answers with [handler]. */
async function recordingServer(handler) {
    const requests = [];
    const server = http.createServer((request, response) => {
        const chunks = [];
        request.on("data", (chunk) => chunks.push(chunk));
        request.on("end", () => {
            const entry = { method: request.method, path: request.url, headers: request.headers };
            requests.push(entry);
            handler(request, response, Buffer.concat(chunks));
        });
    });
    await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
    return { server, requests, port: server.address().port };
}

function json(response, status, body, headers = {}) {
    response.writeHead(status, { "content-type": "application/json", ...headers });
    response.end(JSON.stringify(body));
}

const GAMES = [
    { id: 101, name: "Selftest Alpha" },
    { id: 102, name: "Selftest Beta" },
    { id: 103, name: "Selftest Gamma" },
];

let site;
let api;
let other;
let files;
let scenario = "none";
let siteOrigin;
// The public address in the pages' canonical links, which stands for the staging host in a real run.
let publicOrigin;

/** The answers the app's read-only screens ask for, in the contract's shapes. */
function apiAnswer(request, response) {
    const url = new URL(request.url, "http://localhost");
    const cors = {
        "access-control-allow-origin": siteOrigin,
        "access-control-allow-credentials": "true",
        vary: "Origin",
    };
    if (request.method === "OPTIONS") {
        // Any requested header is allowed, so a token sent to the API would arrive here and fail the test.
        const asked = request.headers["access-control-request-headers"] ?? "";
        response.writeHead(204, {
            ...cors,
            "access-control-allow-methods": "GET",
            "access-control-allow-headers": asked,
        });
        return response.end();
    }
    const id = Number(url.searchParams.get("id"));
    const answers = {
        "/v1/games/trending": GAMES.map(({ id, name }) => ({ id, name, reason: "new_release" })),
        "/v1/games/anticipated": GAMES,
        "/v1/games/this-week": [],
        "/v1/games/top-of-year": { year: 2026, games: GAMES },
        "/v1/games/all-time": GAMES,
        "/v1/giveaways": [{ id: 7, title: "Selftest Giveaway", type: "Game", status: "Active" }],
        "/v1/giveaways/7": { id: 7, title: "Selftest Giveaway", type: "Game", status: "Active" },
        "/v1/events": [{ id: 3, name: "Selftest Showcase", start_time: 4102444800 }],
        "/v1/events/games": [],
        "/v1/games/details": GAMES.filter((game) => game.id === id).map((game) => ({ ...game, summary: "A game." })),
        "/v1/games/recommendations": [],
        "/v1/games/search": [{ id: 104, name: "Zelda Selftest" }],
    };
    if (url.pathname in answers) return json(response, 200, answers[url.pathname], cors);
    json(response, 404, { error: { code: "not_found", message: "Not found" } }, cors);
}

/** Forwards to serve.mjs what carries the service token, as Access would, and refuses the rest. */
function siteAnswer(request, response) {
    if (
        request.headers["cf-access-client-id"] !== ACCESS.id ||
        request.headers["cf-access-client-secret"] !== ACCESS.secret
    ) {
        response.writeHead(403, { "content-type": "text/plain" });
        return response.end("Access refused the request");
    }
    const forward = http.request(
        { host: "127.0.0.1", port: files.port, path: request.url, method: request.method, headers: request.headers },
        (answer) => {
            const chunks = [];
            answer.on("data", (chunk) => chunks.push(chunk));
            answer.on("end", () => {
                let body = Buffer.concat(chunks);
                if (request.url.startsWith("/assets/index-") && request.url.endsWith(".js")) {
                    body = Buffer.concat([body, Buffer.from(injected())]);
                }
                const headers = { ...answer.headers };
                delete headers["content-length"];
                response.writeHead(answer.statusCode, headers);
                response.end(request.method === "HEAD" ? undefined : body);
            });
        },
    );
    forward.on("error", () => {
        response.writeHead(502);
        response.end();
    });
    forward.end();
}

/** What a broken build would do on the sign-in page, for the scenarios that must fail the journey. */
function injected() {
    if (scenario === "other-host") {
        return `\nif (location.pathname === "/sign-in") location.assign("http://other.localhost:${other.port}/");\n`;
    }
    if (scenario === "post") {
        const post = `fetch("http://localhost:${api.port}/v1/selftest", { method: "POST", body: "x" }).catch(() => {})`;
        return `\nif (location.pathname === "/sign-in") ${post};\n`;
    }
    return "";
}

/** The production distribution with its API address replaced by the local API's. */
function copyDistribution() {
    cpSync(source, dist, { recursive: true });
    const index = readFileSync(join(dist, "index.html"), "utf8");
    const policy = index.match(/<meta http-equiv="Content-Security-Policy"\s+content="([^"]*)"/)?.[1] ?? "";
    // The API is the first source after 'self': the build adds Google Analytics' and Sentry's hosts only after it.
    const origin = (policy.split(";").find((part) => part.trim().startsWith("connect-src ")) ?? "")
        .trim()
        .split(/\s+/)
        .find((part) => part.startsWith("https://"));
    assert.ok(origin, `${source} must be a production-form distribution that names an API`);
    publicOrigin = index.match(/<link rel="canonical" href="(https:\/\/[^/"]+)/)?.[1];
    assert.ok(publicOrigin, "the page names its public address");
    const walk = (dir) =>
        readdirSync(dir).flatMap((name) => {
            const path = join(dir, name);
            return statSync(path).isDirectory() ? walk(path) : [path];
        });
    for (const path of walk(dist).filter((file) => /\.(html|js)$/.test(file))) {
        const text = readFileSync(path, "utf8");
        if (text.includes(origin)) writeFileSync(path, text.replaceAll(origin, `http://localhost:${api.port}`));
    }
}

async function startFiles() {
    const child = spawn(process.execPath, [join(here, "serve.mjs"), dist], { stdio: ["ignore", "pipe", "inherit"] });
    const url = await new Promise((resolve, reject) => {
        child.stdout.once("data", (data) => resolve(String(data).trim()));
        child.once("exit", (code) => reject(new Error(`serve.mjs stopped (${code})`)));
    });
    return { child, port: Number(new URL(url).port) };
}

/** Runs the live mode against the local servers and returns its exit code, output, and artefact directory. */
async function runLiveMode() {
    const artifacts = mkdtempSync(join(work, "artifacts-"));
    // Without the parent runner's context, the child reports in plain text rather than to this runner.
    const { NODE_TEST_CONTEXT, ...environment } = process.env;
    const child = spawn(process.execPath, ["--test", "--test-reporter=tap", join(here, "smoke.test.mjs")], {
        env: {
            ...environment,
            WEB_E2E_MODE: "live",
            WEB_E2E_BASE_URL: siteOrigin,
            WEB_E2E_ACCESS_ID: ACCESS.id,
            WEB_E2E_ACCESS_SECRET: ACCESS.secret,
            WEB_E2E_ARTIFACTS: artifacts,
        },
        stdio: ["ignore", "pipe", "pipe"],
    });
    let output = "";
    child.stdout.on("data", (data) => (output += data));
    child.stderr.on("data", (data) => (output += data));
    const code = await new Promise((resolve) => child.once("exit", resolve));
    return { code, output, artifacts };
}

function filesUnder(dir) {
    return readdirSync(dir, { recursive: true })
        .map((name) => join(dir, String(name)))
        .filter((path) => statSync(path).isFile());
}

/** The token and the addresses of the site and the API appear nowhere in [text]. */
function assertRedacted(text, where) {
    const hosts = [`site.localhost:${site.port}`, `localhost:${api.port}`, new URL(publicOrigin).host];
    for (const secret of [ACCESS.id, ACCESS.secret, ...hosts]) {
        assert.ok(!text.includes(secret), `${where} names something it must not`);
    }
}

function clearRequests() {
    for (const server of [site, api, other]) server.requests.length = 0;
}

describe("the live mode on local servers", () => {
    before(async () => {
        api = await recordingServer(apiAnswer);
        other = await recordingServer((request, response) => response.end("reached"));
        site = await recordingServer(siteAnswer);
        siteOrigin = `http://site.localhost:${site.port}`;
        copyDistribution();
        files = await startFiles();
    });

    after(() => {
        files?.child.kill();
        for (const server of [site, api, other]) server?.server.close();
        rmSync(work, { recursive: true, force: true });
    });

    it("walks the journeys, and the token reaches the site and nothing else", async () => {
        scenario = "none";
        clearRequests();
        const run = await runLiveMode();
        assert.equal(run.code, 0, run.output);
        for (const journey of [1, 2, 3, 4, 5, 6, 7, 8])
            assert.match(run.output, new RegExp(`\\bok \\d+ - L${journey}\\.`));
        assert.doesNotMatch(run.output, /\bnot ok\b/);
        assertRedacted(run.output, "the output");
        assert.ok(site.requests.length > 20, "the site was walked");
        for (const request of site.requests) {
            assert.equal(request.headers["cf-access-client-id"], ACCESS.id, "every site request carries the token");
        }
        assert.ok(api.requests.length > 0, "the API was asked");
        for (const request of api.requests) {
            assert.equal(request.headers["cf-access-client-id"], undefined, `the API got the token (${request.path})`);
            assert.equal(request.headers["cf-access-client-secret"], undefined, "the API got the token");
        }
        for (const request of api.requests) {
            assert.equal(request.method, "GET", `only GET requests (${request.method} ${request.path})`);
        }
        assert.deepEqual(other.requests, []);
        assert.match(run.output, /Requests: \d+ to this site, \d+ to the API/);
    });

    it("fails a journey that requests a host the page's policy does not name, which it cannot reach", async () => {
        scenario = "other-host";
        clearRequests();
        const run = await runLiveMode();
        assert.notEqual(run.code, 0);
        assert.match(run.output, /a request to a host this mode does not allow/);
        assert.match(run.output, /not ok \d+ - L6\./);
        assert.deepEqual(other.requests, [], "the third host was never reached");
        assertRedacted(run.output, "the output");
        const saved = filesUnder(run.artifacts);
        assert.ok(
            saved.some((path) => path.endsWith("log.txt")),
            "the failed journey left its artefacts",
        );
        for (const path of saved.filter((file) => !file.endsWith(".png"))) {
            assertRedacted(readFileSync(path, "utf8"), path);
        }
    });

    it("fails a journey that sends a POST", async () => {
        scenario = "post";
        clearRequests();
        const run = await runLiveMode();
        assert.notEqual(run.code, 0);
        assert.match(run.output, /a POST request, which the live mode never sends/);
        assert.match(run.output, /not ok \d+ - L6\./);
        assertRedacted(run.output, "the output");
        for (const path of filesUnder(run.artifacts).filter((file) => !file.endsWith(".png"))) {
            assertRedacted(readFileSync(path, "utf8"), path);
        }
    });
});
