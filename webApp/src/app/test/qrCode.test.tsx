// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The size the authenticator's QR code is drawn at: 5 CSS pixels per module within 240 and 320, and a whole number of
// device pixels for every module, so no edge blurs at any pixel ratio.
import { cleanup, render, screen } from "@testing-library/react";
import type { QrMatrix } from "braindance";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { QrCode, qrDrawing, qrSize } from "../components/auth/QrCode";

// Modules per side of the versions the authenticator link produces: 141 characters is version 8, and the longest the
// apps draw, 512 characters, is version 18. Version 17 is the longest link of a 254-character email.
const VERSION_1 = 21;
const VERSION_8 = 49;
const VERSION_17 = 85;
const VERSION_18 = 89;
const QUIET_ZONE_BOTH_SIDES = 8;

function matrix(size: number): QrMatrix {
    return { size, modules: Array.from({ length: size * size }, (_, index) => index % 3 === 0) } as QrMatrix;
}

describe("The size of the authenticator QR code", () => {
    it("is 5 pixels per module, quiet zone included, for a usual link", () => {
        expect(qrSize(VERSION_8)).toBe(5 * (VERSION_8 + QUIET_ZONE_BOTH_SIDES));
        expect(qrSize(VERSION_8)).toBe(285);
    });

    it("stops growing at 320 for a denser link", () => {
        expect(qrSize(VERSION_17)).toBe(320);
        expect(qrSize(VERSION_18)).toBe(320);
    });

    it("is at least 240, even for the smallest code", () => {
        expect(qrSize(VERSION_1)).toBe(240);
    });

    it("never goes under 5 per module for a usual link, at any pixel ratio", () => {
        for (const ratio of [1, 1.25, 1.5, 2, 3]) {
            const drawing = qrDrawing(VERSION_8, ratio);
            expect(drawing.cssSize / (VERSION_8 + QUIET_ZONE_BOTH_SIDES), `ratio ${ratio}`).toBeGreaterThanOrEqual(5);
            expect(drawing.cssSize, `ratio ${ratio}`).toBeLessThanOrEqual(320);
        }
    });

    it("makes every module a whole number of device pixels, at 1 and 2 pixels per CSS pixel and between", () => {
        for (const modules of [VERSION_1, VERSION_8, VERSION_17, VERSION_18]) {
            for (const ratio of [1, 1.25, 1.5, 2, 3]) {
                const drawing = qrDrawing(modules, ratio);
                const total = modules + QUIET_ZONE_BOTH_SIDES;
                const label = `${modules} modules at ${ratio}`;
                expect(Number.isInteger(drawing.modulePixels), label).toBe(true);
                expect(drawing.canvasPixels, label).toBe(drawing.modulePixels * total);
                expect(drawing.cssSize * ratio, label).toBeCloseTo(drawing.canvasPixels, 6);
            }
        }
    });

    it("draws a usual link at 285 CSS pixels with 5 device pixels a module at 1 and 10 at 2", () => {
        expect(qrDrawing(VERSION_8, 1)).toEqual({ modulePixels: 5, canvasPixels: 285, cssSize: 285 });
        expect(qrDrawing(VERSION_8, 2)).toEqual({ modulePixels: 10, canvasPixels: 570, cssSize: 285 });
    });

    it("keeps a dense code within 320 CSS pixels by using the smaller whole number of pixels", () => {
        // 93 modules across: 3.44 pixels at 1, so 3 whole ones (279), because 4 would be 372.
        expect(qrDrawing(VERSION_17, 1)).toEqual({ modulePixels: 3, canvasPixels: 279, cssSize: 279 });
        // 6.88 at 2, so 6 (558 device pixels, 279 CSS pixels), because 7 would be 325.5.
        expect(qrDrawing(VERSION_17, 2)).toEqual({ modulePixels: 6, canvasPixels: 558, cssSize: 279 });
        expect(qrDrawing(VERSION_18, 1).modulePixels).toBe(3);
        expect(qrDrawing(VERSION_18, 2).modulePixels).toBe(6);
    });

    it("never draws under 240 CSS pixels at one device pixel to a CSS pixel or more, for any code a link can make", () => {
        // The floor is only taken when the next whole number does not fit. Under 240 would need fewer than 3 device
        // pixels a module, which no code of at most version 18 comes to at these ratios. Below one device pixel to a CSS
        // pixel, which a zoomed-out page has, a dense code can come out smaller, and a larger count would pass 320.
        for (let modules = VERSION_1; modules <= VERSION_18; modules += 4) {
            for (const ratio of [1, 1.25, 1.5, 2, 2.5, 3]) {
                const { cssSize, modulePixels } = qrDrawing(modules, ratio);
                const label = `${modules} modules at ${ratio}`;
                expect(cssSize, label).toBeGreaterThanOrEqual(240);
                expect(cssSize, label).toBeLessThanOrEqual(320);
                expect(modulePixels, label).toBeGreaterThanOrEqual(3);
            }
        }
    });

    it("keeps the smaller whole number where a page is zoomed out, as the larger one would pass 320", () => {
        // 50% zoom is half a device pixel to a CSS pixel. One device pixel a module is 194 CSS pixels, and two would be
        // 388, past the limit and wider than the card, which would then scale the canvas and blur it.
        expect(qrDrawing(VERSION_18, 0.5)).toEqual({ modulePixels: 1, canvasPixels: 97, cssSize: 194 });
    });

    it("grows a small code to at least 240 with whole pixels", () => {
        const drawing = qrDrawing(VERSION_1, 1);
        expect(drawing.cssSize).toBeGreaterThanOrEqual(240);
        expect(Number.isInteger(drawing.modulePixels)).toBe(true);
    });
});

describe("The QR code on the page", () => {
    /** What the page asked the canvas to draw, in canvas pixels. */
    let fills: Array<{ color: string; x: number; y: number; width: number; height: number }>;

    beforeEach(() => {
        fills = [];
        let color = "";
        const context = {
            set fillStyle(value: string) {
                color = value;
            },
            fillRect: (x: number, y: number, width: number, height: number) =>
                fills.push({ color, x, y, width, height }),
            clearRect: () => {},
        };
        vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(
            context as unknown as CanvasRenderingContext2D,
        );
    });

    afterEach(() => {
        cleanup();
        Object.defineProperty(window, "devicePixelRatio", { value: 1, configurable: true });
    });

    function canvas(): HTMLCanvasElement {
        return screen.getByRole("img", { name: "QR code" }) as HTMLCanvasElement;
    }

    function setRatio(ratio: number) {
        Object.defineProperty(window, "devicePixelRatio", { value: ratio, configurable: true });
    }

    it("is drawn at the size the rule gives, in whole pixels, at 1 and 2 pixels to a CSS pixel", () => {
        for (const ratio of [1, 2]) {
            setRatio(ratio);
            for (const modules of [VERSION_8, VERSION_17, VERSION_18]) {
                render(<QrCode matrix={matrix(modules)} label="QR code" />);
                const total = modules + QUIET_ZONE_BOTH_SIDES;
                const element = canvas();
                const label = `${modules} modules at ${ratio}`;
                expect(element.width % total, label).toBe(0);
                expect(element.height, label).toBe(element.width);
                const cssWidth = Number.parseFloat(element.style.width);
                expect(cssWidth * ratio, label).toBeCloseTo(element.width, 6);
                expect(cssWidth, label).toBeLessThanOrEqual(320);
                expect(cssWidth, label).toBeGreaterThanOrEqual(modules === VERSION_8 ? 285 : 279);
                cleanup();
            }
        }
    });

    it("shows a usual link at 285 CSS pixels", () => {
        setRatio(1);
        render(<QrCode matrix={matrix(VERSION_8)} label="QR code" />);
        expect(canvas().style.width).toBe("285px");
        expect(canvas().width).toBe(285);
    });

    it("draws every dark module as a whole square of device pixels on the module grid, white behind it all", () => {
        for (const ratio of [1, 2]) {
            for (const modules of [VERSION_8, VERSION_17]) {
                setRatio(ratio);
                fills = [];
                render(<QrCode matrix={matrix(modules)} label="QR code" />);
                const { modulePixels, canvasPixels } = qrDrawing(modules, ratio);
                const [background, ...squares] = fills;
                const label = `${modules} modules at ${ratio}`;
                expect(background, label).toEqual({
                    color: "#ffffff",
                    x: 0,
                    y: 0,
                    width: canvasPixels,
                    height: canvasPixels,
                });
                expect(squares.length, label).toBeGreaterThan(0);
                for (const square of squares) {
                    expect(square.color, label).toBe("#000000");
                    expect(square.width, label).toBe(modulePixels);
                    expect(square.height, label).toBe(modulePixels);
                    expect(square.x % modulePixels, label).toBe(0);
                    expect(square.y % modulePixels, label).toBe(0);
                    expect(square.x, label).toBeGreaterThanOrEqual(4 * modulePixels);
                    expect(square.x + square.width, label).toBeLessThanOrEqual(canvasPixels - 4 * modulePixels);
                }
                cleanup();
            }
        }
    });
});
