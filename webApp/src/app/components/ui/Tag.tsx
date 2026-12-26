// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ReactNode } from "react";
import { classes } from "./classes";

/** Yellow stands out, an outline is a quiet state on a surface, and ink is a quiet label on a picture. */
export type TagTone = "yellow" | "outline" | "ink";

/**
 * The one slanted label, as the Shared parts board draws it. It is never pressed. A [rank] is set a little larger, and
 * the small size is for Alpha and New. The words are upright, so a tag whose text is only a look, such as a rank, hides
 * it and gives screen readers its own.
 */
export function Tag({
    children,
    tone = "outline",
    rank = false,
    size = "md",
    decorative = false,
    className,
    id,
}: {
    children: ReactNode;
    tone?: TagTone;
    rank?: boolean;
    size?: "sm" | "md";
    /** Hides it from screen readers, for a tag whose meaning a neighbour already says. */
    decorative?: boolean;
    className?: string;
    /** For a control's `aria-describedby` that points at this tag. */
    id?: string;
}) {
    return (
        <span
            id={id}
            className={classes(
                "bd-tag",
                `bd-tag--${tone}`,
                rank && "bd-tag--rank",
                size === "sm" && "bd-tag--sm",
                className,
            )}
            aria-hidden={decorative || undefined}
        >
            <span className="bd-tag__text">{children}</span>
        </span>
    );
}
