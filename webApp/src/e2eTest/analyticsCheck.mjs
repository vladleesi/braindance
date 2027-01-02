// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Checks analytics events against docs/analytics.md, whose tables are the contract: every event's name, parameters
// and values, no address or value that could name a person, and no event sent twice. The browser journeys run it on
// all they would send to Google, and the analytics-qa skill runs it on a capture from staging or from an app.
//
// Usage: node analyticsCheck.mjs <capture> [--same-as <other capture>]
// A capture has one JSON object per line, either an event or a request to Google Analytics:
//   {"name":"search","parameters":{"results":"1-9"},"at":1766900000000}
//   {"url":"https://www.google-analytics.com/g/collect?…","body":"…","at":1766900000000}
// `at` is in milliseconds and optional, and without it repeats are not looked for. `tab` may name the browser tab.
// --same-as compares two platforms that walked the same scenario. The exit code is 1 when
// something is wrong. No value from the capture is ever printed, since a wrong one may be private.

import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const CONTRACT_FILE = join(dirname(fileURLToPath(import.meta.url)), "../../../docs/analytics.md");
const PAGE_FIELDS = ["page_location", "page_title", "page_referrer"];
/** What Google adds by itself, on the web and in the apps. Their parameters are Google's. */
const AUTOMATIC = new Set([
    "first_visit",
    "session_start",
    "user_engagement",
    "first_open",
    "app_update",
    "os_update",
    "app_remove",
    "app_clear_data",
    "app_exception",
]);
/** Google's own mark on an event of a test device. */
const TEST_MARKS = new Set(["debug_mode"]);
const CAMPAIGN = new Set(["utm_source", "utm_medium", "utm_campaign", "utm_content", "utm_term", "utm_id"]);
/** Two equal events this close together are one action counted twice. */
const REPEAT_MS = 500;
const PRIVATE = [
    ["an email address", /[^\s@/]+(?:@|%40)[^\s@/]+\.[a-z]{2,}/i],
    ["a UUID", /[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}/i],
    ["a long token", /[A-Za-z0-9_-]{32,}/],
];

const quoted = (cell) => [...cell.matchAll(/`([^`]+)`/g)].map((match) => match[1]);

/** The rows of the table whose first header is [header], as lists of cells. */
function tableRows(markdown, header) {
    const lines = markdown.split("\n");
    const start = lines.findIndex((line) => line.startsWith(`| ${header} |`));
    if (start < 0) throw new Error(`docs/analytics.md has no table that starts with ${header}`);
    const end = lines.findIndex((line, index) => index > start && !line.startsWith("|"));
    return lines.slice(start + 2, end < 0 ? undefined : end).map((line) =>
        line
            .split("|")
            .slice(1, -1)
            .map((cell) => cell.trim()),
    );
}

/** Each event's parameters, with the values each may have, or null for the page's fields. */
export function readContract(markdown = readFileSync(CONTRACT_FILE, "utf8")) {
    const rules = tableRows(markdown, "Parameter").map(([names, values]) => {
        const [parameter, ...events] = quoted(names);
        return { parameter, events, values: new Set(quoted(values)) };
    });
    const contract = new Map();
    for (const [event, , parameters] of tableRows(markdown, "Event")) {
        const [name] = quoted(event);
        const allowed = quoted(parameters).map((parameter) => {
            if (PAGE_FIELDS.includes(parameter)) return [parameter, null];
            const rule = rules.find(
                (row) => row.parameter === parameter && (row.events.length === 0 || row.events.includes(name)),
            );
            if (!rule) throw new Error(`docs/analytics.md lists no values for ${parameter} of ${name}`);
            return [parameter, rule.values];
        });
        contract.set(name, new Map(allowed));
    }
    if (contract.size === 0) throw new Error("docs/analytics.md lists no events");
    return contract;
}

/** The events of one line of a capture. A request to Google holds one event in its address or one on each body line. */
export function readLine(line) {
    const entry = JSON.parse(line);
    if (entry.name) return [{ name: entry.name, parameters: entry.parameters ?? {}, at: entry.at, tab: entry.tab }];
    if (!entry.url) throw new Error("A line needs a name or a url");
    const shared = new URL(entry.url).searchParams;
    const bodies = (entry.body ?? "").split(/\r?\n/).filter(Boolean);
    return (bodies.length ? bodies : [""]).map((body) => {
        const fields = new URLSearchParams([...shared, ...new URLSearchParams(body)]);
        // A field on the event's own line wins over one that the whole request shares.
        const last = (name) => fields.getAll(name).at(-1);
        const parameters = {};
        ["dl", "dt", "dr"].forEach((field, index) => {
            if (last(field) !== undefined) parameters[PAGE_FIELDS[index]] = last(field);
        });
        for (const [field, value] of fields) {
            if (/^epn?\./.test(field)) parameters[field.slice(field.indexOf(".") + 1)] = value;
            else if (field === "uid" || field.startsWith("up.")) parameters[field] = value;
        }
        return { name: last("en"), parameters, at: entry.at, tab: entry.tab };
    });
}

/** What is wrong with a counted address, or null. [site] is the origin that every counted page has. */
function addressProblem(value, site, isReferrer) {
    if (isReferrer && value === "") return null;
    let address;
    try {
        address = new URL(value);
    } catch {
        return "is not an address";
    }
    if (address.origin !== site) {
        if (!isReferrer) return "is on another site";
        const onlySite = address.pathname === "/" && !address.search && !address.hash;
        return onlySite ? null : "names more than the site it came from";
    }
    if (address.hash) return "has a fragment";
    if ([...address.searchParams.keys()].some((name) => !CAMPAIGN.has(name))) return "has a query that is no campaign";
    const parts = address.pathname.split("/");
    if (parts[1] === "u" && parts[2] !== ":handle") return "holds a username";
    const list = parts.indexOf("lists");
    if (list > 0 && parts[list + 1] && parts[list + 1] !== ":id") return "holds a list's ID";
    return null;
}

/** The problems of [events], in words that never hold a value of theirs. */
export function findProblems(events, contract, site) {
    const problems = [];
    const seen = new Map();
    events.forEach(({ name, parameters, at, tab }, index) => {
        const say = (what) => problems.push(`event ${index + 1} (${contract.has(name) ? name : "unknown"}): ${what}`);
        const values = Object.entries(parameters).map(([key, value]) => [key, String(value)]);
        for (const [key, value] of values) {
            if (key === "uid" || key === "user_id" || key.startsWith("up.")) say("names the person who sent it");
            for (const [what, pattern] of PRIVATE) if (pattern.test(value)) say(`a value holds ${what}`);
            if (key === "page_location" || key === "page_referrer") {
                const problem = addressProblem(value, site, key === "page_referrer");
                if (problem) say(`${key} ${problem}`);
            }
        }
        if (AUTOMATIC.has(name)) return;
        const allowed = contract.get(name);
        if (!allowed) return say("is not in docs/analytics.md");
        for (const parameter of allowed.keys()) if (!(parameter in parameters)) say(`${parameter} is missing`);
        for (const [key, value] of values) {
            // Every event carries the page it happened on.
            if (PAGE_FIELDS.includes(key) || TEST_MARKS.has(key)) continue;
            if (!allowed.has(key)) say("has a parameter that docs/analytics.md does not list");
            else if (!allowed.get(key).has(value)) say(`${key} has a value that docs/analytics.md does not list`);
        }
        if (at === undefined) return;
        // Two lists or two profiles share one counted address, so two views of such a page may be two pages.
        if (name === "page_view" && /\/:(?:id|handle)(?:\/|$)/.test(parameters.page_location)) return;
        const same = JSON.stringify([tab, name, values.sort()]);
        if (at - (seen.get(same) ?? Number.NEGATIVE_INFINITY) < REPEAT_MS) say("was sent twice");
        seen.set(same, at);
    });
    return problems;
}

/** The events of [events] in the form two platforms must share: Google's own left out, and addresses as paths. */
function comparable(events) {
    return events
        .filter(({ name }) => !AUTOMATIC.has(name))
        .map(({ name, parameters }) => {
            const entries = Object.entries(parameters)
                .filter(([key]) => !TEST_MARKS.has(key) && (name === "page_view" || !PAGE_FIELDS.includes(key)))
                .map(([key, value]) => {
                    const isAddress = key === "page_location" || key === "page_referrer";
                    return [key, isAddress && URL.canParse(value) ? new URL(value).pathname : String(value)];
                })
                .sort(([one], [other]) => (one < other ? -1 : 1));
            return { name, text: JSON.stringify([name, entries]) };
        });
}

/** Where two captures of one scenario differ, by position, or nothing when they are the same. */
export function findDifferences(events, others) {
    const [ours, theirs] = [comparable(events), comparable(others)];
    const differences = [];
    for (let index = 0; index < Math.max(ours.length, theirs.length); index += 1) {
        const [one, other] = [ours[index], theirs[index]];
        if (one?.text === other?.text) continue;
        const what =
            one?.name === other?.name
                ? `${one.name} with other parameters`
                : `${one?.name ?? "nothing"} against ${other?.name ?? "nothing"}`;
        differences.push(`step ${index + 1}: ${what}`);
    }
    return differences;
}

function readCapture(file) {
    const lines = readFileSync(file, "utf8").split("\n");
    return lines.flatMap((line, index) => {
        if (!line.trim()) return [];
        try {
            return readLine(line);
        } catch {
            // The error itself would quote the line.
            throw new Error(`Line ${index + 1} is not an event or a request to Google Analytics`);
        }
    });
}

/** The origin of the first page of [events], which every other counted page must share. */
function siteOf(events) {
    const addresses = events.map(({ parameters }) => parameters.page_location);
    const address = addresses.find((value) => value && URL.canParse(value));
    return address ? new URL(address).origin : "";
}

function main([file, option, other]) {
    if (!file || (option && (option !== "--same-as" || !other))) {
        console.error("Usage: node analyticsCheck.mjs <capture> [--same-as <other capture>]");
        return 2;
    }
    const contract = readContract();
    const captures = [file, other].filter(Boolean).map(readCapture);
    let wrong = 0;
    captures.forEach((events, index) => {
        const isKnown = (name) => contract.has(name) || AUTOMATIC.has(name);
        const counts = Map.groupBy(events, ({ name }) => (isKnown(name) ? name : "unknown"));
        console.log(`Capture ${index + 1}: ${events.length} events`);
        for (const [name, group] of counts) console.log(`  ${name}: ${group.length}`);
        if (events.length === 0) console.log("  Nothing was captured, which proves nothing by itself.");
        const untimed = events.filter(({ at }) => at === undefined).length;
        if (untimed > 0) console.log(`  ${untimed} events have no time, so repeats of them were not looked for.`);
        const problems = findProblems(events, contract, siteOf(events));
        for (const problem of problems) console.log(`  WRONG ${problem}`);
        wrong += problems.length;
    });
    if (captures.length === 2) {
        const differences = findDifferences(...captures);
        for (const difference of differences) console.log(`DIFFERENT ${difference}`);
        if (differences.length === 0) console.log("Both captures hold the same events in the same order.");
        wrong += differences.length;
    }
    console.log(wrong === 0 ? "No problems found." : `${wrong} problems found.`);
    return wrong === 0 ? 0 : 1;
}

if (process.argv[1] === fileURLToPath(import.meta.url)) process.exitCode = main(process.argv.slice(2));
