// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readdirSync, readFileSync } from "node:fs";
import { join, relative, resolve } from "node:path";
import { describe, expect, it } from "vitest";

const app = resolve(import.meta.dirname, "..");
const read = (path: string) => readFileSync(resolve(app, path), "utf8");

/** Every TSX file of the app outside its tests and stories. */
function sources(directory = app): string[] {
    return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
        const path = join(directory, entry.name);
        if (entry.isDirectory()) return entry.name === "test" || entry.name === "testing" ? [] : sources(path);
        return entry.name.endsWith(".tsx") && !entry.name.endsWith(".stories.tsx") ? [path] : [];
    });
}

describe("Where a breadcrumb sits", () => {
    it("is placed only through CrumbRow, so every page puts its trail in the same spot, but a game's hero", () => {
        const bare = sources()
            .filter((path) => !path.endsWith(join("ui", "Breadcrumb.tsx")))
            .filter((path) => /<Breadcrumb\b/.test(readFileSync(path, "utf8")))
            .map((path) => relative(app, path));
        // A game's hero puts its trail above the title, inside the picture's fade, and no row of its own holds it.
        expect(bare).toEqual([join("components", "detail", "GameHero.tsx")]);
    });

    it("leaves a game's own name out of its hero's trail, which sits right above the title", () => {
        const hero = read("components/detail/GameHero.tsx");
        expect(hero).toMatch(/<Breadcrumb items=\{crumbs\} onHero hideCurrent \/>/);
    });

    it("starts the same distance under the header in a hero and at the top of a page", () => {
        expect(read("styles/tokens.css")).toContain("--bd-crumb-top: 20px;");
        expect(read("components/detail/detail.css")).toContain("padding: var(--bd-crumb-top) var(--bd-gutter) 48px;");
        const ui = read("styles/ui.css");
        expect(ui).toContain("padding: var(--bd-page-top) var(--bd-gutter) 72px;");
        expect(ui).toMatch(
            /\.bd-page > \.bd-crumb-row,\n\.bd-page > \.bd-title-block > \.bd-crumb-row \{\n\s+margin-top: calc\(var\(--bd-crumb-top\) - var\(--bd-page-top\)\);/,
        );
    });
});
