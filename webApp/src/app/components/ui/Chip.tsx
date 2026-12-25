// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ButtonHTMLAttributes, ReactNode, Ref } from "react";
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
 * One of a group of radios drawn as a chip, such as a game's editions. The radio stays for keyboards and screen readers;
 * the arrow keys move between the group's chips.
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

/** A tab drawn as a chip, with an optional count after its name. Its tab list handles the arrow keys. */
export function TabChip({
    selected,
    count,
    children,
    className,
    type,
    ref,
    ...rest
}: Omit<ButtonHTMLAttributes<HTMLButtonElement>, "role" | "aria-selected"> & {
    selected: boolean;
    count?: number;
    children: ReactNode;
    ref?: Ref<HTMLButtonElement>;
}) {
    return (
        <button
            {...rest}
            ref={ref}
            type={type ?? "button"}
            role="tab"
            aria-selected={selected}
            tabIndex={selected ? 0 : -1}
            className={classes("bd-chip", "bd-choice", selected && "is-selected", className)}
        >
            {selected && <Icon name="check" size={16} strokeWidth={2.2} />}
            {children}
            {count !== undefined && <span className="bd-choice__count">{count}</span>}
        </button>
    );
}
