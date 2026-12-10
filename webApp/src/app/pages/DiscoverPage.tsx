// SPDX-License-Identifier: MPL-2.0

import { type DiscoverScreen, type DiscoverView, HomeSection, ListKind, type SearchView } from "braindance";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { FeatureCard, Panel } from "../components/browse/ComingSoon";
import { cardSizes, GameCover } from "../components/browse/cards";
import { CardGrid, GridSkeleton, MoreFooter, Shelf } from "../components/browse/collections";
import { PageTitleRow, SoonButton, SoonNote, TabBar, usePhoneLayout } from "../components/browse/PageParts";
import { SearchField } from "../components/shell/SearchField";
import { Button } from "../components/ui/Button";
import { Icon } from "../components/ui/Icon";
import { FailedSection } from "../components/ui/SectionNotice";
import { PageHeading } from "../router/PageHeading";
import type { PageProps } from "../router/pages";
import { usePageHolder } from "../router/RouterContext";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

/**
 * Discover: Popular and Most anticipated with the features on the way, or the results of the search the header field
 * and this page share through Kotlin. Results follow the text as it is typed. Phones show Popular alone, as their
 * artboard does.
 */
export default function DiscoverPage(_: PageProps) {
    const app = useApp();
    const discover = usePageHolder("discover", () => app.openDiscover());
    const view = useObservable(discover.state);
    const search = useObservable(app.search.state);
    const phone = usePhoneLayout();
    usePageTitle(strings.pages.Discover);
    const searching = search.phase.name !== "Idle";
    return (
        <div className="bd-page bd-discover">
            {phone ? (
                <div className="bd-discover__top">
                    {!searching && <TabBar title={strings.pages.Discover} />}
                    <div className="bd-discover__search">
                        {searching && (
                            <button
                                type="button"
                                className="bd-round-button"
                                aria-label={strings.discover.closeSearch}
                                onClick={() => app.search.clear()}
                            >
                                <Icon name="chevronLeft" size={20} strokeWidth={2} />
                            </button>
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
                    <PopularShelf view={view} discover={discover} />
                    {!phone && (
                        <Shelf
                            title={strings.mostAnticipated}
                            seeAll={app.routes.list(ListKind.Anticipated)}
                            status={view.anticipated.status}
                            error={view.anticipated.error}
                            items={view.anticipated.items}
                            itemKey={(game) => game.id}
                            onRetry={() => discover.retry(HomeSection.Anticipated)}
                            size="coverSmall"
                            shape="coverTitle"
                            placeholders={8}
                        >
                            {(game) => <GameCover game={game} sizes={cardSizes.shelfCoverSmall} showLabel={false} />}
                        </Shelf>
                    )}
                </>
            )}
        </div>
    );
}

function PopularShelf({ view, discover }: { view: DiscoverView; discover: DiscoverScreen }) {
    const app = useApp();
    return (
        <Shelf
            title={strings.popularRightNow}
            seeAll={app.routes.list(ListKind.Popular)}
            status={view.popular.status}
            error={view.popular.error}
            items={view.popular.items}
            itemKey={(game) => game.id}
            onRetry={() => discover.retry(HomeSection.Popular)}
            size="cover"
            shape="cover"
            placeholders={7}
        >
            {(game, index) => <GameCover game={game} rank={index + 1} sizes={cardSizes.shelfCover} />}
        </Shelf>
    );
}

/** The filters that are on their way: enabled, and each says so when used. */
function Filters() {
    const filters = strings.discover.filters;
    return (
        <div className="bd-filters">
            <div className="bd-filters__row">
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
                    <PopularShelf view={view} discover={discover} />
                </>
            )}
        </>
    );
}
