// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { LibraryCard, LibraryResults, LibrarySortKey } from "braindance";
import { type ReactNode, useId, useState } from "react";
import { useApp, usePreferences } from "../../bridge/AppContext";
import { LibraryViewKind } from "../../bridge/preferences";
import { useObservable } from "../../bridge/useObservable";
import { Link } from "../../router/Link";
import { usePhoneLayout } from "../browse/PageParts";
import { Button, IconButton } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { ProgressBar } from "../ui/Loader";
import { FailedSection, SectionNotice } from "../ui/SectionNotice";
import { CardMedia, cardLabel, LabelMark, releaseLine } from "./CardParts";
import { EmptyBlock } from "./EmptyBlock";
import {
    CoverPlaceholder,
    LibraryTable,
    type OnRowButton,
    type OpenRowPicker,
    PhoneRowPlaceholder,
    PhoneRowsSkeleton,
    PLACEHOLDER_ROWS,
    type SecondColumn,
    TableSkeleton,
} from "./LibraryTable";
import { libraryStrings } from "./libraryStrings";
import type { PickerIntent } from "./PickerParts";
import { SortControl } from "./SortControl";

const words = libraryStrings;
const cardSizes = "(width < 37.5em) 45vw, 12.5rem";

/**
 * A phone row's line under the title: the release on the wishlist, the status or where the game stands, then when the
 * game was added. The status has its icon in front of it, wherever it comes in the line. The line breaks between its two
 * pieces, the words and the date, and the date stays whole.
 */
function RowMeta({
    card,
    onList,
    showRelease,
    added,
}: {
    card: LibraryCard;
    onList: boolean;
    showRelease: boolean;
    added: string | null;
}) {
    const release = showRelease ? releaseLine(card) : null;
    const label = cardLabel(card, onList);
    if (!release && !label && !added) return null;
    return (
        <span className="bd-card__meta bd-lib-meta">
            {(release || label) && (
                <span className="bd-lib-meta__part">
                    {release && (label ? `${release} · ` : release)}
                    {label && <LabelMark card={card} onList={onList} />}
                    {label}
                    {added && " ·"}
                </span>
            )}
            {(release || label) && added && " "}
            {added && <span className="bd-lib-meta__part bd-lib-meta__date">{added}</span>}
        </span>
    );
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
    intent,
    lazy,
}: {
    card: LibraryCard;
    onList: boolean;
    showRelease: boolean;
    row: boolean;
    onPick: (card: LibraryCard, button: HTMLButtonElement) => void;
    intent: PickerIntent;
    lazy: boolean;
}) {
    const label = cardLabel(card, onList);
    const lead = [showRelease ? releaseLine(card) : null, label].filter(Boolean).join(" · ");
    const title = card.title ?? words.unavailableGame;
    // A row says when the game was added, in its own piece, so a narrow line breaks between pieces and not in a date.
    const added = row && card.addedShortText ? words.addedOn(card.addedShortText) : null;
    const media = <CardMedia card={card} title={title} sizes={cardSizes} lazy={lazy} />;
    const text = (
        <span className="bd-card__text">
            <span className="bd-card__title">{title}</span>
            {row ? (
                <RowMeta card={card} onList={onList} showRelease={showRelease} added={added} />
            ) : (
                lead && <span className="bd-card__meta">{lead}</span>
            )}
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
                    data-game-control={card.id}
                    aria-label={
                        card.title == null
                            ? words.quickLabelUnavailable
                            : row
                              ? words.row.moreName(title)
                              : words.quickLabel(title)
                    }
                    onClick={(event) => onPick(card, event.currentTarget)}
                    {...intent(card.id)}
                >
                    <Icon name="more" size={18} strokeWidth={3} />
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
    count?: ReactNode;
    onSort: (key: LibrarySortKey) => void;
    onSearch: (text: string) => void;
}) {
    const app = useApp();
    const preferences = usePreferences();
    const view = useObservable(preferences.libraryView.state);
    const searchId = useId();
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
            <SortControl sorts={sorts} current={results.sort} onSort={onSort} />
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
    heading,
    empty,
    onList,
    showRelease,
    onPick,
    intent,
    openPicker,
    onRowButton,
    onLoadMore,
    onRetry,
}: {
    results: LibraryResults;
    /** The page's heading, which names the list or the table of games. */
    heading: string;
    /** What an empty page says when no search is active. */
    empty: string;
    onList: boolean;
    showRelease: boolean;
    onPick: (card: LibraryCard, button: HTMLButtonElement) => void;
    /** Starts reading what the picker of a game will show, from the intent to open it. */
    intent: PickerIntent;
    /**
     * The picker a computer's list row has open, if any, and which of its buttons opened it: see
     * {@link LibraryTable}.
     */
    openPicker: OpenRowPicker;
    onRowButton: OnRowButton;
    onLoadMore: () => void;
    onRetry: () => void;
}) {
    const preferences = usePreferences();
    const view = useObservable(preferences.libraryView.state);
    const phone = usePhoneLayout();
    const row = view === LibraryViewKind.List;
    // A computer's list view is a table, and a phone's is rows of the same games without its columns.
    const table = row && !phone;
    const second: SecondColumn = onList ? "yours" : showRelease ? "release" : "status";
    // While the next page is read, its first games' places hold placeholders, as the design draws them: six covers, or
    // four rows.
    const pending = results.phase.name !== "Loading" && results.more.name === "Loading" ? (row ? 4 : 6) : 0;
    // The games on screen are about to move only when a new sort or search reads them again, so only then does a light
    // sweep over them. A background reload after a change elsewhere keeps the bar alone. Kotlin names the new sort
    // before its read starts, so the games are known to be in the order of [loadedFor] only once a read has finished
    // well, or while none are shown.
    const asked = `${results.sort.name}\n${results.query ?? ""}`;
    const [loadedFor, setLoadedFor] = useState(asked);
    const [wasReloading, setWasReloading] = useState(results.reloading);
    if (wasReloading !== results.reloading) {
        setWasReloading(results.reloading);
        if (!results.reloading && !results.reloadFailed) setLoadedFor(asked);
    }
    if (!results.reloading && results.cards.length === 0 && loadedFor !== asked) setLoadedFor(asked);
    const resorting = results.reloading && loadedFor !== asked;
    // The games shown, or none, may be old: the page says so whether or not any of them are left to show.
    const stale = results.reloadFailed && (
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
    );
    switch (results.phase.name) {
        case "Loading":
            return (
                <>
                    <p className="bd-visually-hidden" role="status">
                        {words.loading}
                    </p>
                    {!row ? (
                        <ul className="bd-lib-grid" aria-hidden="true">
                            {Array.from({ length: PLACEHOLDER_ROWS }, (_, index) => (
                                // biome-ignore lint/suspicious/noArrayIndexKey: placeholders have no identity.
                                <li key={index} className="bd-lib-grid__item">
                                    <CoverPlaceholder index={index} />
                                </li>
                            ))}
                        </ul>
                    ) : table ? (
                        <TableSkeleton heading={heading} second={second} sort={results.sort.name} />
                    ) : (
                        <PhoneRowsSkeleton />
                    )}
                </>
            );
        case "Failed":
            return <FailedSection error={results.error} onRetry={onRetry} />;
        case "Empty":
            return (
                <>
                    {stale}
                    <EmptyBlock>{results.query == null ? empty : words.noMatches(results.query)}</EmptyBlock>
                </>
            );
        default:
            return (
                <div
                    className={classes("bd-results", resorting && "bd-results--resorting")}
                    aria-busy={results.reloading || undefined}
                >
                    {/* The page's top-edge bar stands over the page, so the games stay put as it comes and goes. */}
                    {results.reloading && (
                        <>
                            <span className="bd-visually-hidden" role="progressbar" aria-label={words.loading} />
                            <ProgressBar />
                        </>
                    )}
                    {stale}
                    {table ? (
                        <LibraryTable
                            cards={results.cards}
                            heading={heading}
                            second={second}
                            sort={results.sort.name}
                            openPicker={openPicker}
                            onRowButton={onRowButton}
                            intent={intent}
                            pending={pending}
                        />
                    ) : (
                        <ul
                            className={classes("bd-lib-grid", row && "bd-lib-grid--rows")}
                            aria-label={heading}
                            tabIndex={-1}
                            data-focus-fallback=""
                        >
                            {results.cards.map((card, index) => (
                                <li key={card.id ?? `gone-${index}`} className="bd-lib-grid__item">
                                    <GameCard
                                        card={card}
                                        onList={onList}
                                        showRelease={showRelease}
                                        row={row}
                                        onPick={onPick}
                                        intent={intent}
                                        lazy={index >= 12}
                                    />
                                </li>
                            ))}
                            {Array.from({ length: pending }, (_, index) => (
                                <li
                                    // biome-ignore lint/suspicious/noArrayIndexKey: placeholders have no identity.
                                    key={`pending-${index}`}
                                    className="bd-lib-grid__item"
                                    aria-hidden="true"
                                >
                                    {row ? <PhoneRowPlaceholder index={index} /> : <CoverPlaceholder index={index} />}
                                </li>
                            ))}
                        </ul>
                    )}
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
