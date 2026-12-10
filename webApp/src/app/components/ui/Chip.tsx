// SPDX-License-Identifier: MPL-2.0

import type { ButtonHTMLAttributes, ReactNode } from "react";
import { classes } from "./classes";
import { Icon } from "./Icon";

/** A selectable chip. The selected one has the inverse fill and a check, never the trail. */
export function Chip({
    selected = false,
    children,
    className,
    type,
    ...rest
}: ButtonHTMLAttributes<HTMLButtonElement> & { selected?: boolean; children: ReactNode }) {
    return (
        <button
            {...rest}
            type={type ?? "button"}
            aria-pressed={selected}
            className={classes("bd-chip", selected && "is-selected", className)}
        >
            {selected && <Icon name="check" size={16} strokeWidth={2.2} />}
            {children}
        </button>
    );
}

/** A static, outlined label, such as a genre or "Coming soon". */
export function Tag({ children, size = "md" }: { children: ReactNode; size?: "sm" | "md" }) {
    return <span className={classes("bd-tag", size === "sm" && "bd-tag--sm")}>{children}</span>;
}
