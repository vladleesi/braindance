// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const base = readFileSync(resolve(import.meta.dirname, "../styles/base.css"), "utf8");

describe("The page's scrollbar", () => {
    // jsdom lays nothing out and the browser tests hide scrollbars, so the rule itself is what can be checked.
    it("keeps its room on a page that does not scroll, so the header stays still as a page loads", () => {
        const html = base.match(/(?:^|\n)html \{([^}]*)\}/)?.[1];
        expect(html, "a rule for html").toBeTruthy();
        expect(html).toMatch(/^\s*scrollbar-gutter: stable;$/m);
    });
});
