// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type KeyboardEvent, type ReactNode, type RefObject, useEffect, useRef } from "react";
import { createPortal } from "react-dom";
import { useCloseOnBack } from "../../router/RouterContext";
import { classes } from "./classes";
import { isComposing } from "./isComposing";
import { useKeepFocus } from "./useKeepFocus";
import "./modal.css";

const FOCUSABLE =
    'a[href], button:not([disabled]), input:not([disabled]):not([type="hidden"]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

export interface ModalProps {
    /** The id of the element that names the dialog. */
    labelledBy: string;
    onClose: () => void;
    /**
     * What takes focus first. Without one, the first control in the dialog does. "dialog" is the dialog itself, which
     * suits one whose controls come and go, so the first one is not a stable place for focus.
     */
    initialFocus?: RefObject<HTMLElement | null> | "dialog";
    /**
     * What takes focus back when the dialog closes. Without one, it is whatever had focus when the dialog opened, which
     * is not the button that was pressed in browsers that do not focus a button on a press, such as Safari.
     */
    returnFocus?: HTMLElement | null;
    /**
     * Takes over giving focus back when the dialog closes, with [returnFocus] or the element that had focus when it
     * opened, for a dialog whose opener may have left the page or stopped being shown by then.
     */
    restoreFocus?: (opener: HTMLElement | null) => void;
    /** A sheet rises from the bottom edge, as phones show the picker. */
    sheet?: boolean;
    className?: string;
    /** Whether what the dialog shows is still being read, which assistive technology is told. */
    busy?: boolean;
    /** Data attributes for the dialog's box, which a style sheet can key on. */
    data?: Record<`data-${string}`, string>;
    children: ReactNode;
}

/**
 * A modal dialog over the page: the page behind is inert and does not scroll, focus stays inside and returns to what
 * opened it, and Escape, a press on the scrim, and the browser's Back close it. It draws in `body`, outside the inert
 * app root.
 */
export function Modal({
    labelledBy,
    onClose,
    initialFocus,
    returnFocus,
    restoreFocus,
    sheet = false,
    className,
    busy,
    data,
    children,
}: ModalProps) {
    const dialog = useRef<HTMLDivElement>(null);
    const close = useRef(onClose);
    close.current = onClose;
    const restore = useRef(restoreFocus);
    restore.current = restoreFocus;
    useKeepFocus(dialog);
    useCloseOnBack(onClose);
    useEffect(() => {
        const opener = returnFocus ?? (document.activeElement instanceof HTMLElement ? document.activeElement : null);
        const root = document.getElementById("root");
        root?.setAttribute("inert", "");
        document.documentElement.classList.add("bd-scroll-locked");
        const first =
            initialFocus === "dialog"
                ? dialog.current
                : (initialFocus?.current ?? dialog.current?.querySelector<HTMLElement>(FOCUSABLE) ?? dialog.current);
        first?.focus({ preventScroll: true });
        return () => {
            root?.removeAttribute("inert");
            document.documentElement.classList.remove("bd-scroll-locked");
            if (restore.current) restore.current(opener);
            else if (opener?.isConnected) opener.focus({ preventScroll: true });
        };
    }, [initialFocus, returnFocus]);
    const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
        if (event.key === "Escape") {
            // Escape cancels an input method's composition first, and the dialog stays.
            if (isComposing(event.nativeEvent)) return;
            event.preventDefault();
            event.stopPropagation();
            close.current();
            return;
        }
        if (event.key !== "Tab") return;
        // A hidden part keeps what was typed in it, and takes no focus.
        const focusable = [...(dialog.current?.querySelectorAll<HTMLElement>(FOCUSABLE) ?? [])].filter(
            (element) => !element.closest("[hidden]"),
        );
        const first = focusable[0];
        const last = focusable[focusable.length - 1];
        if (!first || !last) return;
        // The dialog itself can hold focus, such as when the control that had it was removed.
        if (event.shiftKey && (document.activeElement === first || document.activeElement === dialog.current)) {
            event.preventDefault();
            last.focus();
        } else if (!event.shiftKey && document.activeElement === last) {
            event.preventDefault();
            first.focus();
        }
    };
    return createPortal(
        <div className="bd-modal">
            <div className="bd-modal__scrim" onPointerDown={() => close.current()} aria-hidden="true" />
            <div
                ref={dialog}
                role="dialog"
                aria-modal="true"
                aria-labelledby={labelledBy}
                aria-busy={busy || undefined}
                tabIndex={-1}
                className={classes("bd-modal__panel", sheet && "bd-modal__panel--sheet", className)}
                onKeyDown={onKeyDown}
                {...data}
            >
                {children}
            </div>
        </div>,
        document.body,
    );
}
