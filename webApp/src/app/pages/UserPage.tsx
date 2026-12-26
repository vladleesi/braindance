// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { UserPart, type UserView } from "braindance";
import { useLayoutEffect } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { GamesTab, ListsTab, OverviewBody, WishlistTab } from "../components/profile/UserBody";
import { UserHeader, UserTabs } from "../components/profile/UserHeader";
import { UserListPage, UserListSkeleton } from "../components/profile/UserListPage";
import { userStrings } from "../components/profile/userStrings";
import { ButtonLink } from "../components/ui/Button";
import { Icon } from "../components/ui/Icon";
import { FailedSection } from "../components/ui/SectionNotice";
import { Skeleton } from "../components/ui/Skeleton";
import { PageHeading } from "../router/PageHeading";
import type { PageProps } from "../router/pages";
import { useLocation, usePageHolder } from "../router/RouterContext";
import { usePageTitle } from "../router/title";

/**
 * Someone's public profile or one part of it (WebUser and the boards beside it): the overview, the Games, Wishlist, and
 * Lists tabs, and one of their lists. The tabs are one page with one holder, so a tab changes only what is under the
 * tabs. Everything is data from Kotlin, which reads the API with no sign-in, so the page
 * is the same for a visitor and for the owner, who also gets Edit profile. Names and bios are drawn as text only.
 */
export default function UserPage({ page }: PageProps) {
    const app = useApp();
    const handle = page?.handle ?? "";
    const part = page?.userPart ?? UserPart.Overview;
    const listId = page?.listId ?? null;
    const holder = usePageHolder("user", () => app.openUser(handle, part, listId));
    const view = useObservable(holder.state);
    const back = useLocation().cause === "pop";
    // biome-ignore lint/correctness/useExhaustiveDependencies: how the player got here matters only as a part opens.
    useLayoutEffect(() => holder.show(part, back), [holder, part]);
    const title =
        view.phase.name === "Ready" || view.phase.name === "OwnPrivate"
            ? view.listName && part.name === "Lists"
                ? userStrings.listTitle(view.listName, view.name ?? view.handle)
                : userStrings.pageTitle(view.name ?? view.handle)
            : null;
    usePageTitle(title ?? (view.phase.name === "NotAvailable" ? userStrings.notAvailableTitle : null));
    switch (view.phase.name) {
        case "Loading":
            return listId ? <UserListSkeleton /> : <UserSkeleton />;
        case "NotAvailable":
            return <NotAvailable />;
        case "Failed":
            return (
                <div className="bd-page bd-user">
                    <PageHeading className="bd-visually-hidden">{handle}</PageHeading>
                    <FailedSection error={view.error} onRetry={() => holder.retry()} />
                </div>
            );
        case "OwnPrivate":
            return (
                <div className="bd-page bd-user">
                    <UserHeader view={view} />
                    <section className="bd-user__state" aria-labelledby="user-private">
                        <span className="bd-user__state-tile" aria-hidden="true">
                            <Icon name="lock" size={28} strokeWidth={1.7} />
                        </span>
                        <h2 id="user-private" className="bd-user__state-title">
                            {userStrings.privateTitle}
                        </h2>
                        <p className="bd-user__state-body">{userStrings.privateBody}</p>
                        <ButtonLink to={app.routes.settingsPart("Profile")} variant="primary">
                            {userStrings.openSettings}
                        </ButtonLink>
                    </section>
                </div>
            );
        default:
            // Someone else's list is a page of its own, with no profile header or tabs around it.
            if (part.name === "Lists" && view.listPhase.name !== "None") {
                return <UserListPage view={view} onLoadMore={() => holder.loadMore()} onRetry={() => holder.retry()} />;
            }
            return (
                <div className="bd-page bd-user">
                    <UserHeader view={view} />
                    <UserTabs view={view} current={part} handle={view.handle} />
                    <Body
                        view={view}
                        part={part}
                        onStatus={(status) => holder.setStatus(status)}
                        onSort={(sort) => holder.setSort(sort)}
                        onLoadMore={() => holder.loadMore()}
                        onRetry={() => holder.retry()}
                    />
                </div>
            );
    }
}

function Body({
    view,
    part,
    onStatus,
    onSort,
    onLoadMore,
    onRetry,
}: {
    view: UserView;
    part: UserPart;
    onStatus: Parameters<typeof GamesTab>[0]["onStatus"];
    onSort: Parameters<typeof GamesTab>[0]["onSort"];
    onLoadMore: () => void;
    onRetry: () => void;
}) {
    switch (part.name) {
        case "Games":
            return (
                <GamesTab view={view} onStatus={onStatus} onSort={onSort} onLoadMore={onLoadMore} onRetry={onRetry} />
            );
        case "Wishlist":
            return <WishlistTab view={view} onSort={onSort} onLoadMore={onLoadMore} onRetry={onRetry} />;
        case "Lists":
            return <ListsTab view={view} onLoadMore={onLoadMore} onRetry={onRetry} />;
        default:
            return <OverviewBody view={view} handle={view.handle} />;
    }
}

/** The one answer for a page that is not there, whatever the reason: it says nothing about the profile. */
export function NotAvailable() {
    const app = useApp();
    return (
        <div className="bd-page bd-user">
            <section className="bd-user__state" aria-labelledby="user-gone">
                <span className="bd-user__state-tile" aria-hidden="true">
                    <Icon name="lock" size={28} strokeWidth={1.7} />
                </span>
                <PageHeading id="user-gone" className="bd-user__state-title">
                    {userStrings.notAvailableTitle}
                </PageHeading>
                <p className="bd-user__state-body">{userStrings.notAvailableBody}</p>
                <ButtonLink to={app.routes.home()} variant="primary">
                    {userStrings.goHome}
                </ButtonLink>
            </section>
        </div>
    );
}

/**
 * The profile's place while it is read: the running head's row without words, since whose page it is is not known yet,
 * the picture and the name's lines, and the tabs, in their sizes.
 */
export function UserSkeleton() {
    return (
        <div className="bd-page bd-user" aria-busy="true">
            <p className="bd-visually-hidden" role="status">
                {userStrings.loading}
            </p>
            <PageHeading className="bd-visually-hidden">{userStrings.loading}</PageHeading>
            <div className="bd-user__header" aria-hidden="true">
                {/* The phone's bar holds its place, empty, so the picture does not drop when the profile arrives. */}
                <div className="bd-user__bar" />
                <div className="bd-user__head-place" />
                <div className="bd-user__identity">
                    <span className="bd-user__avatar bd-user__avatar--placeholder" />
                    <div className="bd-user__who">
                        <Skeleton width="14rem" className="bd-user__name-placeholder" />
                        <Skeleton width="9rem" />
                        <Skeleton width="22rem" />
                    </div>
                </div>
            </div>
            <div className="bd-user__tabs-placeholder" aria-hidden="true">
                <Skeleton width="6rem" className="bd-user__tab-placeholder" />
                <Skeleton width="6rem" className="bd-user__tab-placeholder" />
                <Skeleton width="6rem" className="bd-user__tab-placeholder" />
            </div>
        </div>
    );
}
