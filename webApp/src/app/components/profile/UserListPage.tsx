// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { UserView } from "braindance";
import { useApp } from "../../bridge/AppContext";
import { Link } from "../../router/Link";
import { PageHeading } from "../../router/PageHeading";
import { BackBar, PageTitleRow, usePhoneLayout } from "../browse/PageParts";
import { ShareButton } from "../browse/ShareButton";
import { libraryStrings } from "../library/libraryStrings";
import { InitialAvatar } from "../ui/InitialAvatar";
import { SectionNotice } from "../ui/SectionNotice";
import { Skeleton } from "../ui/Skeleton";
import { GamesGrid } from "./UserBody";
import { userStrings } from "./userStrings";

/**
 * Someone else's list as a page of its own (WebListUser, WebMListUser): a trail from the owner's profile and the title
 * with its count and Share on a computer, a bar with Back, the title, and Share on a phone, then the note, who made it
 * and when it changed, the games, and a line saying only the owner can change it. It has no profile header, tabs, or
 * Sort. The games are the profile's own grid, so a card opens its game.
 */
export function UserListPage({
    view,
    onLoadMore,
    onRetry,
}: {
    view: UserView;
    onLoadMore: () => void;
    onRetry: () => void;
}) {
    const app = useApp();
    const phone = usePhoneLayout();
    const owner = view.name ?? view.handle;
    const profile = app.routes.user(view.handle);
    const name = view.listName;
    const share = view.shareUrl && name ? <ShareButton url={view.shareUrl} title={name} /> : undefined;
    if (view.listPhase.name === "NotAvailable") {
        return (
            <div className="bd-page bd-list-page bd-ulp">
                {phone ? (
                    <BackBar title={owner} />
                ) : (
                    <PageTitleRow title={owner} crumbs={[{ label: owner, to: profile }]} />
                )}
                <SectionNotice kind="info">{userStrings.listNotAvailable}</SectionNotice>
            </div>
        );
    }
    if (view.listPhase.name === "Loading" || name == null) return <UserListSkeleton />;
    const count = libraryStrings.games(view.listCount ?? 0, view.listCountText ?? "0");
    const results = view.results;
    const updated = view.listUpdatedText ? userStrings.updatedOn(view.listUpdatedText) : null;
    return (
        <div className="bd-page bd-list-page bd-ulp">
            {phone ? (
                <BackBar title={name} action={share} />
            ) : (
                <PageTitleRow
                    title={name}
                    note={count}
                    action={share}
                    crumbs={[{ label: owner, to: profile }, { label: name }]}
                />
            )}
            {view.listDescription && <p className="bd-ulp__note">{view.listDescription}</p>}
            <p className="bd-ulp__by">
                <InitialAvatar name={owner} className="bd-ulp__avatar" iconSize={16} />
                <span>
                    {userStrings.listBy}{" "}
                    <Link to={profile} className="bd-ulp__owner">
                        {owner}
                    </Link>
                    {phone && ` · ${count}`}
                    {updated && ` · ${updated}`}
                </span>
            </p>
            {results && (
                <GamesGrid
                    results={results}
                    empty={userStrings.emptyList}
                    heading={name}
                    withStatus={false}
                    countWhenComplete={false}
                    onLoadMore={onLoadMore}
                    onRetry={onRetry}
                />
            )}
            <p className="bd-ulp__read-only">{userStrings.readOnly(owner)}</p>
        </div>
    );
}

/** The list's place while it is read: its title and a line, in their sizes. */
export function UserListSkeleton() {
    const phone = usePhoneLayout();
    return (
        <div className="bd-page bd-list-page bd-ulp" aria-busy="true">
            <p className="bd-visually-hidden" role="status">
                {userStrings.loading}
            </p>
            {phone ? (
                <BackBar title={userStrings.loading} />
            ) : (
                <PageHeading className="bd-visually-hidden">{userStrings.loading}</PageHeading>
            )}
            <Skeleton width="16rem" />
            <Skeleton width="10rem" />
        </div>
    );
}
