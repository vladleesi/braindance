// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readdirSync, readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const app = resolve(import.meta.dirname, "..");
const sheets = readdirSync(app, { recursive: true, encoding: "utf8" })
    .filter((path) => path.endsWith(".css"))
    .map((path) => readFileSync(resolve(app, path), "utf8"));
const tokens = readFileSync(resolve(app, "styles/tokens.css"), "utf8");

describe("The keyboard's ring", () => {
    it("is Ink on the light theme's surfaces and cyan on those that stay dark", () => {
        const light = /:root\[data-theme="light"\] \{[^}]*--bd-focus: var\(--bd-ink\);/;
        expect(tokens).toMatch(light);
        const plates = /:root :is\(([^{]*)\) \{\s*--bd-focus: var\(--bd-cyan\);/.exec(tokens)?.[1] ?? "";
        for (const plate of [".bd-hero", ".bd-info-hero", ".bd-viewer", ".bd-game-top"]) {
            expect(plates).toContain(plate);
        }
    });

    it("is covered by the import's sticky bar, which reaches as far past its sides as a tile's ring", () => {
        const sheet = readFileSync(resolve(app, "components/import/import.css"), "utf8");
        const ring =
            /\.bd-import-tile:has\(input:focus-visible\) \{\s*outline: (\d+)px [^;]*;\s*outline-offset: (\d+)px;/;
        const [, width, offset] = ring.exec(sheet) ?? [];
        const sides = /box-shadow:\s*-(\d+)px 0 var\(--bd-bg\),\s*(\d+)px 0 var\(--bd-bg\);/;
        const [, left, right] = sides.exec(sheet) ?? [];
        expect(Math.min(Number(left), Number(right))).toBeGreaterThanOrEqual(Number(width) + Number(offset));
    });

    it("takes its colour from the one token everywhere", () => {
        const colours = sheets.flatMap((sheet) => [...sheet.matchAll(/outline: 2px solid ([^;]+);/g)]);
        const others = new Set(colours.map((match) => match[1]).filter((colour) => colour !== "var(--bd-focus)"));
        // The rest mark the chosen thing, or show only where the system sets the colours.
        expect([...others].sort()).toEqual([
            "CanvasText",
            "currentColor",
            "transparent",
            "var(--bd-outline)",
            "var(--bd-text)",
        ]);
    });
});

describe("A text field's edge", () => {
    const fields: [string, string][] = [
        ["components/ui/formControls.css", ".bd-field__input"],
        ["styles/shell.css", ".bd-search"],
        ["components/about/about.css", ".bd-switcher__search"],
        ["components/library/library.css", ".bd-lib-search"],
        ["components/library/library.css", ".bd-picker__input"],
        ["components/library/library.css", ".bd-list-form__description"],
    ];

    it.each(fields)("in %s, %s, shows at rest and turns to the text colour under the pointer", (path, field) => {
        const css = cssAt(path);
        expect(css(1440, field, "border")).toBe("1px solid var(--bd-muted)");
        expect(css(1440, `${field}:hover`, "border-color")).toBe("var(--bd-text)");
    });

    it.each(fields)("in %s, %s, doubles with focus without moving anything", (path, field) => {
        const css = cssAt(path);
        const focused = ["search", "switcher__search", "lib-search"].some((end) => field.endsWith(end))
            ? `${field}:focus-within`
            : `${field}:focus`;
        expect(css(1440, focused, "box-shadow")).toBe("inset 0 0 0 1px var(--bd-text)");
        expect(css(1440, focused, "border-width")).toBeUndefined();
    });
});
