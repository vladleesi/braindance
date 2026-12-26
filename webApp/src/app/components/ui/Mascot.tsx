// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import errorDark from "../../../../../docs/branding/mascot/svg/error-dark.svg";
import errorLight from "../../../../../docs/branding/mascot/svg/error-light.svg";
import stillDark from "../../../../../docs/branding/mascot/svg/still-dark.svg";
import stillLight from "../../../../../docs/branding/mascot/svg/still-light.svg";
import { useLightTheme } from "../shell/Theme";
import { classes } from "./classes";

/** The poses BD has in the app: the error pose with its last frame held, and standing still. */
export type MascotPose = "error" | "still";

const files = {
    error: { dark: errorDark, light: errorLight },
    still: { dark: stillDark, light: stillLight },
} as const;

/**
 * BD, the mascot, as the Mascot board draws it, in a [pose] at [size] pixels square. The pictures are files, so the
 * page draws nothing itself. The two themes differ only in the ground shadow, and the page's theme picks the file, as
 * the wordmark does. BD shows where something is missing, waiting or new, and never twice on a screen. The place's CSS
 * can change the size, and the attributes give the box before the file loads.
 */
export function Mascot({
    pose = "error",
    size = 160,
    className,
}: {
    pose?: MascotPose;
    size?: number;
    className?: string;
}) {
    const light = useLightTheme();
    return (
        <img
            className={classes("bd-mascot", className)}
            src={files[pose][light ? "light" : "dark"]}
            alt=""
            width={size}
            height={size}
        />
    );
}
