// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { QrMatrix } from "braindance";
import { useEffect, useRef } from "react";

// The standard quiet zone around a QR code, in modules.
const QUIET_ZONE = 4;
// The apps draw at least 5 per module, and the whole code from 240 to at most 320 (docs/design/README.md).
const MIN_MODULE_SIZE = 5;
const MIN_SIZE = 240;
const MAX_SIZE = 320;
// A size that divides evenly can come out a hair over a whole number, which must not count as the next one.
const ROUNDING_TOLERANCE = 1e-9;

/** The width and height to draw a code of [modules] modules per side at, in CSS pixels: 5 per module within limits. */
export function qrSize(modules: number): number {
    return Math.min(MAX_SIZE, Math.max(MIN_SIZE, MIN_MODULE_SIZE * (modules + QUIET_ZONE * 2)));
}

export interface QrDrawing {
    /** Device pixels of one module, always a whole number, so every edge of the code is sharp. */
    modulePixels: number;
    /** Device pixels of the canvas along each side, quiet zone included. */
    canvasPixels: number;
    /** The CSS pixels the canvas takes along each side, so that one canvas pixel is one device pixel. */
    cssSize: number;
}

/**
 * How to draw a code of [modules] modules per side on a screen with [ratio] device pixels to a CSS pixel. [qrSize]
 * says how big it is meant to be. A module is a whole number of device pixels, so no edge blurs, and it is the larger
 * whole number whenever that keeps the code within the largest size, so that a module is never under what the size
 * asks for without need.
 */
export function qrDrawing(modules: number, ratio: number): QrDrawing {
    const total = modules + QUIET_ZONE * 2;
    const ideal = (qrSize(modules) * ratio) / total;
    const larger = Math.ceil(ideal - ROUNDING_TOLERANCE);
    const fits = (larger * total) / ratio <= MAX_SIZE + ROUNDING_TOLERANCE;
    const modulePixels = Math.max(1, fits ? larger : Math.floor(ideal));
    const canvasPixels = modulePixels * total;
    return { modulePixels, canvasPixels, cssSize: canvasPixels / ratio };
}

/**
 * The authenticator setup's QR code, drawn on a canvas from the matrix Kotlin returns only for an `otpauth://` link.
 * The code stays out of the page's markup: no attribute holds it, and it is gone when the step ends.
 */
export function QrCode({ matrix, label }: { matrix: QrMatrix; label: string }) {
    const canvas = useRef<HTMLCanvasElement>(null);
    const drawing = qrDrawing(matrix.size, window.devicePixelRatio || 1);
    const { modulePixels, canvasPixels } = drawing;
    useEffect(() => {
        const element = canvas.current;
        const context = element?.getContext("2d");
        if (!element || !context) return;
        // Dark on white in both themes, so every scanner reads it.
        context.fillStyle = "#ffffff";
        context.fillRect(0, 0, canvasPixels, canvasPixels);
        context.fillStyle = "#000000";
        const cells = matrix.modules;
        for (let row = 0; row < matrix.size; row++) {
            for (let column = 0; column < matrix.size; column++) {
                if (!cells[row * matrix.size + column]) continue;
                context.fillRect(
                    (column + QUIET_ZONE) * modulePixels,
                    (row + QUIET_ZONE) * modulePixels,
                    modulePixels,
                    modulePixels,
                );
            }
        }
        return () => {
            context.clearRect(0, 0, canvasPixels, canvasPixels);
        };
    }, [matrix, modulePixels, canvasPixels]);
    return (
        <canvas
            ref={canvas}
            className="bd-auth-qr"
            width={canvasPixels}
            height={canvasPixels}
            style={{ width: drawing.cssSize }}
            role="img"
            aria-label={label}
        />
    );
}
