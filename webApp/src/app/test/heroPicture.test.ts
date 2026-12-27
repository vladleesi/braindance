// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { ownSize, placePicture, plateRoom } from "../components/detail/heroPicture";

/** The cases the hero scaling guide draws: a screenshot's 16:9 at 1920 px, and smaller and squarer files. */
describe("placePicture", () => {
    const place = (
        width: number,
        band: number,
        pictureWidth: number,
        pictureHeight: number,
        { grows = true, onPhone = false } = {},
        windowHeight = 1300,
    ) =>
        placePicture({
            width,
            band,
            room: plateRoom(windowHeight),
            pictureWidth,
            pictureHeight,
            phone: onPhone,
            grows,
        });

    /** A window wider than 1920 px, where the band follows from the picture and the measured one is not read. */
    const large = (width: number, windowHeight: number, pictureWidth: number, pictureHeight: number) =>
        place(width, 0.5, pictureWidth, pictureHeight, {}, windowHeight);

    it("spans a 1440 px laptop's band with a 1920 × 1080 picture, cropped to its subject", () => {
        const placed = place(1440, 440, 1920, 1080);
        expect(placed.mode).toBe("full");
        expect([placed.boxLeft, placed.boxWidth, placed.boxHeight]).toEqual([0, 1440, 440]);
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
        expect(large(3440, 1300, 1721, 968).boxWidth).toBe(2581.5);
        expect(large(2560, 1300, 1280, 720).boxWidth).toBe(1920);
        expect(Math.round(large(2560, 1300, 1280, 720).boxHeight)).toBe(520);
    });

    it("still spans the band at exactly 1.5 times when the browser rounded the picture's size", () => {
        // A real 1721 × 968 file in a 3440 px window, which Chrome reports as 2581 × 1452.
        const { width, height } = ownSize(2581, 1452, 2880);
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
        const zoomed = place(2400, 420, 1920, 1080, { grows: false });
        expect([zoomed.boxLeft, zoomed.boxWidth, zoomed.boxHeight]).toEqual([240, 1920, 420]);
        expect([zoomed.capped, zoomed.plateWidth]).toEqual([true, null]);
    });

    // Owner's design note of 2026-12-25: no framed picture. It fills the plate, or the hero has none.
    it("fills the plate with any picture enlarged up to 2 times, however much of it is cropped", () => {
        // 889 px across 1440 px is 1.6 times its size, a square shows under a third of itself, and a 3:4 one under a
        // quarter.
        for (const [width, height] of [
            [889, 500],
            [1080, 1080],
            [810, 1080],
            [720, 405],
        ] as const) {
            const placed = place(1440, 440, width, height);
            expect([placed.mode, placed.boxLeft, placed.boxWidth, placed.boxHeight], `${width}`).toEqual([
                "full",
                0,
                1440,
                440,
            ]);
            expect(placed.width / placed.height, `${width}: not stretched`).toBeCloseTo(width / height, 5);
            expect(placed.top, `${width}`).toBeLessThanOrEqual(0);
            expect(placed.top + placed.height, `${width}`).toBeGreaterThanOrEqual(440);
        }
        // A low picture is judged by its height too.
        expect(place(1440, 440, 1920, 220).mode).toBe("full");
        expect(place(1440, 440, 1920, 200).mode).toBe("none");
    });

    it("shows no picture that would be enlarged more, so a small file can show on a laptop and not on a desktop", () => {
        expect(place(1440, 440, 700, 394).mode).toBe("none");
        expect(place(1440, 440, 320, 427).mode).toBe("none");
        expect(place(1920, 520, 889, 500).mode).toBe("none");
        expect(place(1920, 520, 960, 540).mode).toBe("full");
        const wide = large(2560, 1300, 889, 500);
        expect([wide.mode, wide.plateWidth, wide.capped], "an empty band does not grow").toEqual(["none", 1920, false]);
    });

    it("centres a square in a window wider than 1920 px, which 1.5 times its width does not fill", () => {
        const placed = large(2560, 1300, 1080, 1080);
        expect([placed.mode, placed.boxLeft, placed.boxWidth, placed.capped]).toEqual(["full", 320, 1920, true]);
    });

    // Owner 2026-12-25: old games' screenshots, such as Heroes III's 4:3, are cropped to fill the whole width.
    it("spans every window with a 4:3 or squarer screenshot wherever a 16:9 one does, cropped and never stretched", () => {
        const windows = [
            [1366, 311, 660],
            [1440, 440, 790],
            [1536, 381, 730],
            [1920, 520, 1300],
            [2560, 0.5, 1300],
            [3440, 0.5, 1300],
        ] as const;
        // Heroes III, Super Mario World and Tetris at IGDB's 1080p, which is 1080 px tall.
        for (const pictureWidth of [1440, 1234, 1152]) {
            for (const [width, band, windowHeight] of windows) {
                // At the limit of twice its size a squarer one stops sooner in a wider window, which the next test holds.
                if (Math.min(width, 2880) > 2 * pictureWidth) continue;
                const old = place(width, band, pictureWidth, 1080, {}, windowHeight);
                const wide = place(width, band, 1920, 1080, {}, windowHeight);
                const name = `${pictureWidth} in ${width}`;
                expect(old.mode, name).toBe("full");
                expect([old.boxLeft, old.boxWidth, old.boxHeight], name).toEqual([
                    wide.boxLeft,
                    wide.boxWidth,
                    wide.boxHeight,
                ]);
                expect(old.width / old.height, name).toBeCloseTo(pictureWidth / 1080, 5);
                expect(old.top, name).toBeLessThanOrEqual(0);
                expect(old.top + old.height, name).toBeGreaterThanOrEqual(old.boxHeight);
            }
        }
    });

    it("shows the lower part of a squarer screenshot, where its characters stand, and leaves 16:9 where it was", () => {
        // The share of the height that is cropped away above the band, of all that is cropped away.
        const above = (pictureWidth: number, pictureHeight: number) => {
            const placed = place(1440, 440, pictureWidth, pictureHeight);
            return placed.top / (placed.boxHeight - placed.height);
        };
        expect(above(1920, 1080)).toBeCloseTo(0.3, 5);
        expect(above(1920, 960)).toBeCloseTo(0.3, 5);
        expect(above(1440, 1080), "Heroes III, 4:3").toBeCloseTo(0.5, 2);
        expect(above(1234, 1080), "Super Mario World, 8:7").toBeCloseTo(0.586, 2);
    });

    it("stops a squarer screenshot at twice its own width in the widest windows", () => {
        const placed = large(2560, 1300, 1234, 1080);
        expect([placed.mode, placed.boxLeft, placed.boxWidth, placed.capped]).toEqual(["full", 46, 2468, true]);
        expect(large(3440, 1300, 1440, 1080).boxWidth, "4:3 reaches a 16:9 one's 2880 px").toBe(2880);
    });

    it("holds a phone's picture to the same limit", () => {
        const onPhone = { grows: false, onPhone: true };
        expect(place(390, 240, 300, 200, onPhone).mode).toBe("full");
        expect(place(390, 240, 150, 100, onPhone).mode).toBe("none");
    });

    it("fills a band taller than the picture's shape across its height and crops the sides", () => {
        // A square on a phone is taller than the band's shape, so it fills the width; a 21:9 one fills the height.
        const wide = place(390, 240, 2560, 1097, { grows: false, onPhone: true });
        expect(wide.mode).toBe("full");
        expect(wide.height).toBe(240);
        expect(wide.left).toBeLessThanOrEqual(0);
        expect(wide.left + wide.width).toBeGreaterThanOrEqual(390);
    });

    it("shows nothing before the band or the file has a size", () => {
        expect(place(1440, 0, 1920, 1080).mode).toBe("none");
        expect(place(1440, 440, 0, 0).mode).toBe("none");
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

    it("rounds a capped picture's bottom corners only, and has no framed one", () => {
        expect(rules).not.toContain("--frame");
        expect(rules).toMatch(
            /\.bd-game-hero__picture--capped \{[^}]*border-radius: 0 0 var\(--bd-radius-image\) var\(--bd-radius-image\);/,
        );
    });

    it("caps the band by the window's height on a wide layout, and leaves phones as they were", () => {
        const wide = rules.match(/--bd-game-band: min\([^;]*max\(200px, 100vh - 349px\)\s*\);/g) ?? [];
        expect(wide, "the three wide classes").toHaveLength(3);
        expect(rules).toContain("--bd-game-band: min(clamp(200px, 61.5vw, 300px), 58vh);");
    });

    it("grows the band past 1920 px by the numbers useHeroPicture places the picture with, and only in the widest layout", () => {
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
            /\.bd-game-page--picture \{[^}]*--bd-game-text: calc\(var\(--bd-game-over\) \+ var\(--bd-game-pad\) \/ 2\);/,
        );
        expect(rules).toContain("--bd-game-lift: calc(var(--bd-game-band) - var(--bd-game-over));");
    });
});
