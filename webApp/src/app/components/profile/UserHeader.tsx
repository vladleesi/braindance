// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { UserPart, type UserView } from "braindance";
import { type ReactNode, useCallback, useId, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { Link } from "../../router/Link";
import { PageHeading } from "../../router/PageHeading";
import { BackLink, usePhoneLayout } from "../browse/PageParts";
import { ShareButton } from "../browse/ShareButton";
import { ButtonLink, IconButton, IconButtonLink } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { InitialAvatar } from "../ui/InitialAvatar";
import { RunningHead } from "../ui/RunningHead";
import { Tag } from "../ui/Tag";
import { useDismiss } from "../ui/useDismiss";
import "./profile.css";
import { userStrings } from "./userStrings";

/** The profile's picture: the initial of its name, as no photo can be uploaded yet. */
function Avatar({ name }: { name: string }) {
    return <InitialAvatar name={name} className="bd-user__avatar" iconSize={40} />;
}

/** More, on someone else's profile: Report, which opens an email to support with the profile's link in it. */
function MoreMenu({ name, link }: { name: string; link: string | null }) {
    const [open, setOpen] = useState(false);
    const button = useRef<HTMLButtonElement>(null);
    const panel = useRef<HTMLDivElement>(null);
    const panelId = useId();
    const close = useCallback(() => setOpen(false), []);
    const app = useApp();
    useDismiss(open, close, button, panel);
    const subject = encodeURIComponent(userStrings.reportSubject);
    const body = encodeURIComponent(userStrings.reportBody(link ?? ""));
    return (
        <div className="bd-share">
            <IconButton
                ref={button}
                icon="more"
                label={userStrings.moreLabel(name)}
                tone="filled"
                aria-haspopup="menu"
                aria-expanded={open}
                aria-controls={panelId}
                iconSize={18}
                iconStrokeWidth={3}
                onClick={() => setOpen((was) => !was)}
            />
            <div ref={panel} id={panelId} className="bd-menu bd-share__menu" hidden={!open}>
                {open && (
                    <a
                        className="bd-row"
                        href={`${app.links.supportMail}?subject=${subject}&body=${body}`}
                        onClick={close}
                    >
                        <Icon name="mail" size={18} />
                        <span className="bd-row__label">{userStrings.report}</span>
                    </a>
                )}
            </div>
        </div>
    );
}

/**
 * The top of a profile: the running head, the picture, the name as the page's h1, the username and when they joined,
 * the bio, and the actions. On a phone the actions sit in a bar with Back above it, as WebMUser draws it, and the
 * running head follows the bar.
 */
export function UserHeader({ view }: { view: UserView }) {
    const app = useApp();
    const phone = usePhoneLayout();
    const name = view.name ?? view.handle;
    const link = view.shareUrl ?? null;
    const editTo = app.routes.settingsPart("Profile");
    const edit = view.isOwn && (
        <ButtonLink to={editTo} variant="secondary" icon="edit">
            {userStrings.editProfile}
        </ButtonLink>
    );
    // On a phone it is a round pencil in the toolbar before Share, as WebMUser draws it for the owner.
    const editRound = view.isOwn && (
        <IconButtonLink
            to={editTo}
            icon="edit"
            label={userStrings.editProfile}
            tone="filled"
            iconSize={19}
            iconStrokeWidth={1.9}
        />
    );
    // On a phone the toolbar's Share is the only one, so on a list's page it shares the list, by the list's name
    // (D22a).
    const sharesList = phone && view.listName;
    const share = link && (
        <ShareButton
            url={link}
            title={sharesList || name}
            {...(sharesList ? {} : { label: userStrings.shareLabel(name) })}
        />
    );
    const head = view.isOwn
        ? view.phase.name === "OwnPrivate"
            ? userStrings.heads.ownPrivate
            : userStrings.heads.own
        : userStrings.heads.other;
    const actions = phone ? (
        <>
            {editRound}
            {share}
            {!view.isOwn && <MoreMenu name={name} link={link} />}
        </>
    ) : (
        <>
            {edit}
            {share}
            {!view.isOwn && <MoreMenu name={name} link={link} />}
        </>
    );
    return (
        <header className="bd-user__header">
            {phone && (
                <div className="bd-user__bar">
                    <BackLink />
                    <span className="bd-user__bar-actions">{actions}</span>
                </div>
            )}
            <RunningHead kicker={head} />
            <div className="bd-user__identity">
                <Avatar name={name} />
                <div className="bd-user__who">
                    <div className="bd-user__name-row">
                        <PageHeading className="bd-user__name">{name}</PageHeading>
                        {view.isOwn && (
                            <Tag>
                                {view.phase.name === "OwnPrivate"
                                    ? userStrings.ownerTags.private
                                    : userStrings.ownerTags.public}
                            </Tag>
                        )}
                    </div>
                    <p className="bd-user__meta">
                        {`@${view.handle}`}
                        {view.joinedText && ` · ${userStrings.joined(view.joinedText)}`}
                    </p>
                    {!phone && view.bio && <p className="bd-user__bio">{view.bio}</p>}
                </div>
                {!phone && <div className="bd-user__actions">{actions}</div>}
            </div>
            {phone && view.bio && <p className="bd-user__bio">{view.bio}</p>}
        </header>
    );
}

/** The profile's tabs, each a link with its count. The current one is filled and carries a check. */
export function UserTabs({ view, current, handle }: { view: UserView; current: UserPart; handle: string }) {
    const app = useApp();
    const track = useRef<HTMLDivElement>(null);
    const tab = (part: UserPart, label: string, count: string | null | undefined): ReactNode => {
        const isCurrent = part.name === current.name;
        return (
            <Link
                key={part.name}
                to={app.routes.userPart(handle, part)}
                keepPlace
                className={classes("bd-user__tab-link", isCurrent && "is-current")}
                aria-current={isCurrent ? "page" : undefined}
                {...(count != null ? { "aria-label": userStrings.tabName(label, count) } : {})}
            >
                {isCurrent && <Icon name="check" size={16} strokeWidth={2.2} />}
                {label}
                {count != null && <span className="bd-numeral bd-user__tab-count">{count}</span>}
            </Link>
        );
    };
    const tabs = userStrings.tabs;
    return (
        <nav className="bd-user__tabs" aria-label={userStrings.tabsNav}>
            <div ref={track} className="bd-user__tabs-track bd-edge-scroll">
                <div className="bd-user__tabs-set">
                    {tab(UserPart.Overview, tabs.Overview, null)}
                    {view.gamesCountText != null && tab(UserPart.Games, tabs.Games, view.gamesCountText)}
                    {view.wishlistCountText != null && tab(UserPart.Wishlist, tabs.Wishlist, view.wishlistCountText)}
                    {tab(UserPart.Lists, tabs.Lists, view.listsCountText)}
                </div>
            </div>
        </nav>
    );
}
