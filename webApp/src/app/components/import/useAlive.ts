// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useEffect, useRef } from "react";

/** Whether the component is still on the page, asked by an answer that was waited for. */
export function useAlive() {
    const alive = useRef(false);
    useEffect(() => {
        alive.current = true;
        return () => {
            alive.current = false;
        };
    }, []);
    return alive;
}
