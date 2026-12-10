// SPDX-License-Identifier: MPL-2.0

import type { ButtonHTMLAttributes, ReactNode, Ref } from "react";
import { Link, type LinkProps } from "../../router/Link";
import { classes } from "./classes";
import { Icon, type IconName } from "./Icon";
import { Loader } from "./Loader";

/**
 * The button family. `primary` is the one action a screen is for and the only control with the trail. `secondary` is
 * a filled control. `ghost` is bare until hovered, for icon buttons in chrome. `outline` is for external links in
 * rows of links. `text` is a quiet inline action, such as See all.
 */
export type ButtonVariant = "primary" | "secondary" | "ghost" | "outline" | "text";

interface Look {
    variant?: ButtonVariant;
    /** Larger on phones, as the design's 52 px primary button. */
    size?: "md" | "lg";
    icon?: IconName;
    /** An icon after the label, such as the chevron of See all. */
    trailingIcon?: IconName;
    /** Stretches across its container. */
    block?: boolean;
}

function lookClass({ variant = "secondary", size = "md", block }: Look, extra?: string): string {
    return classes(
        "bd-button",
        `bd-button--${variant}`,
        size === "lg" && "bd-button--lg",
        block && "bd-button--block",
        extra,
    );
}

function Content({ icon, trailingIcon, children }: { icon?: IconName; trailingIcon?: IconName; children: ReactNode }) {
    return (
        <>
            {icon && <Icon name={icon} size={18} strokeWidth={1.8} />}
            <span className="bd-button__label">{children}</span>
            {trailingIcon && <Icon className="bd-button__trailing" name={trailingIcon} size={16} strokeWidth={2} />}
        </>
    );
}

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement>, Look {
    /** Waiting for its action: the button shows the loader, stays in place, and ignores presses. */
    busy?: boolean;
    ref?: Ref<HTMLButtonElement>;
}

export function Button({
    variant,
    size,
    icon,
    trailingIcon,
    block,
    busy,
    className,
    children,
    type,
    ref,
    ...rest
}: ButtonProps) {
    const look: Look = { variant: variant ?? "secondary", size: size ?? "md", block: block ?? false };
    return (
        <button
            {...rest}
            ref={ref}
            type={type ?? "button"}
            className={lookClass(look, classes(busy && "is-busy", className))}
            aria-busy={busy || undefined}
            aria-disabled={busy || undefined}
            onClick={busy ? undefined : rest.onClick}
        >
            {busy && <Loader small />}
            <Content {...(icon ? { icon } : {})} {...(trailingIcon ? { trailingIcon } : {})}>
                {children}
            </Content>
        </button>
    );
}

export interface ButtonLinkProps extends LinkProps, Look {}

/** A link to an app page that looks like a button, such as "Explore games" or "Sign in". */
export function ButtonLink({
    variant,
    size,
    icon,
    trailingIcon,
    block,
    className,
    children,
    ...rest
}: ButtonLinkProps) {
    const look: Look = { variant: variant ?? "secondary", size: size ?? "md", block: block ?? false };
    return (
        <Link {...rest} className={lookClass(look, className)}>
            <Content {...(icon ? { icon } : {})} {...(trailingIcon ? { trailingIcon } : {})}>
                {children}
            </Content>
        </Link>
    );
}

export interface IconButtonProps extends Omit<ButtonHTMLAttributes<HTMLButtonElement>, "aria-label"> {
    icon: IconName;
    /** The button's name for screen readers and its tooltip. */
    label: string;
    /** "filled" sits on the control fill, as the avatar does. */
    tone?: "bare" | "filled";
    iconSize?: number;
    ref?: Ref<HTMLButtonElement>;
}

/** A round button with only an icon. Bare at rest so chrome stays quiet. */
export function IconButton({
    icon,
    label,
    tone = "bare",
    iconSize = 20,
    className,
    type,
    ref,
    ...rest
}: IconButtonProps) {
    return (
        <button
            {...rest}
            ref={ref}
            type={type ?? "button"}
            aria-label={label}
            className={classes("bd-icon-button", tone === "filled" && "bd-icon-button--filled", className)}
        >
            <Icon name={icon} size={iconSize} />
        </button>
    );
}
