// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import {
    createContext,
    type ReactNode,
    type RefObject,
    useCallback,
    useContext,
    useEffect,
    useMemo,
    useRef,
    useState,
} from "react";
import { useApp } from "../../bridge/AppContext";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { Icon } from "../ui/Icon";

type ToastIcon = "check" | "clock" | "info" | "alert";

interface ToastOptions {
    /** A named button, such as Undo. It closes the toast. */
    action?: { label: string; onPress: () => void };
    /** A link to an app page, such as View list. */
    link?: { label: string; to: string };
    /** Runs when the toast goes away without being replaced by a newer one, or when it is dismissed. */
    onClose?: () => void;
}

type ShowToast = (message: string, icon?: ToastIcon, options?: ToastOptions) => void;

const ToastContext = createContext<ShowToast | null>(null);

/** Whether a toast is on screen, and the region that holds it, for what must keep clear of the toast. */
export interface ToastPresence {
    showing: boolean;
    region: RefObject<HTMLElement | null>;
}

const NO_REGION: RefObject<HTMLElement | null> = { current: null };

const ToastPresenceContext = createContext<ToastPresence>({ showing: false, region: NO_REGION });

interface ShownToast {
    id: number;
    message: string;
    icon: ToastIcon;
    options: ToastOptions;
}

/**
 * Short confirmations, such as "Link copied" or a coming-soon note: an inverse pill above the bottom bar, announced
 * politely, gone after four seconds unless the pointer or focus is on it. A toast with an action or a link stays six
 * seconds. Kotlin holds both times, which the apps share. A modal dialog over the page does not hold it: the dialog, such
 * as the picker, already shows what changed, and a toast that waited behind it would come back stale once it closes. A
 * new message replaces the one showing.
 */
export function ToastProvider({ children }: { children: ReactNode }) {
    const { shownMillis, shownWithActionMillis } = useApp().toastRules;
    const [toast, setToast] = useState<ShownToast | null>(null);
    const [held, setHeld] = useState(false);
    const region = useRef<HTMLDivElement>(null);
    const showing = toast !== null;
    const presence = useMemo<ToastPresence>(() => ({ showing, region }), [showing]);
    const nextId = useRef(0);
    const show = useCallback<ShowToast>((message, icon = "clock", options = {}) => {
        nextId.current += 1;
        setToast({ id: nextId.current, message, icon, options });
    }, []);
    const close = useCallback((closing: ShownToast | null) => {
        setToast((current) => (current && current === closing ? null : current));
        closing?.options.onClose?.();
    }, []);
    const lasting = toast !== null && (toast.options.action !== undefined || toast.options.link !== undefined);
    // A control that had focus and went with its toast, such as a link that was followed, takes the focus away without
    // a blur event, and the pointer that rested on one leaves no pointerleave until it moves. Each new toast reads
    // whether it is held from where the focus and the pointer are now, so it is never held by one that has gone.
    useEffect(() => {
        if (!toast) return;
        const box = region.current;
        setHeld(!!box && (box.contains(document.activeElement) || box.matches(":hover")));
    }, [toast]);
    useEffect(() => {
        if (!toast || held) return;
        const timer = window.setTimeout(() => close(toast), lasting ? shownWithActionMillis : shownMillis);
        return () => window.clearTimeout(timer);
    }, [toast, held, lasting, close, shownMillis, shownWithActionMillis]);
    return (
        <ToastContext.Provider value={show}>
            <ToastPresenceContext.Provider value={presence}>{children}</ToastPresenceContext.Provider>
            <div
                ref={region}
                className="bd-toast-region"
                role="status"
                onPointerEnter={() => setHeld(true)}
                onPointerLeave={() => setHeld(false)}
                onFocus={() => setHeld(true)}
                onBlur={() => setHeld(false)}
            >
                {toast && (
                    <div key={toast.id} className="bd-toast">
                        <Icon name={toast.icon} size={18} strokeWidth={toast.icon === "check" ? 2.2 : 1.8} />
                        <span className="bd-toast__message">{toast.message}</span>
                        {toast.options.action && (
                            <button
                                type="button"
                                className="bd-toast__action"
                                onClick={() => {
                                    toast.options.action?.onPress();
                                    setHeld(false);
                                    setToast(null);
                                }}
                            >
                                {toast.options.action.label}
                            </button>
                        )}
                        {toast.options.link && (
                            <Link to={toast.options.link.to} className="bd-toast__action" onClick={() => close(toast)}>
                                {toast.options.link.label}
                            </Link>
                        )}
                        <button
                            type="button"
                            className="bd-toast__close"
                            aria-label={strings.dismiss}
                            onClick={() => {
                                setHeld(false);
                                close(toast);
                            }}
                        >
                            <Icon name="close" size={16} strokeWidth={2} />
                        </button>
                    </div>
                )}
            </div>
        </ToastContext.Provider>
    );
}

export function useToast(): ShowToast {
    const show = useContext(ToastContext);
    if (!show) throw new Error("useToast needs a ToastProvider");
    return show;
}

/**
 * Whether a toast is showing, which changes in the same render as the toast, and the region the toast is drawn in.
 * A popover reads the region's box only while a toast shows, so it keeps clear of it and keeps no room otherwise.
 */
export function useToastPresence(): ToastPresence {
    return useContext(ToastPresenceContext);
}
