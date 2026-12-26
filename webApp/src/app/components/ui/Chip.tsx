// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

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

/**
 * One of a group of radios drawn as a chip, such as the statuses on a profile. The radio stays for keyboards and
 * screen readers, and the arrow keys move between the group's chips.
 */
export function RadioChip({
    name,
    value,
    checked,
    onSelect,
    children,
}: {
    name: string;
    value: string | number;
    checked: boolean;
    onSelect: () => void;
    children: ReactNode;
}) {
    return (
        <label className={classes("bd-chip", "bd-choice", checked && "is-selected")}>
            <input
                type="radio"
                className="bd-visually-hidden"
                name={name}
                value={value}
                checked={checked}
                onChange={onSelect}
            />
            {checked && <Icon name="check" size={16} strokeWidth={2.2} />}
            {children}
        </label>
    );
}
