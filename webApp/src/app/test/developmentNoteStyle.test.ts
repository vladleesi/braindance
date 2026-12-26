// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The development note's measures by screen class, read from its stylesheet (phase 2 spec P2.10).
import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const at = cssAt("components/browse/developmentNote.css");

const UNDER_600 = [320, 360, 390, 599];
const STACKED = [600, 640, 700, 759];
const ROW = [760, 820, 1023, 1440, 1920];

describe("The development note by screen class", () => {
    it("stacks under 760 px with 20 px padding, 16 apart, and is one row from 760 with the board's padding", () => {
        for (const width of [...UNDER_600, ...STACKED]) {
            expect(at(width, ".bd-dev-note", "padding"), `${width}`).toBe("20px");
            expect(at(width, ".bd-dev-note", "flex-direction"), `${width}`).toBe("column");
            expect(at(width, ".bd-dev-note", "gap"), `${width}`).toBe("16px");
        }
        for (const width of ROW) {
            expect(at(width, ".bd-dev-note", "padding"), `${width}`).toBe("28px 72px 28px 32px");
            expect(at(width, ".bd-dev-note", "flex-direction"), `${width}`).toBe("row");
            expect(at(width, ".bd-dev-note", "gap"), `${width}`).toBe("40px");
        }
    });

    it("sits 24 px under the banner on phones and 32 px from 600, against the page's 40 and 56 px gaps", () => {
        for (const width of UNDER_600) expect(at(width, ".bd-dev-note", "margin-top"), `${width}`).toBe("-16px");
        for (const width of [...STACKED, ...ROW]) {
            expect(at(width, ".bd-dev-note", "margin-top"), `${width}`).toBe("-24px");
        }
    });

    it("draws BD 72 px on top when stacked, 112 px centred in the row, 24 px from the text", () => {
        for (const width of [...UNDER_600, ...STACKED]) {
            expect(at(width, ".bd-dev-note__mascot", "width"), `${width}`).toBe("72px");
            expect(at(width, ".bd-dev-note__mascot", "height"), `${width}`).toBe("72px");
        }
        for (const width of ROW) {
            expect(at(width, ".bd-dev-note__mascot", "width"), `${width}`).toBe("112px");
            expect(at(width, ".bd-dev-note__mascot", "align-self"), `${width}`).toBe("center");
            expect(at(width, ".bd-dev-note__mascot", "margin-right"), `${width}`).toBe("-16px");
        }
    });

    it("sets the alpha button 48 px across the note on phones, its label free to wrap, and 44 px on one line from 600", () => {
        for (const width of UNDER_600) {
            expect(at(width, ".bd-dev-note__join", "width"), `${width}`).toBe("100%");
            expect(at(width, ".bd-dev-note__join", "min-height"), `${width}`).toBe("48px");
        }
        for (const width of [...STACKED, ...ROW]) {
            expect(at(width, ".bd-dev-note__join", "width"), `${width}`).toBe("auto");
            expect(at(width, ".bd-dev-note__join", "min-height"), `${width}`).toBe("44px");
        }
        // At 200% text the label is wider than a phone's note, so it wraps there and stays in its button.
        for (const width of UNDER_600)
            expect(at(width, ".bd-dev-note__join", "white-space"), `${width}`).toBeUndefined();
        for (const width of [...STACKED, ...ROW]) {
            expect(at(width, ".bd-dev-note__join", "white-space"), `${width}`).toBe("nowrap");
        }
    });

    it("gives the close button a 44 px target, 12 px from the corner and 6 on phones", () => {
        for (const width of [...UNDER_600, ...STACKED, ...ROW]) {
            expect(at(width, ".bd-dev-note__close", "width"), `${width}`).toBe("44px");
            expect(at(width, ".bd-dev-note__close", "height"), `${width}`).toBe("44px");
        }
        for (const width of UNDER_600) {
            expect([at(width, ".bd-dev-note__close", "top"), at(width, ".bd-dev-note__close", "right")]).toEqual([
                "6px",
                "6px",
            ]);
        }
        for (const width of [...STACKED, ...ROW]) {
            expect([at(width, ".bd-dev-note__close", "top"), at(width, ".bd-dev-note__close", "right")]).toEqual([
                "12px",
                "12px",
            ]);
        }
    });

    it("limits the two messages to 520 and 460 px, with a 1 px line between them", () => {
        for (const width of ROW) {
            expect(at(width, ".bd-dev-note__status", "max-width"), `${width}`).toBe("520px");
            expect(at(width, ".bd-dev-note__alpha", "max-width"), `${width}`).toBe("460px");
            expect(at(width, ".bd-dev-note__alpha", "border-left"), `${width}`).toBe("1px solid var(--bd-line)");
            expect(at(width, ".bd-dev-note__alpha", "border-top"), `${width}`).toBe("0");
        }
        for (const width of [...UNDER_600, ...STACKED]) {
            expect(at(width, ".bd-dev-note__alpha", "border-top"), `${width}`).toBe("1px solid var(--bd-line)");
        }
        expect(at(1440, ".bd-dev-note__text", "max-width")).toBe("520px");
        expect(at(1440, ".bd-dev-note__alpha .bd-dev-note__text", "max-width")).toBe("460px");
    });

    it("uses a surface fill and a 16 px radius, and 17 px headings", () => {
        expect(at(1440, ".bd-dev-note", "background")).toBe("var(--bd-surface)");
        expect(at(1440, ".bd-dev-note", "border-radius")).toBe("var(--bd-radius-card)");
        expect(at(1440, ".bd-dev-note__title", "font-size")).toBe("1.0625rem");
        expect(at(1440, ".bd-dev-note__subtitle", "font-size")).toBe("1.0625rem");
        for (const width of UNDER_600)
            expect(at(width, ".bd-dev-note__subtitle", "font-size"), `${width}`).toBe("1rem");
    });
});
