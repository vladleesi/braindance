// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useEffect, useState } from "react";

/**
 * [on] once it has stayed true for [delayMs], and false as soon as it turns false, so work that finishes quickly
 * shows no busy state at all. Pair it with useLingering so a busy state that does show never flashes.
 */
export function useDelayed(on: boolean, delayMs: number): boolean {
    const [elapsed, setElapsed] = useState(false);
    useEffect(() => {
        setElapsed(false);
        if (!on) return;
        const timer = setTimeout(() => setElapsed(true), delayMs);
        return () => clearTimeout(timer);
    }, [on, delayMs]);
    return on && elapsed;
}
