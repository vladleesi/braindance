// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The banner's measures by screen class, read from its stylesheet as a browser would at each width. The Phase 0 review
// found the banner broken from 600 to 690 px, where nothing stacked it, and no check caught it. 600 to 759 px is the
// stacked layout, which no board draws, so these cells are the contract for it.
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const at = cssAt("components/browse/homeHero.css");

const PHONE = [320, 359, 360, 390, 599];
const STACKED_TABLET = [600, 640, 690, 700, 759];
const TWO_COLUMNS_NARROW = [760, 820, 899];
// No board draws 900 to 1099 px, so it keeps the narrow columns' size and steps to the 1180 board's at 1100.
const TWO_COLUMNS_MIDDLE = [900, 1023, 1099];
const TWO_COLUMNS = [1100, 1179, 1279];
const WIDE = [1280, 1440, 1920];

describe("The Home banner by screen class", () => {
    it("stacks, covers first, under 760 px, and keeps two columns from there", () => {
        for (const width of [...PHONE, ...STACKED_TABLET]) {
            expect(at(width, ".bd-hero", "flex-direction"), `${width}`).toBe("column");
            expect(at(width, ".bd-hero__covers", "order"), `${width}`).toBe("-1");
            expect(at(width, ".bd-hero", "min-height"), `${width}`).toBe("0");
        }
        for (const width of [...TWO_COLUMNS_NARROW, ...TWO_COLUMNS_MIDDLE, ...TWO_COLUMNS, ...WIDE]) {
            expect(at(width, ".bd-hero", "flex-direction"), `${width}`).toBeUndefined();
            expect(at(width, ".bd-hero__covers", "order"), `${width}`).toBeUndefined();
        }
    });

    it("is at least 468 px tall from 1280, and 420 from 760 to 1279", () => {
        for (const width of WIDE) expect(at(width, ".bd-hero", "min-height"), `${width}`).toBe("468px");
        for (const width of [...TWO_COLUMNS_NARROW, ...TWO_COLUMNS_MIDDLE, ...TWO_COLUMNS]) {
            expect(at(width, ".bd-hero", "min-height"), `${width}`).toBe("420px");
        }
    });

    it("pads the text as the table says", () => {
        const expected: Array<[number[], string]> = [
            [WIDE, "40px 24px 36px 56px"],
            [TWO_COLUMNS, "36px 24px 32px 40px"],
            [[...TWO_COLUMNS_NARROW, ...TWO_COLUMNS_MIDDLE], "32px 20px 28px 32px"],
            [STACKED_TABLET, "32px 32px 28px"],
            [PHONE, "20px"],
        ];
        for (const [widths, padding] of expected) {
            for (const width of widths) expect(at(width, ".bd-hero__text", "padding"), `${width}`).toBe(padding);
        }
    });

    it("sizes the covers 176, 140 and 116 px, a third each up to 108 px on phones, and steps them down", () => {
        for (const width of WIDE) expect(at(width, ".bd-hero__cover-item", "flex-basis"), `${width}`).toBeUndefined();
        expect(at(1440, ".bd-hero__cover-item", "flex")).toBe("0 1 176px");
        for (const width of TWO_COLUMNS) expect(at(width, ".bd-hero__cover-item", "flex-basis")).toBe("140px");
        for (const width of [...TWO_COLUMNS_NARROW, ...TWO_COLUMNS_MIDDLE, ...STACKED_TABLET]) {
            expect(at(width, ".bd-hero__cover-item", "flex-basis"), `${width}`).toBe("116px");
        }
        for (const width of PHONE) {
            expect(at(width, ".bd-hero__cover-item", "flex"), `${width}`).toBe("1 1 0");
            expect(at(width, ".bd-hero__cover-item", "max-width"), `${width}`).toBe("108px");
        }
        for (const width of [...STACKED_TABLET, ...TWO_COLUMNS_MIDDLE, ...TWO_COLUMNS, ...WIDE]) {
            expect(at(width, ".bd-hero__cover-item:nth-child(2)", "margin-top"), `${width}`).toBe("36px");
            expect(at(width, ".bd-hero__cover-item:nth-child(3)", "margin-top"), `${width}`).toBe("72px");
        }
        for (const width of PHONE) {
            expect(at(width, ".bd-hero__cover-item:nth-child(2)", "margin-top"), `${width}`).toBe("12px");
            expect(at(width, ".bd-hero__cover-item:nth-child(3)", "margin-top"), `${width}`).toBe("24px");
        }
    });

    it("sizes the cover area: 620, 500 and 400 wide beside the text, left-aligned and automatic when stacked", () => {
        const wide: Array<[number[], string, string, string]> = [
            [WIDE, "0 1 620px", "52px 40px 0 0", "20px"],
            [TWO_COLUMNS, "0 1 500px", "44px 32px 0 0", "16px"],
            [[...TWO_COLUMNS_NARROW, ...TWO_COLUMNS_MIDDLE], "0 1 400px", "40px 24px 0 0", "max(12px, 0.75rem)"],
        ];
        for (const [widths, , padding, gap] of wide) {
            for (const width of widths) {
                expect(at(width, ".bd-hero__covers", "padding"), `${width}`).toBe(padding);
                expect(at(width, ".bd-hero__covers", "gap"), `${width}`).toBe(gap);
            }
        }
        expect(at(1440, ".bd-hero__covers", "flex")).toBe("0 1 620px");
        for (const width of TWO_COLUMNS) expect(at(width, ".bd-hero__covers", "flex-basis")).toBe("500px");
        for (const width of [...TWO_COLUMNS_NARROW, ...TWO_COLUMNS_MIDDLE]) {
            expect(at(width, ".bd-hero__covers", "flex-basis")).toBe("400px");
        }
        for (const width of STACKED_TABLET) {
            expect(at(width, ".bd-hero__covers", "flex"), `${width}`).toBe("none");
            expect(at(width, ".bd-hero__covers", "padding"), `${width}`).toBe("28px 32px 0");
            expect(at(width, ".bd-hero__covers", "justify-content"), `${width}`).toBe("flex-start");
            expect(at(width, ".bd-hero__covers", "height"), `${width}`).toBeUndefined();
        }
        for (const width of PHONE) {
            expect(at(width, ".bd-hero__covers", "height"), `${width}`).toBe("190px");
            expect(at(width, ".bd-hero__covers", "padding"), `${width}`).toBe("20px 20px 0");
            expect(at(width, ".bd-hero__covers", "gap"), `${width}`).toBe("max(12px, 0.75rem)");
        }
    });

    it("sets the numbers at 32 px and 22 on phones, with the labels under them from 600 to 899 and under 360", () => {
        for (const width of [
            ...STACKED_TABLET,
            ...TWO_COLUMNS_NARROW,
            ...TWO_COLUMNS_MIDDLE,
            ...TWO_COLUMNS,
            ...WIDE,
        ]) {
            expect(at(width, ".bd-hero__number", "font-size"), `${width}`).toBe("2rem");
        }
        for (const width of PHONE) expect(at(width, ".bd-hero__number", "font-size"), `${width}`).toBe("1.375rem");
        for (const width of [...STACKED_TABLET, ...TWO_COLUMNS_NARROW, 320, 359]) {
            expect(at(width, ".bd-hero__count", "flex-direction"), `${width}`).toBe("column");
        }
        for (const width of [360, 390, 599, ...WIDE]) {
            expect(at(width, ".bd-hero__count", "flex-direction"), `${width}`).toBeUndefined();
        }
        expect(at(320, ".bd-hero__count", "gap")).toBe("4px");
        expect(at(700, ".bd-hero__count", "gap")).toBe("6px");
        for (const width of [...PHONE]) {
            expect(at(width, ".bd-hero__count-break", "display"), `${width}`).toBe("inline");
        }
        for (const width of [700, 820, 1440]) {
            expect(at(width, ".bd-hero__count-break", "display"), `${width}`).toBe("none");
        }
    });

    it("keeps the two buttons equal side by side where both fit, and gives each a line where they do not", () => {
        for (const width of PHONE) {
            expect(at(width, ".bd-hero__actions .bd-button", "flex"), `${width}`).toBe("1 1 0");
            expect(at(width, ".bd-hero__actions .bd-button", "min-width"), `${width}`).toBe("max-content");
            expect(at(width, ".bd-hero__actions .bd-button", "white-space"), `${width}`).toBe("nowrap");
        }
        expect(at(1440, ".bd-hero__actions .bd-button", "white-space")).toBeUndefined();
        expect(at(1440, ".bd-hero__actions", "flex-wrap")).toBe("wrap");
    });

    // Large text made Home scroll sideways on a phone: the strap and the shelf title were each one unbreakable line wider
    // than the window.
    it("lets the strap and a shelf title wrap, so large text never widens Home", () => {
        for (const width of [320, 390, 599, 600, 1440]) {
            expect(at(width, ".bd-hero__eyebrow", "white-space"), `${width}`).toBeUndefined();
        }
        const ui = cssAt("styles/ui.css");
        const title = ".bd-section-header__heading > .bd-section-header__title";
        for (const width of [320, 390, 599]) expect(ui(width, title, "white-space"), `${width}`).toBeUndefined();
        for (const width of [600, 1440]) expect(ui(width, title, "white-space"), `${width}`).toBe("nowrap");
    });

    it("lets the counts wrap rather than overlap when large text leaves them no room", () => {
        for (const width of [320, 1440]) {
            expect(at(width, ".bd-hero__counts", "flex-wrap"), `${width}`).toBe("wrap");
            expect(at(width, ".bd-hero__counts > li", "min-width"), `${width}`).toBe("min-content");
        }
    });

    it("sizes the rank tag at 26 px high on a screen and 20 on phones, as the board draws it", () => {
        expect(at(1440, ".bd-hero__place", "min-height")).toBe("1.625rem");
        expect(at(1440, ".bd-hero__place", "left")).toBe("-8px");
        expect(at(1440, ".bd-hero__place", "top")).toBe("12px");
        expect(at(1440, ".bd-hero__place > .bd-tag__text", "font-size")).toBe("0.8125rem");
        for (const width of PHONE) {
            expect(at(width, ".bd-hero__place", "min-height"), `${width}`).toBe("1.25rem");
            expect(at(width, ".bd-hero__place", "left"), `${width}`).toBe("-5px");
            expect(at(width, ".bd-hero__place", "top"), `${width}`).toBe("8px");
            expect(at(width, ".bd-hero__place", "padding"), `${width}`).toBe("0 0.4375rem");
            expect(at(width, ".bd-hero__place > .bd-tag__text", "font-size"), `${width}`).toBe("0.625rem");
        }
    });

    it("shows a pulsing plate for each count while loading, never its words, and gives the link its own line on phones only", () => {
        for (const width of [...PHONE, ...STACKED_TABLET, ...TWO_COLUMNS_NARROW, ...TWO_COLUMNS, ...WIDE]) {
            for (const part of ["number", "count-label"]) {
                const plate = `.bd-hero__today--loading .bd-hero__${part}`;
                expect(at(width, plate, "color"), `${width}`).toBe("transparent");
                expect(at(width, plate, "background"), `${width}`).toBe("var(--bd-ink-control)");
                expect(at(width, plate, "animation"), `${width}`).toMatch(/^bd-pulse /);
            }
            expect(at(width, ".bd-hero__today--loading", "visibility"), `${width}`).toBeUndefined();
            expect(at(width, ".bd-hero__today--loading", "display"), `${width}`).toBeUndefined();
            expect(at(width, ".bd-hero__today--loading .bd-hero__counts", "flex-wrap"), `${width}`).toBe("nowrap");
        }
        for (const width of PHONE) expect(at(width, ".bd-hero__about-row", "flex-basis"), `${width}`).toBe("100%");
        for (const width of [...STACKED_TABLET, ...TWO_COLUMNS_NARROW, ...TWO_COLUMNS, ...WIDE]) {
            expect(at(width, ".bd-hero__about-row", "flex-basis"), `${width}`).toBeUndefined();
        }
    });

    it("gives the page file's banner one empty header bar, the phone's under 600 px", () => {
        const phoneBar = ".bd-home-frame__phone-bar.bd-mobile-header";
        for (const width of PHONE) {
            expect(at(width, ".bd-home-frame__bar", "display"), `${width}`).toBe("none");
            expect(at(width, phoneBar, "display"), `${width}`).toBe("flex");
        }
        for (const width of [...STACKED_TABLET, ...TWO_COLUMNS_NARROW, ...TWO_COLUMNS, ...WIDE]) {
            expect(at(width, ".bd-home-frame__bar", "display"), `${width}`).toBeUndefined();
            expect(at(width, phoneBar, "display"), `${width}`).toBe("none");
        }
    });

    it("puts the labels under the numbers where the text column is under 28rem, from 900 px", () => {
        // A container query depends on the column's own width, which the width reader above cannot follow, so this
        // reads the source: its rule sits inside the 900 px media query and turns the count into a column.
        const css = readFileSync(resolve(import.meta.dirname, "../components/browse/homeHero.css"), "utf8");
        const rule =
            /@media \(width >= 56\.25em\) \{\s*@container \(width < 28rem\) \{\s*\.bd-hero__count \{([^}]*)\}/.exec(
                css,
            );
        expect(rule?.[1]).toContain("flex-direction: column");
        expect(css).toContain("container-type: inline-size;");
    });
});
