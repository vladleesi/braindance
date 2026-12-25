// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb } from "braindance";
import { pagePreferences } from "../bridge/preferences";
import type { Router } from "../router/router";
import type { Landing } from "./landing";
import { createVisitCounting, type VisitCounting } from "./visitCounting";

/**
 * The page's visit counting, started once with the page and before anything is drawn, or null when this build has no
 * measurement ID, which is how counting is switched off: then no box, no link and no Google part exists for the page.
 */
export function startVisitCounting({
    app,
    router,
    landing,
}: {
    app: BraindanceWeb;
    router: Router;
    landing: Landing;
}): VisitCounting | null {
    const measurementId = import.meta.env.VITE_GA_MEASUREMENT_ID;
    if (!measurementId) return null;
    return createVisitCounting({
        measurementId,
        analytics: app.analytics,
        choice: pagePreferences().analyticsChoice,
        pages: router,
        landing,
        origin: window.location.origin,
    });
}
