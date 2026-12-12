// SPDX-License-Identifier: MPL-2.0

import type { QrMatrix } from "braindance";
import { useEffect, useRef } from "react";

// The standard quiet zone around a QR code, in modules.
const QUIET_ZONE = 4;

/**
 * The authenticator setup's QR code, drawn on a canvas from the matrix Kotlin returns only for an `otpauth://` link.
 * The code stays out of the page's markup: no attribute holds it, and it is gone when the step ends.
 */
export function QrCode({ matrix, label, size = 176 }: { matrix: QrMatrix; label: string; size?: number }) {
    const canvas = useRef<HTMLCanvasElement>(null);
    useEffect(() => {
        const element = canvas.current;
        const context = element?.getContext("2d");
        if (!element || !context) return;
        const ratio = window.devicePixelRatio || 1;
        element.width = Math.round(size * ratio);
        element.height = Math.round(size * ratio);
        const modules = matrix.size + QUIET_ZONE * 2;
        const scale = (size * ratio) / modules;
        // Dark on white in both themes, so every scanner reads it.
        context.fillStyle = "#ffffff";
        context.fillRect(0, 0, element.width, element.height);
        context.fillStyle = "#000000";
        const cells = matrix.modules;
        for (let row = 0; row < matrix.size; row++) {
            for (let column = 0; column < matrix.size; column++) {
                if (!cells[row * matrix.size + column]) continue;
                const x = Math.floor((column + QUIET_ZONE) * scale);
                const y = Math.floor((row + QUIET_ZONE) * scale);
                const next = (value: number) => Math.floor((value + QUIET_ZONE + 1) * scale);
                context.fillRect(x, y, next(column) - x, next(row) - y);
            }
        }
        return () => {
            context.clearRect(0, 0, element.width, element.height);
        };
    }, [matrix, size]);
    return <canvas ref={canvas} className="bd-auth-qr" role="img" aria-label={label} />;
}
