// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type RefObject, useLayoutEffect } from "react";

/** The gap between the header and a sticky rail, and between the rail's end and the window's bottom edge. */
const RAIL_GAP_PX = 24;

/**
 * Keeps the rail under [ref] in view while the page scrolls past it, whatever its height. A rail that fits the window
 * sticks under the header. A taller one scrolls with the page until its end is in view, and then stays with its end
 * above the window's bottom edge, so all of it can be read. The offset is written to `--bd-rail-top` on the element,
 * and measured again when the element or the window changes size.
 *
 * With [onlyWhileFits] a taller rail does not stick at all: it is written as `--bd-rail-position: static` and scrolls
 * with the page. That is for a rail whose links must all be in view when they take focus, since a stuck rail that is
 * taller than the window always has some off screen. The sheet reads `position: var(--bd-rail-position, sticky)`.
 */
export function useStickyRail(ref: RefObject<HTMLElement | null>, enabled: boolean, onlyWhileFits = false) {
    useLayoutEffect(() => {
        const element = ref.current;
        if (!element || !enabled) return;
        const measure = () => {
            const header = Number.parseFloat(
                getComputedStyle(document.documentElement).getPropertyValue("--bd-sticky-top"),
            );
            const underHeader = (Number.isFinite(header) ? header : 0) + RAIL_GAP_PX;
            const endInView = window.innerHeight - element.offsetHeight - RAIL_GAP_PX;
            element.style.setProperty("--bd-rail-top", `${Math.min(underHeader, endInView)}px`);
            if (onlyWhileFits) {
                element.style.setProperty("--bd-rail-position", endInView >= underHeader ? "sticky" : "static");
            }
        };
        measure();
        // Every browser the app supports has it. The guard is for test runners without one.
        const observer = typeof ResizeObserver === "undefined" ? undefined : new ResizeObserver(measure);
        observer?.observe(element);
        window.addEventListener("resize", measure);
        return () => {
            observer?.disconnect();
            window.removeEventListener("resize", measure);
            element.style.removeProperty("--bd-rail-top");
            element.style.removeProperty("--bd-rail-position");
        };
    }, [ref, enabled, onlyWhileFits]);
}
