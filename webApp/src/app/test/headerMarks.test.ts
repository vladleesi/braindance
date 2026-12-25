// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const shell = readFileSync(resolve(import.meta.dirname, "../styles/shell.css"), "utf8");

/** The declarations of the rule in the shell's sheet with exactly the selector [selector]. */
function rule(selector: string): string {
    const escaped = selector.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    const found = shell.match(new RegExp(`(?:^|\\n)${escaped} \\{([^}]*)\\}`));
    expect(found, `a rule for ${selector}`).toBeTruthy();
    return found?.[1] ?? "";
}

describe("The header's and the bottom bar's current-page marks", () => {
    it("draws the current item as a bar in the text colour that ends in three 6px colour blocks", () => {
        const bar = rule(".bd-nav__marker::before");
        expect(bar).toContain("flex: 1;");
        expect(bar).toContain("background: var(--bd-text);");
        const blocks = rule(".bd-nav__marker i");
        expect(blocks).toContain("flex: none;");
        expect(blocks).toContain("width: 6px;");
    });

    it("marks the bottom bar's current item with 14px of the text colour and three 5px colour blocks, side by side", () => {
        const bar = rule(".bd-bottom-nav__marker::before");
        expect(bar).toContain("width: 14px;");
        expect(bar).toContain("background: var(--bd-text);");
        const blocks = rule(".bd-bottom-nav__marker i");
        expect(blocks).toContain("width: 5px;");
        expect(rule(".bd-bottom-nav__marker")).not.toContain("gap");
    });

    it("rings the current account icon with a plain 2px line in the text colour, and no brand colours", () => {
        const ring = rule(".bd-avatar.is-current::before");
        expect(ring).toContain("inset: -4px;");
        expect(ring).toContain("border: 2px solid var(--bd-text);");
        expect(ring).not.toContain("gradient");
        expect(shell).not.toContain("conic-gradient");
    });
});
