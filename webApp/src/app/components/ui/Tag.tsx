// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ReactNode } from "react";
import { classes } from "./classes";

/** A static, outlined label, such as a genre or "Coming soon". [strong] draws its text at full contrast. */
export function Tag({
    children,
    size = "md",
    strong = false,
    as: Element = "span",
    className,
}: {
    children: ReactNode;
    size?: "xs" | "sm" | "md";
    strong?: boolean;
    /** "li" when the tags are a list. */
    as?: "span" | "li";
    className?: string;
}) {
    return (
        <Element
            className={classes("bd-tag", size !== "md" && `bd-tag--${size}`, strong && "bd-tag--strong", className)}
        >
            {children}
        </Element>
    );
}
