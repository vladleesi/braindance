// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { createReader } from "../importFile/reader";
import type { ReaderWorker } from "../importFile/readerSession";

/** The real reader, run in the test's own thread where the page starts a worker. */
export function inThreadWorker(terminate: () => void): ReaderWorker {
    const listeners: ((event: Event) => void)[] = [];
    const read = createReader(
        (answer) =>
            queueMicrotask(() => {
                for (const hear of listeners) hear({ data: answer } as never);
            }),
        () => new Date(),
    );
    return {
        addEventListener: (type: string, hear: unknown) => {
            if (type === "message") listeners.push(hear as (event: Event) => void);
        },
        postMessage: (request: Parameters<typeof read>[0]) => void read(request),
        terminate,
    } as ReaderWorker;
}
