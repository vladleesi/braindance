// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const detail = readFileSync(resolve(import.meta.dirname, "../components/detail/detail.css"), "utf8").replace(
    /\/\*[\s\S]*?\*\//g,
    "",
);

/** The text between the braces that open at [start], which holds the rules of an at-rule. */
function block(start: string): string {
    const open = detail.indexOf(start);
    expect(open, start).toBeGreaterThanOrEqual(0);
    let depth = 0;
    for (let at = detail.indexOf("{", open); at < detail.length; at++) {
        if (detail[at] === "{") depth++;
        if (detail[at] === "}" && --depth === 0) return detail.slice(detail.indexOf("{", open) + 1, at);
    }
    throw new Error(`No end for ${start}`);
}

/**
 * The side column of the game page and of the giveaway page, which share its rules: beside the text from 1012 px, under
 * it from 600 px, and inside the column on phones.
 */
describe("The game page's rail", () => {
    // Owner 2026-12-25: the game's rail always scrolls with the page. Only the giveaway's short card stays in view.
    it("is sticky only for the giveaway's card, and only from 1012 px, where it stands beside the text", () => {
        const wide = block("@media (width >= 63.25em)");
        expect(wide).toMatch(/\.bd-detail-aside--sticky \{[^}]*position: var\(--bd-rail-position, sticky\);/);
        expect(detail.match(/position:[^;]*sticky/g), "no other rule makes a rail sticky").toHaveLength(1);
    });

    it("takes the full width under the main column from 600 to 1011 px, its cards in a wrapping row", () => {
        const middle = block("@media (37.5em <= width < 63.25em)");
        expect(middle).toMatch(/\.bd-detail-aside \{[^}]*flex: 1 1 100%;/);
        expect(middle).toMatch(/\.bd-detail-aside \{[^}]*flex-wrap: wrap;/);
        expect(middle).toMatch(/\.bd-detail-aside > \.bd-rail-card \{[^}]*flex: 1 1 200px;[^}]*min-width: 0;/);
        expect(middle).not.toContain("sticky");
    });

    it("stacks each About fact's label over its value in the row of cards, so no value breaks inside a word", () => {
        const middle = block("@media (37.5em <= width < 63.25em)");
        expect(middle).toMatch(/\.bd-about-facts \{[^}]*grid-template-columns: minmax\(0, 1fr\);/);
        expect(middle).toMatch(/\.bd-about-facts__row \{[^}]*display: flex;[^}]*flex-direction: column;/);
    });

    it("gives the giveaway's Details card the same rules, and leaves none to a page's own", () => {
        const selectors = [...block("@media (37.5em <= width < 63.25em)").matchAll(/([^{}]+)\{/g)].map((rule) =>
            (rule[1] ?? "").trim(),
        );
        expect(selectors).toEqual([
            ".bd-detail-aside",
            ".bd-detail-aside > .bd-rail-card",
            ".bd-about-facts",
            ".bd-about-facts__row",
        ]);
        expect(detail).not.toMatch(/\.bd-detail-body--(game|giveaway) \.bd-detail-aside/);
    });
});

// Owner 2026-12-25: from 1360 px the column stands beside the title, 20 px under the picture and level with the trail.
describe("The game page's side column from 1360 px", () => {
    const hero = cssAt("components/detail/gameHero.css");
    const page = ".bd-game-page--side";

    it("spans the hero and the page under it, 284px wide and 32px from the hero's 720px of text", () => {
        for (const width of [1360, 1440, 2560]) {
            expect(hero(width, page, "display"), `${width}`).toBe("grid");
            expect(hero(width, page, "grid-template")?.replace(/\s+/g, " "), `${width}`).toBe(
                "auto 1fr / minmax(var(--bd-game-pad), 1fr) var(--bd-game-column) minmax(0, 32px) 284px minmax(var(--bd-game-pad), 1fr)",
            );
            expect(hero(width, page, "--bd-game-column"), `${width}`).toBe(
                "calc(var(--bd-game-cover-width) + var(--bd-game-gap) + var(--bd-reading-width))",
            );
            expect(hero(width, `${page} .bd-detail-aside`, "grid-area"), `${width}`).toBe("1 / 4 / 3");
        }
        expect(hero(1359, page, "display")).toBeUndefined();
    });

    it("starts where the hero's text does, with and without a picture", () => {
        expect(hero(1440, `${page} .bd-detail-aside`, "margin")).toBe(
            "calc(var(--bd-game-lift) + var(--bd-game-text)) 0 72px",
        );
        expect(hero(1440, ".bd-game-hero__head", "padding-top")).toBe("var(--bd-game-text)");
        expect(hero(1440, ".bd-game-page", "--bd-game-text")).toBe("0px");
    });

    it("moves the line under the hero to the text's column", () => {
        expect(hero(1440, `${page} > .bd-game-hero`, "box-shadow")).toBe("none");
        expect(hero(1440, `${page} .bd-detail-main`, "grid-area")).toBe("2 / 2");
        expect(hero(1440, `${page} .bd-detail-main`, "box-shadow")).toBe("inset 0 1px 0 var(--bd-line)");
        expect(hero(1359, `${page} > .bd-game-hero`, "box-shadow")).toBeUndefined();
    });
});

describe("The game hero's parallax", () => {
    // Owner 2026-12-25: it began only once the hero no longer fitted the window, so the first scrolling moved nothing.
    it("follows the page's scroll from its first pixel until the band is gone, and only when motion is welcome", () => {
        const hero = readFileSync(resolve(import.meta.dirname, "../components/detail/gameHero.css"), "utf8");
        const motion = hero.slice(hero.indexOf("@media (prefers-reduced-motion: no-preference)"));
        expect(motion).toMatch(
            /animation-timeline: scroll\(root block\);\s*animation-range: 0px var\(--bd-game-band\);/,
        );
        expect(hero.match(/animation-timeline:/g)).toHaveLength(2);
        expect(hero).not.toContain("view-timeline");
    });
});

describe("The page body's labels", () => {
    it("has no rule left for the old fact pill", () => {
        expect(detail).not.toMatch(/\.bd-highlight[ ,{:]/);
    });

    it("leaves the YouTube tag's look to the shared tag and only places it on the still", () => {
        const placed = detail.match(/\.bd-media-source \{([^}]*)\}/)?.[1] ?? "";
        expect(placed).toContain("position: absolute;");
        expect(placed).toContain("left: 12px;");
        expect(placed).toContain("bottom: 12px;");
        expect(placed).not.toMatch(/background|border|padding|font/);
        expect(detail).toMatch(/\.bd-media-source \{[^}]*left: 10px;[^}]*bottom: 10px;/);
    });
});

describe("The About card's labels with large text", () => {
    // At 200% text "Perspective" ran 46 px into its value, because the label column was fixed at 104 px.
    const detailAt = cssAt("components/detail/detail.css");
    const facts = ".bd-about-facts";

    it("lets a phone's label column grow to its longest word, and stacks each label over its value under 16em", () => {
        for (const width of [320, 390, 599]) {
            expect(detailAt(width, facts, "grid-template-columns"), `${width}`).toBe(
                "minmax(104px, max-content) minmax(0, 1fr)",
            );
        }
        for (const width of [100, 255]) {
            expect(detailAt(width, facts, "grid-template-columns"), `${width}`).toBe("minmax(0, 1fr)");
            expect(detailAt(width, ".bd-about-facts__row", "flex-direction"), `${width}`).toBe("column");
        }
        expect(detailAt(390, ".bd-about-facts__row", "flex-direction")).toBeUndefined();
    });
});

describe("Related", () => {
    const at = cssAt("components/detail/detail.css");
    it("lists its games in two columns, and in one on a phone, with 15px names over 13px kinds", () => {
        expect(at(1440, ".bd-related__rows", "grid-template-columns")).toBe("repeat(2, minmax(0, 1fr))");
        expect(at(390, ".bd-related__rows", "grid-template-columns")).toBe("minmax(0, 1fr)");
        expect(at(1440, ".bd-related-row__title", "font-size")).toBe("0.9375rem");
        expect(at(1440, ".bd-related-row__meta", "font-size")).toBe("0.8125rem");
    });

    it("draws its kinds without a button's own border, and the chosen one as a ring", () => {
        const hero = cssAt("components/detail/gameHero.css");
        expect(hero(1440, ".bd-game-option", "border")).toBe("0");
        expect(hero(1440, ".bd-game-option.is-selected", "background")).toBe("transparent");
        expect(hero(1440, ".bd-game-option.is-selected", "box-shadow")).toBe("inset 0 0 0 1.5px var(--bd-text)");
    });
});
