// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { describe, expect, it } from "vitest";
import { placePicture } from "../components/detail/heroPicture";

/** The cases the hero scaling guide draws: a screenshot's 16:9 at 1920 px, and smaller and squarer files. */
describe("placePicture", () => {
    it("spans a 1440 px laptop's band with a 1920 × 1080 picture, cropped to its subject", () => {
        const placed = placePicture(1440, 440, 1920, 1080, false);
        expect(placed.mode).toBe("full");
        expect([placed.boxLeft, placed.boxWidth]).toEqual([0, 1440]);
        // Wider than the band, the picture fills its width and its height overflows, never leaving a gap.
        expect(placed.width).toBe(1440);
        expect(placed.height).toBeCloseTo(810);
        expect(placed.top).toBeLessThanOrEqual(0);
        expect(placed.top + placed.height).toBeGreaterThanOrEqual(440);
        expect([placed.fadeLeft, placed.fadeRight]).toEqual([false, false]);
    });

    it("centres the picture at 1920 px on a wider window and fades both its ends", () => {
        const placed = placePicture(2560, 520, 1920, 1080, false);
        expect(placed.mode).toBe("full");
        expect([placed.boxLeft, placed.boxWidth]).toEqual([320, 1920]);
        expect([placed.fadeLeft, placed.fadeRight]).toEqual([true, true]);
    });

    it("shows a picture too small to span the band as a 16:9 picture at the right, fading in from its left", () => {
        // 889 × 500 enlarged to 1440 wide would be 1.6 times its size.
        const placed = placePicture(1440, 440, 889, 500, false);
        expect(placed.mode).toBe("side");
        expect(placed.boxWidth).toBe(782);
        expect(placed.boxLeft + placed.boxWidth).toBe(1440);
        expect([placed.fadeLeft, placed.fadeRight]).toEqual([true, false]);
    });

    it("shows no picture when neither box keeps a third of it in view without enlarging it past 1.5 times", () => {
        // A cover's 3:4 in a 3.27:1 band keeps under a quarter in view, and 16:9 enlarges it past 1.5.
        expect(placePicture(1440, 440, 320, 427, false).mode).toBe("none");
    });

    it("never offers a phone the side picture", () => {
        // 300 × 200 across a 390 px phone's 240 px band is 1.3 times its size, so it fits. Half its size does not.
        expect(placePicture(390, 240, 300, 200, true).mode).toBe("full");
        expect(placePicture(390, 240, 150, 100, true).mode).toBe("none");
    });

    it("fills a band taller than the picture's shape across its height and crops the sides", () => {
        // A square on a phone is taller than the band's shape, so it fills the width; a 21:9 one fills the height.
        const wide = placePicture(390, 240, 2560, 1097, true);
        expect(wide.mode).toBe("full");
        expect(wide.height).toBe(240);
        expect(wide.left).toBeLessThanOrEqual(0);
        expect(wide.left + wide.width).toBeGreaterThanOrEqual(390);
    });

    it("shows nothing before the band or the file has a size", () => {
        expect(placePicture(1440, 0, 1920, 1080, false).mode).toBe("none");
        expect(placePicture(1440, 440, 0, 0, false).mode).toBe("none");
    });
});
