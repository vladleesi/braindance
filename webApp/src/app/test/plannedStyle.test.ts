// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The measures of Releases and News by screen class, read from their stylesheets as a browser would at each width.
// They are the boards' numbers, so a change to one is a change to the design.
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const planned = cssAt("components/browse/planned.css");
const ui = cssAt("styles/ui.css");
const browse = cssAt("styles/browse.css");
const read = (path: string) => readFileSync(resolve(import.meta.dirname, "..", path), "utf8");

const PHONE = [320, 359, 360, 390, 599];
const TABLET = [600, 640, 700, 759];
const WIDE = [760, 820, 899, 900, 1099, 1100, 1180, 1440, 1920];

describe("The week of Releases", () => {
    it("is seven equal columns 12px apart from 760px", () => {
        for (const width of WIDE) {
            expect(planned(width, ".bd-week", "display"), `${width}`).toBe("grid");
            expect(planned(width, ".bd-week", "grid-template-columns"), `${width}`).toBe("repeat(7, minmax(0, 1fr))");
            expect(planned(width, ".bd-week", "gap"), `${width}`).toBe("12px");
            expect(planned(width, ".bd-week__day", "width"), `${width}`).toBeUndefined();
        }
    });

    it("is a row of 6.5rem cells (104px) that scrolls under 760px, 12px apart, and 8px on phones", () => {
        for (const width of [...PHONE, ...TABLET]) {
            expect(planned(width, ".bd-week", "display"), `${width}`).toBe("flex");
            expect(planned(width, ".bd-week__day", "width"), `${width}`).toBe("6.5rem");
            expect(planned(width, ".bd-week__day", "flex"), `${width}`).toBe("none");
        }
        for (const width of TABLET) expect(planned(width, ".bd-week", "gap"), `${width}`).toBe("12px");
        for (const width of PHONE) expect(planned(width, ".bd-week", "gap"), `${width}`).toBe("8px");
    });

    it("runs to the screen's edge on phones with its first cell at the gutter, and stays in the column after", () => {
        // The class check cannot see this: `.bd-week`'s own margin once overrode the edge-to-edge row's.
        for (const width of PHONE) {
            expect(planned(width, ".bd-week", "margin-inline"), `${width}`).toBe("calc(-1 * var(--bd-gutter))");
            expect(planned(width, ".bd-week", "padding-inline"), `${width}`).toBe("var(--bd-gutter)");
            expect(planned(width, ".bd-week", "scroll-padding-inline"), `${width}`).toBe("var(--bd-gutter)");
        }
        for (const width of [...TABLET, ...WIDE]) {
            expect(planned(width, ".bd-week", "margin-inline"), `${width}`).toBeUndefined();
            expect(planned(width, ".bd-week", "padding-inline"), `${width}`).toBeUndefined();
        }
    });

    it("lets the month wrap whole and its buttons drop under it at large text, keeping one row at the normal size", () => {
        for (const width of [...PHONE, ...TABLET, ...WIDE]) {
            expect(planned(width, ".bd-planned .bd-running-head", "flex-wrap"), `${width}`).toBe("wrap");
            expect(planned(width, '.bd-planned .bd-running-head__strap[role="status"]', "white-space")).toBe("normal");
            expect(planned(width, '.bd-planned .bd-running-head__strap[role="status"]', "min-width")).toBe(
                "min-content",
            );
        }
        // The shared head keeps its one line and its ellipsis for every other page.
        expect(ui(1440, ".bd-running-head__strap", "white-space")).toBe("nowrap");
    });

    it("hides the scrollbar on phones through the edge-to-edge row, and draws a thin one from 600px", () => {
        for (const width of PHONE) expect(ui(width, ".bd-edge-scroll", "scrollbar-width"), `${width}`).toBe("none");
        for (const width of TABLET) {
            expect(ui(width, ".bd-edge-scroll", "scrollbar-width"), `${width}`).toBeUndefined();
            expect(planned(width, ".bd-week", "scrollbar-width"), `${width}`).toBe("thin");
        }
        for (const width of WIDE) expect(planned(width, ".bd-week", "scrollbar-width"), `${width}`).toBeUndefined();
    });

    it("sets a cell 112px high on phones and 132 from 600px, 14 and 16px padded, 16px round, on a surface fill", () => {
        for (const width of PHONE) expect(planned(width, ".bd-week__day", "min-height"), `${width}`).toBe("112px");
        for (const width of [...TABLET, ...WIDE]) {
            expect(planned(width, ".bd-week__day", "min-height"), `${width}`).toBe("132px");
        }
        // A least height: larger text grows a cell, and its Today tag never spills out onto the filters below.
        for (const width of [...PHONE, ...TABLET, ...WIDE]) {
            expect(planned(width, ".bd-week__day", "height"), `${width}`).toBeUndefined();
        }
        for (const width of [...PHONE, ...TABLET, ...WIDE]) {
            expect(planned(width, ".bd-week__day", "padding"), `${width}`).toBe("14px 16px");
            expect(planned(width, ".bd-week__day", "border-radius"), `${width}`).toBe("var(--bd-radius-card)");
            expect(planned(width, ".bd-week__day", "background"), `${width}`).toBe("var(--bd-surface)");
            expect(planned(width, ".bd-week__day", "border"), `${width}`).toBe("1px solid var(--bd-surface)");
            expect(planned(width, ".bd-week__day", "gap"), `${width}`).toBe("8px");
        }
        // Today's border is the text colour, and no other state changes the cell.
        expect(planned(1440, ".bd-week__day.is-today", "border-color")).toBe("var(--bd-text)");
    });

    it("draws the weekday as a strap and the date as a 30px numeral", () => {
        expect(planned(1440, ".bd-week__name", "font-size")).toBe("0.75rem");
        expect(planned(1440, ".bd-week__name", "letter-spacing")).toBe("0.16em");
        expect(planned(1440, ".bd-week__name", "text-transform")).toBe("uppercase");
        expect(planned(1440, ".bd-week__name", "color")).toBe("var(--bd-muted)");
        for (const width of [...PHONE, ...TABLET, ...WIDE]) {
            expect(planned(width, ".bd-week__date", "font-size"), `${width}`).toBe("1.875rem");
        }
    });

    it("puts the Today tag under the date, and beside it from 1100px, wrapping under when it must", () => {
        for (const width of [...PHONE, ...TABLET, 760, 899, 1099]) {
            expect(planned(width, ".bd-week__when", "flex-direction"), `${width}`).toBe("column");
            expect(planned(width, ".bd-week__when", "gap"), `${width}`).toBe("6px");
        }
        for (const width of [1100, 1180, 1440, 1920]) {
            expect(planned(width, ".bd-week__when", "flex-direction"), `${width}`).toBe("row");
            expect(planned(width, ".bd-week__when", "flex-wrap"), `${width}`).toBe("wrap");
            expect(planned(width, ".bd-week__when", "gap"), `${width}`).toBe("6px 10px");
        }
    });

    it("never breaks the Today tag inside its word, though the cell's content is a few pixels narrower than it", () => {
        for (const width of [320, 600, 760, 1100, 1440]) {
            expect(planned(width, ".bd-week__when > .bd-tag > .bd-tag__text", "white-space"), `${width}`).toBe(
                "nowrap",
            );
            expect(planned(width, ".bd-week__when > .bd-tag", "max-width"), `${width}`).toBe("none");
        }
    });

    it("has no rule left from the old calendar", () => {
        const sheet = read("components/browse/planned.css");
        for (const old of [
            ".bd-calendar-head",
            ".bd-month",
            ".bd-week__date.is-today",
            ".bd-week__day {\n    min-height",
        ]) {
            expect(sheet, old).not.toContain(old);
        }
        expect(read("styles/browse.css")).not.toMatch(/\.bd-(calendar-head|month|week)/);
    });
});

describe("The panel of Releases and News", () => {
    it("is an outline with 20px and 24px of padding, centred as a row, 150px high and 120 on phones", () => {
        for (const width of [...PHONE, ...TABLET, ...WIDE]) {
            expect(planned(width, ".bd-planned-panel", "padding"), `${width}`).toBe("20px 24px");
            expect(planned(width, ".bd-planned-panel", "border"), `${width}`).toBe("1px solid var(--bd-line)");
            expect(planned(width, ".bd-planned-panel", "border-radius"), `${width}`).toBe("var(--bd-radius-card)");
            expect(planned(width, ".bd-planned-panel", "background"), `${width}`).toBeUndefined();
            expect(planned(width, ".bd-planned-panel", "justify-content"), `${width}`).toBe("center");
            expect(planned(width, ".bd-planned-panel", "align-items"), `${width}`).toBe("center");
            expect(planned(width, ".bd-planned-panel__text", "gap"), `${width}`).toBe("6px");
        }
        for (const width of PHONE) {
            expect(planned(width, ".bd-planned-panel", "min-height"), `${width}`).toBe("120px");
            expect(planned(width, ".bd-planned-panel", "gap"), `${width}`).toBe("14px");
            expect(planned(width, ".bd-planned-panel__title", "font-size"), `${width}`).toBe("1rem");
            expect(planned(width, ".bd-planned-panel__description", "font-size"), `${width}`).toBe("0.8125rem");
        }
        for (const width of [...TABLET, ...WIDE]) {
            expect(planned(width, ".bd-planned-panel", "min-height"), `${width}`).toBe("150px");
            expect(planned(width, ".bd-planned-panel", "gap"), `${width}`).toBe("22px");
            expect(planned(width, ".bd-planned-panel__title", "font-size"), `${width}`).toBe("1.0625rem");
            expect(planned(width, ".bd-planned-panel__description", "font-size"), `${width}`).toBe("0.875rem");
        }
        expect(planned(1440, ".bd-planned-panel__description", "line-height")).toBe("1.55");
        expect(planned(1440, ".bd-planned-panel__description", "color")).toBe("var(--bd-muted)");
    });

    it("shows BD's strip through a 96 by 106 window, slides eight frames three times, and rests on the ninth", () => {
        expect(planned(1440, ".bd-scan", "width")).toBe("96px");
        expect(planned(1440, ".bd-scan", "height")).toBe("106px");
        expect(planned(1440, ".bd-scan", "margin-top")).toBe("-10px");
        expect(planned(1440, ".bd-scan", "overflow")).toBe("hidden");
        // Eight frames of 96px, and the ninth, the still pose, is where the page's own transform rests.
        expect(planned(1440, ".bd-scan img", "transform")).toBe("translateX(-768px)");
        // The page's reset limits an image to its box's width, which would squeeze the nine frames into one.
        expect(planned(1440, ".bd-scan img", "max-width")).toBe("none");
        expect(planned(1440, ".bd-scan img", "animation")).toBe("bd-scan 1.28s steps(8) 3");
        expect(read("components/browse/planned.css")).toMatch(
            /@keyframes bd-scan \{\s*from \{\s*transform: none;\s*\}\s*\}/,
        );
    });

    it("rests on the still pose with reduced motion, which the base sheet gives every animation", () => {
        const base = read("styles/base.css");
        const reduced = base.slice(base.indexOf("@media (prefers-reduced-motion: reduce)"));
        expect(reduced).toMatch(/animation: none;/);
        // The strip's own transform is the rest, so nothing else sets the frame.
        expect(read("components/browse/planned.css").match(/translateX/g)).toHaveLength(1);
    });
});

describe("The head of Releases and News", () => {
    it("sets the page 32px apart and 24 on phones, the head 24px above the title row", () => {
        for (const width of [...TABLET, ...WIDE]) expect(planned(width, ".bd-planned", "gap"), `${width}`).toBe("32px");
        for (const width of PHONE) {
            expect(planned(width, ".bd-planned", "--bd-page-gap"), `${width}`).toBe("24px");
            expect(planned(width, ".bd-planned", "gap"), `${width}`).toBe("var(--bd-page-gap)");
        }
        for (const width of [...TABLET, ...WIDE]) {
            expect(browse(width, ".bd-title-block", "gap"), `${width}`).toBe("24px");
            expect(browse(width, ".bd-title-row", "gap"), `${width}`).toBe("16px");
            expect(browse(width, ".bd-title-row", "flex-wrap"), `${width}`).toBe("wrap");
        }
    });

    it("keeps the title and its tag 14px apart, the tag 3px in, the filters 8px and the action 12px apart", () => {
        expect(read("styles/ui.css")).toMatch(/\.bd-tag \{[^}]*margin-inline-start: 3px;/);
        expect(browse(1440, ".bd-tab-head__main > .bd-tag", "margin-inline-start")).toBeUndefined();
        for (const width of [...PHONE, ...TABLET, ...WIDE]) {
            expect(browse(width, ".bd-tab-head__main", "flex-wrap"), `${width}`).toBe("wrap");
        }
        for (const width of [...TABLET, ...WIDE]) {
            expect(browse(width, ".bd-tab-head__main", "gap"), `${width}`).toBe("8px 14px");
            expect(browse(width, ".bd-tab-head__main", "row-gap"), `${width}`).toBe("10px");
            expect(planned(width, ".bd-planned__tools", "gap"), `${width}`).toBe("8px 12px");
        }
        expect(browse(1440, ".bd-chips", "gap")).toBe("8px");
        for (const width of PHONE) {
            // The tag wraps under the title when the bar has no room for both.
            expect(browse(width, ".bd-page-bar > .bd-tab-head__main", "gap"), `${width}`).toBe("0 10px");
            expect(browse(width, ".bd-page-bar > .bd-tab-head__main", "flex"), `${width}`).toBe("1");
            expect(browse(width, ".bd-tab-head__main > .bd-page-bar__title--large", "flex"), `${width}`).toBe("none");
        }
    });

    it("keeps the title whole on a phone, with the buttons dropping to a second row when text is very large", () => {
        for (const width of PHONE) {
            expect(browse(width, ".bd-page-bar--tab", "flex-wrap"), `${width}`).toBe("wrap");
            expect(browse(width, ".bd-page-bar > .bd-tab-head__main", "min-width"), `${width}`).toBe("min-content");
            expect(browse(width, ".bd-tab-head__main > .bd-page-bar__title--large", "overflow-wrap"), `${width}`).toBe(
                "normal",
            );
        }
    });

    it("keeps a phone's filters on one line, each label whole", () => {
        for (const width of PHONE) {
            expect(planned(width, ".bd-planned .bd-chips.bd-edge-scroll", "flex-wrap"), `${width}`).toBe("nowrap");
        }
        for (const width of [...PHONE, ...TABLET, ...WIDE]) {
            expect(planned(width, ".bd-planned .bd-chip", "white-space"), `${width}`).toBe("nowrap");
            expect(planned(width, ".bd-planned .bd-chip", "flex"), `${width}`).toBe("none");
        }
    });

    it("puts a phone's running head 16px from the top, the 64px bar right under it, the week 8px below", () => {
        for (const width of PHONE) {
            expect(browse(width, ".bd-tab-head > .bd-running-head", "margin-top"), `${width}`).toBe("8px");
            expect(browse(width, ".bd-page-bar--tab", "margin-top"), `${width}`).toBe("0");
            expect(browse(width, ".bd-page-bar", "margin"), `${width}`).toBe(
                "-8px 0 calc(var(--bd-after-bar, 8px) - var(--bd-page-gap, 40px))",
            );
            expect(browse(width, ".bd-page-bar", "min-height"), `${width}`).toBe("64px");
        }
    });

    it("never lets the controls beside a title make its row taller, so every page's title sits as high", () => {
        for (const width of [...TABLET, ...WIDE]) {
            // 44px controls take 36px of the row, and the title's line is 32px at 1.15, which is 36.8px.
            expect(browse(width, ".bd-title-row > * + *", "margin-block"), `${width}`).toBe("-4px");
        }
        for (const width of PHONE) {
            // A tag that wraps makes the bar taller below the title, which stays in the bar's first 44px.
            expect(browse(width, ".bd-page-bar--tab", "align-items"), `${width}`).toBe("flex-start");
            expect(browse(width, ".bd-tab-head__main > .bd-page-bar__title--large", "padding-block"), `${width}`).toBe(
                "calc(22px - 0.6em)",
            );
            // The title's line is 28px at 1.2. Settings is 40px and the other buttons 44px, all centred on that line.
            expect(browse(width, ".bd-page-bar--tab > * + *", "margin-top"), `${width}`).toBe(
                "max(0px, 1.05rem - 22px)",
            );
            expect(browse(width, ".bd-page-bar--tab > :last-child", "margin-block"), `${width}`).toBe(
                "max(2px, 1.05rem - 20px) 2px",
            );
        }
    });

    it("adds no height to the running head for its two 44px buttons", () => {
        for (const width of [...PHONE, ...TABLET, ...WIDE]) {
            expect(ui(width, ".bd-running-head__actions", "margin-block"), `${width}`).toBe("-12px");
            expect(ui(width, ".bd-running-head__actions", "gap"), `${width}`).toBe("4px");
            expect(ui(width, ".bd-running-head__actions", "flex"), `${width}`).toBe("none");
        }
    });
});
