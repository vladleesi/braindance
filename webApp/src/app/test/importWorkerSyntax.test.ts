// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The reader is one worker file, so syntax a browser of the build's target cannot parse stops every import in it.

import { readFileSync } from "node:fs";
import { dirname, relative, resolve } from "node:path";
import { describe, expect, it } from "vitest";

const ROOT = resolve(import.meta.dirname, "..");

/** The worker's entry and every source it imports, by what is written after `from` and `import`. */
function workerSources(): string[] {
    const found = new Set([resolve(ROOT, "importFile/reader.worker.ts")]);
    for (const file of found) {
        if (file.endsWith(".json")) continue;
        for (const [, path = ""] of readFileSync(file, "utf8").matchAll(/(?:from|import) "(\.[^"]+)"/g)) {
            const target = resolve(dirname(file), path);
            found.add(path.endsWith(".json") ? target : `${target}.ts`);
        }
    }
    return [...found];
}

describe("the sources of the reader's worker", () => {
    it("are found from its entry", () => {
        const names = workerSources().map((file) => relative(ROOT, file));
        expect(names).toContain("importFile/survey.ts");
        expect(names).toContain("importFile/knownFiles.ts");
        expect(names).toContain("importFile/platforms.json");
    });

    // Safari has lookbehind only from 16.4, while it has the rest the app needs from 15.4.
    it("hold no lookbehind in a pattern", () => {
        const held = workerSources().filter((file) => /\(\?<[=!]/.test(readFileSync(file, "utf8")));
        expect(held.map((file) => relative(ROOT, file))).toEqual([]);
    });
});
