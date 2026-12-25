// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useCallback, useSyncExternalStore } from "react";

/** The desktop layout from 768 px at the default text size. In em, so larger text gets the roomier phone layout. */
export const DESKTOP_QUERY = "(min-width: 48em)";

/** Whether [query] matches now, kept current as the window or the system setting changes. */
export function useMediaQuery(query: string): boolean {
    const subscribe = useCallback(
        (listener: () => void) => {
            const list = window.matchMedia(query);
            list.addEventListener("change", listener);
            return () => list.removeEventListener("change", listener);
        },
        [query],
    );
    const read = useCallback(() => window.matchMedia(query).matches, [query]);
    return useSyncExternalStore(subscribe, read, read);
}
