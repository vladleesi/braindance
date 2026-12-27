// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { createContext, useContext, useEffect, useLayoutEffect, useRef } from "react";

/** A focused step that replaces a page's content, such as deleting the account: its Close ends the step. */
export interface FocusedStep {
    close: () => void;
}

export const FocusedStepContext = createContext<(step: FocusedStep | null) => void>(() => {});

/**
 * While [active], the page shows a focused step: on desktop the header becomes the minimal one, whose Close calls
 * [close] instead of leaving the page, and the footer goes, as the sign-in artboards draw it.
 */
export function useFocusedStep(active: boolean, close: () => void): void {
    const show = useContext(FocusedStepContext);
    const latest = useRef(close);
    useLayoutEffect(() => {
        latest.current = close;
    });
    useEffect(() => {
        if (!active) return;
        show({ close: () => latest.current() });
        return () => show(null);
    }, [active, show]);
}
