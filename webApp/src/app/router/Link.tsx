// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { AnchorHTMLAttributes, MouseEvent, Ref } from "react";
import { useRouter } from "./RouterContext";

export interface LinkProps extends Omit<AnchorHTMLAttributes<HTMLAnchorElement>, "href"> {
    /** An app path from Kotlin, such as `routes.game(id)` or a card's `path`. */
    to: string;
    /** Replaces the current history entry instead of adding one. */
    replace?: boolean;
    /** For another tab of the open page: the scroll and the focus stay where they are. */
    keepPlace?: boolean;
    ref?: Ref<HTMLAnchorElement>;
}

/**
 * A real link to an app page. A plain click opens the page in place. Clicks with Ctrl, Meta, Shift, or Alt, other
 * buttons, and links with a target stay with the browser, so new tabs, windows, and downloads work as for any link.
 */
export function Link({ to, replace = false, keepPlace = false, onClick, ref, ...rest }: LinkProps) {
    const router = useRouter();
    const handleClick = (event: MouseEvent<HTMLAnchorElement>) => {
        onClick?.(event);
        if (event.defaultPrevented || !isPlainClick(event)) return;
        if (rest.target && rest.target !== "_self") return;
        if (rest.download !== undefined) return;
        event.preventDefault();
        router.navigate(to, { replace, keepPlace });
    };
    return <a {...rest} ref={ref} href={router.href(to)} onClick={handleClick} />;
}

export function isPlainClick(event: MouseEvent): boolean {
    return event.button === 0 && !event.metaKey && !event.ctrlKey && !event.shiftKey && !event.altKey;
}
