// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb } from "braindance";
import { pagePreferences } from "../bridge/preferences";
import type { Router } from "../router/router";
import type { Arrival } from "./arrival";
import { listenForLinkOpens } from "./linkOpens";
import { createVisitCounting, type VisitCounting } from "./visitCounting";

/**
 * The page's visit counting, started once with the page and before anything is drawn, or null when this build has no
 * measurement ID, which is how counting is switched off: then no box, no link, no Google part and no listener for
 * opened links exists for the page.
 */
export function startVisitCounting({
    app,
    router,
    arrival,
}: {
    app: BraindanceWeb;
    router: Router;
    arrival: Arrival;
}): VisitCounting | null {
    const measurementId = import.meta.env.VITE_GA_MEASUREMENT_ID;
    if (!measurementId) return null;
    const counting = createVisitCounting({
        measurementId,
        analytics: app.analytics,
        choice: pagePreferences().analyticsChoice,
        pages: router,
        arrival,
        origin: window.location.origin,
    });
    // Only where counting exists. The shared code's gate drops what it hears until someone allowed counting.
    if (counting) listenForLinkOpens(app.analytics);
    return counting;
}
