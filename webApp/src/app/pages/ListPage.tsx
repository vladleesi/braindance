// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { ListKind, type ListScreen, type ListView } from "braindance";
import type { ReactNode } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { cardSizes, GameCover, GiveawayArt } from "../components/browse/cards";
import { CardGrid, GridSkeleton, MoreFooter } from "../components/browse/collections";
import { BackBar, PageTitleRow, PhoneHead, usePhoneLayout } from "../components/browse/PageParts";
import { ShareButton } from "../components/browse/ShareButton";
import { FailedPage } from "../components/browse/StatusBlock";
import { Count, CountPlace } from "../components/ui/Count";
import { EmptySection } from "../components/ui/SectionNotice";
import type { PageProps } from "../router/pages";
import { usePageHolder } from "../router/RouterContext";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

const kinds = {
    Popular: () => ListKind.Popular,
    Anticipated: () => ListKind.Anticipated,
    Giveaways: () => ListKind.Giveaways,
    AllTime: () => ListKind.AllTime,
} as const;

type ListName = keyof typeof kinds;

function listName(props: PageProps): ListName {
    const name = props.page?.kind.name;
    return name === "Anticipated" || name === "Giveaways" || name === "AllTime" ? name : "Popular";
}

/**
 * The full lists behind the See all links of Home and Discover: Popular, Most anticipated, and Popular of all time
 * page by page with Load more, and every current giveaway. A failed first load takes the page, and a failed later page
 * keeps what loaded.
 */
export default function ListPage(props: PageProps) {
    const name = listName(props);
    const app = useApp();
    const holder = usePageHolder(`list-${name}`, () => app.openList(kinds[name]()));
    const view = useObservable(holder.state);
    const phone = usePhoneLayout();
    const title = strings.lists[name];
    usePageTitle(title);
    if (view.phase.name === "Failed") return <FailedPage error={view.error} onRetry={() => holder.retry()} />;
    const share = view.shareUrl ? <ShareButton url={view.shareUrl} title={title} inTitleRow /> : undefined;
    const giveaways = name === "Giveaways";
    const count = listCount(view, giveaways);
    const trail = [
        // Popular of all time is reached from Discover.
        name === "AllTime"
            ? { label: strings.navigation.discover, to: app.routes.discover() }
            : { label: strings.navigation.home, to: app.routes.home() },
        { label: title },
    ];
    return (
        <div className="bd-page bd-list-page">
            {phone ? (
                <>
                    <BackBar title={title} action={share} />
                    <PhoneHead trail={trail}>
                        {/* Giveaways always end with a count, so their row holds its place while they load and the
                            games do not move. A game list may end without one, so it shows no row until it is
                            complete, and its first games arrive where the row would be. */}
                        {view.phase.name === "Loading" && giveaways ? <CountPlace /> : count}
                    </PhoneHead>
                </>
            ) : (
                <PageTitleRow title={title} note={count} action={share} trail={trail} />
            )}
            <ListBody view={view} holder={holder} giveaways={giveaways} ranked={name !== "AllTime"} phone={phone} />
        </div>
    );
}

/** The count after the title: once every item is loaded and the count is the total, and none before. */
function listCount(view: ListView, giveaways: boolean): ReactNode {
    if (view.phase.name !== "Ready" || !view.complete) return undefined;
    return giveaways ? (
        <Count number={view.loadedCountText} word={strings.freeRightNow} />
    ) : (
        <Count number={view.loadedCountText} word={strings.gamesUnit(view.loadedCount)} />
    );
}

function ListBody({
    view,
    holder,
    giveaways,
    ranked,
    phone,
}: {
    view: ListView;
    holder: ListScreen;
    giveaways: boolean;
    /** Whether the games carry their place: Popular of all time lists them without one. */
    ranked: boolean;
    phone: boolean;
}) {
    const kind = giveaways ? "art" : "covers";
    switch (view.phase.name) {
        case "Loading":
            return (
                <>
                    <p className="bd-visually-hidden" role="status">
                        {strings.loading}
                    </p>
                    <GridSkeleton kind={kind} count={giveaways ? (phone ? 3 : 8) : phone ? 12 : 21} />
                </>
            );
        case "Empty":
            return <EmptySection />;
        default:
            return (
                <div className="bd-results">
                    {giveaways ? (
                        <CardGrid items={view.giveaways} itemKey={(giveaway) => giveaway.id} kind="art">
                            {(giveaway, index) => <GiveawayArt giveaway={giveaway} lazy={index >= 8} />}
                        </CardGrid>
                    ) : (
                        <CardGrid items={view.games} itemKey={(game) => game.id} kind="covers">
                            {(game, index) => (
                                <GameCover
                                    game={game}
                                    {...(ranked ? { rank: index + 1 } : {})}
                                    sizes={cardSizes.gridCover}
                                    lazy={index >= 14}
                                    twoLineTitle
                                />
                            )}
                        </CardGrid>
                    )}
                    <MoreFooter
                        more={view.more}
                        moreError={view.moreError}
                        complete={view.complete}
                        countText={view.loadedCountText}
                        onLoadMore={() => holder.loadMore()}
                        onRetry={() => holder.retry()}
                    />
                </div>
            );
    }
}
