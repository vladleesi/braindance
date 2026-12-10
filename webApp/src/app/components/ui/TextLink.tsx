// SPDX-License-Identifier: MPL-2.0

import type { AnchorHTMLAttributes, ReactNode } from "react";
import { strings } from "../../strings";
import { classes } from "./classes";
import { Icon } from "./Icon";

/**
 * A link that leaves the app, with an arrow. [href] must come from Kotlin, which allows only safe addresses. Pages
 * open in a new tab without access to this one; the support address opens the mail app in place.
 */
export function ExternalLink({
    href,
    children,
    className,
    arrow = true,
    ...rest
}: Omit<AnchorHTMLAttributes<HTMLAnchorElement>, "target" | "rel"> & {
    href: string;
    children: ReactNode;
    arrow?: boolean;
}) {
    const mail = href.startsWith("mailto:");
    return (
        <a
            {...rest}
            href={href}
            className={className}
            {...(mail ? {} : { target: "_blank", rel: "noopener noreferrer" })}
        >
            {children}
            {!mail && <span className="bd-visually-hidden"> ({strings.opensInNewTab})</span>}
            {arrow && <Icon className="bd-arrow" name="external" size={13} strokeWidth={2} />}
        </a>
    );
}

/** An external link in the quiet text style of the footer and credits. */
export function ExternalTextLink(props: { href: string; children: ReactNode; arrow?: boolean; className?: string }) {
    return <ExternalLink {...props} className={classes("bd-text-link", props.className)} />;
}

/** An external link as an outlined pill, as in About and Community. */
export function OutlineLink({ href, children }: { href: string; children: ReactNode }) {
    return (
        <ExternalLink href={href} className="bd-button bd-button--outline" arrow={false}>
            {children}
        </ExternalLink>
    );
}
