// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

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
import { Button, IconButton, IconButtonLink } from "../ui/Button";
import { classes } from "../ui/classes";
import type { IconName } from "../ui/Icon";
import { RunningHead, type WayBackLevel } from "../ui/RunningHead";
import { Tag } from "../ui/Tag";

/** Whether the phone layout shows: below 600 px at the default text size, as the shell decides. */
export function usePhoneLayout(): boolean {
    return !useMediaQuery(DESKTOP_QUERY);
}

/** The phone's link to Settings, as the round avatar in the top bars. */
export function AvatarLink() {
    const app = useApp();
    return (
        <Link to={app.routes.settings()} className="bd-avatar" aria-label={strings.settings}>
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
        <IconButtonLink
            to={from ?? app.routes.home()}
            icon="chevronLeft"
            label={strings.back}
            tone="filled"
            iconStrokeWidth={2}
            onClick={(event) => {
                if (from === null || !isPlainClick(event)) return;
                event.preventDefault();
                window.history.back();
            }}
        />
    );
}

/**
 * The phone top bar of a page below Home: Back, the page's h1, and an action such as Share. A [name] is what someone
 * wrote, such as a list's, which stops at two lines. A fixed title shows whole. With [heading] false the title is
 * plain text, for a page whose hero holds the one h1.
 */
export function BackBar({
    title,
    action,
    name = false,
    heading = true,
}: {
    title: string;
    action?: ReactNode;
    name?: boolean;
    heading?: boolean;
}) {
    const Title = heading ? PageHeading : "span";
    return (
        <div className="bd-page-bar">
            <BackLink />
            <Title className={classes("bd-page-bar__title", name && "bd-page-bar__title--name")}>{title}</Title>
            {action}
        </div>
    );
}

/**
 * The head of a main tab: the running head, then the h1 with its [tag]. Every tab uses it, so the words stay where they
 * are when the tab changes, whatever stands beside them. A phone shows the 64px bar with [phoneActions] and Settings.
 * From 600px the [tools] end the title's row, or follow the title with [toolsFollow].
 *
 * It is one element at every width, so the running head's [headActions] keep their place and focus.
 */
export function TabHead({
    title,
    tag,
    kicker,
    kickerChanges = false,
    headActions,
    tools,
    toolsFollow = false,
    phoneActions,
}: {
    title: string;
    tag?: ReactNode;
    kicker: string;
    /** Makes the kicker a live region, for a page whose buttons change it. */
    kickerChanges?: boolean;
    headActions?: ReactNode;
    tools?: ReactNode;
    toolsFollow?: boolean;
    phoneActions?: ReactNode;
}) {
    const phone = usePhoneLayout();
    const main = (
        <div className="bd-tab-head__main">
            <PageHeading className={phone ? "bd-page-bar__title bd-page-bar__title--large" : "bd-title"}>
                {title}
            </PageHeading>
            {tag}
        </div>
    );
    return (
        <div className={phone ? "bd-tab-head" : "bd-title-block"}>
            <RunningHead
                kicker={kicker}
                live={kickerChanges}
                {...(headActions === undefined ? {} : { actions: headActions })}
            />
            {phone ? (
                <div className="bd-page-bar bd-page-bar--tab">
                    {main}
                    {phoneActions}
                    <AvatarLink />
                </div>
            ) : (
                <div className={classes("bd-title-row", toolsFollow && "bd-title-row--follow")}>
                    {main}
                    {tools}
                </div>
            )}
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

/**
 * A desktop page's title row: the h1, a quiet note after it, and an action at the end, under a running head when the
 * page has a [kicker] or a [trail]. [children] are rows under the title row, 24px below it.
 */
export function PageTitleRow({
    title,
    note,
    noteLive = false,
    action,
    kicker,
    trail,
    children,
}: {
    title: string;
    note?: ReactNode;
    noteLive?: boolean;
    action?: ReactNode;
    kicker?: string;
    trail?: WayBackLevel[];
    children?: ReactNode;
}) {
    return (
        <div className="bd-title-block">
            {(kicker !== undefined || trail) && (
                <RunningHead {...(kicker === undefined ? {} : { kicker })} {...(trail ? { trail } : {})} />
            )}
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
            {children}
        </div>
    );
}

/**
 * What a phone shows under the back bar of a page that has no hero: the way back as a running head, 8px below the bar,
 * and the page's count or note 10px under it.
 */
export function PhoneHead({ trail, children }: { trail: WayBackLevel[]; children?: ReactNode }) {
    return (
        <div className="bd-phone-head">
            <RunningHead trail={trail} />
            {children}
        </div>
    );
}

/** The outlined "Coming soon" tag. */
export function SoonTag({ children = strings.soon.comingSoon }: { children?: ReactNode }) {
    return <Tag>{children}</Tag>;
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
    describedBy,
}: {
    icon?: IconName;
    label: string;
    note: string;
    round?: boolean;
    tone?: "filled" | "bare";
    trailingIcon?: IconName;
    /** The id of a visible note that says what the control is, such as Discover's "Filters coming soon" tag. */
    describedBy?: string;
}) {
    const toast = useToast();
    if (round && icon) {
        return (
            <IconButton
                icon={icon}
                label={note}
                tone={tone}
                iconSize={19}
                iconStrokeWidth={1.9}
                onClick={() => toast(note)}
            />
        );
    }
    return (
        <Button
            variant="secondary"
            {...(icon ? { icon } : {})}
            {...(trailingIcon ? { trailingIcon } : {})}
            {...(describedBy ? { "aria-describedby": describedBy } : {})}
            onClick={() => toast(note)}
        >
            {label}
        </Button>
    );
}
