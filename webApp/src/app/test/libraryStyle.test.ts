// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const read = (path: string) => readFileSync(resolve(import.meta.dirname, path), "utf8");
const css = read("../components/library/library.css");
const shell = read("../styles/shell.css");
// The modal's own rules load with the modal, since pages other than Library open one.
const modal = read("../components/ui/modal.css");

/** The declarations of every rule in [sheet] with exactly the selector [selector], joined, so a later rule counts. */
function rule(selector: string, sheet = css): string {
    const escaped = selector.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    const found = [...sheet.matchAll(new RegExp(`(?:^|\\n)[ \\t]*${escaped} \\{([^}]*)\\}`, "g"))];
    expect(found.length, `a rule for ${selector}`).toBeGreaterThan(0);
    return found.map((match) => match[1]).join("\n");
}

/** A px value in the declaration [property] of [declarations], as a number. */
function px(declarations: string, property: string): number {
    const found = declarations.match(new RegExp(`${property}: (-?\\d+)px`));
    expect(found, `${property} in px`).not.toBeNull();
    return Number(found?.[1]);
}

// jsdom lays nothing out, so these hold the numbers the style sheet's layout depends on, which Chrome shows.
describe("The library's style sheet", () => {
    it("gives the phone's view choice a 44 by 44 touch target around its smaller mark, with no overlap", () => {
        const mark = css.slice(css.indexOf("@media (width < 37.5em)", css.indexOf(".bd-lib-view__option:has")));
        const small = rule(".bd-lib-view__option", mark);
        expect(small).toContain("position: relative;");
        expect(rule(".bd-lib-view__option::after", mark)).toContain("position: absolute;");
        const insets = (selector: string) => {
            const found = rule(selector, mark).match(/inset: (-?\d+)px (-?\d+)px (-?\d+)px (-?\d+)px;/);
            expect(found, `${selector} insets on all four sides`).not.toBeNull();
            return (found ?? []).slice(1).map(Number) as [number, number, number, number];
        };
        const first = insets(".bd-lib-view__option:first-of-type::after");
        const last = insets(".bd-lib-view__option:last-of-type::after");
        for (const [top, right, bottom, left] of [first, last]) {
            expect(px(small, "height") - top - bottom).toBeGreaterThanOrEqual(44);
            expect(px(small, "width") - right - left).toBeGreaterThanOrEqual(44);
        }
        // The first target ends and the second begins inside the gap between the marks, so they cannot overlap.
        const gap = px(rule(".bd-lib-view"), "gap");
        expect(-first[1] + -last[3]).toBeLessThanOrEqual(gap);
        // The mark is the design's 36px circle.
        expect([px(small, "width"), px(small, "height")]).toEqual([36, 36]);
    });

    it("makes the phone's tabs equal thirds that scroll when a label does not fit", () => {
        const set = rule(".bd-lib-tabs__set");
        expect(set).toContain("display: grid;");
        expect(set).toContain("grid-auto-flow: column;");
        // One fraction each, on a box as wide as the widest label needs for all three, never narrower than the track.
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
        expect(padding(row)).toBe("12");
        expect(px(row, "margin-inline")).toBe(-12);
        expect(px(rule(".bd-picker__action"), "margin-inline")).toBe(-12);
        expect(rule(".bd-picker__legend")).not.toMatch(/padding: 0 [1-9]/);
        const lists = rule(".bd-picker--pinned .bd-picker__lists");
        expect(lists).toContain("margin: -4px -12px;");
        expect(lists).toContain("padding: 4px 12px;");
    });

    it("rounds a toast by half its minimum height, so several lines of text stay inside its corners", () => {
        const toast = rule(".bd-toast", shell);
        expect(px(toast, "min-height") / 2).toBe(px(toast, "border-radius"));
        expect(toast).not.toContain("--bd-radius-pill");
    });

    it("keeps the toast above the bottom bar by the bar's own height, which grows with the text size", () => {
        expect(rule("body:has(.bd-bottom-nav) .bd-toast-region", shell)).toContain(
            "calc(var(--bd-bottom-nav-height, 87px) + 12px)",
        );
    });

    it("sizes the covers by the root font size, so a large text size gets fewer and wider ones", () => {
        expect(rule(".bd-lib-grid")).toContain("minmax(9.5rem, 1fr)");
        const phone = css.slice(css.indexOf("@media (width < 37.5em)", css.indexOf("Three covers across a phone")));
        expect(rule(".bd-lib-grid", phone)).toContain("minmax(calc(50px + 3.125rem), 1fr)");
    });

    it("centres the phone's empty blocks in the room under the tabs", () => {
        const phone = css.slice(
            css.indexOf("@media (width < 37.5em)", css.indexOf("On a phone the empty, signed-out")),
        );
        expect(rule(".bd-library .bd-lib-empty", phone)).toContain("align-content: center;");
        expect(rule(".bd-library .bd-lib-empty", phone)).toContain("flex: 1 0 auto;");
        expect(rule(".bd-main:has(> .bd-library)", phone)).toContain("display: flex;");
    });
    it("shows one clear button in the library search: its own, with the browser's hidden", () => {
        expect(rule(".bd-lib-search__input::-webkit-search-cancel-button")).toContain("appearance: none;");
    });

    it("draws the cover's more button as the design does: a 36px dark circle in the corner, on hover", () => {
        const quick = rule(".bd-lib-card__quick");
        expect(px(quick, "width")).toBe(36);
        expect(px(quick, "height")).toBe(36);
        expect(quick).toContain("opacity: 0;");
    });

    it("gives a phone's row the design's 44px button at its end, in view for a finger, with room left for it", () => {
        const phone = css.slice(
            css.indexOf("@media (width < 37.5em)", css.indexOf("Room for the row's 44px button") - 200),
        );
        const button = rule(".bd-lib-card--row .bd-lib-card__quick", phone);
        expect(px(button, "width")).toBe(44);
        expect(px(button, "height")).toBe(44);
        expect(button).toContain("right: 0;");
        // 44 for the button and the design's 8px gap before it.
        expect(rule(".bd-lib-card--row .bd-card", phone)).toContain("padding: 8px 52px 8px 0;");
        const touch = css.slice(css.indexOf("@media (pointer: coarse)"));
        const finger = rule(
            [
                ".bd-lib-card.bd-lib-card--row .bd-lib-card__quick",
                ".bd-lib-card--row:hover .bd-lib-card__quick",
                ".bd-lib-card--row:focus-within .bd-lib-card__quick",
            ].join(",\n    "),
            touch,
        );
        expect(finger).toContain("opacity: 1;");
        expect(finger).toContain("pointer-events: auto;");
        // A cover's button stays out of a finger's way.
        expect(
            rule(
                [
                    ".bd-lib-card .bd-lib-card__quick",
                    ".bd-lib-card:hover .bd-lib-card__quick",
                    ".bd-lib-card:focus-within .bd-lib-card__quick",
                ].join(",\n    "),
                touch,
            ),
        ).toContain("pointer-events: none;");
    });

    it("gives every sheet and dialog over the page a surface of its own, since the modal's panel has none", () => {
        expect(rule(".bd-modal__panel", modal)).not.toContain("background");
        for (const panel of [".bd-picker", ".bd-modal__panel--sheet.bd-sort-sheet"]) {
            expect(rule(panel), panel).toContain("background: var(--bd-surface);");
        }
    });

    it("lets a row's picker that the window caps scroll whole, with no part of it squeezed", () => {
        expect(rule(".bd-picker--row")).toContain("overflow-y: auto;");
        expect(rule(".bd-picker--row > *")).toContain("flex-shrink: 0;");
    });
});

describe("A list's card on the smallest phones", () => {
    // At 320 px the full strip of covers left 66 px for the name, which broke "Favorites" inside the word.
    it("overlaps its covers more below 360 px, so the name keeps room", () => {
        const narrow = css.slice(css.indexOf("@media (width < 22.5em)"));
        expect(narrow).toMatch(/\.bd-lib-list-card \.bd-lib-stack \{[^}]*--bd-stack-step: 20px;/);
        expect(narrow).toMatch(/\.bd-lib-list-card__stack-placeholder \{[^}]*width: 108px;/);
    });
});
