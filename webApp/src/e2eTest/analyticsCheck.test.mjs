// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The analytics checker finds what it is there to find, and prints no value of a capture. It runs with webE2e.

import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import { it } from "node:test";
import { fileURLToPath } from "node:url";
import { findDifferences, findProblems, readContract, readLine } from "./analyticsCheck.mjs";

const SITE = "https://app.example.test";
const contract = readContract();
const problemsOf = (...events) => findProblems(events, contract, SITE);
const view = (path, more = {}) => ({
    name: "page_view",
    parameters: { page_location: SITE + path, page_title: "Game", page_referrer: "", ...more },
});

it("reads every event and value of docs/analytics.md", () => {
    assert.deepEqual(
        [...contract.keys()],
        [
            "page_view",
            "sign_up",
            "login",
            "search",
            "library_add",
            "library_import",
            "list_create",
            "make_public",
            "share",
            "open_link",
        ],
    );
    assert.deepEqual([...contract.get("search").get("results")], ["0", "1-9", "10+"]);
    assert.deepEqual([...contract.get("make_public").get("content_type")], ["profile", "list"]);
    assert.ok(contract.get("share").get("content_type").has("giveaway"), "share has its own content types");
    assert.ok(!contract.get("login").get("method").has("copy"), "and login its own methods");
    assert.throws(() => readContract("no table"), /no table/);
});

it("accepts what the apps may send", () => {
    assert.deepEqual(
        problemsOf(
            view("/games/1?utm_source=youtube&utm_medium=video", { page_referrer: "https://www.youtube.com/" }),
            view("/u/:handle/lists/:id", { page_referrer: `${SITE}/games/1` }),
            view("/library/lists"),
            { name: "search", parameters: { results: "1-9", page_location: `${SITE}/discover`, debug_mode: "1" } },
            { name: "list_create", parameters: {} },
            { name: "session_start", parameters: { anything: "of Google's" } },
        ),
        [],
    );
});

for (const [what, event, expected] of [
    ["an unknown event", { name: "ios_share", parameters: {} }, /unknown.*not in docs/],
    ["a missing parameter", { name: "search", parameters: {} }, /results is missing/],
    ["an extra parameter", { name: "list_create", parameters: { list: "x" } }, /does not list/],
    ["a value outside the list", { name: "search", parameters: { results: "7" } }, /results has a value/],
    ["another event's value", { name: "login", parameters: { method: "copy" } }, /method has a value/],
    ["a username", view("/u/ann"), /holds a username/],
    ["a list's ID", view("/lists/abc"), /holds a list's ID/],
    ["a query", view("/discover?q=zelda"), /query that is no campaign/],
    ["a fragment", view("/games/1#top"), /fragment/],
    ["another site", { ...view("/"), parameters: { ...view("/").parameters, page_location: "https://other.test/" } }, /another site/],
    ["a full referrer", view("/", { page_referrer: "https://other.test/a?b=c" }), /more than the site/],
    ["an email address", view("/", { page_title: "ann@mail.test" }), /an email address/],
    ["an encoded email address", view("/?utm_source=ann%40mail.test"), /an email address/],
    ["an account ID", view("/", { uid: "1" }), /names the person/],
    ["a UUID", view("/", { page_title: "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b" }), /a UUID/],
]) {
    it(`finds ${what}`, () => assert.match(problemsOf(event).join("\n"), expected));
}

it("finds one action counted twice, and not two actions", () => {
    const search = (at) => ({ name: "search", parameters: { results: "0" }, at });
    assert.match(problemsOf(search(1000), search(1200)).join(), /sent twice/);
    assert.deepEqual(problemsOf(search(1000), search(2000)), []);
    assert.match(problemsOf({ ...view("/games/1"), at: 1000 }, { ...view("/games/1"), at: 1200 }).join(), /sent twice/);
    const inTab = (tab) => ({ ...view("/"), at: 1000, tab });
    assert.deepEqual(problemsOf(inTab(1), inTab(2)), [], "the same page in two tabs");
    assert.match(problemsOf(inTab(1), inTab(1)).join(), /sent twice/);
    const list = (at) => ({ ...view("/u/:handle/lists/:id"), at });
    assert.deepEqual(problemsOf(list(1000), list(1200)), [], "two lists that share a counted address");
});

it("reads a request to Google with one event, and one with several in its body", () => {
    const url = `https://www.google-analytics.com/g/collect?v=2&tid=G-TEST&dl=${encodeURIComponent(`${SITE}/`)}&dt=Home&dr=`;
    const [single] = readLine(JSON.stringify({ url: `${url}&en=page_view` }));
    assert.deepEqual(single.parameters, { page_location: `${SITE}/`, page_title: "Home", page_referrer: "" });
    const batch = readLine(JSON.stringify({ url, body: "en=search&ep.results=0\r\nen=share&ep.content_type=game&ep.method=copy", at: 5 }));
    assert.deepEqual(batch.map(({ name, at }) => [name, at]), [["search", 5], ["share", 5]]);
    assert.deepEqual(problemsOf(single, ...batch), []);
});

it("compares two platforms by what they did, whatever the site and Google's own events", () => {
    const web = [view("/games/1"), { name: "open_link", parameters: { destination: "store" } }];
    const app = [
        { name: "first_open", parameters: {} },
        { ...view("/games/1"), parameters: { ...view("/games/1").parameters, page_location: "https://staging.example.test/games/1" } },
        { name: "open_link", parameters: { destination: "store" } },
    ];
    assert.deepEqual(findDifferences(web, app), []);
    assert.deepEqual(findDifferences(web, app.slice(0, 2)), ["step 2: open_link against nothing"]);
    assert.deepEqual(findDifferences(web, [web[0], { name: "open_link", parameters: { destination: "event" } }]), [
        "step 2: open_link with other parameters",
    ]);
});

it("reports from the command line without printing a private value", () => {
    const folder = mkdtempSync(join(tmpdir(), "analytics-check-"));
    try {
        const file = join(folder, "capture.ndjson");
        const checker = join(dirname(fileURLToPath(import.meta.url)), "analyticsCheck.mjs");
        const run = (events) => {
            writeFileSync(file, events.map((event) => JSON.stringify(event)).join("\n"));
            return spawnSync(process.execPath, [checker, file], { encoding: "utf8" });
        };
        assert.equal(run([view("/")]).status, 0);
        const bad = run([view("/u/ann"), { name: "ann@mail.test", parameters: { note: "secret words" } }]);
        assert.equal(bad.status, 1);
        assert.match(bad.stdout, /holds a username/);
        assert.doesNotMatch(bad.stdout + bad.stderr, /ann|secret/);
        assert.match(run([]).stdout, /proves nothing/);
        writeFileSync(file, "ann@mail.test");
        const unreadable = spawnSync(process.execPath, [checker, file], { encoding: "utf8" });
        assert.notEqual(unreadable.status, 0);
        assert.match(unreadable.stderr, /Line 1 is not an event/);
        assert.doesNotMatch(unreadable.stdout + unreadable.stderr, /ann/);
    } finally {
        rmSync(folder, { recursive: true });
    }
});
