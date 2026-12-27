// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { AnchorHTMLAttributes, ButtonHTMLAttributes, ReactNode, Ref } from "react";
import { Link, type LinkProps } from "../../router/Link";
import { classes } from "./classes";
import { Icon, type IconName } from "./Icon";
import { Loader } from "./Loader";
import { ExternalLink } from "./TextLink";

/**
 * The button family. `primary` is the one action a screen is for and the only control with the trail. `secondary` is
 * a filled control. `ink` keeps Ink's colours in both themes, for the quiet action beside the hero's primary one.
 * `ghost` is bare until hovered. `outline` is for external links in rows of links. `text` is a quiet inline action,
 * such as See all. `danger` is for what cannot be undone, once per view, and never with the trail. `inverse` has the
 * primary's fill without the trail, for a choice already made that opens again, such as a game's status in the
 * collection.
 */
export type ButtonVariant = "primary" | "inverse" | "secondary" | "ink" | "ghost" | "outline" | "text" | "danger";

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

export interface ExternalButtonLinkProps extends Omit<AnchorHTMLAttributes<HTMLAnchorElement>, "target" | "rel">, Look {
    /** From Kotlin, which allows only safe addresses. */
    href: string;
    children: ReactNode;
}

/**
 * A link that leaves the app and looks like a button, such as "Get giveaway" or "Watch". It opens in a new tab, as
 * every [ExternalLink] does; give it the `external` trailing icon to show that.
 */
export function ExternalButtonLink({
    variant,
    size,
    icon,
    trailingIcon,
    block,
    className,
    children,
    ...rest
}: ExternalButtonLinkProps) {
    const look: Look = { variant: variant ?? "secondary", size: size ?? "md", block: block ?? false };
    return (
        <ExternalLink {...rest} className={lookClass(look, className)} arrow={false}>
            <Content {...(icon ? { icon } : {})} {...(trailingIcon ? { trailingIcon } : {})}>
                {children}
            </Content>
        </ExternalLink>
    );
}

interface IconLook {
    icon: IconName;
    /** "filled" sits on the control fill, as the avatar and Back do. */
    tone?: "bare" | "filled";
    /** "sm" is 32 px, as a row's Previous and Next. */
    size?: "md" | "sm";
    iconSize?: number;
    iconStrokeWidth?: number;
}

function iconLookClass({ tone = "bare", size = "md" }: IconLook, extra?: string): string {
    return classes(
        "bd-icon-button",
        tone === "filled" && "bd-icon-button--filled",
        size === "sm" && "bd-icon-button--sm",
        extra,
    );
}

function IconLookIcon({ icon, iconSize = 20, iconStrokeWidth }: IconLook) {
    return (
        <Icon
            name={icon}
            size={iconSize}
            {...(iconStrokeWidth === undefined ? {} : { strokeWidth: iconStrokeWidth })}
        />
    );
}

export interface IconButtonProps extends Omit<ButtonHTMLAttributes<HTMLButtonElement>, "aria-label">, IconLook {
    /** The button's name for screen readers and its tooltip. */
    label: string;
    ref?: Ref<HTMLButtonElement>;
}

/** A round button with only an icon. Bare at rest so chrome stays quiet. */
export function IconButton({
    icon,
    label,
    tone,
    size,
    iconSize,
    iconStrokeWidth,
    className,
    type,
    ref,
    ...rest
}: IconButtonProps) {
    const look: IconLook = { icon, tone: tone ?? "bare", size: size ?? "md" };
    return (
        <button
            {...rest}
            ref={ref}
            type={type ?? "button"}
            aria-label={label}
            className={iconLookClass(look, className)}
        >
            <IconLookIcon
                icon={icon}
                {...(iconSize === undefined ? {} : { iconSize })}
                {...(iconStrokeWidth === undefined ? {} : { iconStrokeWidth })}
            />
        </button>
    );
}

export interface IconButtonLinkProps extends Omit<LinkProps, "aria-label" | "children">, IconLook {
    /** The link's name for screen readers. */
    label: string;
}

/** A link to an app page drawn as an [IconButton], such as Back. */
export function IconButtonLink({
    icon,
    label,
    tone,
    size,
    iconSize,
    iconStrokeWidth,
    className,
    ...rest
}: IconButtonLinkProps) {
    const look: IconLook = { icon, tone: tone ?? "bare", size: size ?? "md" };
    return (
        <Link {...rest} aria-label={label} className={iconLookClass(look, className)}>
            <IconLookIcon
                icon={icon}
                {...(iconSize === undefined ? {} : { iconSize })}
                {...(iconStrokeWidth === undefined ? {} : { iconStrokeWidth })}
            />
        </Link>
    );
}
