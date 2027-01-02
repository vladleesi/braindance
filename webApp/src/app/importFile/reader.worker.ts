// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The reader in a worker of its own: ending the worker drops the file from memory, and a file that takes too long
// never freezes the page. Only messages are here.

import type { ReaderRequest } from "./messages";
import { createReader } from "./reader";

const read = createReader(
    (answer) => self.postMessage(answer),
    () => new Date(),
);

self.onmessage = (event: MessageEvent<ReaderRequest>) => void read(event.data);
