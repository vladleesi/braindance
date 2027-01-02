// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The measures of the search, list, events and someone's list heads by screen class, read from their stylesheets as a
// browser would at each width. They are the boards' numbers, so a change to one is a change to the design.
import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const discover = cssAt("components/browse/discover.css");
const events = cssAt("components/browse/eventSection.css");
const profile = cssAt("components/profile/profile.css");
const count = cssAt("components/ui/count.css");
const share = cssAt("components/browse/shareButton.css");
const browse = cssAt("styles/browse.css");

const PHONE = [320, 359, 360, 390, 599];
const WIDE = [600, 820, 899, 900, 1180, 1279, 1280, 1440, 1920];

describe("Discover's head", () => {
    it("is one wrapping row, 12 px apart, centred, with the title 8 px further from the filters", () => {
        for (const width of WIDE) {
            expect(browse(width, ".bd-title-row", "display"), `${width}`).toBe("flex");
            expect(browse(width, ".bd-title-row", "flex-wrap"), `${width}`).toBe("wrap");
            expect(browse(width, ".bd-title-row", "align-items"), `${width}`).toBe("center");
            expect(browse(width, ".bd-title-row--follow", "justify-content"), `${width}`).toBe("flex-start");
            expect(browse(width, ".bd-title-row--follow", "column-gap"), `${width}`).toBe("12px");
            expect(browse(width, ".bd-title-row--follow > :first-child", "margin-inline-end"), `${width}`).toBe("8px");
            expect(browse(width, ".bd-title-block", "gap"), `${width}`).toBe("24px");
            // The 40px filters take 36px of the row, which is less than the title's line.
            expect(discover(width, ".bd-title-row .bd-filters__row > *", "margin-block"), `${width}`).toBe("-2px");
        }
    });

    it("draws nothing for the filters' wrappers from 600 px, so the buttons and the tag are items of the row", () => {
        for (const width of WIDE) {
            expect(discover(width, ".bd-filters", "display"), `${width}`).toBe("contents");
            expect(discover(width, ".bd-filters__row", "display"), `${width}`).toBe("contents");
        }
        for (const width of PHONE) {
            expect(discover(width, ".bd-filters", "display"), `${width}`).toBe("flex");
            expect(discover(width, ".bd-filters", "flex-direction"), `${width}`).toBe("column");
            expect(discover(width, ".bd-filters__row", "display"), `${width}`).toBe("flex");
        }
    });

    it("sets each filter 40 px high with 6 px between words and chevron, and the tag 6 px in (3 on phones)", () => {
        for (const width of [...PHONE, ...WIDE]) {
            expect(discover(width, ".bd-filters .bd-button", "min-height"), `${width}`).toBe("40px");
            expect(discover(width, ".bd-filters .bd-button", "padding"), `${width}`).toBe("0 12px 0 16px");
            expect(discover(width, ".bd-filters .bd-button", "gap"), `${width}`).toBe("6px");
        }
        for (const width of WIDE) expect(discover(width, ".bd-filters__tag", "margin-inline-start")).toBe("6px");
        for (const width of PHONE) expect(discover(width, ".bd-filters__tag", "margin-inline-start")).toBe("3px");
    });

    it("lets the tag wrap inside its row at large text, so a narrow window never scrolls sideways", () => {
        for (const width of WIDE)
            expect(discover(width, ".bd-filters__tag", "max-width"), `${width}`).toBe("calc(100% - 6px)");
        for (const width of PHONE)
            expect(discover(width, ".bd-filters__tag", "max-width"), `${width}`).toBe("calc(100% - 3px)");
        expect(discover(1440, ".bd-filters__tag > .bd-tag__text", "white-space")).toBe("normal");
        expect(discover(1440, ".bd-filters__tag", "height")).toBe("auto");
        expect(discover(1440, ".bd-filters__tag", "min-height")).toBe("1.375rem");
    });

    it("keeps a phone's filters scrolling edge to edge 8 px apart, with their tag 10 px under them", () => {
        for (const width of PHONE) {
            expect(discover(width, ".bd-filters__row", "gap"), `${width}`).toBe("8px");
            expect(discover(width, ".bd-filters__row", "width"), `${width}`).toBe("calc(100% + 2 * var(--bd-gutter))");
            expect(discover(width, ".bd-filters", "gap"), `${width}`).toBe("10px");
        }
    });

    it("spaces the page 40 px apart, and 28 on a phone", () => {
        for (const width of WIDE) expect(discover(width, ".bd-discover", "gap"), `${width}`).toBe("40px");
        for (const width of PHONE) expect(discover(width, ".bd-discover", "gap"), `${width}`).toBe("28px");
    });

    it("puts the phone's kicker 16 px from the top, right above the 64 px bar", () => {
        for (const width of PHONE) {
            expect(browse(width, ".bd-tab-head > .bd-running-head", "margin-top"), `${width}`).toBe("8px");
            // The search field follows the bar at the 4px gap of the block that holds both.
            expect(discover(width, ".bd-discover__top", "--bd-page-gap"), `${width}`).toBe("8px");
            expect(discover(width, ".bd-discover__top", "gap"), `${width}`).toBe("4px");
            // While it searches the field is alone, and stands where a page's bar does.
            expect(discover(width, ".bd-discover__search:first-child", "min-height"), `${width}`).toBe("64px");
            expect(discover(width, ".bd-discover__search:first-child", "margin-top"), `${width}`).toBe("-8px");
        }
    });

    it("sets the phone's results head with 12 px under the way back and 4 under the title", () => {
        for (const width of [...PHONE, ...WIDE]) {
            expect(discover(width, ".bd-results-head", "gap"), `${width}`).toBe("4px");
            expect(discover(width, ".bd-results-head > .bd-running-head", "margin-bottom"), `${width}`).toBe("8px");
        }
        for (const width of PHONE) {
            expect(discover(width, ".bd-results-head .bd-title-row__note", "font-size"), `${width}`).toBe("0.8125rem");
        }
        // The title is the page's working title, so its size is the token's and no rule of this sheet names it.
        expect(discover(390, ".bd-results-head .bd-title", "font-size")).toBeUndefined();
    });

    it("sets the empty panel for the search alone, as the boards draw it", () => {
        const panel = ".bd-panel";
        for (const width of WIDE) {
            expect(discover(width, panel, "padding"), `${width}`).toBe("40px 24px");
            expect(discover(width, ".bd-panel__title", "font-size"), `${width}`).toBe("1.375rem");
            expect(discover(width, ".bd-panel__text", "max-width"), `${width}`).toBe("420px");
            expect(discover(width, `${panel} > .bd-button`, "min-height"), `${width}`).toBe("44px");
            expect(discover(width, `${panel} > .bd-button`, "margin-top"), `${width}`).toBe("12px");
        }
        for (const width of PHONE) {
            expect(discover(width, panel, "padding"), `${width}`).toBe("36px 20px");
            expect(discover(width, ".bd-icon-tile--large", "width"), `${width}`).toBe("52px");
            expect(discover(width, ".bd-panel__title", "font-size"), `${width}`).toBe("1.25rem");
            expect(discover(width, ".bd-panel__text", "line-height"), `${width}`).toBe("1.55");
        }
    });

    it("keeps the panel out of the first sheet, since only the search draws it", () => {
        for (const selector of [".bd-panel", ".bd-panel__title", ".bd-panel__text", ".bd-icon-tile--large"]) {
            expect(browse(1440, selector, "padding")).toBeUndefined();
            expect(browse(1440, selector, "font-size")).toBeUndefined();
            expect(browse(1440, selector, "width")).toBeUndefined();
        }
    });
});

describe("A count beside a title", () => {
    it("is a 20 px numeral and a 14 px muted word, 16 and 13 on phones", () => {
        for (const width of WIDE) {
            expect(count(width, ".bd-count > .bd-numeral", "font-size"), `${width}`).toBe("1.25rem");
            expect(count(width, ".bd-count", "font-size"), `${width}`).toBe("0.875rem");
        }
        for (const width of PHONE) {
            expect(count(width, ".bd-count > .bd-numeral", "font-size"), `${width}`).toBe("1rem");
            expect(count(width, ".bd-count", "font-size"), `${width}`).toBe("0.8125rem");
        }
        expect(count(1440, ".bd-count", "color")).toBe("var(--bd-muted)");
        expect(count(1440, ".bd-count > .bd-numeral", "color")).toBe("var(--bd-text)");
        expect(count(1440, ".bd-count > .bd-numeral", "margin-inline-end")).toBe("2px");
    });

    it("holds a place as an invisible row: the held count is hidden, so no phone shows '0 games' while loading", () => {
        expect(count(390, ".bd-count--place", "visibility")).toBe("hidden");
        expect(count(1440, ".bd-count--place", "visibility")).toBe("hidden");
    });

    it("is inline text: no flex, no hidden twin", () => {
        expect(count(1440, ".bd-count", "display")).toBeUndefined();
        expect(count(1440, ".bd-count > .bd-numeral", "display")).toBeUndefined();
    });
});

describe("The lists and events pages", () => {
    it("space a full list 32 px apart and 28 on phones, and events 40 and 32", () => {
        for (const width of WIDE) {
            expect(browse(width, ".bd-list-page", "gap"), `${width}`).toBe("32px");
            expect(events(width, ".bd-list-page.bd-events-page", "gap"), `${width}`).toBe("40px");
        }
        for (const width of PHONE) {
            expect(browse(width, ".bd-list-page", "--bd-page-gap"), `${width}`).toBe("28px");
            expect(browse(width, ".bd-events-page", "--bd-page-gap"), `${width}`).toBe("32px");
            expect(events(width, ".bd-list-page.bd-events-page", "gap"), `${width}`).toBeUndefined();
        }
    });

    it("hold a section 16 px under its heading (14 on phones), the count a muted 20 px numeral 10 px away (8)", () => {
        for (const width of WIDE) {
            expect(events(width, ".bd-event-section", "gap"), `${width}`).toBe("16px");
            expect(events(width, ".bd-count-header", "gap"), `${width}`).toBe("10px");
        }
        for (const width of PHONE) {
            expect(events(width, ".bd-event-section", "gap"), `${width}`).toBe("14px");
            expect(events(width, ".bd-count-header", "gap"), `${width}`).toBe("8px");
        }
        for (const width of [...PHONE, ...WIDE]) {
            expect(events(width, ".bd-count-header__count", "font-size"), `${width}`).toBe("1.25rem");
            expect(events(width, ".bd-count-header__count", "color"), `${width}`).toBe("var(--bd-muted)");
        }
    });

    it("draw Load more 44 px high and at least 200 wide, and full width and 48 high on phones", () => {
        for (const width of WIDE) expect(browse(width, ".bd-more__button", "min-width"), `${width}`).toBe("200px");
        for (const width of PHONE) {
            expect(browse(width, ".bd-more__button", "min-height"), `${width}`).toBe("48px");
            expect(browse(width, ".bd-more", "align-items"), `${width}`).toBe("stretch");
        }
    });

    it("size the cover grid by 152 px at least, three fixed on phones, and the art grid by 272", () => {
        for (const width of WIDE) {
            expect(browse(width, ".bd-grid--covers", "grid-template-columns"), `${width}`).toBe(
                "repeat(auto-fill, minmax(152px, 1fr))",
            );
            expect(browse(width, ".bd-grid--art", "grid-template-columns"), `${width}`).toBe(
                "repeat(auto-fill, minmax(min(272px, 100%), 1fr))",
            );
        }
        for (const width of PHONE) {
            expect(browse(width, ".bd-grid--covers", "grid-template-columns"), `${width}`).toBe(
                "repeat(3, minmax(0, 1fr))",
            );
            expect(browse(width, ".bd-grid--art", "grid-template-columns"), `${width}`).toBe("minmax(0, 1fr)");
        }
    });
});

describe("The phone's back bar", () => {
    it("breaks a name someone wrote anywhere and stops it at two lines, and shows a fixed title whole", () => {
        const title = ".bd-page-bar__title--name";
        expect(browse(390, title, "-webkit-line-clamp")).toBe("2");
        expect(browse(390, title, "overflow-wrap")).toBe("anywhere");
        expect(browse(390, title, "overflow")).toBe("hidden");
        // The base rule, which every title has, clamps nothing, and neither does the large tab title.
        expect(browse(390, ".bd-page-bar__title", "-webkit-line-clamp")).toBeUndefined();
        expect(browse(390, ".bd-page-bar__title", "overflow")).toBeUndefined();
        expect(browse(390, ".bd-page-bar__title--large", "-webkit-line-clamp")).toBeUndefined();
    });
});

describe("Someone else's list", () => {
    it("spaces its parts 24 px apart, with 14 under the note and 32 around the games, and 28 on phones", () => {
        for (const width of WIDE) {
            expect(profile(width, ".bd-ulp", "gap"), `${width}`).toBe("24px");
            expect(profile(width, ".bd-ulp__note", "margin"), `${width}`).toBe("0 0 -10px");
            expect(profile(width, ".bd-ulp__by", "margin"), `${width}`).toBe("0 0 8px");
            expect(profile(width, ".bd-ulp__read-only", "margin"), `${width}`).toBe("8px 0 0");
        }
        for (const width of PHONE) {
            expect(profile(width, ".bd-ulp", "gap"), `${width}`).toBe("var(--bd-page-gap)");
            expect(profile(width, ".bd-ulp", "--bd-page-gap"), `${width}`).toBe("28px");
            expect(profile(width, ".bd-ulp__note", "margin-block-end"), `${width}`).toBe("-14px");
            expect(profile(width, ".bd-ulp__by", "margin-block-end"), `${width}`).toBe("0");
            expect(profile(width, ".bd-ulp__read-only", "margin-block-start"), `${width}`).toBe("0");
        }
    });

    it("sets the note at 15 px and 1.6, 640 wide at most, and the owner row's picture at 32", () => {
        expect(profile(1440, ".bd-ulp__note", "font-size")).toBe("0.9375rem");
        expect(profile(1440, ".bd-ulp__note", "line-height")).toBe("1.6");
        expect(profile(1440, ".bd-ulp__note", "max-inline-size")).toBe("640px");
        expect(profile(1440, ".bd-ulp__avatar", "inline-size")).toBe("32px");
        expect(profile(1440, ".bd-ulp__by", "font-size")).toBe("0.8125rem");
        expect(profile(1440, ".bd-ulp__read-only", "font-size")).toBe("0.8125rem");
        expect(profile(1440, ".bd-ulp__read-only", "line-height")).toBe("1.6");
    });

    it("never widens the page for a long owner name: one shrinking column, and names that break anywhere", () => {
        for (const width of [...PHONE, ...WIDE]) {
            // An auto column grows to the one-line strap of a name with no space, and the page scrolls sideways.
            expect(profile(width, ".bd-ulp", "grid-template-columns"), `${width}`).toBe("minmax(0, 1fr)");
            expect(profile(width, ".bd-ulp__by > span", "overflow-wrap"), `${width}`).toBe("anywhere");
            expect(profile(width, ".bd-ulp__read-only", "overflow-wrap"), `${width}`).toBe("anywhere");
            expect(profile(width, ".bd-ulp__by > span", "min-width"), `${width}`).toBe("0");
        }
    });

    it("has no rule of its own for Share: the shared title-row button is 40 px, and Load more keeps its size", () => {
        for (const width of [...PHONE, ...WIDE]) {
            expect(profile(width, ".bd-ulp .bd-share > .bd-button", "min-block-size"), `${width}`).toBeUndefined();
            // The earlier rule named every button in the page, which cut Load more to 40 as well.
            expect(profile(width, ".bd-ulp .bd-button", "min-block-size"), `${width}`).toBeUndefined();
            expect(profile(width, ".bd-ulp .bd-button", "padding-inline"), `${width}`).toBeUndefined();
        }
    });
});

describe("The title row's Share button", () => {
    it("is 40 px high with 14 and 16 px of padding and a 16 px icon, from one rule for every page", () => {
        for (const width of WIDE) {
            expect(share(width, ".bd-share--title > .bd-button", "min-height"), `${width}`).toBe("40px");
            expect(share(width, ".bd-share--title > .bd-button", "padding-inline"), `${width}`).toBe("14px 16px");
            expect(share(width, ".bd-share--title > .bd-button svg", "width"), `${width}`).toBe("16px");
            expect(share(width, ".bd-share--title > .bd-button svg", "height"), `${width}`).toBe("16px");
        }
    });
});
