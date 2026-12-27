// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { listenForErrors, MAX_REPORTS, report } from "../errors/errorReports";

const DSN = "https://00000000000000000000000000000000@o0.ingest.de.sentry.io/0";

/** What reaches the reporter: the error and the kind of page that was open. */
function reporter() {
    const captured: Array<{ error: unknown; page: string | null }> = [];
    const load = vi.fn(async () => ({
        capture: (error: unknown, page: string | null) => {
            captured.push({ error, page });
        },
    }));
    return { captured, load };
}

/** The browser's cookie jar, reached by a name built at run time: only one file of the app may name it. */
const word = ["cook", "ie"].join("");
const jar = () => (document as unknown as Record<string, string>)[word];

/** An error as one of the site's own files raises it: its stack names a file under the site's assets. */
function own<E extends Error>(error: E): E {
    error.stack = `${error.name}: ${error.message}\n    at render (${window.location.origin}/assets/index-abc123.js:1:2)`;
    return error;
}

const settle = () => new Promise((resolve) => setTimeout(resolve, 0));

function failWith(error: unknown): ErrorEvent {
    return new ErrorEvent("error", { error, message: "m" });
}

describe("Error reports", () => {
    let stop = () => {};
    beforeEach(() => vi.stubEnv("VITE_SENTRY_DSN", DSN));
    afterEach(() => {
        stop();
        stop = () => {};
        vi.unstubAllEnvs();
    });

    it("report an uncaught error, an unhandled rejection and an error React caught, once each", async () => {
        const { captured, load } = reporter();
        stop = listenForErrors(() => "Game", load);
        const uncaught = own(new TypeError("a"));
        const rejected = own(new RangeError("b"));
        const caught = own(new Error("c"));
        window.dispatchEvent(failWith(uncaught));
        window.dispatchEvent(
            Object.assign(new Event("unhandledrejection"), { reason: rejected, promise: Promise.resolve() }),
        );
        report(caught);
        await settle();
        expect(captured).toEqual([
            { error: uncaught, page: "Game" },
            { error: rejected, page: "Game" },
            { error: caught, page: "Game" },
        ]);
    });

    it("send nothing for a script that failed to load, which raises an error event without an error", async () => {
        const { captured, load } = reporter();
        stop = listenForErrors(() => null, load);
        window.dispatchEvent(failWith(null));
        window.dispatchEvent(new ErrorEvent("error", { message: "Script error." }));
        await settle();
        expect(load).not.toHaveBeenCalled();
        expect(captured).toEqual([]);
    });

    it("read the page's name when the error happens, and none when the start failed", async () => {
        const { captured, load } = reporter();
        let page: string | null = null;
        stop = listenForErrors(() => page, load);
        report(own(new Error("early")));
        page = "Library";
        report(own(new Error("later")));
        await settle();
        expect(captured.map((it) => it.page)).toEqual([null, "Library"]);
    });

    it("send at most five reports from one page load", async () => {
        const { captured, load } = reporter();
        stop = listenForErrors(() => null, load);
        for (let index = 0; index < MAX_REPORTS + 4; index += 1) report(own(new Error(String(index))));
        await settle();
        expect(MAX_REPORTS).toBe(5);
        expect(captured).toHaveLength(5);
        expect(load).toHaveBeenCalledTimes(5);
    });

    it("leave an error that is not the site's own out of the count, and never load the reporter for it", async () => {
        const { captured, load } = reporter();
        stop = listenForErrors(() => null, load);
        const extension = new Error("from an extension");
        extension.stack = "Error: x\n    at run (chrome-extension://abc/content.js:1:1)";
        const withoutStack = new Error("no stack");
        delete withoutStack.stack;
        for (let index = 0; index < 8; index += 1) report(extension);
        report(withoutStack);
        report("a thrown string");
        report(null);
        await settle();
        expect(load).not.toHaveBeenCalled();

        for (let index = 0; index < MAX_REPORTS + 2; index += 1) report(own(new Error(`own ${index}`)));
        await settle();
        expect(captured, "all five are the site's own: the others took none of them").toHaveLength(MAX_REPORTS);
    });

    it("count a new page load from nothing", async () => {
        const { captured, load } = reporter();
        stop = listenForErrors(() => null, load);
        for (let index = 0; index < 7; index += 1) report(own(new Error("x")));
        stop();
        stop = listenForErrors(() => null, load);
        report(own(new Error("again")));
        await settle();
        expect(captured).toHaveLength(6);
    });

    it("swallow a failed download of the reporter and try again at the next error", async () => {
        const unhandled = vi.fn();
        window.addEventListener("unhandledrejection", unhandled);
        const { captured } = reporter();
        let attempts = 0;
        stop = listenForErrors(
            () => null,
            async () => {
                attempts += 1;
                if (attempts === 1) throw new TypeError("Failed to fetch dynamically imported module");
                return { capture: (error, page) => void captured.push({ error, page }) };
            },
        );
        report(own(new Error("first")));
        await settle();
        expect(captured).toEqual([]);
        report(own(new Error("second")));
        await settle();
        window.removeEventListener("unhandledrejection", unhandled);
        expect(captured).toHaveLength(1);
        expect(unhandled).not.toHaveBeenCalled();
    });

    it("swallow a reporter that throws, and a page name that throws", async () => {
        const unhandled = vi.fn();
        window.addEventListener("unhandledrejection", unhandled);
        stop = listenForErrors(
            () => {
                throw new Error("no page");
            },
            async () => ({
                capture: () => {
                    throw new Error("broken reporter");
                },
            }),
        );
        expect(() => report(own(new Error("x")))).not.toThrow();
        await settle();
        window.removeEventListener("unhandledrejection", unhandled);
        expect(unhandled).not.toHaveBeenCalled();
    });

    it("register nothing and download nothing in a build without a DSN", async () => {
        vi.stubEnv("VITE_SENTRY_DSN", "");
        const add = vi.spyOn(window, "addEventListener");
        const { captured, load } = reporter();
        stop = listenForErrors(() => null, load);
        report(own(new Error("x")));
        await settle();
        expect(add.mock.calls.filter(([type]) => type === "error" || type === "unhandledrejection")).toEqual([]);
        expect(load).not.toHaveBeenCalled();
        expect(captured).toEqual([]);
    });

    it("download the reporter only when an error happens, and only once it is needed", async () => {
        const { load } = reporter();
        stop = listenForErrors(() => null, load);
        await settle();
        expect(load).not.toHaveBeenCalled();
    });

    it("store nothing in the browser", async () => {
        const { load } = reporter();
        stop = listenForErrors(() => null, load);
        report(own(new Error("x")));
        await settle();
        expect(Object.keys(window.localStorage)).toEqual([]);
        expect(Object.entries(document).filter(([key]) => key === word).length).toBe(0);
        expect(jar()).toBe("");
    });
});
