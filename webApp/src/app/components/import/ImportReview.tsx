// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder, ImportRowView, ImportView } from "braindance";
import { useEffect, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { PageHeading } from "../../router/PageHeading";
import { Button, ButtonLink } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { GameCover } from "./GameTile";
import { ImportBar } from "./ImportBar";
import { importStatuses, importStrings as words } from "./importStrings";
import { RowMenu } from "./RowMenu";
import "../ui/formControls.css";

/** How many rows show at first, and how many more each press adds. */
const PAGE = 20;

const kinds = ["Add", "Owned", "LeftOut"];

/** The most games that show all at once, with nothing to search and no chips. */
const FEW = 3;

/** A title as the search compares it: without its accents and its case. */
const folded = (text: string) => text.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase();

/** Who sees the games, one line, or one for each shelf when the two differ. */
function audienceLines(view: ImportView, adding: ImportRowView[]): string[] {
    const wishlist = adding.filter((row) => row.status === "wishlist").length;
    const collection = adding.length - wishlist;
    const forCollection = words.audience[view.collectionAudience] ?? "";
    const forWishlist = words.audience[view.wishlistAudience] ?? "";
    if (wishlist === 0) return [forCollection];
    if (collection === 0 || forCollection === forWishlist) return [forWishlist];
    return [words.forCollection(collection, forCollection), words.forWishlist(wishlist, forWishlist)];
}

/** A row is [fixed] when its game is in the collection already, so nothing about it can change. */
function Row({
    holder,
    row,
    fixed,
    onUse,
}: {
    holder: ImportHolder;
    row: ImportRowView;
    fixed: boolean;
    /** Told before the row's menu changes it, which can move it out of the list. */
    onUse: () => void;
}) {
    const leftOut = row.kind === "LeftOut";
    const status = importStatuses.find((option) => option.value === row.status);
    const game = row.game;
    return (
        <li className="bd-import-row" data-game={game.id}>
            <span className="bd-import-row__cover">
                <GameCover game={game} sizes="48px" />
            </span>
            <span className="bd-import-row__text">
                <span className="bd-import-row__name">{game.title}</span>
                <span className="bd-import-row__note">{game.labelValue ?? words.yearUnknown}</span>
                {row.leavesWishlist && <span className="bd-import-row__note">{words.movesFromWishlist}</span>}
                {row.kind === "Owned" && <span className="bd-import-row__note">{words.alreadyYours}</span>}
            </span>
            <span className="bd-import-row__status">
                <Icon name={leftOut ? "close" : (status?.icon ?? "library")} size={14} strokeWidth={2} />
                {leftOut ? words.leftOut : status?.name}
            </span>
            {fixed ? (
                <span />
            ) : (
                <RowMenu
                    game={game.title}
                    leftOut={leftOut}
                    onStatus={(value) => {
                        onUse();
                        holder.change(game.id, value);
                    }}
                    onPutBack={() => {
                        onUse();
                        holder.putBack(game.id);
                    }}
                />
            )}
        </li>
    );
}

/** Step 4: every game before it is saved, and the only way to start saving. */
export function ImportReview({ holder, view }: { holder: ImportHolder; view: ImportView }) {
    const app = useApp();
    const [chosen, setChosen] = useState("Add");
    const [limit, setLimit] = useState(PAGE);
    const [query, setQuery] = useState("");
    // The game whose menu was used last, and its place in the list then.
    const used = useRef<{ id: number; at: number } | null>(null);
    const list = useRef<HTMLUListElement>(null);
    const listTitle = useRef<HTMLHeadingElement>(null);
    // biome-ignore lint/correctness/useExhaustiveDependencies: [view.rows] is what a used menu changes.
    useEffect(() => {
        const last = used.current;
        used.current = null;
        if (!last || list.current?.querySelector(`[data-game="${last.id}"]`)) return;
        // The row left the list with the focus on it: the menu now in its place takes it.
        const menus = list.current?.querySelectorAll<HTMLElement>(".bd-import-menu > button");
        (menus?.[Math.min(last.at, menus.length - 1)] ?? listTitle.current)?.focus();
    }, [view.rows]);
    const of = (kind: string) => view.rows.filter((row) => row.kind === kind);
    const adding = of("Add");
    const searchable = view.rows.length > FEW;
    const shownKinds = kinds.filter((kind) => of(kind).length > 0);
    const kind = shownKinds.includes(chosen) ? chosen : (shownKinds[0] ?? "Add");
    const all = searchable ? of(kind) : view.rows;
    const sought = searchable ? query.trim() : "";
    const titled = (row: ImportRowView) => folded(row.game.title).includes(folded(sought));
    const rows = all.filter(titled);
    const found = () => {
        if (!sought) return "";
        if (rows.length > 0) return words.matches(rows.length, all.length);
        return view.rows.some(titled) ? words.noTitleHere(sought, words.chips[kind] ?? "") : words.noTitle(sought);
    };
    const tooMany = view.overBy > 0;
    const nothing = adding.length === 0;
    const allOwned = nothing && of("LeftOut").length === 0;
    const [title, lead] = tooMany
        ? [words.tooManyTitle, words.tooManyLead]
        : allOwned
          ? [words.allOwnedTitle, words.allOwnedLead]
          : nothing
            ? [words.nothingTitle, of("Owned").length > 0 ? words.nothingMixedLead : words.nothingLead]
            : [words.ready(adding.length), words.readyLead];
    return (
        <>
            <div className="bd-import-head">
                <PageHeading className="bd-import-head__title">{title}</PageHeading>
                <p>{lead}</p>
            </div>
            {view.unchecked && (
                <p className="bd-import-notice" role="alert">
                    <Icon name="info" size={18} strokeWidth={1.8} />
                    {words.unchecked}
                </p>
            )}
            {tooMany && (
                <div className="bd-import-notice" role="alert">
                    <Icon name="info" size={18} strokeWidth={1.8} />
                    <div>
                        <strong>{words.pastLimit(view.held + view.newGames - view.overBy)}</strong>
                        <p>{words.pastLimitBody(view.held, view.newGames, view.overBy)}</p>
                    </div>
                </div>
            )}
            {!nothing && (
                <div className="bd-import-fact">
                    <h2>{words.audienceTitle}</h2>
                    <div>
                        {audienceLines(view, adding).map((line) => (
                            <p key={line}>{line}</p>
                        ))}
                    </div>
                    <ButtonLink to={app.routes.settingsPart("Profile")}>{words.change}</ButtonLink>
                </div>
            )}
            <div className="bd-import-find">
                <h2 ref={listTitle} className="bd-import-subtitle" tabIndex={-1}>
                    {words.yourGames}
                </h2>
                {searchable && (
                    <div className="bd-field">
                        <label className="bd-field__label" htmlFor="bd-import-find">
                            {words.findLabel}
                        </label>
                        <div className="bd-import-search">
                            <Icon name="search" size={18} strokeWidth={1.8} />
                            <input
                                className="bd-field__input"
                                id="bd-import-find"
                                type="search"
                                placeholder={words.searchPlaceholder}
                                autoComplete="off"
                                value={query}
                                onChange={(event) => {
                                    setQuery(event.target.value);
                                    setLimit(PAGE);
                                }}
                            />
                        </div>
                    </div>
                )}
            </div>
            {searchable && (
                <div className="bd-import-chips">
                    {shownKinds.map((option) => (
                        <button
                            key={option}
                            type="button"
                            className={classes("bd-chip", option === kind && "is-selected")}
                            aria-label={`${words.chips[option]}, ${words.count(of(option).length)}`}
                            aria-pressed={option === kind}
                            onClick={() => {
                                setChosen(option);
                                setLimit(PAGE);
                            }}
                        >
                            {option === kind && <Icon name="check" size={16} strokeWidth={2.2} />}
                            {words.chips[option]} <span className="bd-numeral">{words.count(of(option).length)}</span>
                        </button>
                    ))}
                </div>
            )}
            {searchable && (
                <p className={sought ? "bd-import-found" : "bd-visually-hidden"} role="status">
                    {found()}
                </p>
            )}
            <ul ref={list} className="bd-import-rows">
                {rows.slice(0, limit).map((row, at) => (
                    <Row
                        key={row.game.id}
                        holder={holder}
                        row={row}
                        fixed={row.kind === "Owned" && !view.wishlisted.includes(row.game.id)}
                        onUse={() => {
                            used.current = { id: row.game.id, at };
                        }}
                    />
                ))}
            </ul>
            {rows.length > limit && (
                <div className="bd-import-more">
                    <p>{words.showing(limit, rows.length)}</p>
                    <Button onClick={() => setLimit(limit + PAGE)}>{words.loadMore}</Button>
                </div>
            )}
            <ImportBar
                status={
                    <p>
                        {view.checking ? (
                            words.checking
                        ) : tooMany ? (
                            <>
                                <strong>{words.tooManyBar(view.overBy)}</strong> {words.tooManyBarHint}
                            </>
                        ) : (
                            <strong>{words.nothingSaved}</strong>
                        )}
                    </p>
                }
            >
                <Button onClick={() => holder.back()}>{words.back}</Button>
                {nothing ? (
                    <ButtonLink to={app.routes.library()} variant="primary">
                        {words.goToLibrary}
                    </ButtonLink>
                ) : (
                    <Button variant="primary" disabled={view.checking || tooMany} onClick={() => holder.startImport()}>
                        {words.importCount(adding.length)}
                    </Button>
                )}
            </ImportBar>
        </>
    );
}
