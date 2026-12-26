// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import {
    type ErrorKind,
    LibrarySortKey,
    type LibraryStatusKey,
    LoadStatus,
    type UserCard,
    type UserListCard,
    UserPart,
    type UserResults,
    type UserView,
} from "braindance";
import { useId } from "react";
import { useApp } from "../../bridge/AppContext";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { Shelf } from "../browse/collections";
import { usePhoneLayout } from "../browse/PageParts";
import { EmptyBlock } from "../library/EmptyBlock";
import { ListStack } from "../library/ListStack";
import { libraryStrings } from "../library/libraryStrings";
import { SortControl } from "../library/SortControl";
import { Button } from "../ui/Button";
import { RadioChip } from "../ui/Chip";
import { CoverCard } from "../ui/CoverCard";
import { Icon } from "../ui/Icon";
import { ProgressBar } from "../ui/Loader";
import { FailedSection, SectionNotice } from "../ui/SectionNotice";
import { userStrings } from "./userStrings";

const cardSizes = "(max-width: 37.5em) 40vw, 168px";

/** A game as a cover card that opens its page. A game whose ID no page opens is left out by the caller. */
function GameCard({ card, lazy, withStatus }: { card: UserCard; lazy: boolean; withStatus: boolean }) {
    if (!card.path) return null;
    const status = withStatus && card.status ? strings.libraryNotice.status[card.status.name] : null;
    // Only the Games tab says where a game stands. A shelf or a list shows the cover and the name, as the boards do.
    const meta = status;
    return (
        <CoverCard
            to={card.path}
            title={card.title}
            image={card.image}
            alt={userStrings.cover(card.title)}
            sizes={cardSizes}
            lazy={lazy}
            meta={meta || undefined}
        />
    );
}

/** A list as a card: its covers stacked, its name, and how many games it has. It opens as a page of its own. */
function ListCard({ list }: { list: UserListCard }) {
    return (
        <Link to={list.path} className="bd-user-list">
            <ListStack covers={list.covers.slice(0, 4)} />
            <span className="bd-user-list__text">
                <span className="bd-user-list__name">{list.name}</span>
                <span className="bd-user-list__count">{libraryStrings.games(list.count, list.countText)}</span>
            </span>
        </Link>
    );
}

function Rail({
    title,
    seeAll,
    cards,
    size,
    withStatus = false,
}: {
    title: string;
    seeAll: string;
    cards: readonly UserCard[];
    size: "cover" | "coverSmall";
    withStatus?: boolean;
}) {
    if (cards.length === 0) return null;
    return (
        <Shelf
            title={title}
            seeAll={seeAll}
            status={LoadStatus.Ready}
            error={null}
            items={cards.filter((card) => card.path)}
            itemKey={(card) => card.id ?? card.title}
            onRetry={() => undefined}
            size={size}
            placeholders={0}
            shape="cover"
        >
            {(card) => <GameCard card={card} lazy withStatus={withStatus} />}
        </Shelf>
    );
}

/**
 * The overview: what is playing, what was completed, the lists, and the wishlist. A part the owner keeps off is gone.
 */
export function OverviewBody({ view, handle }: { view: UserView; handle: string }) {
    const app = useApp();
    const phone = usePhoneLayout();
    const listsId = useId();
    if (!view.playing.length && !view.completed.length && !view.lists.length && !view.wishlist.length) {
        return <EmptyBlock>{userStrings.emptyOverview}</EmptyBlock>;
    }
    return (
        <div className="bd-user__sections">
            <Rail
                title={userStrings.sections.playing}
                seeAll={app.routes.userPart(handle, UserPart.Games)}
                cards={view.playing}
                size="cover"
            />
            <Rail
                title={userStrings.sections.completed}
                seeAll={app.routes.userPart(handle, UserPart.Games)}
                cards={view.completed}
                size="coverSmall"
            />
            {view.lists.length > 0 && (
                <section className="bd-user__lists" aria-labelledby={listsId}>
                    <div className="bd-section-header">
                        <h2 id={listsId} className="bd-section-header__title">
                            {userStrings.sections.lists}
                        </h2>
                        {/* WebMUser draws no See all for Lists: a phone reaches them through the tab. */}
                        {!phone && (
                            <Link
                                to={app.routes.userPart(handle, UserPart.Lists)}
                                className="bd-text-link bd-text-link--right"
                                aria-label={strings.seeAllOf(userStrings.sections.lists)}
                            >
                                {userStrings.seeAll}
                                <Icon name="chevronRight" size={16} strokeWidth={2} />
                            </Link>
                        )}
                    </div>
                    <ul className="bd-user-lists">
                        {view.lists.map((list) => (
                            <li key={list.id}>
                                <ListCard list={list} />
                            </li>
                        ))}
                    </ul>
                </section>
            )}
            <Rail
                title={userStrings.sections.wishlist}
                seeAll={app.routes.userPart(handle, UserPart.Wishlist)}
                cards={view.wishlist}
                size="coverSmall"
            />
        </div>
    );
}

const gameSorts = [
    { key: LibrarySortKey.Added, label: userStrings.sortRecent },
    { key: LibrarySortKey.Name, label: userStrings.sortName },
    { key: LibrarySortKey.Release, label: userStrings.sortRelease },
];
const wishlistSorts = [
    { key: LibrarySortKey.Release, label: userStrings.sortRelease },
    { key: LibrarySortKey.Name, label: userStrings.sortName },
    { key: LibrarySortKey.Added, label: userStrings.sortRecent },
];
const listSorts = [
    { key: LibrarySortKey.Added, label: userStrings.sortListOrder },
    { key: LibrarySortKey.Name, label: userStrings.sortName },
    { key: LibrarySortKey.Release, label: userStrings.sortRelease },
];

export const sortsFor = { games: gameSorts, wishlist: wishlistSorts, list: listSorts } as const;

/** Placeholders the size of the covers that replace them, so nothing moves when the page arrives. */
function GridPlaceholders({ count }: { count: number }) {
    return (
        <ul className="bd-lib-grid" aria-hidden="true">
            {Array.from({ length: count }, (_, index) => (
                // biome-ignore lint/suspicious/noArrayIndexKey: placeholders have no identity.
                <li key={index} className="bd-lib-grid__item">
                    <span className="bd-user__placeholder" />
                </li>
            ))}
        </ul>
    );
}

/**
 * A tab of games, or a list's games: the loaded covers with "Showing N of M" and Load more, in every state a read
 * can be in. A reload behind the covers keeps them and shows progress only.
 */
export function GamesGrid({
    results,
    empty,
    heading,
    withStatus,
    countWhenComplete = true,
    onLoadMore,
    onRetry,
}: {
    results: UserResults;
    empty: string;
    heading: string;
    withStatus: boolean;
    /**
     * Whether "Showing N of N" stays once every game is loaded: a list's page has no count then, as WebUserList draws
     * it.
     */
    countWhenComplete?: boolean;
    onLoadMore: () => void;
    onRetry: () => void;
}) {
    switch (results.phase.name) {
        case "Loading":
            return (
                <>
                    <p className="bd-visually-hidden" role="status">
                        {userStrings.loading}
                    </p>
                    <GridPlaceholders count={12} />
                </>
            );
        case "Failed":
            return <FailedSection error={results.error} onRetry={onRetry} />;
        case "Empty":
            return <EmptyBlock>{empty}</EmptyBlock>;
        default:
            return (
                <div className="bd-results" aria-busy={results.reloading || undefined}>
                    {results.reloading && <ProgressBar />}
                    {results.reloadFailed && (
                        <SectionNotice
                            kind="failed"
                            action={
                                <Button variant="secondary" onClick={onRetry}>
                                    {strings.tryAgain}
                                </Button>
                            }
                        >
                            {libraryStrings.reloadFailed}
                        </SectionNotice>
                    )}
                    <ul className="bd-lib-grid" aria-label={heading} tabIndex={-1} data-focus-fallback="">
                        {results.cards.map((card, index) => (
                            <li key={card.id ?? card.title} className="bd-lib-grid__item">
                                <GameCard card={card} lazy={index >= 12} withStatus={withStatus} />
                            </li>
                        ))}
                    </ul>
                    {(countWhenComplete || results.more.name !== "None") && (
                        <MoreRow
                            shown={results.loadedCountText}
                            total={results.totalText}
                            more={results.more.name}
                            onLoadMore={onLoadMore}
                            onRetry={onRetry}
                        />
                    )}
                </div>
            );
    }
}

/** "Showing N of M" with Load more, or what to do when the next page failed. */
export function MoreRow({
    shown,
    total,
    more,
    onLoadMore,
    onRetry,
}: {
    shown: string;
    total: string;
    more: string;
    onLoadMore: () => void;
    onRetry: () => void;
}) {
    return (
        <div className="bd-more">
            <p className="bd-more__count" aria-live="polite">
                {libraryStrings.showing(shown, total)}
            </p>
            {more === "Failed" && (
                <SectionNotice
                    kind="failed"
                    action={
                        <Button variant="secondary" onClick={onRetry}>
                            {strings.tryAgain}
                        </Button>
                    }
                >
                    {libraryStrings.moreFailed}
                </SectionNotice>
            )}
            {(more === "Available" || more === "Loading") && (
                <Button className="bd-more__button" busy={more === "Loading"} onClick={onLoadMore}>
                    {libraryStrings.loadMore}
                </Button>
            )}
        </div>
    );
}

/** The Games tab: the status chips and the sort above the grid. */
export function GamesTab({
    view,
    onStatus,
    onSort,
    onLoadMore,
    onRetry,
}: {
    view: UserView;
    onStatus: (status: LibraryStatusKey | null) => void;
    onSort: (sort: LibrarySortKey) => void;
    onLoadMore: () => void;
    onRetry: () => void;
}) {
    const results = view.results;
    const selected = view.status?.name ?? "";
    const group = useId();
    return (
        <div className="bd-user__tab">
            <div className="bd-user__controls">
                <div className="bd-user__chips" role="radiogroup" aria-label={userStrings.statuses}>
                    {view.statuses.map((chip) => (
                        <RadioChip
                            key={chip.status?.name ?? "all"}
                            name={group}
                            value={chip.status?.name ?? ""}
                            checked={(chip.status?.name ?? "") === selected}
                            onSelect={() => onStatus(chip.status ?? null)}
                        >
                            {chip.status ? strings.libraryNotice.status[chip.status.name] : userStrings.all}{" "}
                            <span className="bd-numeral bd-choice__count">{chip.countText}</span>
                        </RadioChip>
                    ))}
                </div>
                {results && <SortControl sorts={gameSorts} current={results.sort} onSort={onSort} />}
            </div>
            {results && (
                <GamesGrid
                    results={results}
                    empty={selected ? userStrings.emptyStatus : userStrings.emptyGames}
                    heading={userStrings.gamesHeading}
                    withStatus
                    onLoadMore={onLoadMore}
                    onRetry={onRetry}
                />
            )}
        </div>
    );
}

/** The Wishlist tab: the games grid with a sort and no chips. */
export function WishlistTab({
    view,
    onSort,
    onLoadMore,
    onRetry,
}: {
    view: UserView;
    onSort: (sort: LibrarySortKey) => void;
    onLoadMore: () => void;
    onRetry: () => void;
}) {
    const results = view.wishlistResults;
    return (
        <div className="bd-user__tab">
            {results && (
                <div className="bd-user__controls bd-user__controls--end">
                    <SortControl sorts={wishlistSorts} current={results.sort} onSort={onSort} />
                </div>
            )}
            {results && (
                <GamesGrid
                    results={results}
                    empty={userStrings.emptyWishlist}
                    heading={userStrings.wishlistHeading}
                    withStatus={false}
                    onLoadMore={onLoadMore}
                    onRetry={onRetry}
                />
            )}
        </div>
    );
}

/** The Lists tab: a card for each public list. */
export function ListsTab({
    view,
    onLoadMore,
    onRetry,
}: {
    view: UserView;
    onLoadMore: () => void;
    onRetry: () => void;
}) {
    const results = view.listResults;
    if (!results) return null;
    switch (results.phase.name) {
        case "Loading":
            return <GridPlaceholders count={3} />;
        case "Failed":
            return <FailedSection error={results.error as ErrorKind | null} onRetry={onRetry} />;
        case "Empty":
            return <EmptyBlock>{userStrings.emptyLists}</EmptyBlock>;
        default:
            return (
                <div className="bd-user__tab">
                    <ul className="bd-user-lists" aria-label={userStrings.listsHeading}>
                        {results.cards.map((list) => (
                            <li key={list.id}>
                                <ListCard list={list} />
                            </li>
                        ))}
                    </ul>
                    <MoreRow
                        shown={results.loadedCountText}
                        total={results.totalText}
                        more={results.more.name}
                        onLoadMore={onLoadMore}
                        onRetry={onRetry}
                    />
                </div>
            );
    }
}
