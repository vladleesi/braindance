// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useEffect, useState } from "react";
import { strings } from "../../strings";
import { classes } from "./classes";

/** The three-bar loader, for waits longer than a second. */
export function Loader({ small = false, label }: { small?: boolean; label?: string }) {
    const bars = (
        <span className={classes("bd-loader", small && "bd-loader--small")} aria-hidden="true">
            <i />
            <i />
            <i />
        </span>
    );
    if (!label) return bars;
    return (
        <span role="status" aria-label={label} className="bd-loader-status">
            {bars}
        </span>
    );
}

/** The three-stripe bar along the top edge while a page loads. */
export function ProgressBar() {
    return (
        <span className="bd-progress" aria-hidden="true">
            <i />
            <i />
            <i />
        </span>
    );
}

/** What shows while a page's code loads: the top bar at once, and the loader if it takes over a second. */
export function PageLoading() {
    const [slow, setSlow] = useState(false);
    useEffect(() => {
        const timer = window.setTimeout(() => setSlow(true), 1000);
        return () => window.clearTimeout(timer);
    }, []);
    return (
        <div className="bd-page-loading">
            <ProgressBar />
            {slow && <Loader label={strings.loading} />}
        </div>
    );
}
