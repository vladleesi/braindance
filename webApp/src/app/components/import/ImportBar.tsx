// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type ReactNode, useRef } from "react";
import { usePublishedHeight } from "../ui/usePublishedHeight";

/** The row under a step: what the step still needs, or has, and the ways on. */
export function ImportBar({ status, children }: { status: ReactNode; children: ReactNode }) {
    const bar = useRef<HTMLDivElement>(null);
    usePublishedHeight(bar, "--bd-import-bar-height");
    return (
        <div ref={bar} className="bd-import-bar">
            <div className="bd-import-bar__status" aria-live="polite">
                {status}
            </div>
            <div className="bd-import-bar__actions">{children}</div>
        </div>
    );
}
