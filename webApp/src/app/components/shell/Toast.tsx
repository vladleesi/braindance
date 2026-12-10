// SPDX-License-Identifier: MPL-2.0

import { createContext, type ReactNode, useCallback, useContext, useEffect, useRef, useState } from "react";
import { strings } from "../../strings";
import { Icon } from "../ui/Icon";

const SHOWN_MS = 4000;

type ToastIcon = "check" | "clock" | "info";
type ShowToast = (message: string, icon?: ToastIcon) => void;

const ToastContext = createContext<ShowToast | null>(null);

/**
 * Short confirmations, such as "Link copied" or a coming-soon note: an inverse pill above the bottom bar, announced
 * politely, gone after four seconds unless the pointer or focus is on it. A new message replaces the one showing.
 */
export function ToastProvider({ children }: { children: ReactNode }) {
    const [toast, setToast] = useState<{ id: number; message: string; icon: ToastIcon } | null>(null);
    const [held, setHeld] = useState(false);
    const nextId = useRef(0);
    const show = useCallback<ShowToast>((message, icon = "clock") => {
        nextId.current += 1;
        setToast({ id: nextId.current, message, icon });
    }, []);
    useEffect(() => {
        if (!toast || held) return;
        const timer = window.setTimeout(() => setToast(null), SHOWN_MS);
        return () => window.clearTimeout(timer);
    }, [toast, held]);
    return (
        <ToastContext.Provider value={show}>
            {children}
            <div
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
                        <button
                            type="button"
                            className="bd-toast__close"
                            aria-label={strings.dismiss}
                            onClick={() => {
                                setHeld(false);
                                setToast(null);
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
