// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { initialOf } from "../shell/initialOf";
import { classes } from "./classes";
import { Icon } from "./Icon";

/**
 * A round picture made of the first letter of [name], or the user icon when there is none. No photo can be uploaded
 * yet, so every account's picture is this. It is decorative: whatever holds it carries the name. The size and the type
 * come from [className], where each place sets its own, so this holds only what every initial picture shares.
 */
export function InitialAvatar({
    name,
    className,
    iconSize = 24,
}: {
    name: string | null | undefined;
    className?: string;
    /** The user icon's size, for a name that has no letter to show. */
    iconSize?: number;
}) {
    return (
        <span className={classes("bd-initial-avatar", className)} aria-hidden="true">
            {initialOf(name) ?? (
                <Icon className="bd-initial-avatar__icon" name="user" size={iconSize} strokeWidth={1.6} />
            )}
        </span>
    );
}
