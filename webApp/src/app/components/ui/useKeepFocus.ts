// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type RefObject, useEffect } from "react";

/**
 * Keeps focus inside [container] when the control that had it is removed, such as a Retry button that gives way to a
 * loading note. A browser drops the focus to the page then, which leaves a keyboard or screen reader user outside the
 * dialog they are in. The container takes it instead. [container] must be focusable with `tabIndex={-1}`. The same goes
 * for a control removed from [alsoWatched], such as a toast's Undo that was pressed from inside the container.
 */
export function useKeepFocus(container: RefObject<HTMLElement | null>, alsoWatched?: RefObject<HTMLElement | null>) {
    useEffect(() => {
        const element = container.current;
        if (!element) return;
        const observer = new MutationObserver(() => {
            const active = document.activeElement;
            if (!active || active === document.body) element.focus({ preventScroll: true });
        });
        observer.observe(element, { childList: true, subtree: true });
        if (alsoWatched?.current) observer.observe(alsoWatched.current, { childList: true, subtree: true });
        return () => observer.disconnect();
    }, [container, alsoWatched]);
}
