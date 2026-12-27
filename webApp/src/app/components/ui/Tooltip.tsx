// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type ReactNode, useEffect, useRef, useState } from "react";

const DELAY_MS = 400;

/**
 * Names an icon-only control for pointer and keyboard users after a short pause. The control already carries the
 * same name for screen readers, so the tooltip is visual only. It stays while hovered, and Escape dismisses it.
 */
export function Tooltip({ label, children }: { label: string; children: ReactNode }) {
    const [shown, setShown] = useState(false);
    const anchor = useRef<HTMLSpanElement>(null);
    useEffect(() => {
        const element = anchor.current;
        if (!element) return;
        let timer: number | undefined;
        const show = () => {
            window.clearTimeout(timer);
            timer = window.setTimeout(() => setShown(true), DELAY_MS);
        };
        const hide = () => {
            window.clearTimeout(timer);
            setShown(false);
        };
        const onKey = (event: KeyboardEvent) => {
            if (event.key === "Escape") hide();
        };
        element.addEventListener("pointerenter", show);
        element.addEventListener("pointerleave", hide);
        element.addEventListener("focusin", show);
        element.addEventListener("focusout", hide);
        document.addEventListener("keydown", onKey);
        return () => {
            window.clearTimeout(timer);
            element.removeEventListener("pointerenter", show);
            element.removeEventListener("pointerleave", hide);
            element.removeEventListener("focusin", show);
            element.removeEventListener("focusout", hide);
            document.removeEventListener("keydown", onKey);
        };
    }, []);
    return (
        <span ref={anchor} className="bd-tooltip-anchor">
            {children}
            {shown && (
                <span className="bd-tooltip" aria-hidden="true">
                    {label}
                </span>
            )}
        </span>
    );
}
