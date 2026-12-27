// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { Store } from "../bridge/preferences";
import { report } from "../errors/errorReports";
import type { VisitCountingView } from "./visitCounting";

/**
 * Takes the campaign out of the address bar once it has done its work, so that a copied link or a bookmark does not
 * carry it on and count other people under it. That is after the first page view was handed to Google, or when there
 * will be none: a no, a script that did not load, or a build that does not count ([view] is null). Until the question
 * is answered it stays, so a reload does not lose it. The count itself never reads the address: `arrival.ts` did, once.
 */
export function clearCampaignWhenSettled(view: Store<Pick<VisitCountingView, "phase">> | null): void {
    const clear = () => {
        const phase = view?.get().phase;
        if (phase === "asking" || phase === "starting") return;
        try {
            const url = new URL(window.location.href);
            const query = url.search.slice(1);
            const kept = query
                .split("&")
                .filter((part) => !/^utm_/i.test(part))
                .join("&");
            if (kept === query) return;
            url.search = kept;
            // The same history entry with the router's own state, so nothing opens, reloads or moves.
            window.history.replaceState(window.history.state, "", url);
        } catch (error) {
            // A tidy address is worth less than the answer or the page view that led here.
            report(error);
        }
    };
    view?.subscribe(clear);
    // Back can return to an entry from before the answer, also one of the same page, which the router does not tell.
    window.addEventListener("popstate", clear);
    clear();
}
