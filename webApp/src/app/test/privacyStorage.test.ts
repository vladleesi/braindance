// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const root = resolve(import.meta.dirname, "../../../..");
const POLICY = resolve(root, "webApp/src/jsMain/resources/privacy/index.html");

/** What the privacy policy says for each key the web app writes to browser storage. */
const POLICY_WORDS: Record<string, string> = {
    "braindance.theme": "your theme choice",
    "braindance.libraryView": "as a grid or a list",
    "braindance.changelogSeen": "the version whose What’s new page you last opened",
    "braindance.developmentNoteHidden": "whether you closed the note on Home",
    "braindance.analyticsChoice": "whether you let Braindance count your visits and the day you chose",
};

/** Keys the store reads or removes for old versions and never writes: the policy has nothing to say about them. */
const NEVER_WRITTEN = ["braindance.lightTheme", "braindance.sidebarCollapsed"];

const text = (file: string) =>
    readFileSync(file, "utf8")
        .replace(/<[^>]*>/g, "")
        .replace(/\s+/g, " ");

describe("The privacy policy and the browser's storage", () => {
    const store = readFileSync(resolve(import.meta.dirname, "../bridge/preferences.ts"), "utf8");
    const written = [...store.matchAll(/["'`](braindance\.[A-Za-z]+)["'`]/g)]
        .map((match) => match[1] as string)
        .filter((key) => !NEVER_WRITTEN.includes(key));

    it("says something about every key the preferences write, so a new key fails until the policy names it", () => {
        expect([...new Set(written)].sort()).toEqual(Object.keys(POLICY_WORDS).sort());
    });

    it("names each stored choice, and says which the apps keep", () => {
        const policy = text(POLICY);
        for (const [key, words] of Object.entries(POLICY_WORDS)) {
            expect(policy, `${key} is not named in the privacy policy`).toContain(words);
        }
        expect(policy).toContain("The Android and iOS apps keep the first three on your device");
    });
});
