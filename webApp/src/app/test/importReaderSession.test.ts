// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The page's side of the reader: which answer it gets, when a worker is ended, and that nothing of the file is left in
// an error.

import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { ReaderAnswer, ReaderRequest } from "../importFile/messages";
import { createReader } from "../importFile/reader";
import { type ReaderWorker, readerSession } from "../importFile/readerSession";
import { answered, CASES_TODAY, expectAnswer } from "../testing/readerDriver";

/** A worker that only records, and answers when the test says so. */
function fakeWorker() {
    const listeners = new Map<string, (event: unknown) => void>();
    const sent: ReaderRequest[] = [];
    const worker = {
        sent,
        terminate: vi.fn(),
        postMessage: vi.fn((request: ReaderRequest) => sent.push(request)),
        addEventListener: (type: string, listener: (event: unknown) => void) => listeners.set(type, listener),
        answer: (answer: ReaderAnswer) => listeners.get("message")?.({ data: answer }),
        fail: (type: "error" | "messageerror", event: unknown) => listeners.get(type)?.(event),
    };
    return worker;
}

function sessionWith(worker = fakeWorker()) {
    const start = vi.fn(() => worker as unknown as ReaderWorker);
    return { worker, start, session: readerSession(start) };
}

const file = () => new File(["title\nHades"], "games.csv");
const text = (n: number): ReaderAnswer => ({ type: "leftOutText", n, text: `answer ${n}` });
const slow = (n: number) => ({ type: "problem", n, problem: { code: "slow" } });
const failed = (n: number) => ({ type: "problem", n, problem: { code: "failed" } });

beforeEach(() => {
    vi.useFakeTimers();
});

afterEach(() => {
    vi.useRealTimers();
});

describe("the reader session", () => {
    it("starts one worker at the first request and numbers the requests", async () => {
        const { session, worker, start } = sessionWith();
        expect(start).not.toHaveBeenCalled();
        const first = session.leftOutFile([]);
        worker.answer(text(1));
        expect(await first).toEqual(text(1));
        const second = session.leftOutFile([]);
        worker.answer(text(2));
        expect(await second).toEqual(text(2));
        expect(start).toHaveBeenCalledTimes(1);
        expect(worker.sent.map((request) => request.n)).toEqual([1, 2]);
    });

    it("gives null for a request a newer one overtook, and drops its late answer", async () => {
        const { session, worker } = sessionWith();
        const first = session.leftOutFile([]);
        const second = session.leftOutFile([]);
        expect(await first).toBeNull();
        worker.answer(text(1));
        worker.answer({ type: "problem", n: 1, problem: { code: "failed" } });
        worker.answer(text(2));
        expect(await second).toEqual(text(2));
        expect(worker.terminate).not.toHaveBeenCalled();
    });

    it("waits 60 s for a file's bytes, then 15 s for the answer", async () => {
        const { session, worker } = sessionWith();
        const opened = session.openFile(file());
        await vi.advanceTimersByTimeAsync(59_999);
        worker.answer({ type: "received", n: 1 });
        await vi.advanceTimersByTimeAsync(14_999);
        expect(worker.terminate).not.toHaveBeenCalled();
        await vi.advanceTimersByTimeAsync(1);
        expect(await opened).toEqual(slow(1));
        expect(worker.terminate).toHaveBeenCalledTimes(1);
    });

    it("ends a worker that never says it has the bytes", async () => {
        const { session, worker } = sessionWith();
        const opened = session.openFile(file());
        await vi.advanceTimersByTimeAsync(59_999);
        expect(worker.terminate).not.toHaveBeenCalled();
        await vi.advanceTimersByTimeAsync(1);
        expect(await opened).toEqual(slow(1));
        expect(worker.terminate).toHaveBeenCalledTimes(1);
    });

    it("waits 15 s for anything else, and stops counting at the answer", async () => {
        const { session, worker } = sessionWith();
        const first = session.openList("Hades", null);
        worker.answer(text(1));
        await first;
        await vi.advanceTimersByTimeAsync(120_000);
        expect(worker.terminate).not.toHaveBeenCalled();
        const second = session.leftOutFile([]);
        await vi.advanceTimersByTimeAsync(15_000);
        expect(await second).toEqual(slow(2));
    });

    it("ends the worker on a problem, and answers later calls that it failed", async () => {
        const { session, worker, start } = sessionWith();
        const first = session.openList("", null);
        worker.answer({ type: "problem", n: 1, problem: { code: "empty" } });
        expect(await first).toEqual({ type: "problem", n: 1, problem: { code: "empty" } });
        expect(worker.terminate).toHaveBeenCalledTimes(1);
        expect(await session.leftOutFile([])).toEqual(failed(2));
        expect(start).toHaveBeenCalledTimes(1);
    });

    it.each(["error", "messageerror"] as const)("turns the worker's %s event into a failure", async (type) => {
        const { session, worker } = sessionWith();
        const answer = session.openList("Hades", null);
        const preventDefault = vi.fn();
        worker.fail(type, { message: "Uncaught Error: secret-title-7f3a", preventDefault });
        const result = await answer;
        expect(result).toEqual(failed(1));
        expect(JSON.stringify(result)).not.toContain("secret-title");
        // Handled here, so the browser never hands the message to the page's error listeners.
        if (type === "error") expect(preventDefault).toHaveBeenCalled();
        expect(worker.terminate).toHaveBeenCalledTimes(1);
    });

    it("fails when the worker cannot start or be told", async () => {
        const refused = readerSession(() => {
            throw new Error("blocked");
        });
        expect(await refused.openList("Hades", null)).toEqual(failed(1));
        const worker = fakeWorker();
        worker.postMessage.mockImplementation(() => {
            throw new Error("cannot clone");
        });
        const { session } = sessionWith(worker);
        expect(await session.openList("Hades", null)).toEqual(failed(1));
        expect(worker.terminate).toHaveBeenCalledTimes(1);
    });

    it("ends the worker on end, answers what waits with null, and starts no other", async () => {
        const { session, worker, start } = sessionWith();
        const opened = session.openFile(file());
        session.end();
        expect(await opened).toBeNull();
        expect(worker.terminate).toHaveBeenCalledTimes(1);
        expect(await session.leftOutFile([])).toBeNull();
        await vi.advanceTimersByTimeAsync(120_000);
        expect(start).toHaveBeenCalledTimes(1);
        const unused = sessionWith();
        unused.session.end();
        expect(await unused.session.openList("Hades", null)).toBeNull();
        expect(unused.start).not.toHaveBeenCalled();
    });

    it("reads a file through to the rows and the download with the real reader behind it", async () => {
        const worker = fakeWorker();
        const read = createReader(
            (answer) => worker.answer(answer),
            () => CASES_TODAY,
        );
        worker.postMessage.mockImplementation((request) => {
            void read(request);
            return 0;
        });
        const { session } = sessionWith(worker);
        const opened = await session.openFile(new File(["title,hours\nHades,5"], "games.csv"));
        if (!opened) throw new Error("overtaken");
        const choices = answered(expectAnswer(opened, "opened").choices);
        const understood = await session.understand(choices);
        expect(understood?.type).toBe("understood");
        const rows = await session.rows(choices);
        expect(rows?.type).toBe("rowsRead");
        const download = await session.leftOutFile([{ row: 2, reason: "Not found" }]);
        expect(download && expectAnswer(download, "leftOutText").text).toContain("Hades,5,Not found");
    });
});

describe("the worker's address", () => {
    it("passes a Trusted Types policy that returns only that address", async () => {
        const rules: { createScriptURL?: (address: string) => string } = {};
        const createPolicy = vi.fn((_name: string, given: Required<typeof rules>) => {
            Object.assign(rules, given);
            return { createScriptURL: (address: string) => `trusted ${given.createScriptURL(address)}` };
        });
        const made: unknown[][] = [];
        vi.stubGlobal("trustedTypes", { createPolicy });
        vi.stubGlobal(
            "Worker",
            class {
                constructor(...parts: unknown[]) {
                    made.push(parts);
                }
                addEventListener() {}
                postMessage() {}
                terminate() {}
            },
        );
        vi.resetModules();
        const module = await import("../importFile/readerSession");
        const address = (await import("../importFile/reader.worker.ts?worker&url")).default;
        void module.readerSession().openList("Hades", null);
        expect(createPolicy).toHaveBeenCalledWith("braindance-import", expect.anything());
        expect(made).toEqual([[`trusted ${address}`, { type: "module" }]]);
        expect(() => rules.createScriptURL?.("https://example.com/other.js")).toThrow(TypeError);
    });
});
