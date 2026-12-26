// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const detail = readFileSync(resolve(import.meta.dirname, "../components/detail/detail.css"), "utf8");
const hero = readFileSync(resolve(import.meta.dirname, "../components/detail/gameHero.css"), "utf8");

describe("The detail hero's buttons", () => {
    it("leaves the primary button's colours to the shared one, whose fill turns with the theme as the hero does", () => {
        expect(detail).not.toMatch(/bd-detail-hero[^{}]*bd-button--(primary|inverse)[^{}]*\{[^}]*(background|color):/);
        const ui = readFileSync(resolve(import.meta.dirname, "../styles/ui.css"), "utf8");
        const primary = ui.match(/\n\.bd-button--primary \{([^}]*)\}/)?.[1] ?? "";
        expect(primary).toContain("background: var(--bd-inverse);");
        expect(primary).toContain("color: var(--bd-inverse-text);");
    });

    it("keeps the +N more pill 24px tall on a phone and on a computer, with a 44px target around it", () => {
        const more = hero.match(/\n\.bd-game-more \{([^}]*)\}/)?.[1] ?? "";
        expect(more).toContain("height: 24px;");
        expect(more).toContain("padding: 0 9px;");
        expect(more).toContain("position: relative;");
        const frame = hero.match(/\n\.bd-game-more::after \{([^}]*)\}/)?.[1] ?? "";
        // 24px tall and 10px more above and below is 44px.
        expect(frame).toContain("inset: -10px -4px;");
        // Editions' pill is the edition pill's height instead: 36px on a computer and 40px on a phone.
        expect(hero).toMatch(/\.bd-game-more--edition \{[^}]*height: 36px;/);
        expect(hero).toMatch(/\.bd-game-edition,\n\s+\.bd-game-more--edition \{[^}]*height: 40px;/);
    });

    it("clamps a title at three lines, and on a phone at five only past forty characters", () => {
        expect(hero).toMatch(/\n\.bd-game-title \{[^}]*-webkit-line-clamp: 3;[^}]*line-clamp: 3;/);
        const phone = hero.slice(hero.indexOf("    .bd-game-title {"), hero.indexOf("    .bd-game-origin {"));
        const [usual, long] = phone.split("    .bd-game-title--long {");
        expect(usual, "a usual phone title keeps the three lines").not.toContain("line-clamp");
        expect(long).toContain("-webkit-line-clamp: 5;");
        expect(long).toContain("line-clamp: 5;");
    });

    it("makes every pill of your row 44px tall, the first one in the theme's inverse colours", () => {
        const pill = hero.match(/\n\.bd-game-pill \{([^}]*)\}/)?.[1] ?? "";
        expect(pill).toContain("height: 44px;");
        const first = hero.match(/\n\.bd-game-pill--inverse \{([^}]*)\}/)?.[1] ?? "";
        expect(first).toContain("background: var(--bd-inverse);");
        expect(first).toContain("color: var(--bd-inverse-text);");
    });

    it("lets a pill and a tag wrap in a window narrower than their words, so large text never runs them off it", () => {
        const pill = hero.match(/\n\.bd-game-pill \{([^}]*)\}/)?.[1] ?? "";
        expect(pill).toContain("max-width: 100%;");
        expect(pill).not.toContain("white-space: nowrap;");
        expect(hero.match(/\n\.bd-game-pill--add \{([^}]*)\}/)?.[1]).toContain("max-width: calc(100% - 6px);");
        const ui = readFileSync(resolve(import.meta.dirname, "../styles/ui.css"), "utf8");
        const tag = ui.match(/\n\.bd-tag \{([^}]*)\}/)?.[1] ?? "";
        expect(tag).toContain("max-width: 100%;");
        expect(tag).toContain("min-height: 1.375rem;");
        expect(tag).not.toMatch(/(^|[^-])height:/);
        expect(ui.match(/\n\.bd-tag__text \{([^}]*)\}/)?.[1]).not.toContain("white-space: nowrap;");
    });

    it("draws the trail on the sliced Add to collection alone, never on the pill of a made choice or any other pill", () => {
        // The rendered classes are checked in gameRow.test.tsx, and this checks what only a stylesheet can add.
        const bare = hero.replace(/\/\*[\s\S]*?\*\//g, "");
        const rules = [...bare.matchAll(/([^{}]*\.bd-game-pill[^{}]*)\{([^{}]*)\}/g)];
        expect(rules.length, "the row pills' rules").toBeGreaterThan(1);
        for (const [, selector, declarations] of rules) {
            const name = selector?.trim() ?? "";
            if (/trail|box-shadow|drop-shadow/.test(declarations ?? "")) {
                expect(name, "a rule that draws a trail").toMatch(/^\.bd-game-pill--add(:hover|:active)?$/);
            }
        }
        const sliced = hero.match(/\n\.bd-game-pill--add \{([^}]*)\}/)?.[1] ?? "";
        expect(sliced).toContain("box-shadow: var(--bd-trail-sm);");
        expect(sliced).toContain("margin-right: 6px;");
        expect(hero).toMatch(/\.bd-game-pill--add:hover \{[^}]*translate\(-1px, -1px\);[^}]*var\(--bd-trail-md\);/);
        expect(hero).toMatch(/\.bd-game-pill--add:active \{[^}]*translate\(2px, 2px\);[^}]*box-shadow: none;/);
    });

    // Phase 1 review: the width was set only under 600 px, and from 672 to 688 and 772 to 792 px pressing the pill pushed
    // the next one to a new row.
    it("keeps the Wishlist pill at the width of its longer words at every screen size, not only on phones", () => {
        const wish = hero.match(/\n\.bd-game-pill--wish \{([^}]*)\}/)?.[1] ?? "";
        expect(wish).toContain("min-width: calc(52px + 4.75rem);");
        expect(wish).toContain("justify-content: center;");
        const rules = [...hero.matchAll(/\.bd-game-pill--wish \{[^}]*\}/g)];
        expect(rules, "one rule, so no media query can take the width away").toHaveLength(1);
    });

    // Phase 1 review: with the browser's text at 24 px (1920 wide) or 32 px (2560 wide) the two scores were wider than
    // the column under the cover and crossed into the text.
    it("lets the scores under the cover wrap, so large text cannot push them into the text column", () => {
        const scores = hero.match(/\n\.bd-game-scores \{([^}]*)\}/)?.[1] ?? "";
        expect(scores).toContain("display: flex;");
        expect(scores).toContain("flex-wrap: wrap;");
        const side = hero.match(/\n\.bd-game-hero__side \{([^}]*)\}/)?.[1] ?? "";
        expect(side, "the column is as wide as the cover").toContain("width: var(--bd-game-cover-width);");
    });
});
