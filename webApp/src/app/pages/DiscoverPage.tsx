// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type DiscoverScreen, DiscoverSection, type DiscoverView, ListKind, type SearchView } from "braindance";
import { useEffect } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { FeatureCard, Panel } from "../components/browse/ComingSoon";
import { cardSizes, GameCover } from "../components/browse/cards";
import { CardGrid, GridSkeleton, MoreFooter, Shelf } from "../components/browse/collections";
import { PageTitleRow, SoonButton, SoonNote, TabBar, usePhoneLayout } from "../components/browse/PageParts";
import { SearchField } from "../components/shell/SearchField";
import { Button, IconButton } from "../components/ui/Button";
import { FailedSection } from "../components/ui/SectionNotice";
import { PageHeading } from "../router/PageHeading";
import type { PageProps } from "../router/pages";
import { usePageHolder } from "../router/RouterContext";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

/**
 * Discover: the year's top games and Popular of all time with the features on the way, or the results of the search the
 * header field and this page share through Kotlin. Results follow the text as it is typed. The holder follows the
 * clock's page visibility like Home's, so it hears when the tab is hidden.
 */
export default function DiscoverPage(_: PageProps) {
    const app = useApp();
    const discover = usePageHolder("discover", () => app.openDiscover());
    const view = useObservable(discover.state);
    const search = useObservable(app.search.state);
    const phone = usePhoneLayout();
    usePageTitle(strings.pages.Discover);
    useEffect(() => {
        const onVisibility = () => (document.hidden ? discover.pageHidden() : discover.pageShown());
        document.addEventListener("visibilitychange", onVisibility);
        return () => document.removeEventListener("visibilitychange", onVisibility);
    }, [discover]);
    const searching = search.phase.name !== "Idle";
    return (
        <div className="bd-page bd-discover">
            {phone ? (
                <div className="bd-discover__top">
                    {!searching && <TabBar title={strings.pages.Discover} />}
                    <div className="bd-discover__search">
                        {searching && (
                            <IconButton
                                icon="chevronLeft"
                                label={strings.discover.closeSearch}
                                iconStrokeWidth={2}
                                onClick={() => app.search.clear()}
                            />
                        )}
                        <SearchField variant="page" />
                        {!searching && (
                            <SoonButton
                                round
                                icon="filter"
                                label={strings.discover.advancedFiltersComingSoon}
                                note={strings.discover.advancedFiltersComingSoon}
                            />
                        )}
                    </div>
                </div>
            ) : null}
            {searching ? (
                <SearchResults search={search} view={view} discover={discover} phone={phone} />
            ) : (
                <>
                    {phone ? (
                        <Filters />
                    ) : (
                        <div className="bd-discover__head">
                            <PageHeading className="bd-title">{strings.pages.Discover}</PageHeading>
                            <Filters />
                        </div>
                    )}
                    <TopGamesShelf view={view} discover={discover} />
                    <AllTimeShelf view={view} discover={discover} />
                    <ul className="bd-feature-cards">
                        <FeatureCard
                            icon="star"
                            title={strings.discover.recommendationsTitle}
                            description={strings.discover.recommendationsDescription}
                        />
                        <FeatureCard
                            icon="compass"
                            title={strings.discover.genresTitle}
                            description={strings.discover.genresDescription}
                        />
                    </ul>
                </>
            )}
        </div>
    );
}

/** The year's best rated games, ranked, with no list behind them. The year is in the title once it is known. */
function TopGamesShelf({ view, discover }: { view: DiscoverView; discover: DiscoverScreen }) {
    return (
        <Shelf
            title={strings.topGamesOfYear(view.topGamesYear ?? null)}
            status={view.topOfYear.status}
            error={view.topOfYear.error}
            items={view.topOfYear.items}
            itemKey={(game) => game.id}
            onRetry={() => discover.retry(DiscoverSection.TopOfYear)}
            size="cover"
            shape="coverTitle"
            placeholders={7}
        >
            {(game, index) => <GameCover game={game} rank={index + 1} sizes={cardSizes.shelfCover} showLabel={false} />}
        </Shelf>
    );
}

/** The games with the most scores, in the order of their number, with the full list behind See all. */
function AllTimeShelf({ view, discover }: { view: DiscoverView; discover: DiscoverScreen }) {
    const app = useApp();
    return (
        <Shelf
            title={strings.popularAllTime}
            seeAll={app.routes.list(ListKind.AllTime)}
            status={view.allTime.status}
            error={view.allTime.error}
            items={view.allTime.items}
            itemKey={(game) => game.id}
            onRetry={() => discover.retry(DiscoverSection.AllTime)}
            size="coverSmall"
            shape="coverTitle"
            placeholders={8}
        >
            {(game) => <GameCover game={game} sizes={cardSizes.shelfCoverSmall} showLabel={false} />}
        </Shelf>
    );
}

/** The filters that are on their way: enabled, and each says so when used. */
function Filters() {
    const filters = strings.discover.filters;
    return (
        <div className="bd-filters">
            <div className="bd-filters__row bd-edge-scroll">
                {[filters.platform, filters.genre, filters.releaseDate].map((label) => (
                    <SoonButton
                        key={label}
                        label={label}
                        note={strings.discover.filtersComingSoon}
                        trailingIcon="chevronDown"
                    />
                ))}
            </div>
            <SoonNote>{strings.discover.filtersComingSoon}</SoonNote>
        </div>
    );
}

/** The search's results, as they load, when none match, and when the search failed. */
function SearchResults({
    search,
    view,
    discover,
    phone,
}: {
    search: SearchView;
    view: DiscoverView;
    discover: DiscoverScreen;
    phone: boolean;
}) {
    const app = useApp();
    const phase = search.phase.name;
    const title = strings.discover.resultsFor(search.query ?? search.text);
    const note =
        phase === "Loading"
            ? strings.discover.searching
            : phase === "Empty"
              ? strings.discover.noGames
              : phase === "Results"
                ? search.complete
                    ? strings.gamesCount(search.loadedCount, search.loadedCountText)
                    : strings.gamesAndMore(search.loadedCountText)
                : "";
    return (
        <>
            {phone ? (
                <div className="bd-results-head">
                    <PageHeading className="bd-results-head__title">{title}</PageHeading>
                    <span className="bd-title-row__note" role="status">
                        {note}
                    </span>
                </div>
            ) : (
                <div className="bd-discover__head">
                    <PageTitleRow title={title} note={note} noteLive />
                    <Filters />
                </div>
            )}
            {phase === "Loading" && <GridSkeleton kind="covers" count={phone ? 12 : 14} />}
            {phase === "Results" && (
                <div className="bd-results">
                    <CardGrid items={search.games} itemKey={(game) => game.id} kind="covers">
                        {(game, index) => (
                            <GameCover game={game} sizes={cardSizes.gridCover} lazy={index >= 14} twoLineTitle />
                        )}
                    </CardGrid>
                    <MoreFooter
                        more={search.more}
                        moreError={search.moreError}
                        complete={search.complete}
                        countText={search.loadedCountText}
                        onLoadMore={() => app.search.loadMore()}
                        onRetry={() => app.search.retry()}
                    />
                </div>
            )}
            {phase === "Failed" && <FailedSection error={search.error} onRetry={() => app.search.retry()} />}
            {phase === "Empty" && (
                <>
                    <Panel
                        icon="search"
                        title={strings.discover.noGamesFound}
                        description={strings.discover.noGamesHint}
                        action={
                            phone ? undefined : (
                                <Button variant="secondary" onClick={() => app.search.clear()}>
                                    {strings.discover.clearSearch}
                                </Button>
                            )
                        }
                    />
                    <AllTimeShelf view={view} discover={discover} />
                </>
            )}
        </>
    );
}
