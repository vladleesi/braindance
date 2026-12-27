// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { describe, expect, it } from "vitest";
import { fittedSize, limited, type View, WHOLE, zoomedBy } from "../components/media/zoom";

// A 16:9 screenshot on a phone: fitted to the width, with bars above and below. The Android and iOS tests use the same.
const frame = { width: 400, height: 800 };
const fitted = fittedSize({ width: 1280, height: 720 }, frame);

/** Where a point of the whole picture, counted from its centre, is drawn. */
const drawn = (point: number, scale: number, offset: number) => point * scale + offset;

describe("The media viewer's zoom", () => {
    it("fits the picture inside its frame at its own shape, and takes the frame while the size is unknown", () => {
        expect(fitted).toEqual({ width: 400, height: 225 });
        expect(fittedSize({ width: 0, height: 0 }, frame)).toEqual(frame);
    });

    it("neither moves nor shrinks the whole picture", () => {
        expect(limited({ scale: 1, x: 50, y: 50 }, fitted, frame)).toEqual(WHOLE);
        expect(zoomedBy(WHOLE, 0.5, { x: 100, y: 0 }, fitted, frame)).toEqual(WHOLE);
    });

    it("keeps what is under the fingers there", () => {
        const focus = { x: 100, y: 0 };
        const view = zoomedBy(WHOLE, 2, focus, fitted, frame);
        expect(view.scale).toBe(2);
        expect(drawn(focus.x, view.scale, view.x)).toBe(focus.x);
    });

    it("stops at four times, however hard the pinch", () => {
        expect(zoomedBy(WHOLE, 100, { x: 0, y: 0 }, fitted, frame).scale).toBe(4);
        expect(zoomedBy({ scale: 4, x: 0, y: 0 }, 1.25, { x: 0, y: 0 }, fitted, frame).scale).toBe(4);
    });

    it("moves to every edge of the enlarged picture and no further, and not at all where it still fits", () => {
        // Three times 400 wide in 400 leaves 400 either way. Three times 225 high still fits in 800.
        const far: View = { scale: 3, x: 10_000, y: 10_000 };
        expect(limited(far, fitted, frame)).toEqual({ scale: 3, x: 400, y: 0 });
        expect(limited({ ...far, x: -10_000 }, fitted, frame).x).toBe(-400);
    });

    it("centres the picture again on the way out", () => {
        const enlarged = zoomedBy(WHOLE, 4, { x: 150, y: 100 }, fitted, frame);
        expect(zoomedBy(enlarged, 0.01, { x: -150, y: -100 }, fitted, frame)).toEqual(WHOLE);
    });
});
