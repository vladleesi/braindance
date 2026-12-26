// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type DiscoverScreen, DiscoverSection, type DiscoverView, ListKind, type SearchView } from "braindance";
import { type MouseEvent, type ReactNode, useEffect, useId } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { FeatureCard, IconTile } from "../components/browse/ComingSoon";
import "../components/browse/discover.css";
import { cardSizes, GameCover } from "../components/browse/cards";
import { CardGrid, GridSkeleton, MoreFooter, Shelf } from "../components/browse/collections";
import { PageTitleRow, SoonButton, TabBar, usePhoneLayout } from "../components/browse/PageParts";
import { SearchField } from "../components/shell/SearchField";
import { Button, IconButton } from "../components/ui/Button";
import { Count } from "../components/ui/Count";
import { RunningHead } from "../components/ui/RunningHead";
import { FailedSection } from "../components/ui/SectionNotice";
import { Tag } from "../components/ui/Tag";
import { isPlainClick } from "../router/Link";
import { PageHeading } from "../router/PageHeading";
import type { PageProps } from "../router/pages";
import { useEntryKey, usePageHolder, useRouter } from "../router/RouterContext";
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
    const leaveResults = useLeaveResults();
    return (
        <div className="bd-page bd-discover">
            {phone ? (
                <div className="bd-discover__top">
                    {/* Each is a slot of its own, so the field is never rebuilt when a letter starts a search. */}
                    {!searching && <RunningHead kicker={strings.discover.kicker} />}
                    {!searching && <TabBar title={strings.pages.Discover} />}
                    <div className="bd-discover__search">
                        {searching && (
                            <IconButton
                                icon="chevronLeft"
                                label={strings.discover.closeSearch}
                                iconStrokeWidth={2}
                                onClick={leaveResults}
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
                <SearchResults
                    search={search}
                    view={view}
                    discover={discover}
                    phone={phone}
                    leaveResults={leaveResults}
                />
            ) : (
                <>
                    {phone ? (
                        <Filters />
                    ) : (
                        <div className="bd-discover__head">
                            <RunningHead kicker={strings.discover.kicker} />
                            <div className="bd-discover__row">
                                <PageHeading className="bd-title">{strings.pages.Discover}</PageHeading>
                                <Filters />
                            </div>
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

/**
 * Leaves the search results for Discover itself, which is drawn again in place. The page's heading takes focus again,
 * since the button or link that was pressed goes away with the results, and the search text empties. It is the one
 * function behind the way back, Clear search, and the phone's Close search.
 */
function useLeaveResults(): () => void {
    const app = useApp();
    const router = useRouter();
    const entryKey = useEntryKey();
    return () => {
        router.focusAgain(entryKey);
        app.search.clear();
    };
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

/**
 * The filters that are on their way: enabled, and each says so when used. Their tag says it too, and each filter is
 * described by it. From 600 px the wrappers draw nothing, so the buttons and the tag are items of the row they sit in.
 */
function Filters() {
    const filters = strings.discover.filters;
    const tagId = useId();
    return (
        <div className="bd-filters">
            <div className="bd-filters__row bd-edge-scroll">
                {[filters.platform, filters.genre, filters.releaseDate].map((label) => (
                    <SoonButton
                        key={label}
                        label={label}
                        note={strings.discover.filtersComingSoon}
                        trailingIcon="chevronDown"
                        describedBy={tagId}
                    />
                ))}
            </div>
            <Tag id={tagId} className="bd-filters__tag">
                {strings.discover.filtersTag}
            </Tag>
        </div>
    );
}

/** The search's results, as they load, when none match, and when the search failed. */
function SearchResults({
    search,
    view,
    discover,
    phone,
    leaveResults,
}: {
    search: SearchView;
    view: DiscoverView;
    discover: DiscoverScreen;
    phone: boolean;
    leaveResults: () => void;
}) {
    const app = useApp();
    const phase = search.phase.name;
    const title = strings.discover.resultsFor(search.query ?? search.text);
    const note = resultsNote(search);
    const wayBack = [
        {
            label: strings.navigation.discover,
            to: app.routes.discover(),
            onClick: (event: MouseEvent) => {
                if (isPlainClick(event)) leaveResults();
            },
        },
        { label: title },
    ];
    return (
        <>
            {phone ? (
                <div className="bd-results-head">
                    <RunningHead trail={wayBack} />
                    <PageHeading className="bd-title">{title}</PageHeading>
                    <span className="bd-title-row__note" role="status">
                        {note}
                    </span>
                </div>
            ) : (
                <PageTitleRow title={title} note={note} noteLive trail={wayBack}>
                    <div className="bd-discover__row">
                        <Filters />
                    </div>
                </PageTitleRow>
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
                    <NoGamesPanel onClear={phone ? undefined : leaveResults} />
                    <AllTimeShelf view={view} discover={discover} />
                </>
            )}
        </>
    );
}

/** The search's empty result, in the space the games would take, with the way to clear the search on a computer. */
function NoGamesPanel({ onClear }: { onClear: (() => void) | undefined }) {
    return (
        <div className="bd-panel">
            <IconTile name="search" large />
            <h2 className="bd-panel__title">{strings.discover.noGamesFound}</h2>
            <p className="bd-panel__text">{strings.discover.noGamesHint}</p>
            {onClear && (
                <Button variant="secondary" onClick={onClear}>
                    {strings.discover.clearSearch}
                </Button>
            )}
        </div>
    );
}

/** What the status line after the title says: it is searching, the count, or nothing matched. Empty on failure. */
function resultsNote(search: SearchView): ReactNode {
    switch (search.phase.name) {
        case "Loading":
            return strings.discover.searching;
        case "Empty":
            return strings.discover.noGames;
        case "Results":
            // More are found than are loaded yet, and the API gives no total.
            return search.complete ? (
                <Count number={search.loadedCountText} word={strings.gamesUnit(search.loadedCount)} />
            ) : (
                <Count number={`${search.loadedCountText}+`} word={strings.gamesUnit(2)} />
            );
        default:
            return "";
    }
}
