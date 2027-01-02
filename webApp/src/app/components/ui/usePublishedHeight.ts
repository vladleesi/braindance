// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type RefObject, useLayoutEffect } from "react";

/**
 * Publishes the element's height on the root element as the custom [property], so style sheets can keep other things
 * clear of it at every text size. CSSOM only, so the strict content security policy allows it.
 */
export function usePublishedHeight(measured: RefObject<HTMLElement | null>, property: string) {
    useLayoutEffect(() => {
        const element = measured.current;
        if (!element) return;
        const root = document.documentElement;
        const publish = () => root.style.setProperty(property, `${element.offsetHeight}px`);
        publish();
        const watch = typeof ResizeObserver === "undefined" ? null : new ResizeObserver(publish);
        watch?.observe(element);
        return () => {
            watch?.disconnect();
            root.style.removeProperty(property);
        };
    }, [measured, property]);
}
