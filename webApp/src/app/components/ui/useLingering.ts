// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useEffect, useState } from "react";

/**
 * [on], held true for at least [minimumMs] once it turns true, so feedback for work that finishes quickly is still
 * seen instead of flashing for a frame.
 */
export function useLingering(on: boolean, minimumMs: number): boolean {
    const [since, setSince] = useState<number | null>(null);
    useEffect(() => {
        if (on) {
            setSince((started) => started ?? Date.now());
            return;
        }
        if (since === null) return;
        const timer = setTimeout(() => setSince(null), Math.max(0, since + minimumMs - Date.now()));
        return () => clearTimeout(timer);
    }, [on, since, minimumMs]);
    return on || since !== null;
}
