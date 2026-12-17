// SPDX-License-Identifier: MPL-2.0

import type { LibraryCard, LibraryResults, LibrarySortKey } from "braindance";
import { useId } from "react";
import { useApp, usePreferences } from "../../bridge/AppContext";
import { LibraryViewKind } from "../../bridge/preferences";
import { useObservable } from "../../bridge/useObservable";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { GridSkeleton } from "../browse/collections";
import { Button, IconButton } from "../ui/Button";
import { CoverPicture } from "../ui/CoverCard";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { FailedSection, SectionNotice } from "../ui/SectionNotice";
import { EmptyBlock } from "./EmptyBlock";
import { libraryStrings } from "./libraryStrings";

const words = libraryStrings;
const cardSizes = "(width < 48em) 45vw, 12.5rem";

/** What a card's second line says: its status or release, or where it stands when it is on a list. */
function cardLabel(card: LibraryCard, onList: boolean): string | null {
    if (card.standing.name === "InCollection" && card.status) return strings.libraryNotice.status[card.status.name];
    if (card.standing.name === "OnWishlist") return onList ? words.onWishlist : null;
    if (onList && card.standing.name === "NotInLibrary") return words.notInLibrary;
    return null;
}

function releaseLine(card: LibraryCard): string | null {
    if (card.releaseKind.name === "ToBeAnnounced") return words.toBeAnnounced;
    return card.releaseText ?? null;
}

/**
 * One game as a card: the cover and title link to its page, and a "more" button beside the link, never inside it, opens
 * the picker. It shows on hover and focus with a mouse, and not at all for a finger, which has the game's page, but it
 * stays in the page for a screen reader. A game IGDB no longer knows has no link and can only be removed. Adult games
 * have the tag and no cover.
 */
export function GameCard({
    card,
    onList,
    showRelease,
    row,
    onPick,
    lazy,
}: {
    card: LibraryCard;
    onList: boolean;
    showRelease: boolean;
    row: boolean;
    onPick: (card: LibraryCard, button: HTMLButtonElement) => void;
    lazy: boolean;
}) {
    const label = cardLabel(card, onList);
    const meta = [showRelease ? releaseLine(card) : null, label].filter(Boolean).join(" · ");
    const title = card.title ?? words.unavailableGame;
    const media = (
        <span className="bd-card__media">
            {card.image ? (
                <CoverPicture
                    image={card.image}
                    sizes={cardSizes}
                    className="bd-card__image"
                    alt={words.cover(title)}
                    loading={lazy ? "lazy" : "eager"}
                    decoding="async"
                />
            ) : (
                <span className="bd-card__fallback" aria-hidden="true" />
            )}
            {card.adult && <span className="bd-card__badge">{words.adult}</span>}
        </span>
    );
    const text = (
        <span className="bd-card__text">
            <span className="bd-card__title">{title}</span>
            {meta && <span className="bd-card__meta">{meta}</span>}
            {card.title == null && <span className="bd-card__meta">{words.unavailableHint}</span>}
        </span>
    );
    return (
        <div className={classes("bd-lib-card", row && "bd-lib-card--row")}>
            {card.path ? (
                <Link to={card.path} className="bd-card bd-card--cover bd-card--two-lines">
                    {media}
                    {text}
                </Link>
            ) : (
                <div className="bd-card bd-card--cover bd-card--two-lines">
                    {media}
                    {text}
                </div>
            )}
            {card.id != null && (
                <button
                    type="button"
                    className="bd-lib-card__quick"
                    aria-label={card.title == null ? words.quickLabelUnavailable : words.quickLabel(title)}
                    onClick={(event) => onPick(card, event.currentTarget)}
                >
                    <Icon name="more" size={20} strokeWidth={2.4} />
                </button>
            )}
        </div>
    );
}

/**
 * Search, sort, and the grid or list choice above a page's games. On a phone the search has a row of its own and the
 * game count, the sort, and the choice of view share the one under it.
 */
export function ResultsToolbar({
    results,
    sorts,
    count,
    onSort,
    onSearch,
}: {
    results: LibraryResults;
    /** The sorts this page offers, the first being its default, with their names. */
    sorts: Array<{ key: LibrarySortKey; label: string }>;
    /** "33 games", shown in the toolbar on a phone. A computer has it in the page's title row. */
    count?: string | undefined;
    onSort: (key: LibrarySortKey) => void;
    onSearch: (text: string) => void;
}) {
    const app = useApp();
    const preferences = usePreferences();
    const view = useObservable(preferences.libraryView.state);
    const searchId = useId();
    const sortId = useId();
    return (
        <div className="bd-lib-toolbar">
            <div className="bd-lib-search">
                <label htmlFor={searchId} className="bd-visually-hidden">
                    {words.searchLabel}
                </label>
                <Icon name="search" size={18} strokeWidth={1.8} />
                <input
                    id={searchId}
                    type="search"
                    className="bd-lib-search__input"
                    placeholder={words.searchPlaceholder}
                    maxLength={app.libraryRules.maxSearch}
                    value={results.searchText}
                    onChange={(event) => onSearch(event.target.value)}
                    autoComplete="off"
                />
                {results.searchText !== "" && (
                    <IconButton icon="close" label={words.searchClear} size="sm" onClick={() => onSearch("")} />
                )}
            </div>
            {count && <p className="bd-lib-toolbar__count">{count}</p>}
            <div className="bd-lib-sort">
                <label htmlFor={sortId} className="bd-lib-sort__label">
                    {words.sortLabel}
                </label>
                <span className="bd-lib-sort__field">
                    <select
                        id={sortId}
                        className="bd-lib-sort__select"
                        value={results.sort.name}
                        onChange={(event) => {
                            const choice = sorts.find((sort) => sort.key.name === event.target.value);
                            if (choice) onSort(choice.key);
                        }}
                    >
                        {sorts.map((sort) => (
                            <option key={sort.key.name} value={sort.key.name}>
                                {sort.label}
                            </option>
                        ))}
                    </select>
                    <Icon className="bd-lib-sort__chevron" name="chevronDown" size={16} strokeWidth={2} />
                </span>
            </div>
            <fieldset className="bd-lib-view">
                <legend className="bd-visually-hidden">{words.viewLabel}</legend>
                {[
                    { kind: LibraryViewKind.Grid, label: words.viewGrid, icon: "grid" as const },
                    { kind: LibraryViewKind.List, label: words.viewList, icon: "list" as const },
                ].map((option) => (
                    <label
                        key={option.kind}
                        className={classes("bd-lib-view__option", view === option.kind && "is-selected")}
                    >
                        <input
                            type="radio"
                            name={`${searchId}-view`}
                            className="bd-visually-hidden"
                            checked={view === option.kind}
                            onChange={() => preferences.libraryView.choose(option.kind)}
                        />
                        <Icon name={option.icon} size={16} strokeWidth={1.8} />
                        <span className="bd-visually-hidden">{option.label}</span>
                    </label>
                ))}
            </fieldset>
        </div>
    );
}

/**
 * A page's games in every state: the first load, a failure, nothing at all, no search match, and the loaded cards with
 * "Showing X of Y" and Load more. A reload behind the cards keeps them and shows progress only.
 */
export function ResultsBody({
    results,
    empty,
    onList,
    showRelease,
    onPick,
    onLoadMore,
    onRetry,
}: {
    results: LibraryResults;
    /** What an empty page says when no search is active. */
    empty: string;
    onList: boolean;
    showRelease: boolean;
    onPick: (card: LibraryCard, button: HTMLButtonElement) => void;
    onLoadMore: () => void;
    onRetry: () => void;
}) {
    const preferences = usePreferences();
    const view = useObservable(preferences.libraryView.state);
    const row = view === LibraryViewKind.List;
    switch (results.phase.name) {
        case "Loading":
            return (
                <>
                    <p className="bd-visually-hidden" role="status">
                        {words.loading}
                    </p>
                    <GridSkeleton kind="covers" count={12} />
                </>
            );
        case "Failed":
            return <FailedSection error={results.error} onRetry={onRetry} />;
        case "Empty":
            return <EmptyBlock>{results.query == null ? empty : words.noMatches(results.query)}</EmptyBlock>;
        default:
            return (
                <div className="bd-results" aria-busy={results.reloading || undefined}>
                    {results.reloading && (
                        <div className="bd-lib-progress" role="progressbar" aria-label={words.loading} />
                    )}
                    {results.reloadFailed && (
                        <SectionNotice
                            kind="failed"
                            action={
                                <Button variant="secondary" onClick={onRetry}>
                                    {words.retry}
                                </Button>
                            }
                        >
                            {words.reloadFailed}
                        </SectionNotice>
                    )}
                    <ul className={classes("bd-lib-grid", row && "bd-lib-grid--rows")} aria-label={words.allGames}>
                        {results.cards.map((card, index) => (
                            <li key={card.id ?? `gone-${index}`} className="bd-lib-grid__item">
                                <GameCard
                                    card={card}
                                    onList={onList}
                                    showRelease={showRelease}
                                    row={row}
                                    onPick={onPick}
                                    lazy={index >= 12}
                                />
                            </li>
                        ))}
                    </ul>
                    <div className="bd-more">
                        <p className="bd-more__count" aria-live="polite">
                            {words.showing(results.loadedCountText, results.totalText)}
                        </p>
                        {results.more.name === "Failed" && (
                            <SectionNotice
                                kind="failed"
                                action={
                                    <Button variant="secondary" onClick={onRetry}>
                                        {words.retry}
                                    </Button>
                                }
                            >
                                {words.moreFailed}
                            </SectionNotice>
                        )}
                        {(results.more.name === "Available" || results.more.name === "Loading") && (
                            <Button
                                className="bd-more__button"
                                busy={results.more.name === "Loading"}
                                onClick={onLoadMore}
                            >
                                {words.loadMore}
                            </Button>
                        )}
                    </div>
                </div>
            );
    }
}
