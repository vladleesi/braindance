// SPDX-License-Identifier: MPL-2.0

import markOnInk from "../../../../../docs/branding/logo/svg/mark-echo-on-ink.svg";
import wordmarkOnInk from "../../../../../docs/branding/logo/svg/wordmark-echo-on-ink.svg";
import wordmarkInk from "../../../../../docs/branding/logo/svg/wordmark-ink.svg";
import { useLightTheme } from "./Theme";

/** The wordmark from the brand kit: with its trail on Ink in the dark theme, in ink without it in the light theme. */
export function Wordmark({ alt = "" }: { alt?: string }) {
    const light = useLightTheme();
    return <img className="bd-wordmark" src={light ? wordmarkInk : wordmarkOnInk} alt={alt} width={147} height={28} />;
}

/**
 * The desktop header's logo: the wordmark, or the mark from 768 to 1024 px, where the header keeps every part by
 * tightening. The browser loads only the one it shows.
 */
export function HeaderLogo() {
    const light = useLightTheme();
    return (
        <picture>
            <source media="(max-width: 63.99em)" srcSet={markOnInk} width={36} height={36} />
            <img className="bd-wordmark" src={light ? wordmarkInk : wordmarkOnInk} alt="" width={147} height={28} />
        </picture>
    );
}

/** The "bd" mark on its Ink tile, for the phone header. */
export function Mark({ alt = "" }: { alt?: string }) {
    return <img className="bd-mark" src={markOnInk} alt={alt} width={36} height={36} />;
}
