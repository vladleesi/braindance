// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type RefObject, useLayoutEffect } from "react";

/** The gap between the header and a sticky rail, and the least one under it. */
const RAIL_GAP_PX = 24;

/**
 * Keeps the rail under [ref] in view under the header while the page scrolls past it, as long as the whole of it fits
 * the window. A taller one is written as `--bd-rail-position: static` and scrolls with the page, since a stuck rail that
 * is taller than the window always has links off screen that Tab can still reach. The offset is written to
 * `--bd-rail-top`, and both are measured again when the element or the window changes size. The sheet reads
 * `position: var(--bd-rail-position, sticky)`.
 *
 * It is for a short rail, such as a page's navigation. The game page's is content of any height that arrives in parts,
 * so it does not stick (owner 2026-12-25).
 */
export function useStickyRail(ref: RefObject<HTMLElement | null>, enabled: boolean) {
    useLayoutEffect(() => {
        const element = ref.current;
        if (!element || !enabled) return;
        const measure = () => {
            const header = Number.parseFloat(
                getComputedStyle(document.documentElement).getPropertyValue("--bd-sticky-top"),
            );
            const underHeader = (Number.isFinite(header) ? header : 0) + RAIL_GAP_PX;
            const fits = underHeader + element.offsetHeight + RAIL_GAP_PX <= window.innerHeight;
            element.style.setProperty("--bd-rail-top", `${underHeader}px`);
            element.style.setProperty("--bd-rail-position", fits ? "sticky" : "static");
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
    }, [ref, enabled]);
}
