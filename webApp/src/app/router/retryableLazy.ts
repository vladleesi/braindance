// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type ComponentType, lazy } from "react";

/** Code that loads when it is first drawn, and loads again after a failure. */
export interface RetryableLazy<P> {
    /** The component to draw now. */
    readonly component: ComponentType<P>;
    /** Loads the code ahead, so the next draw does not wait for it. A failure is left for that draw to report. */
    preload(): Promise<void>;
    /** After a failed load, makes the next draw load the code again. Does nothing when no load failed. */
    retry(): void;
}

/**
 * A `lazy` component that can load again. React keeps a failed load for good, so a page whose code could not be fetched,
 * because the connection dropped or a new version of the site replaced it, would fail on every visit. After a failure,
 * `retry` puts a new `lazy` component in its place.
 */
export function retryableLazy<P>(load: () => Promise<{ default: ComponentType<P> }>): RetryableLazy<P> {
    let failed = false;
    const make = (): ComponentType<P> =>
        lazy(() =>
            load().catch((error: unknown) => {
                failed = true;
                throw error;
            }),
        );
    let component = make();
    return {
        get component() {
            return component;
        },
        async preload() {
            try {
                component = (await load()).default;
            } catch {
                // Drawing the page loads it again and shows the failure.
            }
        },
        retry() {
            if (!failed) return;
            failed = false;
            component = make();
        },
    };
}
