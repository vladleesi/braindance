// SPDX-License-Identifier: MPL-2.0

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
    shape?: "line" | "cover" | "art";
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

/** A cover card's placeholder: the 3:4 cover and a title line. */
export function CoverSkeleton({ aspect = "cover" }: { aspect?: "cover" | "art" }) {
    return (
        <span className="bd-cover-skeleton" aria-hidden="true">
            <Skeleton shape={aspect} />
            <Skeleton shape="line" width="76%" />
        </span>
    );
}
