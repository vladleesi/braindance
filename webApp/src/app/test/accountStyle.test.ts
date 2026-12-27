// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const auth = cssAt("components/auth/auth.css");
const settings = cssAt("components/settings/settings.css");
const profile = cssAt("components/profile/profile.css");
const browse = cssAt("styles/browse.css");
const ui = cssAt("styles/ui.css");
const tokens = cssAt("styles/tokens.css");

// jsdom lays nothing out, so these hold the measures the sheets state at each screen class, which Chrome then shows.
describe("Sign-in's column", () => {
    it("opens with the running head 24px over Back and the title, and the step 32px under them", () => {
        expect(auth(1440, ".bd-auth__column", "gap")).toBe("24px");
        expect(auth(1440, ".bd-auth__body", "margin-top")).toBe("8px");
        expect(auth(1440, ".bd-auth__column", "max-width")).toBe("440px");
    });

    it("puts the running head 16px under the phone's bar and the step 24px under the head", () => {
        expect(auth(390, ".bd-auth__phone-head", "padding")).toBe("16px 16px 0");
        expect(auth(390, ".bd-auth--phone .bd-auth__body", "margin-top")).toBe("0");
        expect(auth(390, ".bd-auth--phone .bd-auth__body", "padding")).toBe("24px 16px 40px");
        expect(auth(390, ".bd-auth--phone > .bd-auth__column", "gap")).toBe("0");
    });
});

describe("Settings' rows on a phone", () => {
    // With a long address or large text the row's words shrank to a few pixels and showed one letter per line.
    const row = ".bd-settings__row:not(.bd-settings__row--switch)";
    it("lets the control drop under the words under 28em, and leaves a wide window's rows as they were", () => {
        for (const width of [320, 360, 390, 430, 447]) {
            expect(settings(width, ".bd-account-row", "flex-wrap"), `${width}`).toBe("wrap");
            expect(settings(width, row, "flex-wrap"), `${width}`).toBe("wrap");
            expect(settings(width, ".bd-account-row__text", "flex"), `${width}`).toBe("1 1 8em");
            expect(settings(width, `${row} .bd-settings__row-text`, "flex"), `${width}`).toBe("1 1 8em");
            expect(settings(width, ".bd-account-row .bd-account-row__action.bd-button", "white-space")).toBe("normal");
        }
        for (const width of [448, 600, 1440]) {
            expect(settings(width, ".bd-account-row", "flex-wrap"), `${width}`).toBeUndefined();
            expect(settings(width, ".bd-account-row__text", "flex"), `${width}`).toBe("1");
        }
    });

    it("keeps a switch row's switch beside its words", () => {
        expect(settings(320, ".bd-settings__row.bd-settings__row--switch", "flex-wrap")).toBeUndefined();
        expect(settings(320, ".bd-settings__row--switch .bd-settings__row-text", "flex")).toBeUndefined();
    });
});

describe("Settings' measures", () => {
    it("starts 32px under the header, the page's own default, and spaces the head 24px over the columns", () => {
        expect(settings(1440, ".bd-settings", "--bd-page-top")).toBeUndefined();
        expect(settings(1440, ".bd-settings", "gap")).toBe("24px 56px");
        expect(settings(1440, ".bd-settings > .bd-running-head", "width")).toBe("100%");
    });

    it("wraps its columns only from 900px, since a wrapping column sizes every block by its widest content", () => {
        expect(settings(900, ".bd-settings", "flex-wrap")).toBe("wrap");
        expect(settings(899, ".bd-settings", "flex-wrap")).toBe("nowrap");
        expect(settings(899, ".bd-settings", "flex-direction")).toBe("column");
    });

    it("keeps the links of the side column in view only while they fit, from 900px", () => {
        expect(settings(900, ".bd-settings__aside", "position")).toBe("var(--bd-rail-position, sticky)");
        expect(settings(899, ".bd-settings__aside", "position")).toBe("static");
        expect(settings(1440, ".bd-settings__aside", "top")).toBe(
            "var(--bd-rail-top, calc(var(--bd-sticky-top) + 24px))",
        );
    });

    it("lays the links in a wrapping row, 4px apart and 44px high, under 900px, and in a column from there", () => {
        expect(settings(899, ".bd-settings__nav", "flex-direction")).toBe("row");
        expect(settings(899, ".bd-settings__nav", "flex-wrap")).toBe("wrap");
        expect(settings(899, ".bd-settings__nav", "gap")).toBe("4px");
        expect(settings(900, ".bd-settings__nav", "flex-direction")).toBe("column");
        expect(settings(900, ".bd-settings__nav", "gap")).toBe("2px");
        expect(settings(600, ".bd-settings__nav-link", "min-height")).toBe("44px");
    });

    it("draws the phone's group labels as strap lines and the guest's name in the sizes of the board", () => {
        expect(settings(390, ".bd-settings__label", "font-size")).toBe("0.75rem");
        expect(settings(390, ".bd-settings__label", "line-height")).toBe("1.25rem");
        expect(settings(390, ".bd-settings__label", "font-weight")).toBe("600");
        expect(settings(390, ".bd-settings__label", "letter-spacing")).toBe("0.16em");
        expect(settings(390, ".bd-settings__label", "text-transform")).toBe("uppercase");
        expect(settings(390, ".bd-settings__label", "padding")).toBe("0 4px");
        expect(settings(1440, ".bd-settings__guest .bd-settings__card-name", "font-size")).toBe("1.0625rem");
        expect(settings(1440, ".bd-settings__guest .bd-settings__card-name", "font-weight")).toBe("700");
        expect(settings(390, ".bd-settings--phone .bd-settings__guest .bd-settings__card-name", "font-size")).toBe(
            "1rem",
        );
    });

    // The row itself wraps from 28em, which is the rule "Settings' rows on a phone" holds.
    it("stacks the theme segments and fits a row's link to its row under 14em, where very large text overflows", () => {
        expect(settings(390, ".bd-settings__segments .bd-theme", "flex-direction")).toBeUndefined();
        expect(settings(223, ".bd-settings__segments .bd-theme", "flex-direction")).toBe("column");
        expect(settings(223, ".bd-settings__row .bd-settings__row-link", "max-width")).toBe("100%");
        expect(settings(224, ".bd-settings__row .bd-settings__row-link", "max-width")).toBeUndefined();
    });

    it("spaces the blocks of a phone's part 24px apart, and Public profile's 20px", () => {
        expect(settings(390, ".bd-settings--phone", "--bd-page-gap")).toBe("24px");
        expect(settings(390, ".bd-settings--tight", "--bd-page-gap")).toBe("20px");
    });
});

describe("A profile's measures", () => {
    it("starts 32px under the header, 24px from the running head to the picture, 40px between blocks", () => {
        expect(profile(1440, ".bd-user", "--bd-page-top")).toBeUndefined();
        expect(profile(1440, ".bd-user", "gap")).toBe("40px");
        expect(profile(1440, ".bd-user__header", "gap")).toBe("24px");
        expect(profile(1440, ".bd-user__avatar", "inline-size")).toBe("96px");
        expect(profile(1440, ".bd-user__name", "font-size")).toBe("2rem");
    });

    it("wraps the header with the text at 360px or more, so the actions drop under when the row is short", () => {
        expect(profile(700, ".bd-user__identity", "flex-wrap")).toBe("wrap");
        expect(profile(700, ".bd-user__identity", "gap")).toBe("24px 28px");
        expect(profile(700, ".bd-user__who", "flex")).toBe("1 1 360px");
        expect(profile(390, ".bd-user__identity", "flex-wrap")).toBe("nowrap");
    });

    it("sizes a phone's header for the bar, the head, the 72px picture and the 28px name", () => {
        expect(profile(390, ".bd-user", "gap")).toBe("28px");
        expect(profile(390, ".bd-user__bar", "min-block-size")).toBe("64px");
        expect(profile(390, ".bd-user__header > .bd-running-head", "margin-block")).toBe("8px 20px");
        expect(profile(390, ".bd-user__avatar", "inline-size")).toBe("72px");
        expect(profile(390, ".bd-user__name", "font-size")).toBe("1.75rem");
        expect(profile(390, ".bd-user__meta", "font-size")).toBe("0.8125rem");
    });

    it("lets the lists' one column shrink on a phone, so a name never widens the page", () => {
        expect(profile(390, ".bd-user-lists", "grid-template-columns")).toBe("minmax(0, 1fr)");
        expect(profile(390, ".bd-user__sections", "grid-template-columns")).toBe("minmax(0, 1fr)");
    });

    it("sizes the state block's title 22px, and 20px on a phone, with 64px of padding above 600px", () => {
        expect(profile(1440, ".bd-user__state-title", "font-size")).toBe("1.375rem");
        expect(profile(390, ".bd-user__state-title", "font-size")).toBe("1.25rem");
        expect(profile(1440, ".bd-user__state", "padding")).toBe("64px 24px");
    });

    it("draws the counts as 15px numerals at 70% of the label's colour", () => {
        for (const [sheet, selector] of [
            [profile, ".bd-user__tab-count"],
            [ui, ".bd-choice__count"],
        ] as const) {
            expect(sheet(1440, selector, "font-size")).toBe("0.9375rem");
            expect(sheet(1440, selector, "color")).toBe("var(--bd-quieter)");
        }
        expect(tokens(1440, ":root", "--bd-quieter")).toBe("color-mix(in srgb, currentcolor 70%, transparent)");
    });
});

describe("The status pages' title", () => {
    it("steps down under 11em, where very large text on a phone would break 'unavailable' inside the word", () => {
        expect(browse(390, ".bd-status__title", "font-size")).toBe("1.75rem");
        expect(browse(1440, ".bd-status__title", "font-size")).toBe("2rem");
        expect(browse(175, ".bd-status__title", "font-size")).toBe("1.5rem");
    });
});

describe("A profile's loading shape", () => {
    // From 600 px a loaded profile has no bar, so the empty one the shape holds for a phone took 23 px for nothing, and
    // the page jumped up when the profile arrived.
    it("holds the phone's bar and takes no room for it from 600 px", () => {
        expect(profile(599, ".bd-user__header > .bd-user__bar:empty", "display")).toBeUndefined();
        for (const width of [600, 820, 1440]) {
            expect(profile(width, ".bd-user__header > .bd-user__bar:empty", "display"), `${width}`).toBe("none");
        }
        expect(profile(390, ".bd-user__bar", "min-block-size")).toBe("64px");
    });
});
