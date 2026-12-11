// SPDX-License-Identifier: MPL-2.0

import type { ReactNode } from "react";
import { useApp } from "../../bridge/AppContext";
import { isPlainClick, Link } from "../../router/Link";
import { PageHeading } from "../../router/PageHeading";
import { useLocation } from "../../router/RouterContext";
import { strings } from "../../strings";
import { AvatarFace } from "../shell/AvatarFace";
import { Mark } from "../shell/Logo";
import { useToast } from "../shell/Toast";
import { DESKTOP_QUERY, useMediaQuery } from "../shell/useMediaQuery";
import { Breadcrumb } from "../ui/Breadcrumb";
import { Button } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon, type IconName } from "../ui/Icon";

/** Whether the phone layout shows: below 768 px at the default text size, as the shell decides. */
export function usePhoneLayout(): boolean {
    return !useMediaQuery(DESKTOP_QUERY);
}

/** The phone's link to the Profile page, as the round avatar in the top bars. */
export function AvatarLink() {
    const app = useApp();
    return (
        <Link to={app.routes.profile()} className="bd-avatar" aria-label={strings.profile}>
            <AvatarFace />
        </Link>
    );
}

/**
 * Back to the page this one was opened from. With an earlier page in this tab it goes back in history, so that page
 * returns as it was; otherwise it opens Home.
 */
export function BackLink() {
    const app = useApp();
    const { from } = useLocation();
    return (
        <Link
            to={from ?? app.routes.home()}
            className="bd-round-button bd-round-button--filled"
            aria-label={strings.back}
            onClick={(event) => {
                if (from === null || !isPlainClick(event)) return;
                event.preventDefault();
                window.history.back();
            }}
        >
            <Icon name="chevronLeft" size={20} strokeWidth={2} />
        </Link>
    );
}

/** The phone top bar of a page below Home: Back, the page's h1, and an action such as Share. */
export function BackBar({ title, action }: { title: string; action?: ReactNode }) {
    return (
        <div className="bd-page-bar">
            <BackLink />
            <PageHeading className="bd-page-bar__title">{title}</PageHeading>
            {action}
        </div>
    );
}

/** The phone top bar of a main tab: its h1 in large type, its actions, and Profile. */
export function TabBar({ title, actions }: { title: string; actions?: ReactNode }) {
    return (
        <div className="bd-page-bar bd-page-bar--tab">
            <PageHeading className="bd-page-bar__title bd-page-bar__title--large">{title}</PageHeading>
            {actions}
            <AvatarLink />
        </div>
    );
}

/** The phone top bar of the error and not-found pages: the mark to Home and Profile. */
export function BrandBar() {
    const app = useApp();
    return (
        <div className="bd-page-bar">
            <Link to={app.routes.home()} className="bd-mobile-header__logo" aria-label={strings.homeLink}>
                <Mark />
            </Link>
            <span className="bd-header__spacer" />
            <AvatarLink />
        </div>
    );
}

/** A desktop page's title row: the h1, a quiet note after it, and an action at the end, with an optional trail. */
export function PageTitleRow({
    title,
    note,
    noteLive = false,
    action,
    crumbs,
}: {
    title: string;
    note?: ReactNode;
    noteLive?: boolean;
    action?: ReactNode;
    crumbs?: Array<{ label: string; to?: string }>;
}) {
    return (
        <div className="bd-title-block">
            {crumbs && <Breadcrumb items={crumbs} />}
            <div className="bd-title-row">
                <div className="bd-title-row__main">
                    <PageHeading className="bd-title">{title}</PageHeading>
                    {note !== undefined && (
                        <span className="bd-title-row__note" role={noteLive ? "status" : undefined}>
                            {note}
                        </span>
                    )}
                </div>
                {action}
            </div>
        </div>
    );
}

/** A quiet line with a clock, such as "This page is coming soon". */
export function SoonNote({ children }: { children: ReactNode }) {
    return (
        <span className="bd-soon-note">
            <Icon name="clock" size={15} strokeWidth={1.8} />
            {children}
        </span>
    );
}

/** The outlined "Coming soon" pill. */
export function SoonTag({ children = strings.soon.comingSoon }: { children?: ReactNode }) {
    return <span className="bd-tag bd-tag--sm">{children}</span>;
}

/**
 * A control for a feature that is not built yet: enabled, so it can be found, and it says so in a toast when used.
 * Round controls show only an icon and carry the note as their name.
 */
export function SoonButton({
    icon,
    label,
    note,
    round = false,
    tone = "filled",
    trailingIcon,
}: {
    icon?: IconName;
    label: string;
    note: string;
    round?: boolean;
    tone?: "filled" | "bare";
    trailingIcon?: IconName;
}) {
    const toast = useToast();
    if (round) {
        return (
            <button
                type="button"
                className={classes("bd-round-button", tone === "filled" && "bd-round-button--filled")}
                aria-label={note}
                onClick={() => toast(note)}
            >
                {icon && <Icon name={icon} size={19} strokeWidth={1.9} />}
            </button>
        );
    }
    return (
        <Button
            variant="secondary"
            {...(icon ? { icon } : {})}
            {...(trailingIcon ? { trailingIcon } : {})}
            onClick={() => toast(note)}
        >
            {label}
        </Button>
    );
}
