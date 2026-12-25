// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const app = resolve(import.meta.dirname, "..");
const read = (path: string) => readFileSync(resolve(app, path), "utf8");

/** The declarations of the rule whose selector is [selector], or null. */
function rule(css: string, selector: string): string | null {
    const start = css.indexOf(`${selector} {`);
    if (start < 0) return null;
    return css.slice(css.indexOf("{", start), css.indexOf("}", start));
}

describe("A cover answers the keyboard as it answers a mouse", () => {
    it("lifts a game card into the trail on focus, beside its ring, and not only behind the hover query", () => {
        const focus = rule(read("styles/ui.css"), ".bd-card:focus-visible .bd-card__media");
        expect(focus).toContain("outline: 2px solid var(--bd-focus)");
        expect(focus).toContain("transform: translate(-3px, -3px)");
        expect(focus).toContain("box-shadow: var(--bd-trail-md)");
    });

    it("lifts the Home banner's covers the same way", () => {
        const focus = rule(read("components/browse/homeHero.css"), ".bd-hero__cover:focus-visible .bd-hero__art");
        expect(focus).toContain("outline: 2px solid var(--bd-focus)");
        expect(focus).toContain("transform: translate(-3px, -3px)");
        expect(focus).toContain("box-shadow: var(--bd-trail-md)");
    });

    it("keeps the mouse rules behind a hovering fine pointer", () => {
        const ui = read("styles/ui.css");
        const hover = ui.slice(
            ui.indexOf("@media (hover: hover) and (pointer: fine) {", ui.indexOf(".bd-card__media")),
        );
        expect(hover.slice(0, 200)).toContain(".bd-card:hover .bd-card__media");
        expect(read("components/browse/homeHero.css")).toMatch(
            /@media \(hover: hover\) and \(pointer: fine\) \{\s*\.bd-hero__cover:hover/,
        );
    });

    it("keeps the library rows' exemption for focus, where only the ring shows", () => {
        const focus = rule(
            read("components/library/library.css"),
            ".bd-lib-card--row .bd-card:focus-visible .bd-card__media",
        );
        expect(focus).toContain("transform: none");
        expect(focus).toContain("box-shadow: none");
    });

    it("gives the shelves room for the ring, the lift and a tag hanging over the edge", () => {
        for (const sheet of ["styles/browse.css", "components/browse/releasingThisWeek.css"]) {
            const css = read(sheet);
            expect(css, sheet).toContain("margin: -8px 0 -12px -12px;");
            expect(css, sheet).toContain("padding: 8px 12px 12px 12px;");
        }
    });

    it("hangs a yellow tag 6px over the left edge, 10px from the top, and a kind tag 8px inside the right", () => {
        const css = read("styles/ui.css");
        expect(rule(css, ".bd-card__tag")).toMatch(/top: 10px;\s*left: -6px;/);
        expect(rule(css, ".bd-card__tag--end")).toMatch(/left: auto;\s*right: 8px;/);
    });
});
