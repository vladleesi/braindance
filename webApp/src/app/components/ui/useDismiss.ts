// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type RefObject, useEffect } from "react";

/**
 * Closes an open disclosure, such as a menu under its button, on Escape, a press outside it, and focus moving out of
 * it. Escape also returns focus to [button]. [close] should keep its identity between renders. A press or focus in
 * [alsoInside], such as a toast's Undo, counts as inside.
 */
export function useDismiss(
    open: boolean,
    close: () => void,
    button: RefObject<HTMLElement | null>,
    panel: RefObject<HTMLElement | null>,
    alsoInside?: RefObject<HTMLElement | null>,
) {
    useEffect(() => {
        if (!open) return;
        const inside = (target: EventTarget | null) =>
            target instanceof Node &&
            (panel.current?.contains(target) ||
                button.current?.contains(target) ||
                alsoInside?.current?.contains(target));
        const onKey = (event: KeyboardEvent) => {
            if (event.key !== "Escape") return;
            event.preventDefault();
            close();
            button.current?.focus();
        };
        const onPointer = (event: PointerEvent) => {
            if (!inside(event.target)) close();
        };
        const onFocus = (event: FocusEvent) => {
            if (!inside(event.target)) close();
        };
        document.addEventListener("keydown", onKey);
        document.addEventListener("pointerdown", onPointer);
        document.addEventListener("focusin", onFocus);
        return () => {
            document.removeEventListener("keydown", onKey);
            document.removeEventListener("pointerdown", onPointer);
            document.removeEventListener("focusin", onFocus);
        };
    }, [open, close, button, panel, alsoInside]);
}
