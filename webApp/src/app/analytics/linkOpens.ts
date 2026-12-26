// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb } from "braindance";
import { report } from "../errors/errorReports";

/** What a link whose address comes from an API answer is marked with, so that the shared code knows what it leads to. */
export const LINK_KIND_ATTRIBUTE = "data-link-kind";

/** The kinds of such links. The shared code accepts only these five words and ignores any other. */
export type LinkKind = "giveaway" | "store" | "game_site" | "event" | "youtube";

/** The attribute that marks a link as [kind], to spread into the link's props. */
export function linkKind(kind: LinkKind): { "data-link-kind": LinkKind } {
    return { [LINK_KIND_ATTRIBUTE]: kind } as { "data-link-kind": LinkKind };
}

/** The mouse's primary and middle buttons. `auxclick` also fires for the right one, which opens only a menu. */
const PRIMARY_BUTTON = 0;
const MIDDLE_BUTTON = 1;

/**
 * Tells the shared code about every link that is followed, which decides whether it leaves Braindance and where it
 * goes: it names nothing itself. One listener on the document hears a click, which an Enter on a focused link raises
 * too, and the middle button. It runs after every handler of the page, so a click that a handler prevented, as the
 * in-app links do, is not a followed link, and it never prevents or delays the link. A failure goes to the error
 * report and never reaches the page. Returns the function that stops listening.
 */
export function listenForLinkOpens(
    analytics: Pick<BraindanceWeb["analytics"], "linkOpened">,
    target: Document = document,
): () => void {
    const hear = (event: MouseEvent) => {
        try {
            const wanted = event.type === "auxclick" ? MIDDLE_BUTTON : PRIMARY_BUTTON;
            if (event.defaultPrevented || event.button !== wanted) return;
            const link = event.target instanceof Element ? event.target.closest("a[href]") : null;
            if (!link) return;
            analytics.linkOpened(link.getAttribute("href") ?? "", link.getAttribute(LINK_KIND_ATTRIBUTE));
        } catch (error) {
            report(error);
        }
    };
    target.addEventListener("click", hear);
    target.addEventListener("auxclick", hear);
    return () => {
        target.removeEventListener("click", hear);
        target.removeEventListener("auxclick", hear);
    };
}
