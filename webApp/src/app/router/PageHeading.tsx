// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type HTMLAttributes, useEffect, useRef } from "react";
import { useEntryKey, useRouter } from "./RouterContext";

export interface PageHeadingProps extends HTMLAttributes<HTMLHeadingElement> {
    /**
     * The step the page shows, for a page whose steps replace each other in place, such as sign-in. When it changes,
     * the heading takes focus, so the new step is where keyboard and screen reader users are.
     */
    focusKey?: string;
}

/**
 * The page's one h1. After a navigation it takes focus, so keyboard and screen reader users start at the new page's
 * title. A page that shows its heading only once its data arrives takes focus then.
 */
export function PageHeading({ className, children, focusKey, ...rest }: PageHeadingProps) {
    const router = useRouter();
    const key = useEntryKey();
    const heading = useRef<HTMLHeadingElement>(null);
    const shownStep = useRef(focusKey);
    useEffect(() => {
        if (heading.current && router.takeFocus(key)) heading.current.focus({ preventScroll: true });
    }, [router, key]);
    useEffect(() => {
        if (shownStep.current === focusKey) return;
        shownStep.current = focusKey;
        heading.current?.focus({ preventScroll: true });
    }, [focusKey]);
    return (
        <h1
            {...rest}
            ref={heading}
            tabIndex={-1}
            className={className ? `bd-page-heading ${className}` : "bd-page-heading"}
        >
            {children}
        </h1>
    );
}
