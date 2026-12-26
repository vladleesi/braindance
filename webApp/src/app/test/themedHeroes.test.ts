// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The heroes of the game, event and giveaway pages follow the theme, and the banners of Home and About stay Ink. What a
// browser would compute is checked here from the stylesheets, with the contrast of each pair of colours.
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const read = (path: string) =>
    readFileSync(resolve(import.meta.dirname, "..", path), "utf8").replace(/\/\*[\s\S]*?\*\//g, "");
const game = read("components/detail/gameHero.css");
const detail = read("components/detail/detail.css");
const tokens = read("styles/tokens.css");
const [dark = "", light = ""] = tokens.split(':root[data-theme="light"] {');

function luminance(hex: string): number {
    const [red = 0, green = 0, blue = 0] = [1, 3, 5].map((at) => {
        const channel = Number.parseInt(hex.slice(at, at + 2), 16) / 255;
        return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4;
    });
    return 0.2126 * red + 0.7152 * green + 0.0722 * blue;
}

/** The contrast of two tokens in a theme, such as `text` on `bg`. */
function contrast(theme: string, front: string, back: string): number {
    const value = (name: string) => {
        const own = new RegExp(`--bd-${name}: (#[0-9a-f]{6});`);
        return (own.exec(theme) ?? own.exec(dark))?.[1] ?? "";
    };
    const [high = 0, low = 0] = [luminance(value(front)), luminance(value(back))].sort((one, other) => other - one);
    return (high + 0.05) / (low + 0.05);
}

describe("The heroes of the detail pages", () => {
    it("take no Ink colour but for the plate of a missing cover and the buttons that stand on a picture", () => {
        const hero = detail.slice(0, detail.indexOf(".bd-detail-body {"));
        expect(hero).not.toMatch(/--bd-ink/);
        const inks = [...game.matchAll(/([^{}]*)\{([^{}]*--bd-ink[^{}]*)\}/g)];
        expect(inks.map(([, selector]) => selector?.trim())).toEqual([
            ".bd-game-hero",
            ".bd-game-top .bd-icon-button--filled",
        ]);
        expect(inks[0]?.[2]?.match(/var\(--bd-ink[a-z-]*\)/g)).toEqual([
            "var(--bd-ink-plate-a)",
            "var(--bd-ink-plate-b)",
            "var(--bd-ink-plate-c)",
            "var(--bd-ink-plate-mark)",
        ]);
    });

    it("end with a 1px line across the whole width at every size, while the page loads too", () => {
        const sheets = {
            ".bd-game-hero": cssAt("components/detail/gameHero.css"),
            ".bd-detail-hero": cssAt("components/detail/detail.css"),
        };
        for (const [hero, style] of Object.entries(sheets)) {
            for (const width of [320, 390, 820, 1180, 1440, 2560]) {
                expect(style(width, hero, "box-shadow"), `${hero} ${width}`).toBe("inset 0 -1px 0 var(--bd-line)");
            }
        }
    });

    it("read well in both themes", () => {
        for (const [name, theme] of Object.entries({ dark, light })) {
            expect(contrast(theme, "text", "bg"), `${name}: the title`).toBeGreaterThan(15);
            expect(contrast(theme, "muted", "bg"), `${name}: the date and developer`).toBeGreaterThan(5.5);
            expect(contrast(theme, "muted", "control"), `${name}: a detail on a pill`).toBeGreaterThan(5);
            expect(contrast(theme, "inverse-text", "inverse"), `${name}: the main button`).toBeGreaterThan(15);
        }
    });

    it("leave the banners of Home and About on Ink", () => {
        expect(read("components/browse/homeHero.css")).toMatch(/background: var\(--bd-ink\);/);
        expect(read("components/about/about.css")).toMatch(/background: var\(--bd-ink\);/);
    });
});

describe("A game's overview and storyline", () => {
    it("stands on the hero's two columns from 600px, with its text at most 720px wide, and stacks on phones", () => {
        const hero = cssAt("components/detail/gameHero.css");
        const overview = ".bd-detail-main > .bd-game-text";
        for (const width of [600, 820, 1180, 1440, 2560]) {
            expect(hero(width, overview, "grid-template-columns"), `${width}`).toBe(
                "minmax(var(--bd-game-cover-width), max-content) minmax(0, var(--bd-reading-width))",
            );
            expect(hero(width, overview, "gap"), `${width}`).toBe("12px var(--bd-game-gap)");
        }
        for (const width of [320, 390, 599]) {
            expect(hero(width, overview, "display"), `${width}`).toBeUndefined();
        }
        // The columns are the hero's own, so a change to the cover's width moves both.
        for (const [width, cover, gap] of [
            [820, "150px", "24px"],
            [1180, "180px", "32px"],
            [1440, "204px", "40px"],
        ] as const) {
            expect(hero(width, ".bd-game-page", "--bd-game-cover-width"), `${width}`).toBe(cover);
            expect(hero(width, ".bd-game-page", "--bd-game-gap"), `${width}`).toBe(gap);
        }
    });

    it("are cut to four lines, five on phones, and run as one block until they open", () => {
        const detail = cssAt("components/detail/detail.css");
        for (const [width, lines] of [
            [1440, "4"],
            [600, "4"],
            [599, "5"],
            [320, "5"],
        ] as const) {
            expect(detail(width, ".bd-detail-prose--clamped", "-webkit-line-clamp"), `${width}`).toBe(lines);
            expect(detail(width, ".bd-detail-prose--clamped", "white-space"), `${width}`).toBe("normal");
            expect(detail(width, ".bd-detail-prose", "white-space"), `${width}`).toBe("pre-line");
        }
    });
});
