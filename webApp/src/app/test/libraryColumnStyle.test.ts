// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const library = cssAt("components/library/library.css");
const tokens = cssAt("styles/tokens.css");
const sheet = readFileSync(resolve(import.meta.dirname, "../components/library/library.css"), "utf8");

// jsdom lays nothing out, so these hold the measures the library's sheet states at each screen class.
describe("The library's side column", () => {
    it("is 224px from 900px with 48px to the content, and the full width above it under 900px", () => {
        expect(library(900, ".bd-lib-layout", "grid-template-columns")).toBe("224px minmax(0, 1fr)");
        expect(library(1440, ".bd-lib-layout", "grid-template-columns")).toBe("224px minmax(0, 1fr)");
        expect(library(899, ".bd-lib-layout", "grid-template-columns")).toBe("minmax(0, 1fr)");
        expect(library(600, ".bd-lib-layout", "grid-template-columns")).toBe("minmax(0, 1fr)");
        // The row gap is 32px where the column is on top, and the column gap 48px where it is beside.
        expect(library(900, ".bd-lib-layout", "gap")).toBe("32px 48px");
        expect(library(600, ".bd-lib-layout", "gap")).toBe("32px 48px");
    });

    it("sticks from 900px under the header, only while it fits the window, and not under 900px", () => {
        // useStickyRail writes `static` for a column taller than the window, and nothing while it fits.
        expect(library(900, ".bd-lib-side", "position")).toBe("var(--bd-rail-position, sticky)");
        expect(library(899, ".bd-lib-side", "position")).toBeUndefined();
        // useStickyRail's offset, with the header's height and a 24px gap when it has written none.
        expect(library(900, ".bd-lib-side", "top")).toBe("var(--bd-rail-top, calc(var(--bd-sticky-top) + 24px))");
    });

    it("spaces its parts as the design does: 20px, groups 16px apart and 2px inside, links 44px", () => {
        expect(library(1440, ".bd-lib-side", "gap")).toBe("20px");
        expect(library(1440, ".bd-lib-nav", "margin")).toBe("0 -12px");
        expect(library(1440, ".bd-lib-nav", "gap")).toBe("16px");
        expect(library(1440, ".bd-lib-nav__group", "gap")).toBe("2px");
        expect(library(1440, ".bd-lib-nav__list", "gap")).toBe("2px");
        expect(library(1440, ".bd-lib-nav__link", "min-height")).toBe("44px");
        expect(library(1440, ".bd-lib-nav__link", "padding")).toBe("0 12px");
        expect(library(1440, ".bd-lib-nav__link", "border-radius")).toBe("10px");
        expect(library(1440, ".bd-lib-nav__link", "gap")).toBe("12px");
        expect(library(1440, ".bd-lib-nav__heading", "min-height")).toBe("36px");
        expect(library(1440, ".bd-lib-nav__heading", "padding")).toBe("0 4px 0 12px");
        expect(library(1440, ".bd-lib-nav__add", "width")).toBe("36px");
        expect(library(1440, ".bd-lib-profile", "min-height")).toBe("44px");
    });

    it("sets a link's count at 15px in the link's colour, never shrinking, with room for one not read yet", () => {
        expect(library(1440, ".bd-lib-nav__count", "font-size")).toBe("0.9375rem");
        expect(library(1440, ".bd-lib-nav__count", "flex")).toBe("none");
        expect(library(1440, ".bd-lib-nav__count", "color")).toBeUndefined();
        expect(library(600, ".bd-lib-nav__count:empty", "min-width")).toBe("1.4em");
        expect(library(1440, ".bd-lib-nav__link", "color")).toBe("var(--bd-muted)");
        expect(library(1440, ".bd-lib-nav__link:hover", "color")).toBe("var(--bd-text)");
        expect(library(1440, ".bd-lib-nav__link.is-current", "font-weight")).toBe("600");
    });

    it("flows its links in wrapping rows, 4px apart, under 900px, with no box for the groups and the lists", () => {
        expect(library(899, ".bd-lib-nav", "display")).toBe("flex");
        expect(library(899, ".bd-lib-nav", "flex-wrap")).toBe("wrap");
        expect(library(899, ".bd-lib-nav", "gap")).toBe("4px");
        expect(library(900, ".bd-lib-nav", "display")).toBe("grid");
        for (const selector of [".bd-lib-nav__group", ".bd-lib-nav__list", ".bd-lib-nav__row"]) {
            expect(library(899, selector, "display"), selector).toBe("contents");
            expect(library(900, selector, "display"), selector).not.toBe("contents");
        }
        // A list item keeps its box, so the list keeps its role and a link longer than the row can be cut.
        expect(sheet).not.toMatch(/\.bd-lib-nav li[^{]*\{[^}]*display: contents/);
        expect(library(899, ".bd-lib-nav li", "flex")).toBe("none");
        expect(library(899, ".bd-lib-nav li", "max-width")).toBe("100%");
        // A strap and its plus do not shrink or stretch in the row.
        expect(library(899, ".bd-lib-nav__row > .bd-lib-nav__heading", "flex")).toBe("none");
        expect(library(899, ".bd-lib-nav__add", "flex")).toBe("none");
        expect(library(899, ".bd-lib-nav__link", "width")).toBe("auto");
    });

    it("cuts a link's name with an ellipsis, so a name of 60 letters never widens the column", () => {
        const label = (selector: string, property: string) => library(1440, selector, property);
        expect(label(".bd-lib-nav__label", "overflow")).toBe("hidden");
        expect(label(".bd-lib-nav__label", "text-overflow")).toBe("ellipsis");
        expect(label(".bd-lib-nav__label", "min-width")).toBe("0");
        expect(label(".bd-lib-nav", "grid-template-columns")).toBe("minmax(0, 1fr)");
    });
});

describe("The library's content", () => {
    it("starts 24px under the running head, and a phone's tabs 8px under its bar", () => {
        expect(library(1440, ".bd-library", "gap")).toBe("24px");
        expect(library(600, ".bd-library", "gap")).toBe("24px");
        // A phone's gap is the page's, which the bar's own margin reads to leave 8px.
        expect(library(599, ".bd-library", "--bd-page-gap")).toBe("20px");
        expect(library(599, ".bd-library", "gap")).toBe("var(--bd-page-gap)");
        expect(library(599, ".bd-lib-top > .bd-running-head", "margin")).toBe("8px 0");
    });

    it("sets the part's name at 22px in a 44px row that breaks a long name anywhere", () => {
        expect(library(1440, ".bd-lib-content-title", "min-height")).toBe("44px");
        expect(library(1440, ".bd-lib-content-title", "align-items")).toBe("center");
        expect(library(1440, ".bd-lib-content-title__name", "font-size")).toBe("1.375rem");
        expect(library(1440, ".bd-lib-content-title__name", "line-height")).toBe("1.25");
        expect(library(1440, ".bd-lib-content-title__name", "overflow-wrap")).toBe("anywhere");
        expect(library(1440, ".bd-lib-content", "gap")).toBe("24px");
        expect(library(599, ".bd-lib-content", "gap")).toBe("20px");
    });

    it("puts the description 12px under the title, at 15px over at most 640px, and 14px on a phone", () => {
        expect(library(1440, ".bd-lib-content-title + .bd-lib-description", "margin-top")).toBe("-12px");
        expect(library(1440, ".bd-lib-description", "font-size")).toBe("0.9375rem");
        expect(library(1440, ".bd-lib-description", "max-width")).toBe("40rem");
        expect(library(1440, ".bd-lib-description", "white-space")).toBe("pre-line");
        expect(library(599, ".bd-lib-list-about .bd-lib-description", "font-size")).toBe("0.875rem");
    });

    it("keeps the toolbar on one row from 600px, with the search giving way first", () => {
        expect(library(600, ".bd-lib-toolbar", "flex-wrap")).toBe("nowrap");
        expect(library(599, ".bd-lib-toolbar", "flex-wrap")).toBe("wrap");
        expect(library(600, ".bd-lib-sort", "flex")).toBe("none");
        expect(library(1440, ".bd-lib-search", "min-height")).toBe("44px");
        expect(library(1440, ".bd-lib-search", "flex")).toBe("0 1 18.75rem");
        expect(library(1440, ".bd-lib-search", "min-width")).toBe("11.25rem");
        // A phone's sort takes the room the count and the view leave, so all three stay on one line at 320px.
        expect(library(599, ".bd-lib-sort", "flex")).toBe("1 1 0");
        expect(library(599, ".bd-lib-sort", "min-width")).toBe("0");
    });
});

/** A length in px from a sheet value that is a plain rem, or `calc(Npx + Nrem)`, at a root font size of [root]px. */
function lengthIn(value: string, root: number): number {
    const calc = /^calc\((\d+)px \+ ([\d.]+)rem\)$/.exec(value);
    if (calc) return Number(calc[1]) + Number(calc[2]) * root;
    const rem = /^([\d.]+)rem$/.exec(value);
    if (rem) return Number(rem[1]) * root;
    throw new Error(`Cannot read the length ${value}`);
}

/** How many covers a row holds at [width] px of window and a root font size of [root]px, as `auto-fill` makes them. */
function coversAcross(width: number, root: number): number {
    const columns = library(width, ".bd-lib-grid", "grid-template-columns") ?? "";
    const least = /minmax\((.+), 1fr\)\)$/.exec(columns)?.[1] ?? "";
    const gap = Number.parseFloat(library(width, ".bd-lib-grid", "gap")?.split(" ")[1] ?? "");
    const gutter = Number.parseFloat(tokens(width, ":root", "--bd-gutter") ?? "");
    const room = width - 2 * gutter;
    return Math.floor((room + gap) / (lengthIn(least, root) + gap));
}

describe("The library's grid of covers", () => {
    it("holds three across at 320px and from there to 599px, and two at 200% text", () => {
        for (const width of [320, 340, 359, 360, 390, 430]) expect(coversAcross(width, 16), `${width}px`).toBe(3);
        // 38px less room per column under 360px keeps three at 320px, and the text-size part still grows with it.
        expect(coversAcross(320, 32)).toBe(2);
        expect(library(359, ".bd-lib-grid", "grid-template-columns")).toBe(
            "repeat(auto-fill, minmax(calc(38px + 3.125rem), 1fr))",
        );
        expect(library(360, ".bd-lib-grid", "grid-template-columns")).toBe(
            "repeat(auto-fill, minmax(calc(50px + 3.125rem), 1fr))",
        );
    });

    it("steps up with the width: four at 820px, three at 900px, five at 1180px, six at 1440px", () => {
        // A grid with the side column from 900px: its content is the page's less 224px and 48px.
        const room = (width: number, side: number) =>
            width - 2 * Number.parseFloat(tokens(width, ":root", "--bd-gutter") ?? "") - side;
        const across = (width: number, side: number) =>
            Math.floor((room(width, side) + 16) / (lengthIn("9.5rem", 16) + 16));
        expect(across(820, 0)).toBe(4);
        expect(across(900, 272)).toBe(3);
        expect(across(1180, 272)).toBe(5);
        expect(across(1440, 272)).toBe(6);
    });
});
