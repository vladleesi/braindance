// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ButtonHTMLAttributes, Ref } from "react";
import { classes } from "./classes";
import "./formControls.css";

export interface SwitchProps
    extends Omit<ButtonHTMLAttributes<HTMLButtonElement>, "role" | "aria-checked" | "type" | "onChange" | "children"> {
    checked: boolean;
    /** The new state the press asks for. The switch does not flip itself: [checked] is the caller's truth. */
    onChange: (checked: boolean) => void;
    /** What the switch turns on or off. A switch always needs a name, since it has no visible text of its own. */
    "aria-label": string;
    ref?: Ref<HTMLButtonElement>;
}

/**
 * A 52 by 32 switch for a setting that applies at once. On is the inverse fill with the thumb at the end, off is the
 * control fill with the thumb at the start, and the two differ in position as well as colour. Its press area is 52 by
 * 44. The caller owns the state, so a switch whose save fails simply goes back.
 */
export function Switch({ checked, onChange, className, ref, ...rest }: SwitchProps) {
    return (
        <button
            {...rest}
            ref={ref}
            type="button"
            role="switch"
            aria-checked={checked}
            className={classes("bd-switch", checked && "is-on", className)}
            onClick={() => onChange(!checked)}
        >
            <span className="bd-switch__thumb" aria-hidden="true" />
        </button>
    );
}
