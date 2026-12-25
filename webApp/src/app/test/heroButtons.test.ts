// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const detail = readFileSync(resolve(import.meta.dirname, "../components/detail/detail.css"), "utf8");
const hero = readFileSync(resolve(import.meta.dirname, "../components/detail/gameHero.css"), "utf8");

describe("The detail hero's buttons", () => {
    it("draws the primary and the in-collection button in Ink's inverse colours, since the hero is Ink in both themes", () => {
        const found = detail.match(
            /\n\.bd-detail-hero \.bd-button--primary,\n\.bd-detail-hero \.bd-button--inverse \{([^}]*)\}/,
        );
        expect(found, "one rule for both buttons").toBeTruthy();
        expect(found?.[1]).toContain("background: var(--bd-ink-text);");
        expect(found?.[1]).toContain("color: var(--bd-ink);");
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

    it("makes every pill of your row 44px tall, the white one first and light on Ink", () => {
        const pill = hero.match(/\n\.bd-game-pill \{([^}]*)\}/)?.[1] ?? "";
        expect(pill).toContain("height: 44px;");
        const white = hero.match(/\n\.bd-game-pill--white \{([^}]*)\}/)?.[1] ?? "";
        expect(white).toContain("background: var(--bd-ink-text);");
        expect(white).toContain("color: var(--bd-ink);");
        // The trail is the primary button's own: no rule for a row pill, the white one in any state included, draws it.
        // The rendered pill is checked in gameRow.test.tsx, and this checks what only a stylesheet can add.
        const rules = [...hero.matchAll(/([^{}]*\.bd-game-pill[^{}]*)\{([^{}]*)\}/g)];
        expect(rules.length, "the row pills' rules").toBeGreaterThan(1);
        for (const [, selector, declarations] of rules) {
            expect(declarations, `${selector?.trim()} draws no trail`).not.toMatch(/trail|box-shadow|drop-shadow/);
        }
    });
});
