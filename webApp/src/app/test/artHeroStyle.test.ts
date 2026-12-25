// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The measures of the event and giveaway pages by screen class, read from their stylesheets as a browser would at
// each width. They are the boards' numbers, so a change to one is a change to the design.
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const detail = cssAt("components/detail/detail.css");
const read = (path: string) => readFileSync(resolve(import.meta.dirname, "..", path), "utf8");

const PHONE = [320, 360, 390, 599];
const TABLET = [600, 759, 820, 899];
const WIDE = [900, 1012, 1180, 1279, 1280, 1440, 1920];
const ALL = [...PHONE, ...TABLET, ...WIDE];

describe("The hero of an event or a giveaway", () => {
    it("pads 12px above and 28 below on phones, and 32 and 48 from 600px, with the gutter at the sides", () => {
        for (const width of PHONE) {
            expect(detail(width, ".bd-detail-hero__inner", "padding"), `${width}`).toBe("12px var(--bd-gutter) 28px");
        }
        for (const width of [...TABLET, ...WIDE]) {
            expect(detail(width, ".bd-detail-hero__inner", "padding"), `${width}`).toBe("32px var(--bd-gutter) 48px");
        }
    });

    it("clips nothing, so the Share menu can hang out of it, and the menu opens to the right of its button", () => {
        for (const width of ALL) {
            expect(detail(width, ".bd-detail-hero", "overflow"), `${width}`).toBeUndefined();
            expect(detail(width, ".bd-detail-hero__inner", "overflow"), `${width}`).toBeUndefined();
            expect(detail(width, ".bd-detail-hero .bd-share__menu", "left"), `${width}`).toBe("0");
            expect(detail(width, ".bd-detail-hero .bd-share__menu", "right"), `${width}`).toBe("auto");
        }
    });

    it("has neither the tall wide hero nor the text pushed to its bottom edge", () => {
        for (const width of ALL) {
            expect(detail(width, ".bd-detail-hero", "min-height"), `${width}`).toBeUndefined();
            expect(
                detail(width, ".bd-detail-hero__inner > .bd-detail-top + *", "margin-top"),
                `${width}`,
            ).toBeUndefined();
        }
        expect(read("components/detail/detail.css")).not.toContain("margin-top: auto");
    });

    it("puts the art and the text 40px apart, wrapping, centred, the text at least 420px wide on a computer", () => {
        for (const width of [...TABLET, ...WIDE]) {
            expect(detail(width, ".bd-detail-lead", "gap"), `${width}`).toBe("40px");
            expect(detail(width, ".bd-detail-lead", "flex-wrap"), `${width}`).toBe("wrap");
            expect(detail(width, ".bd-detail-lead", "align-items"), `${width}`).toBe("center");
            expect(detail(width, ".bd-detail-lead__text", "flex"), `${width}`).toBe("1 1 420px");
            expect(detail(width, ".bd-detail-lead__text", "gap"), `${width}`).toBe("16px");
        }
        for (const width of PHONE) {
            expect(detail(width, ".bd-detail-lead", "flex-direction"), `${width}`).toBe("column");
            expect(detail(width, ".bd-detail-lead", "gap"), `${width}`).toBe("16px");
            expect(detail(width, ".bd-detail-art", "width"), `${width}`).toBe("100%");
            expect(detail(width, ".bd-detail-lead__text", "gap"), `${width}`).toBe("16px");
        }
    });

    it("draws the art 448px wide, 16:9 and 460:215 for a giveaway, 8px round, outlined, dimmed when ended", () => {
        for (const width of [...TABLET, ...WIDE])
            expect(detail(width, ".bd-detail-art", "width"), `${width}`).toBe("448px");
        expect(detail(1440, ".bd-detail-art", "max-width")).toBe("100%");
        expect(detail(1440, ".bd-detail-art", "aspect-ratio")).toBe("16 / 9");
        expect(detail(1440, ".bd-detail-art--giveaway", "aspect-ratio")).toBe("460 / 215");
        expect(detail(1440, ".bd-detail-art", "border-radius")).toBe("var(--bd-radius-image)");
        expect(detail(1440, ".bd-detail-art", "outline")).toBe("1px solid var(--bd-ink-rule)");
        expect(detail(1440, ".bd-detail-art--logo img", "object-fit")).toBe("contain");
        expect(detail(1440, ".bd-detail-art--ended", "opacity")).toBe("0.55");
        // The old placeholder and its name are gone with the date plate's arrival.
        expect(read("components/detail/detail.css")).not.toContain("bd-detail-art__");
    });

    it("sets the title at 1.08, and tighter on phones: 1.1 for an event and 1.15 for a giveaway", () => {
        for (const width of [...TABLET, ...WIDE]) {
            expect(detail(width, ".bd-detail-title", "line-height"), `${width}`).toBe("1.08");
        }
        for (const width of PHONE) {
            expect(detail(width, ".bd-detail-title", "line-height"), `${width}`).toBe("1.1");
            expect(detail(width, ".bd-detail-hero--giveaway .bd-detail-title", "line-height"), `${width}`).toBe("1.15");
        }
        expect(detail(1440, ".bd-detail-title", "font-size")).toBe("var(--bd-title-feature)");
        expect(detail(1440, ".bd-detail-title", "letter-spacing")).toBe("-0.03em");
    });

    it("sets the tags 10px apart, 3px in, and 8px apart on phones, with an outline in Ink's muted colour", () => {
        // The shared tag's own 3px of margin is the offset and part of every gap, so the hero adds neither.
        for (const width of [...TABLET, ...WIDE]) expect(detail(width, ".bd-hero-tags", "gap"), `${width}`).toBe("7px");
        for (const width of PHONE) expect(detail(width, ".bd-hero-tags", "gap"), `${width}`).toBe("5px");
        expect(detail(1440, ".bd-hero-tags", "padding-left")).toBeUndefined();
        expect(read("styles/ui.css")).toMatch(/\.bd-tag \{[^}]*margin-inline-start: 3px;/);
        expect(detail(1440, ".bd-detail-hero .bd-tag--outline", "color")).toBe("var(--bd-ink-muted)");
    });

    it("sets the actions 12px and 16px apart, with Share 48px high, and the trail's 44px target drawing 24", () => {
        for (const width of [...TABLET, ...WIDE]) {
            expect(detail(width, ".bd-detail-actions-row", "gap"), `${width}`).toBe("12px 16px");
            expect(detail(width, ".bd-detail-hero .bd-button--secondary", "min-height"), `${width}`).toBe("48px");
            expect(detail(width, ".bd-detail-lead__text > .bd-breadcrumb", "margin-block"), `${width}`).toBe("-10px");
        }
    });

    it("draws the ended giveaway's button at full strength in Ink's control colour, muted words, no hover", () => {
        const ended = ".bd-detail-hero .bd-button.bd-ended-action";
        expect(detail(1440, ended, "background")).toBe("var(--bd-ink-control)");
        expect(detail(1440, ended, "color")).toBe("var(--bd-ink-muted)");
        expect(detail(1440, ended, "opacity")).toBe("1");
        expect(detail(1440, ended, "box-shadow")).toBeUndefined();
        // The hover that lifts a secondary button in the hero is only for one that can be pressed.
        expect(detail(1440, ".bd-detail-hero .bd-button--secondary:not(:disabled):hover", "background")).toBe(
            "var(--bd-ink-control-hover)",
        );
        expect(detail(1440, ".bd-detail-hero .bd-button--secondary:hover", "background")).toBeUndefined();
        expect(detail(390, ".bd-detail-ended .bd-button.bd-ended-action", "min-height")).toBe("52px");
    });
});

describe("The page under the hero of an event or a giveaway", () => {
    it("pads an event's games 40px and 72, 28 and 40 on phones, with 16 or 14px under the heading", () => {
        for (const width of [...TABLET, ...WIDE]) {
            expect(detail(width, ".bd-event-body", "padding"), `${width}`).toBe("40px var(--bd-gutter) 72px");
            expect(detail(width, ".bd-event-body", "gap"), `${width}`).toBe("16px");
            expect(detail(width, ".bd-event-games", "grid-template-columns"), `${width}`).toBe(
                "repeat(auto-fill, minmax(132px, 1fr))",
            );
            expect(detail(width, ".bd-event-games", "gap"), `${width}`).toBe("24px 16px");
        }
        for (const width of PHONE) {
            expect(detail(width, ".bd-event-body", "padding"), `${width}`).toBe("28px var(--bd-gutter) 40px");
            expect(detail(width, ".bd-event-body", "gap"), `${width}`).toBe("14px");
            expect(detail(width, ".bd-event-games", "grid-template-columns"), `${width}`).toBe(
                "repeat(2, minmax(0, 1fr))",
            );
            expect(detail(width, ".bd-event-games", "gap"), `${width}`).toBe("20px 12px");
        }
    });

    it("pads a giveaway's body 40px and 72, 24 and 48 on phones, with 40px between its parts and 32 on phones", () => {
        for (const width of [...TABLET, ...WIDE]) {
            expect(detail(width, ".bd-detail-body", "padding"), `${width}`).toBe("40px var(--bd-gutter) 72px");
            expect(detail(width, ".bd-detail-body", "gap"), `${width}`).toBe("48px 32px");
            expect(detail(width, ".bd-detail-body--giveaway .bd-detail-main", "gap"), `${width}`).toBe("40px");
        }
        for (const width of PHONE) {
            expect(detail(width, ".bd-detail-body", "padding"), `${width}`).toBe("28px var(--bd-gutter) 48px");
            expect(detail(width, ".bd-detail-body--giveaway", "padding-top"), `${width}`).toBe("24px");
            expect(detail(width, ".bd-detail-body--giveaway .bd-detail-main", "gap"), `${width}`).toBe("32px");
        }
        expect(detail(1440, ".bd-detail-section--text", "max-width")).toBe("var(--bd-reading-width)");
    });

    it("sets the steps at 16 over 1.6, 16px apart, 15 and 14 on phones, with a 20px muted numeral in 28px", () => {
        for (const width of [...TABLET, ...WIDE]) {
            expect(detail(width, ".bd-step", "font-size"), `${width}`).toBe("1rem");
            expect(detail(width, ".bd-step", "gap"), `${width}`).toBe("16px");
        }
        for (const width of PHONE) {
            expect(detail(width, ".bd-step", "font-size"), `${width}`).toBe("0.9375rem");
            expect(detail(width, ".bd-step", "gap"), `${width}`).toBe("14px");
        }
        expect(detail(1440, ".bd-step", "line-height")).toBe("1.6");
        expect(detail(1440, ".bd-steps", "gap")).toBe("12px");
        const number = ".bd-step > .bd-step__number";
        expect(detail(1440, number, "min-width")).toBe("28px");
        expect(detail(1440, number, "font-size")).toBe("1.25rem");
        expect(detail(1440, number, "line-height")).toBe("26px");
        expect(detail(1440, number, "color")).toBe("var(--bd-muted)");
        // The numeral is not a round: no fill, no radius.
        expect(detail(1440, number, "border-radius")).toBeUndefined();
        expect(detail(1440, number, "background")).toBeUndefined();
    });

    it("lets the facts and the Details rows give way to larger text instead of breaking a word", () => {
        for (const width of PHONE) {
            expect(detail(width, ".bd-detail-facts", "grid-template-columns"), `${width}`).toBe(
                "repeat(auto-fill, minmax(7.5rem, 1fr))",
            );
        }
        expect(detail(1440, ".bd-detail-row", "flex-wrap")).toBe("wrap");
        expect(detail(1440, ".bd-detail-row dd", "overflow-wrap")).toBe("break-word");
    });

    it("makes View on GamerPower 48px high on phones", () => {
        expect(detail(390, ".bd-source-link", "min-height")).toBe("48px");
    });
});

describe("The loading hero of an event or a giveaway", () => {
    it("holds the art's own shape, 16:9 for an event and 460:215 for a giveaway, and the title's height", () => {
        for (const width of [...TABLET, ...WIDE]) {
            expect(detail(width, ".bd-detail-skeleton__art", "width"), `${width}`).toBe("448px");
        }
        expect(detail(1440, ".bd-detail-skeleton__art", "aspect-ratio")).toBe("16 / 9");
        expect(detail(1440, ".bd-detail-skeleton__art--giveaway", "aspect-ratio")).toBe("460 / 215");
    });

    it("is as tall as the loaded hero: a tag row and a title of one loaded line, so the page does not move", () => {
        // The title's height is the loaded title's own: its size token times its line height (1.08, and 1.1 on phones).
        for (const width of [...TABLET, ...WIDE]) {
            expect(detail(width, ".bd-detail-skeleton__title", "height"), `${width}`).toBe(
                "calc(var(--bd-title-feature) * 1.08)",
            );
            expect(detail(width, ".bd-detail-title", "line-height"), `${width}`).toBe("1.08");
        }
        for (const width of PHONE) {
            expect(detail(width, ".bd-detail-skeleton__title", "height"), `${width}`).toBe(
                "calc(var(--bd-title-feature) * 1.1)",
            );
            expect(detail(width, ".bd-detail-title", "line-height"), `${width}`).toBe("1.1");
        }
        // The trail's row leaves 24px on a computer, the facts are 41px and a phone's button 52px, as when loaded.
        expect(detail(1440, ".bd-detail-skeleton__crumbs", "margin-block")).toBe("5px");
        expect(detail(1440, ".bd-detail-skeleton__facts", "height")).toBe("41px");
        expect(detail(1440, ".bd-detail-skeleton__action", "height")).toBe("48px");
        expect(detail(390, ".bd-detail-skeleton__action", "height")).toBe("52px");
        // The tag row is as high as a tag.
        expect(detail(1440, ".bd-detail-skeleton__tags", "height")).toBe("1.375rem");
    });
});
