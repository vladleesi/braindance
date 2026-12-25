// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import markOnInk from "../../../../../docs/branding/logo/svg/mark-echo-on-ink.svg";
import wordmarkEcho from "../../../../../docs/branding/logo/svg/wordmark-echo.svg";
import wordmarkInk from "../../../../../docs/branding/logo/svg/wordmark-ink.svg";
import { classes } from "../ui/classes";
import { useLightTheme } from "./Theme";

/**
 * The wordmark from the brand kit, as the landing site shows it: white with its trail in the dark theme, in ink without
 * it in the light theme. Both files place the letters identically, so the two themes put them on the same pixels. The
 * box is cropped to the letters, and each place sets its width in CSS.
 */
export function Wordmark({ alt = "", className }: { alt?: string; className?: string }) {
    const light = useLightTheme();
    return (
        <span className={classes("bd-wordmark", className)}>
            <picture>
                <ForcedColorsWordmarks />
                <img src={light ? wordmarkInk : wordmarkEcho} alt={alt} width={2480} height={720} />
            </picture>
        </span>
    );
}

/**
 * Forced colours paint the page in the system's palette but leave images alone, so there the wordmark follows that
 * palette's scheme instead of the chosen theme: ink on a light palette, white on a dark one.
 */
function ForcedColorsWordmarks() {
    return (
        <>
            <source
                media="(forced-colors: active) and (prefers-color-scheme: dark)"
                srcSet={wordmarkEcho}
                width={2480}
                height={720}
            />
            <source media="(forced-colors: active)" srcSet={wordmarkInk} width={2480} height={720} />
        </>
    );
}

/**
 * The desktop header's logo: the wordmark, or the mark from 768 to 1024 px, where the header keeps every part by
 * tightening. The browser loads only the one it shows.
 */
export function HeaderLogo() {
    const light = useLightTheme();
    return (
        <span className="bd-wordmark bd-wordmark--header">
            <picture>
                <source media="(max-width: 63.99em)" srcSet={markOnInk} width={36} height={36} />
                <ForcedColorsWordmarks />
                <img src={light ? wordmarkInk : wordmarkEcho} alt="" width={2480} height={720} />
            </picture>
        </span>
    );
}

/** The "bd" mark on its Ink tile, for the phone header. */
export function Mark({ alt = "" }: { alt?: string }) {
    return <img className="bd-mark" src={markOnInk} alt={alt} width={36} height={36} />;
}
