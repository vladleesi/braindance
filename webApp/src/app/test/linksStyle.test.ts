// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { describe, expect, it } from "vitest";
import { cssAt } from "../testing/cssAt";

const links = cssAt("components/browse/links.css");

// jsdom lays nothing out, so these hold the measures the Links boards draw, as the sheet states them at each width.
describe("The Links page's measures", () => {
    it("is one centred column of at most 560 px, with its title block 4 px closer under the running head", () => {
        for (const width of [600, 1440, 1920]) {
            expect(links(width, ".bd-links__column", "max-width"), `${width}`).toBe("560px");
            expect(links(width, ".bd-links__column", "gap"), `${width}`).toBe("28px");
            expect(links(width, ".bd-links__intro", "margin-top"), `${width}`).toBe("-4px");
            expect(links(width, ".bd-links__lead", "font-size"), `${width}`).toBe("1rem");
        }
    });

    it("draws a row 64 px high at least, with 16 px corners, on the control fill, and hovers to the control's hover", () => {
        for (const width of [320, 1440]) {
            expect(links(width, ".bd-links__row", "min-height"), `${width}`).toBe("64px");
            expect(links(width, ".bd-links__row", "border-radius"), `${width}`).toBe("16px");
            expect(links(width, ".bd-links__row", "padding"), `${width}`).toBe("10px 18px 10px 20px");
            expect(links(width, ".bd-links__row", "background"), `${width}`).toBe("var(--bd-control)");
            expect(links(width, ".bd-links__row:hover", "background"), `${width}`).toBe("var(--bd-control-hover)");
            expect(links(width, ".bd-links__list", "gap"), `${width}`).toBe("8px");
            expect(links(width, ".bd-links__name", "font-size"), `${width}`).toBe("1rem");
            expect(links(width, ".bd-links__line", "overflow-wrap"), `${width}`).toBe("anywhere");
            expect(links(width, ".bd-links__name-row", "flex-wrap"), `${width}`).toBe("wrap");
        }
    });

    it("puts a phone's title in the height of a bar and the button 52 px high with room for its trail", () => {
        for (const width of [320, 599]) {
            expect(links(width, ".bd-links__column", "gap"), `${width}`).toBe("0");
            expect(links(width, ".bd-links__title", "min-height"), `${width}`).toBe("64px");
            expect(links(width, ".bd-links__lead", "font-size"), `${width}`).toBe("0.875rem");
            expect(links(width, ".bd-links__column > .bd-links__open", "min-height"), `${width}`).toBe("52px");
            expect(links(width, ".bd-links__column > .bd-links__open", "margin"), `${width}`).toBe("0 6px 20px 0");
        }
        expect(links(600, ".bd-links__title", "min-height")).toBeUndefined();
    });
});
