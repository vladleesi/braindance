// SPDX-License-Identifier: MPL-2.0

import { type RefObject, useLayoutEffect, useState } from "react";

/** The gap between the header and a sticky rail, and between the rail's end and the window's bottom edge. */
const RAIL_GAP_PX = 24;

/**
 * Whether the element under [ref] is short enough to stay in view under the sticky header while the page scrolls past
 * it. A rail taller than the window must not stick, since its end would never be reachable, so it scrolls with the
 * page. Measured again when the element or the window changes size.
 */
export function useStickyWhenItFits(ref: RefObject<HTMLElement | null>, enabled: boolean): boolean {
    const [fits, setFits] = useState(false);
    useLayoutEffect(() => {
        const element = ref.current;
        if (!element || !enabled) {
            setFits(false);
            return;
        }
        const measure = () => {
            const header = Number.parseFloat(
                getComputedStyle(document.documentElement).getPropertyValue("--bd-sticky-top"),
            );
            const room = window.innerHeight - (Number.isFinite(header) ? header : 0) - 2 * RAIL_GAP_PX;
            setFits(element.offsetHeight <= room);
        };
        measure();
        // Every browser the app supports has it. The guard is for test runners without one.
        const observer = typeof ResizeObserver === "undefined" ? undefined : new ResizeObserver(measure);
        observer?.observe(element);
        window.addEventListener("resize", measure);
        return () => {
            observer?.disconnect();
            window.removeEventListener("resize", measure);
        };
    }, [ref, enabled]);
    return fits;
}
