// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { type HeroMeasures, ownSize, placePicture, plateRoom } from "../components/detail/heroPicture";

/** The hero's measures from 1280 px: 40 px of padding, a 204 px cover and a 40 px gap. */
const laptop: HeroMeasures = { padding: 40, coverWidth: 204, gap: 40, grows: true };
const tablet: HeroMeasures = { padding: 24, coverWidth: 150, gap: 24, grows: false };
const phone: HeroMeasures = { padding: 16, coverWidth: 112, gap: 16, grows: false };

/** The cases the hero scaling guide draws: a screenshot's 16:9 at 1920 px, and smaller and squarer files. */
describe("placePicture", () => {
    const place = (
        width: number,
        band: number,
        pictureWidth: number,
        pictureHeight: number,
        measures: HeroMeasures = laptop,
        onPhone = false,
        windowHeight = 1300,
    ) =>
        placePicture({
            width,
            band,
            room: plateRoom(windowHeight),
            pictureWidth,
            pictureHeight,
            phone: onPhone,
            measures,
        });

    /** A window wider than 1920 px, where the band follows from the picture and the measured one is not read. */
    const large = (width: number, windowHeight: number, pictureWidth: number, pictureHeight: number) =>
        place(width, 0.5, pictureWidth, pictureHeight, laptop, false, windowHeight);

    it("spans a 1440 px laptop's band with a 1920 × 1080 picture, cropped to its subject", () => {
        const placed = place(1440, 440, 1920, 1080);
        expect(placed.mode).toBe("full");
        expect([placed.boxLeft, placed.boxTop, placed.boxWidth, placed.boxHeight]).toEqual([0, 0, 1440, 440]);
        // Wider than the band, the picture fills its width and its height overflows, never leaving a gap.
        expect(placed.width).toBe(1440);
        expect(placed.height).toBeCloseTo(810);
        expect(placed.top).toBeLessThanOrEqual(0);
        expect(placed.top + placed.height).toBeGreaterThanOrEqual(440);
        expect(placed.capped).toBe(false);
    });

    it("grows with a window wider than 1920 px in the shape of 1920 × 520, from edge to edge", () => {
        const placed = large(2560, 1300, 1920, 1080);
        expect([placed.mode, placed.boxLeft, placed.boxWidth, placed.capped]).toEqual(["full", 0, 2560, false]);
        expect(Math.round(placed.boxHeight)).toBe(693);
        expect(placed.plateWidth).toBe(2560);
    });

    it("stops at 1.5 times its image, centred with hard sides", () => {
        const placed = large(3440, 1300, 1920, 1080);
        expect([placed.mode, placed.boxLeft, placed.boxWidth, placed.capped]).toEqual(["full", 280, 2880, true]);
        expect(Math.round(placed.boxHeight)).toBe(780);
        // A narrower file stops sooner, and one under 1280 px never makes the plate narrower than 1920 px.
        expect(large(3440, 1300, 1721, 1080).boxWidth).toBe(2581.5);
        expect(large(2560, 1300, 1280, 720).boxWidth).toBe(1920);
        expect(Math.round(large(2560, 1300, 1280, 720).boxHeight)).toBe(520);
    });

    it("still spans the band at exactly 1.5 times when the browser rounded the picture's size", () => {
        // A real 1721 × 1080 file in a 3440 px window, which Chrome reports as 2581 × 1620.
        const { width, height } = ownSize(2581, 1620, 2880);
        const placed = large(3440, 1300, width, height);
        expect([placed.mode, Math.round(placed.boxWidth), placed.capped]).toEqual(["full", 2581, true]);
    });

    it("is never taller than the window less 349 px, so the buttons stay on the first screen", () => {
        expect(large(2560, 950, 1920, 1080).boxHeight).toBe(601);
        expect(large(2560, 500, 1920, 1080).boxHeight).toBe(200);
    });

    it("changes nothing up to 1920 px, nor on a wide window that a larger text size gives a smaller layout", () => {
        const placed = place(1920, 520, 1920, 1080);
        expect([placed.boxWidth, placed.boxHeight, placed.capped, placed.plateWidth]).toEqual([1920, 520, false, null]);
        const zoomed = place(2400, 420, 1920, 1080, tablet);
        expect([zoomed.boxLeft, zoomed.boxWidth, zoomed.boxHeight]).toEqual([240, 1920, 420]);
        expect([zoomed.capped, zoomed.plateWidth]).toEqual([true, null]);
    });

    it("frames a picture too small to span the band, as wide as the text block, at the content's left edge", () => {
        // 889 × 500 enlarged to 1440 wide would be 1.6 times its size.
        const placed = place(1440, 440, 889, 500);
        expect(placed.mode).toBe("frame");
        // The cover, its gap and the 720 px text column: 204 + 40 + 720. Its left is the content's, 40 px in from the
        // 1360 px column's edge, and its top is the side padding.
        expect([placed.boxLeft, placed.boxTop, placed.boxWidth, placed.boxHeight]).toEqual([80, 40, 964, 400]);
        expect(placed.capped).toBe(false);
    });

    it("crops a frame at the middle across and 30% down, and never leaves a gap in it", () => {
        const placed = place(1440, 440, 889, 500);
        // 964 / 400 is wider than the picture, so the picture fills the width and its height overflows.
        expect(placed.width).toBeCloseTo(964);
        expect(placed.height).toBeCloseTo(964 / (889 / 500));
        // The subject at 30% of the picture lands at 30% of the box.
        expect(placed.top + 0.3 * placed.height).toBeCloseTo(0.3 * 400);
        expect(placed.top + placed.height).toBeGreaterThanOrEqual(400);
        // A wider picture than the box fills its height and crops the sides, evenly about the middle.
        const wide = place(1440, 440, 880, 338);
        expect(wide.mode).toBe("frame");
        expect(wide.height).toBe(400);
        expect(wide.width).toBeGreaterThan(964);
        expect(wide.left).toBeCloseTo((964 - wide.width) / 2);
    });

    it("keeps a frame inside a narrow window's content, and follows the 1360 px column on a wide one", () => {
        // 600 px less 24 px of padding on each side.
        const narrow = place(600, 300, 380, 214, tablet);
        expect(narrow.mode).toBe("frame");
        expect([narrow.boxLeft, narrow.boxTop, narrow.boxWidth, narrow.boxHeight]).toEqual([24, 24, 552, 276]);
        const wide = large(2560, 1300, 889, 500);
        expect(wide.mode).toBe("frame");
        expect([wide.boxHeight, wide.plateWidth], "a frame keeps the band of a 1920 px window").toEqual([480, 1920]);
        expect(wide.boxLeft, "the column's left edge in a 2560 px window, plus the padding").toBe(600 + 40);
        expect(wide.boxWidth).toBe(964);
        expect(wide.capped, "only a full picture is capped").toBe(false);
    });

    it("shows no picture when neither box keeps a third of it in view without enlarging it past 1.5 times", () => {
        // A cover's 3:4 in a 3.27:1 band keeps under a quarter in view, and the frame enlarges it past 1.5.
        expect(large(2560, 1300, 320, 427).mode).toBe("none");
        expect(large(2560, 1300, 320, 427).plateWidth, "an empty band does not grow").toBe(1920);
        expect(place(1440, 440, 320, 427).mode).toBe("none");
    });

    it("never offers a phone the frame", () => {
        // 300 × 200 across a 390 px phone's 240 px band is 1.3 times its size, so it fits. Half its size does not.
        expect(place(390, 240, 300, 200, phone, true).mode).toBe("full");
        expect(place(390, 240, 150, 100, phone, true).mode).toBe("none");
        // The same file would fit a frame in a window of 600 px, but not on a phone.
        expect(place(600, 300, 380, 214, tablet).mode).toBe("frame");
        expect(place(600, 300, 380, 214, tablet, true).mode).toBe("none");
    });

    it("fills a band taller than the picture's shape across its height and crops the sides", () => {
        // A square on a phone is taller than the band's shape, so it fills the width; a 21:9 one fills the height.
        const wide = place(390, 240, 2560, 1097, phone, true);
        expect(wide.mode).toBe("full");
        expect(wide.height).toBe(240);
        expect(wide.left).toBeLessThanOrEqual(0);
        expect(wide.left + wide.width).toBeGreaterThanOrEqual(390);
    });

    it("shows nothing before the band or the file has a size", () => {
        expect(place(1440, 0, 1920, 1080).mode).toBe("none");
        expect(place(1440, 440, 0, 0).mode).toBe("none");
    });

    it("shows no frame when the padding leaves no room for one", () => {
        expect(place(1440, 40, 889, 500).mode, "a band no taller than the padding").toBe("none");
    });
});

describe("ownSize", () => {
    it("gives a file's own size back from the one a browser reports for the place it is drawn in", () => {
        // A square 1080 px file in a 1440 px window: 810 px whichever file of the srcset is loaded.
        expect(ownSize(810, 810, 1440)).toEqual({ width: 1080, height: 1080 });
        expect(ownSize(2560, 1440, 2560)).toEqual({ width: 1920, height: 1080 });
        expect(ownSize(390, 219.375, 390)).toEqual({ width: 1920, height: 1080 });
    });
});

describe("The hero's stylesheet", () => {
    const css = readFileSync(resolve(import.meta.dirname, "../components/detail/gameHero.css"), "utf8");
    const rules = css.replace(/\/\*[\s\S]*?\*\//g, "");

    it("draws the picture as a plate: no shade, fade or scrim, and nothing on the picture or its band", () => {
        expect(rules).not.toMatch(/scrim|--bd-game-fade/);
        // The one gradient left is the light that sweeps over the text while a version loads.
        expect(rules.match(/gradient/g)).toHaveLength(1);
        expect(rules).toMatch(/bd-detail-page--switching[^{]*::after \{[^}]*linear-gradient/);
        // The band and the picture have no generated content over them, and the headline no shade behind it.
        expect(rules).not.toMatch(/__(band|picture|art|headline)[^{,]*::(before|after)/);
        expect(rules).not.toMatch(/__picture--(fade|side)/);
    });

    it("lets a cropped image outgrow its box, or the page's own image rule leaves a gap at the box's edge", () => {
        const art = rules.match(/\.bd-game-hero__art \{([^}]*)\}/)?.[1] ?? "";
        expect(art).toContain("max-width: none;");
        expect(art).toContain("max-height: none;");
    });

    it("gives a framed picture its corners, and a capped one its bottom corners only", () => {
        expect(rules).toMatch(/\.bd-game-hero__picture--frame \{[^}]*border-radius: var\(--bd-radius-image\);/);
        expect(rules).toMatch(
            /\.bd-game-hero__picture--capped \{[^}]*border-radius: 0 0 var\(--bd-radius-image\) var\(--bd-radius-image\);/,
        );
    });

    it("caps the band by the window's height on a wide layout, and leaves phones as they were", () => {
        const wide = rules.match(/--bd-game-band: min\([^;]*max\(200px, 100vh - 349px\)\s*\);/g) ?? [];
        expect(wide, "the three wide classes").toHaveLength(3);
        expect(rules).toContain("--bd-game-band: min(clamp(200px, 61.5vw, 300px), 58vh);");
    });

    it("grows the band past 1920 px by the numbers GameHero places the picture with, and only in the widest layout", () => {
        expect(rules).toContain(
            "max(clamp(400px, 30.56vw, 520px), var(--bd-game-plate, min(100vw, 2880px)) * 0.270833)",
        );
        expect(0.270833 * 1920).toBeCloseTo(520, 2);
        expect(rules.match(/--bd-game-grows: \d;/g)).toEqual(["--bd-game-grows: 1;", "--bd-game-grows: 0;"]);
        expect(rules.indexOf("--bd-game-grows: 0;")).toBeGreaterThan(rules.indexOf("@media (width < 80em)"));
        expect([plateRoom(1300), plateRoom(500)]).toEqual([951, 200]);
    });

    it("gives a window under 360 px the smaller cover and title after the phone rules, which would otherwise win", () => {
        const small = rules.indexOf("@media (width < 22.5em)");
        const phone = rules.indexOf("@media (width < 37.5em)", rules.indexOf(".bd-game-top"));
        expect(small, "the small-phone block").toBeGreaterThan(phone);
        const block = rules.slice(small, rules.indexOf("\n}\n", small));
        expect(block).toContain("--bd-game-cover-width: 96px;");
        expect(block).toContain("--bd-game-cover-height: 128px;");
        expect(block).toContain("--bd-game-title: 1.375rem;");
    });

    it("starts the text under the plate by half the side padding more than the cover's reach", () => {
        expect(rules).toMatch(
            /\.bd-game-hero--picture \.bd-game-hero__head \{[^}]*padding-top: calc\(var\(--bd-game-over\) \+ var\(--bd-game-pad\) \/ 2\);/,
        );
        expect(rules).toContain("--bd-game-lift: calc(var(--bd-game-band) - var(--bd-game-over));");
    });
});
