// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ErrorEvent as SentryEvent } from "@sentry/browser";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { cleanEvent, createClient, safeMessage } from "../errors/sentry";

const DSN = "https://00000000000000000000000000000000@o0.ingest.de.sentry.io/0";
const OWN = `${location.origin}/assets/index-abc123.js`;

/** A stack in Chrome's format with the given files, newest first. */
function stack(header: string, ...files: string[]): string {
    return [header, ...files.map((file, index) => `    at f${index} (${file}:${index + 1}:${index + 10})`)].join("\n");
}

function failure(type: string, message: string, ...files: string[]): Error {
    const error = new Error(message);
    error.name = type;
    error.stack = stack(`${type}: ${message}`, ...files);
    return error;
}

/** Sends a report through the real client and returns the events the transport was given. */
async function sentFor(error: unknown, page: string | null = "Game"): Promise<SentryEvent[]> {
    const events: SentryEvent[] = [];
    const client = createClient(() => ({
        send: async (envelope) => {
            for (const item of envelope[1]) events.push(item[1] as SentryEvent);
            return {};
        },
        flush: async () => true,
    }));
    const { Scope } = await import("@sentry/browser");
    const scope = new Scope();
    scope.setTag("page", page ?? "none");
    scope.setTag("commit", "0123456789ab");
    // Things a default setup would add: they must not leave.
    scope.setUser({ id: "u1", email: "a@b.example", ip_address: "{{auto}}" });
    scope.setExtra("typed", "zelda");
    scope.addBreadcrumb({ message: "clicked", data: { url: "/v1/games/search?q=zelda" } });
    scope.setContext("page", { url: `${location.origin}/lists/9b2e` });
    scope.setContext("link", {
        url: `${location.origin}/u/ann_plays/lists/4b1f3a2e`,
        referrer: "/u/ann_plays/lists/4b1f3a2e",
    });
    client.captureException(error, undefined, scope);
    await client.flush(2000);
    return events;
}

describe("The error report", () => {
    beforeEach(() => {
        vi.stubEnv("VITE_SENTRY_DSN", DSN);
        vi.stubEnv("VITE_APP_VERSION", "0.41.0");
        vi.stubEnv("VITE_STAGING", "true");
        vi.stubEnv("VITE_SOURCE_COMMIT", "0123456789ab");
    });
    afterEach(() => vi.unstubAllEnvs());

    it("holds the kind, the site's own frames, the release, the environment, the commit and the page, and nothing else", async () => {
        const [event, ...others] = await sentFor(failure("TypeError", "x is not a function", OWN));
        expect(others).toEqual([]);
        expect(event).toBeDefined();
        // What a request carries is its JSON, in which an undefined field does not exist.
        const { event_id, timestamp, sdk, ...rest } = JSON.parse(JSON.stringify(event)) as SentryEvent;
        expect(event_id).toMatch(/^[0-9a-f]{32}$/);
        expect(typeof timestamp).toBe("number");
        // The client adds its own name and version after the cleaning, and says it never infers an address.
        expect(sdk?.name).toBe("sentry.javascript.browser");
        expect(sdk?.settings).toEqual({ infer_ip: "never" });
        expect(rest).toEqual({
            platform: "javascript",
            level: "error",
            release: "braindance-web@0.41.0",
            environment: "staging",
            tags: { page: "Game", commit: "0123456789ab" },
            exception: {
                values: [
                    {
                        type: "TypeError",
                        value: "A value is not a function",
                        stacktrace: { frames: [{ filename: OWN, function: "f0", lineno: 1, colno: 10 }] },
                    },
                ],
            },
        });
    });

    it("is the production environment unless the build is staging, and says none for a start that failed", async () => {
        vi.stubEnv("VITE_STAGING", "false");
        const [event] = await sentFor(failure("RangeError", "bad", OWN), null);
        expect(event?.environment).toBe("production");
        expect(event?.tags).toEqual({ page: "none", commit: "0123456789ab" });
    });

    it("carries no page address, query, request, breadcrumb, user, address, context or typed text", async () => {
        const [event] = await sentFor(failure("TypeError", "x", OWN));
        const text = JSON.stringify(event);
        for (const forbidden of [
            "zelda",
            "a@b.example",
            "u1",
            "ip_address",
            "/lists/",
            "9b2e",
            "4b1f3a2e",
            "ann_plays",
            "breadcrumbs",
            "request",
        ]) {
            expect(text, forbidden).not.toContain(forbidden);
        }
        expect(Object.keys(JSON.parse(text)).sort()).toEqual(
            ["environment", "event_id", "exception", "level", "platform", "release", "sdk", "tags", "timestamp"].sort(),
        );
    });

    it("leaves out the frames of other files and sends nothing without a frame of the site's own", async () => {
        const [event] = await sentFor(
            failure("TypeError", "x", "chrome-extension://abc/content.js", OWN, "https://evil.example/assets/a.js"),
        );
        expect(event?.exception?.values?.[0]?.stacktrace?.frames).toEqual([
            { filename: OWN, function: "f1", lineno: 2, colno: 11 },
        ]);
        expect(await sentFor(failure("TypeError", "x", "chrome-extension://abc/content.js"))).toEqual([]);
        expect(await sentFor(failure("TypeError", "x", `${location.origin}/other/file.js`))).toEqual([]);
        expect(await sentFor("a thrown string")).toEqual([]);
        expect(await sentFor(failure("TypeError", "x"))).toEqual([]);
    });

    it("leaves out a function's name that is not one, as when a message holds a line that looks like a frame", async () => {
        const error = new TypeError("x");
        error.stack = `TypeError: no\n    at my private words (${OWN}:1:2)\n    at async Object.load (${OWN}:3:4)`;
        const [event] = await sentFor(error);
        expect(JSON.stringify(event)).not.toContain("private");
        const names = event?.exception?.values?.[0]?.stacktrace?.frames?.map((frame) => frame.function);
        expect(names).toContain(undefined);
        expect(names?.some((name) => name?.includes("Object.load"))).toBe(true);
    });

    it("strips a query and a fragment from a frame's file", async () => {
        const [event] = await sentFor(failure("TypeError", "x", `${OWN}?q=zelda#h`));
        expect(event?.exception?.values?.[0]?.stacktrace?.frames?.[0]?.filename).toBe(OWN);
    });

    it("keeps an error's name only when it is a plain name", async () => {
        const [plain] = await sentFor(failure("NetworkError", "x", OWN));
        expect(plain?.exception?.values?.[0]?.type).toBe("NetworkError");
        const [odd] = await sentFor(failure("zelda botw?q=1@x.example", "x", OWN));
        expect(odd?.exception?.values?.[0]?.type).toBe("Error");
        const [long] = await sentFor(failure(`A${"b".repeat(80)}`, "x", OWN));
        expect(long?.exception?.values?.[0]?.type).toBe("Error");
    });
});

describe("The message of a report", () => {
    const typed = "zelda breath anna@example.com /v1/games?q=secret";
    /** What each browser writes when the code made a mistake with something that held what someone typed. */
    const hostile: Array<[string, string, string]> = [
        [
            "TypeError",
            `Cannot use 'in' operator to search for 'x' in ${typed}`,
            "Cannot use the in operator on a value that is not an object",
        ],
        [
            "TypeError",
            `Cannot create property 'x' on string '${typed}'`,
            "Cannot create a property on a value that is not an object",
        ],
        [
            "TypeError",
            `Cannot read properties of undefined (reading '${typed}')`,
            "Cannot read a property of undefined or null",
        ],
        [
            "TypeError",
            `Cannot read properties of null (reading '${typed}')`,
            "Cannot read a property of undefined or null",
        ],
        [
            "TypeError",
            `Cannot set properties of undefined (setting '${typed}')`,
            "Cannot set a property of undefined or null",
        ],
        [
            "TypeError",
            `Cannot destructure property '${typed}' of 'undefined' as it is undefined.`,
            "Cannot read a property of undefined or null",
        ],
        ["TypeError", `${typed} is not a function`, "A value is not a function"],
        ["TypeError", `${typed} is not iterable`, "A value is not iterable"],
        ["ReferenceError", `${typed} is not defined`, "A name is not defined"],
        ["ReferenceError", `Cannot access '${typed}' before initialization`, "A name is used before it is initialized"],
        // Firefox
        [
            "TypeError",
            `can't access property "${typed}", a.b is undefined`,
            "Cannot read a property of undefined or null",
        ],
        ["TypeError", `${typed} is not a constructor`, "A value is not a function"],
        [
            "TypeError",
            `can't assign to property "${typed}" on "${typed}": not an object`,
            "Cannot set a property of undefined or null",
        ],
        // Safari
        ["TypeError", `undefined is not an object (evaluating '${typed}.x')`, "A value is undefined or null"],
        ["TypeError", `null is not an object (evaluating 'a.${typed}')`, "A value is undefined or null"],
        ["TypeError", `Attempted to assign to readonly property.`, "A constant is assigned to"],
        ["RangeError", "Maximum call stack size exceeded", "Maximum call stack size exceeded"],
        ["RangeError", `Invalid array length ${typed}`, "A length is not valid"],
        ["TypeError", "Load failed", "A request failed"],
    ];

    it("is left out for every kind of error but the three that describe the code", () => {
        for (const type of ["Error", "SyntaxError", "NetworkError", "KtorError", "HttpRequestTimeoutException"]) {
            expect(safeMessage(type, "x is not a function"), type).toBe(undefined);
            expect(safeMessage(type, "Request failed for https://api.example/v1/games/search?q=zelda"), type).toBe(
                undefined,
            );
        }
    });

    it("is the fixed text of a known form, never the browser's words, for Chrome's, Firefox's and Safari's mistakes", () => {
        for (const [type, message, expected] of hostile) {
            const kept = safeMessage(type, message);
            expect(kept, message).toBe(expected);
            for (const word of ["zelda", "breath", "anna", "example.com", "secret", "/v1/"]) {
                expect(kept, `${word} in ${message}`).not.toContain(word);
            }
        }
    });

    it("has nothing for a message that is not one of the forms, so a value in an unknown message never leaves", () => {
        for (const message of [
            `Failed to execute 'fetch' on 'Window': Failed to parse URL from ${typed}`,
            `Invalid URL: ${typed}`,
            `${typed}`,
            `Cannot convert ${typed} to a BigInt`,
            "",
            undefined,
            42,
        ]) {
            expect(safeMessage("TypeError", message), String(message)).toBe(undefined);
        }
    });

    it("keeps only the number of a minified React error, whatever its kind", () => {
        const message = "Minified React error #31; visit https://react.dev/errors/31?args[]=zelda for the full message";
        expect(safeMessage("Error", message)).toBe("Minified React error #31");
    });
});

describe("cleanEvent", () => {
    it("sends nothing for an event without an exception", () => {
        expect(cleanEvent({ type: undefined, message: "x" })).toBe(null);
    });
});
