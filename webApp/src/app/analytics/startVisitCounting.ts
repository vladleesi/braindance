// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb } from "braindance";
import { pagePreferences } from "../bridge/preferences";
import type { Router } from "../router/router";
import type { VisitEntry } from "./arrival";
import { clearCampaignWhenSettled } from "./campaignAddress";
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
    entry,
}: {
    app: BraindanceWeb;
    router: Router;
    entry: VisitEntry;
}): VisitCounting | null {
    const measurementId = import.meta.env.VITE_GA_MEASUREMENT_ID;
    const counting = measurementId
        ? createVisitCounting({
              measurementId,
              analytics: app.analytics,
              choice: pagePreferences().analyticsChoice,
              pages: router,
              entry,
              origin: window.location.origin,
          })
        : null;
    clearCampaignWhenSettled(counting?.view ?? null);
    // Only where counting exists. The shared code's gate drops what it hears until someone allowed counting.
    if (counting) listenForLinkOpens(app.analytics);
    return counting;
}
