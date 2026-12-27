// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { CollectionPicker, LibraryStatusKey } from "braindance";
import { useEffect, useMemo, useRef } from "react";

/**
 * How long the arrow keys must rest before the status they stopped on is saved. The radios check at once, as the
 * WAI-ARIA radio group pattern has it, but each step is not a decision, and each save sends a write and posts a toast.
 */
export const STATUS_IDLE_MILLIS = 600;

/** Saves the status a person settles on, once, however many radios the arrow keys passed over. */
export interface StatusCommit {
    /** Remembers [status] as the choice. It is saved at once when [now] is set, and otherwise when the keys rest. */
    choose(status: LibraryStatusKey, now: boolean): void;
    /** Saves the choice that is waiting, if any. Safe to call at any time. */
    flush(): void;
    /** Whether a choice is waiting to be saved. */
    waiting(): boolean;
    /** Calls [listener] each time a waiting choice is handed to the picker. Returns what stops it. */
    onFlushed(listener: () => void): () => void;
}

/**
 * Commits a status choice to [picker] once. The choice is saved at once for a click, Space or Enter, after a short idle
 * for arrow keys, and always before the picker closes (through [StatusCommit.flush]), when the screen goes away, and
 * when the page is hidden or unloaded, so no choice is lost. The caller flushes before it closes the picker, because a
 * picker that is already closed ignores a status.
 */
export function useStatusCommit(picker: CollectionPicker): StatusCommit {
    const choice = useRef<LibraryStatusKey | null>(null);
    const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);
    const commit = useMemo<StatusCommit>(() => {
        const listeners = new Set<() => void>();
        const flush = () => {
            clearTimeout(timer.current);
            timer.current = undefined;
            const status = choice.current;
            if (status === null) return;
            choice.current = null;
            picker.pickStatus(status);
            for (const listener of listeners) listener();
        };
        return {
            choose(status, now) {
                choice.current = status;
                clearTimeout(timer.current);
                timer.current = undefined;
                if (now) flush();
                else timer.current = setTimeout(flush, STATUS_IDLE_MILLIS);
            },
            flush,
            waiting: () => choice.current !== null,
            onFlushed(listener) {
                listeners.add(listener);
                return () => listeners.delete(listener);
            },
        };
    }, [picker]);
    useEffect(() => {
        const flush = () => commit.flush();
        const onHidden = () => {
            if (document.visibilityState === "hidden") commit.flush();
        };
        window.addEventListener("pagehide", flush);
        document.addEventListener("visibilitychange", onHidden);
        return () => {
            window.removeEventListener("pagehide", flush);
            document.removeEventListener("visibilitychange", onHidden);
            commit.flush();
        };
    }, [commit]);
    return commit;
}
