// SPDX-License-Identifier: MPL-2.0

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const read = (path: string) => readFileSync(resolve(import.meta.dirname, path), "utf8");
const css = read("../components/library/library.css");
const shell = read("../styles/shell.css");

/** The declarations of the first rule in [sheet] whose selector is [selector]. */
function rule(selector: string, sheet = css): string {
    const start = sheet.indexOf(`${selector} {`);
    expect(start, `a rule for ${selector}`).toBeGreaterThanOrEqual(0);
    return sheet.slice(start, sheet.indexOf("}", start));
}

/** A px value in the declaration [property] of [declarations], as a number. */
function px(declarations: string, property: string): number {
    const found = declarations.match(new RegExp(`${property}: (-?\\d+)px`));
    expect(found, `${property} in px`).not.toBeNull();
    return Number(found?.[1]);
}

// jsdom lays nothing out, so these hold the numbers the style sheet's layout depends on, which Chrome shows.
describe("The library's style sheet", () => {
    it("gives the phone's view choice a 44 by 44 touch target around its smaller mark", () => {
        const mark = css.slice(css.indexOf("@media (width < 48em)", css.indexOf(".bd-lib-view__option:has")));
        const small = rule(".bd-lib-view__option", mark);
        const reach = rule(".bd-lib-view__option::after", mark);
        expect(small).toContain("position: relative;");
        const inset = reach.match(/inset: (-?\d+)px (-?\d+)px;/);
        expect(inset, "an inset of the block and the inline side").not.toBeNull();
        const [block, inline] = [Number(inset?.[1]), Number(inset?.[2])];
        expect(px(small, "height") - 2 * block).toBeGreaterThanOrEqual(44);
        expect(px(small, "width") - 2 * inline).toBeGreaterThanOrEqual(44);
        // The mark keeps the size it had.
        expect([px(small, "width"), px(small, "height")]).toEqual([38, 36]);
    });

    it("makes the phone's tabs equal thirds that scroll when a label does not fit", () => {
        const set = rule(".bd-lib-tabs__set");
        expect(set).toContain("display: grid;");
        expect(set).toContain("grid-auto-flow: column;");
        // One fraction each, on a box as wide as the widest label needs for all three, and never narrower than the track.
        expect(set).toContain("grid-auto-columns: 1fr;");
        expect(set).toContain("width: max-content;");
        expect(set).toContain("min-width: 100%;");
        const track = rule(".bd-lib-tabs__track");
        expect(track).toContain("overflow-x: auto;");
        expect(track).toContain("position: relative;");
        expect(rule(".bd-lib-tab")).not.toMatch(/flex:/);
    });

    it("sets a list card's name at 17 bold, as the design has it", () => {
        const name = rule(".bd-lib-list-card__name");
        expect(name).toContain("font-size: 1.0625rem;");
        expect(name).toContain("font-weight: 700;");
    });

    it("lines the picker's rows up with its section labels, which are flush with the heading and the footer", () => {
        // A row's side padding is its hover fill, and the same negative margin takes it out of the line, so the mark
        // starts where the label above it does. The scrolling lists keep that much room, so the fill is not clipped.
        const padding = (declarations: string) => declarations.match(/padding: \d+(?:px)? (\d+)px/)?.[1];
        const row = rule(".bd-picker__option");
        expect(padding(row)).toBe("8");
        expect(px(row, "margin-inline")).toBe(-8);
        expect(px(rule(".bd-picker__new"), "margin-inline")).toBe(-8);
        expect(rule(".bd-picker__legend")).not.toMatch(/padding: 0 [1-9]/);
        const lists = rule(".bd-picker--pinned .bd-picker__lists");
        expect(lists).toContain("margin: -4px -8px;");
        expect(lists).toContain("padding: 4px 8px;");
    });

    it("draws a toast as a pill", () => {
        expect(rule(".bd-toast", shell)).toContain("border-radius: var(--bd-radius-pill);");
    });

    it("sizes the covers by the root font size, so a large text size gets fewer and wider ones", () => {
        expect(rule(".bd-lib-grid")).toContain("minmax(9.5rem, 1fr)");
        const phone = css.slice(css.indexOf("@media (width < 48em)", css.indexOf("Three covers across a phone")));
        expect(rule(".bd-lib-grid", phone)).toContain("minmax(6rem, 1fr)");
    });

    it("centres the phone's empty blocks in the room under the tabs", () => {
        const phone = css.slice(css.indexOf("@media (width < 48em)", css.indexOf("On a phone the empty, signed-out")));
        expect(rule(".bd-library .bd-lib-empty", phone)).toContain("align-content: center;");
        expect(rule(".bd-library .bd-lib-empty", phone)).toContain("flex: 1 0 auto;");
        expect(rule(".bd-main:has(> .bd-library)", phone)).toContain("display: flex;");
    });
});
