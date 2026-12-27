// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { classes } from "./classes";

/**
 * A placeholder in the size of what replaces it, so nothing jumps when data arrives. Pulses gently, and stays still
 * with reduced motion.
 */
export function Skeleton({
    shape = "line",
    width,
    className,
}: {
    shape?: "line" | "cover" | "art" | "giveaway";
    width?: string;
    className?: string;
}) {
    return (
        <span
            className={classes("bd-skeleton", `bd-skeleton--${shape}`, className)}
            style={width ? { width } : undefined}
            aria-hidden="true"
        />
    );
}
