// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { AnchorHTMLAttributes, ButtonHTMLAttributes, ReactNode } from "react";
import { Link, type LinkProps } from "../../router/Link";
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

/**
 * A link to an app page in the quiet text style of the footer. With [chevron] it ends in a chevron that nudges on
 * hover, as "See all" does.
 */
export function TextLink({ chevron = false, className, children, ...rest }: LinkProps & { chevron?: boolean }) {
    return (
        <Link {...rest} className={classes("bd-text-link", chevron && "bd-text-link--right", className)}>
            {children}
            {chevron && <Icon name="chevronRight" size={16} strokeWidth={2} />}
        </Link>
    );
}

/** A button in the text style of [TextLink], for an action that sits among links, such as the header's Close. */
export function TextButton({ className, type, ...rest }: ButtonHTMLAttributes<HTMLButtonElement>) {
    return <button {...rest} type={type ?? "button"} className={classes("bd-text-link", className)} />;
}
