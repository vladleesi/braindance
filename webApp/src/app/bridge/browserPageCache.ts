// SPDX-License-Identifier: MPL-2.0

import type { PageCache } from "./pageCacheGuard";

/**
 * The browser's own page cache service. The page is hidden through CSSOM (`style.visibility`), which a content security
 * policy without `unsafe-inline` for styles still allows, unlike a `style` attribute or a style element.
 */
export const browserPageCache: PageCache = {
    listen({ onHide, onShow, onResume }) {
        const hide = (event: Event) => onHide(isPersisted(event));
        const show = (event: Event) => onShow(isPersisted(event));
        const visible = () => {
            if (document.visibilityState === "visible") onResume();
        };
        const focused = () => onResume();
        window.addEventListener("pagehide", hide);
        window.addEventListener("pageshow", show);
        document.addEventListener("visibilitychange", visible);
        window.addEventListener("focus", focused);
        return () => {
            window.removeEventListener("pagehide", hide);
            window.removeEventListener("pageshow", show);
            document.removeEventListener("visibilitychange", visible);
            window.removeEventListener("focus", focused);
        };
    },

    setHidden(hidden) {
        const root = document.documentElement;
        if (hidden) {
            root.style.visibility = "hidden";
        } else {
            root.style.removeProperty("visibility");
            // Leaves the page as it was before: no empty style attribute behind.
            if (!root.getAttribute("style")) root.removeAttribute("style");
        }
    },

    later(delayMs, action) {
        window.setTimeout(action, delayMs);
    },
};

function isPersisted(event: Event): boolean {
    return (event as { persisted?: unknown }).persisted === true;
}
