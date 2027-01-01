// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The only file of the reader that a page uses. It starts the worker, numbers the requests, drops the answers that
// came too late, and ends a worker that takes too long or fails.

import type { AnswerOf, Choices, ReaderAnswer, ReaderRequest, Unnumbered } from "./messages";
import workerAddress from "./reader.worker.ts?worker&url";

/** Until the worker says it has read the file's bytes, which a slow disk or a cloud folder can take long over. */
const BYTES_WAIT_MS = 60_000;
const ANSWER_WAIT_MS = 15_000;

/** The part of the Trusted Types API used here. TypeScript's DOM library has no types for it. */
interface ScriptUrlPolicy {
    createScriptURL(address: string): string;
}

interface TrustedTypesGlobal {
    trustedTypes?: { createPolicy(name: string, rules: ScriptUrlPolicy): ScriptUrlPolicy };
}

/** Vouches for the reader's own address and no other. A browser without Trusted Types has no policy. */
const workerPolicy = (globalThis as TrustedTypesGlobal).trustedTypes?.createPolicy("braindance-import", {
    createScriptURL(address) {
        if (address !== workerAddress) throw new TypeError("Not the reader");
        return address;
    },
});

export type ReaderWorker = Pick<Worker, "addEventListener" | "postMessage" | "terminate">;

const startWorker = (): ReaderWorker =>
    new Worker(workerPolicy?.createScriptURL(workerAddress) ?? workerAddress, { type: "module" });

type Opened = AnswerOf<"opened" | "problem"> | null;

/** The reader of one file or list. Each call gives its answer, or null when a newer one or `end` overtook it. */
export interface ReaderSession {
    openFile(file: File): Promise<Opened>;
    openList(text: string, splitCommas: boolean | null): Promise<Opened>;
    /** Reads the file again as the tracker's, or by its columns' names alone, with fresh choices. */
    reread(asKnown: boolean): Promise<Opened>;
    /** [base] is the answer the choices were made from, the last with choices unless said. */
    understand(choices: Choices, base?: number): Promise<AnswerOf<"understood" | "problem"> | null>;
    rows(choices: Choices, base?: number): Promise<AnswerOf<"rowsRead" | "understood" | "problem"> | null>;
    leftOutFile(rows: { row: number; reason: string }[]): Promise<AnswerOf<"leftOutText" | "problem"> | null>;
    /** Ends the worker, and with it everything it holds of the file. */
    end(): void;
}

interface Waiting {
    n: number;
    resolve: (answer: ReaderAnswer | null) => void;
    timer: ReturnType<typeof setTimeout>;
}

/** [start] is for tests. After a problem the worker is gone, and every later call answers that it failed. */
export function readerSession(start: () => ReaderWorker = startWorker): ReaderSession {
    let worker: ReaderWorker | null = null;
    let over: "ended" | "failed" | null = null;
    let newest = 0;
    /** The last answer with choices that reached the page, which is what its next choices are made from. */
    let seen: number | undefined;
    let waiting: Waiting | null = null;

    function settle(answer: ReaderAnswer | null): void {
        if (!waiting) return;
        const { resolve, timer } = waiting;
        waiting = null;
        clearTimeout(timer);
        resolve(answer);
    }

    function stop(reason: "ended" | "failed"): void {
        // What ended stays ended, whatever the worker still reports.
        if (over !== "ended") over = reason;
        worker?.terminate();
        worker = null;
    }

    function fail(code: "slow" | "failed"): void {
        stop("failed");
        settle({ type: "problem", n: newest, problem: { code } });
    }

    function listen(started: ReaderWorker): void {
        started.addEventListener("message", (event) => {
            const answer = (event as MessageEvent<ReaderAnswer>).data;
            if (!waiting || answer.n !== waiting.n) return;
            if (answer.type === "received") {
                clearTimeout(waiting.timer);
                waiting.timer = setTimeout(() => fail("slow"), ANSWER_WAIT_MS);
                return;
            }
            if (answer.type === "problem") stop("failed");
            if (answer.type === "opened" || answer.type === "understood") seen = answer.n;
            settle(answer);
        });
        started.addEventListener("error", (event) => {
            // The event's message can quote the file, and an error nobody handles here goes to the error reports.
            event.preventDefault();
            fail("failed");
        });
        started.addEventListener("messageerror", () => fail("failed"));
    }

    function send<Type extends ReaderAnswer["type"]>(
        request: Unnumbered<ReaderRequest>,
        wait = ANSWER_WAIT_MS,
    ): Promise<AnswerOf<Type> | null> {
        settle(null);
        if (over === "ended") return Promise.resolve(null);
        newest += 1;
        const n = newest;
        return new Promise((resolve) => {
            const timer = setTimeout(() => fail("slow"), wait);
            waiting = { n, resolve: resolve as Waiting["resolve"], timer };
            if (over) return fail("failed");
            try {
                if (!worker) {
                    worker = start();
                    listen(worker);
                }
                worker.postMessage({ ...request, n });
            } catch {
                fail("failed");
            }
        });
    }

    return {
        openFile: (file) => send({ type: "openFile", file }, BYTES_WAIT_MS),
        openList: (text, splitCommas) => send({ type: "openList", text, splitCommas }),
        reread: (asKnown) => send({ type: "reread", asKnown }),
        understand: (choices, base = seen) => send({ type: "understand", choices, base }),
        rows: (choices, base = seen) => send({ type: "rows", choices, base }),
        leftOutFile: (rows) => send({ type: "leftOutFile", rows }),
        end() {
            stop("ended");
            settle(null);
        },
    };
}
