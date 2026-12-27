// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Owner 2026-12-25: the poster headline's sizes and the last scene's measures by screen class, read from the sheets as
// a browser would at each width, with the design's section 3 as the table.
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const poster = cssAt("components/ui/posterHeading.css");
const scene = cssAt("components/ui/lastScene.css");
const hero = cssAt("components/browse/homeHero.css");
const about = cssAt("components/about/about.css");

describe("The poster headline", () => {
    it("is 84px from 1280, 64 and 48 under that, and 44 and 38 on phones, with the page's own middle sizes", () => {
        for (const width of [1280, 1440, 1920])
            expect(poster(width, ".bd-poster", "font-size"), `${width}`).toBe("min(5.25rem, var(--bd-poster-fit))");
        for (const width of [900, 1100, 1279]) {
            expect(poster(width, ".bd-poster", "font-size"), `${width}`).toBe(
                "min(var(--bd-poster-mid), var(--bd-poster-fit))",
            );
        }
        for (const width of [600, 760, 899]) {
            expect(poster(width, ".bd-poster", "font-size"), `${width}`).toBe(
                "min(var(--bd-poster-narrow), var(--bd-poster-fit))",
            );
        }
        for (const width of [360, 390, 599])
            expect(poster(width, ".bd-poster", "font-size"), `${width}`).toBe("min(2.75rem, var(--bd-poster-fit))");
        for (const width of [320, 359])
            expect(poster(width, ".bd-poster", "font-size"), `${width}`).toBe("min(2.375rem, var(--bd-poster-fit))");
        // Home steps 64 then 48. About steps 68 then 52.
        expect(poster(1440, ".bd-poster", "--bd-poster-mid")).toBe("4rem");
        expect(poster(1440, ".bd-poster", "--bd-poster-narrow")).toBe("3rem");
        expect(about(1440, ".bd-poster.bd-about-hero__title", "--bd-poster-mid")).toBe("4.25rem");
        expect(about(1440, ".bd-poster.bd-about-hero__title", "--bd-poster-narrow")).toBe("3.25rem");
        // A line never wraps: the widest takes 5.57 times the size on Home and 7.45 on About.
        expect(poster(1440, ".bd-poster", "--bd-poster-fit")).toBe("17.6cqw");
        expect(about(1440, ".bd-poster.bd-about-hero__title", "--bd-poster-fit")).toBe("13.2cqw");
    });

    it("is bold italic capitals on white with a tight line, and never breaks inside a word", () => {
        expect(poster(1440, ".bd-poster", "line-height")).toBe("0.94");
        expect(poster(1440, ".bd-poster", "letter-spacing")).toBe("-0.04em");
        expect(poster(1440, ".bd-poster", "font-style")).toBe("italic");
        expect(poster(1440, ".bd-poster", "text-transform")).toBe("uppercase");
        expect(poster(1440, ".bd-poster", "color")).toBe("var(--bd-ink-text)");
        expect(poster(1440, ".bd-page-heading.bd-poster", "overflow-wrap")).toBe("normal");
    });

    it("draws the echo as a text shadow of 4, 8 and 12px, and 2, 4 and 6px on phones", () => {
        const echo = (width: number) => poster(width, ".bd-poster__echo", "text-shadow")?.replace(/\s+/g, " ");
        expect(echo(1440)).toBe("4px 4px 0 var(--bd-cyan), 8px 8px 0 var(--bd-magenta), 12px 12px 0 var(--bd-yellow)");
        expect(echo(390)).toBe("2px 2px 0 var(--bd-cyan), 4px 4px 0 var(--bd-magenta), 6px 6px 0 var(--bd-yellow)");
    });
});

describe("The Home banner is an Ink plate in both themes", () => {
    it("takes Ink's colours for itself and the parts inside it", () => {
        expect(hero(1440, ".bd-hero", "background")).toBe("var(--bd-ink)");
        expect(hero(1440, ".bd-hero", "--bd-text")).toBe("var(--bd-ink-text)");
        expect(hero(1440, ".bd-hero", "--bd-inverse")).toBe("var(--bd-ink-text)");
        expect(hero(1440, ".bd-hero", "border")).toBe("1px solid var(--bd-hero-line)");
        expect(hero(1440, ".bd-hero", "min-height")).toBe("468px");
    });

    it("has no rule of its own for the light theme, which would put the echo on a light surface", () => {
        const css = readFileSync(resolve(import.meta.dirname, "../components/browse/homeHero.css"), "utf8").replace(
            /\/\*[\s\S]*?\*\//g,
            "",
        );
        expect(css).not.toMatch(/data-theme|prefers-color-scheme/);
    });
});

describe("The last scene", () => {
    it("is a panel of 300px at least, with the word 340px behind the card, and 240px while the panel is under 820", () => {
        expect(scene(1440, ".bd-last-scene", "min-height")).toBe("300px");
        expect(scene(1440, ".bd-last-scene", "padding")).toBe("72px 16px 40px");
        expect(scene(1440, ".bd-last-scene__word", "font-size")).toBe("21.25rem");
        expect(scene(1440, ".bd-last-scene__card", "max-width")).toBe("440px");
        expect(scene(1440, ".bd-last-scene__card", "padding")).toBe("24px 28px");
        // A container query follows the panel's own width, which the width reader cannot, so this reads the source.
        const css = readFileSync(resolve(import.meta.dirname, "../components/ui/lastScene.css"), "utf8");
        expect(css).toContain("container-type: inline-size;");
        expect(/@container \(width < 820px\) \{\s*\.bd-last-scene__word \{\s*font-size: 15rem;/.test(css)).toBe(true);
    });

    it("puts the 132px word whole 18px from the top on phones, the card full width under it", () => {
        expect(scene(390, ".bd-last-scene", "padding")).toBe("104px 16px 16px");
        expect(scene(390, ".bd-last-scene__word", "font-size")).toBe("min(8.25rem, 41cqw)");
        expect(scene(390, ".bd-last-scene__word", "inset")).toBe("18px 0 auto");
        expect(scene(390, ".bd-last-scene__word", "transform")).toBe("translateX(-0.14em)");
        expect(scene(390, ".bd-last-scene__card", "width")).toBe("100%");
        expect(scene(600, ".bd-last-scene__card", "width")).toBeUndefined();
    });

    it("stands 72px under Home's content on a computer, where its sections are 56px apart", () => {
        expect(scene(1440, ".bd-home > .bd-last-scene", "margin-top")).toBe("16px");
        expect(scene(390, ".bd-home > .bd-last-scene", "margin-top")).toBeUndefined();
    });
});
