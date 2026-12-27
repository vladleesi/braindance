// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const read = (path: string) =>
    readFileSync(resolve(import.meta.dirname, path), "utf8").replace(/\/\*[\s\S]*?\*\//g, "");
const settings = read("../components/settings/settings.css");
const changelog = read("../components/about/about.css");

/** The declarations of the first rule for [selector] inside the at-rule that starts with [query]. */
function inside(sheet: string, query: string, selector: string): string {
    const start = sheet.indexOf(query);
    expect(start, query).toBeGreaterThanOrEqual(0);
    const end = sheet.indexOf("\n}\n", start);
    const block = sheet.slice(start, end);
    const found = block.match(new RegExp(`${selector.replace(/[.]/g, "\\.")} \\{([^}]*)\\}`));
    expect(found, `${selector} in ${query}`).not.toBeNull();
    return found?.[1] ?? "";
}

// jsdom lays nothing out, so these hold the widths where the layouts change, which Chrome shows.
describe("Settings' layout", () => {
    it("is a row with a 224 px column from 900 px, and stacks with its links in a wrapping row under it", () => {
        expect(settings).toMatch(/\.bd-settings \{[^}]*flex-direction: row;/);
        expect(settings).toMatch(/\.bd-settings__aside \{[^}]*width: 224px;/);
        const stacked = "@media (width < 56.25em)";
        expect(inside(settings, stacked, ".bd-settings")).toContain("flex-direction: column;");
        const aside = inside(settings, stacked, ".bd-settings__aside");
        expect(aside).toContain("position: static;");
        expect(aside).toContain("width: auto;");
        const nav = inside(settings, stacked, ".bd-settings__nav");
        expect(nav).toContain("flex-direction: row;");
        expect(nav).toContain("flex-wrap: wrap;");
    });
});

describe("The changelog's release picker", () => {
    it("stacks above the release only under 768 px, and keeps its column beside it from there", () => {
        expect(changelog).toContain("@media (width < 48em) {\n    .bd-changelog {");
        expect(changelog).not.toMatch(/@media \(width < 56\.25em\) \{\s*\.bd-changelog \{/);
        expect(inside(changelog, "@media (width < 48em) {\n    .bd-changelog {", ".bd-changelog")).toContain(
            "flex-direction: column;",
        );
    });
});
