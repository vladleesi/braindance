// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { GameCard, ImportHolder, ImportRowView, ImportView } from "braindance";
import { type ReactNode, useEffect, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { PageHeading } from "../../router/PageHeading";
import { Button, ButtonLink } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { ChangeGame } from "./ChangeGame";
import { NotImported } from "./DownloadRows";
import { rowsNotImported, rowsWithoutGame } from "./download";
import { fileStrings } from "./fileStrings";
import { GameCover } from "./GameTile";
import { copyWords } from "./givenCopy";
import { ImportBar } from "./ImportBar";
import { ImportListFacts } from "./ImportListFacts";
import { importStatuses, importStrings as words } from "./importStrings";
import { listDraft } from "./listDraft";
import { isListed, type LostTitle, lostTitles, placeName } from "./lostTitles";
import { RowMenu } from "./RowMenu";
import { canBeWrittenOver, comesAlong } from "./rowWords";
import "../ui/formControls.css";

/** How many rows show at first, and how many more each press adds. */
const PAGE = 20;

const kinds = ["Add", "Owned", "LeftOut"];

/** The most games that show all at once, with nothing to search and no chips. */
const FEW = 3;

/** A long import says how long saving takes: the server takes 100 games at a time, 5 requests at once, then 12 a minute. */
const LONG = 1000;
const savingMinutes = (total: number) => Math.ceil((Math.ceil(total / 100) - 5) / 12);

/** A title as the search compares it: without its accents and its case. */
const folded = (text: string) => text.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase();

/** Who sees the games, one line, or one for each shelf when the two differ. */
function audienceLines(view: ImportView, sent: ImportRowView[]): string[] {
    const wishlist = sent.filter((row) => row.status === "wishlist").length;
    const collection = sent.length - wishlist;
    const forCollection = words.audience[view.collectionAudience] ?? "";
    const forWishlist = words.audience[view.wishlistAudience] ?? "";
    if (wishlist === 0) return [forCollection];
    if (collection === 0 || forCollection === forWishlist) return [forWishlist];
    return [words.forCollection(collection, forCollection), words.forWishlist(wishlist, forWishlist)];
}

/** A row is [fixed] when its game is in the collection already, so nothing about what is saved of it can change. */
function Row({
    holder,
    row,
    fixed,
    typed,
    onUse,
    onChangeGame,
    changing,
    fromFile,
    replacing,
}: {
    holder: ImportHolder;
    row: ImportRowView;
    fixed: boolean;
    /** What the list calls the game, when that is not its name here. */
    typed: string | null;
    /** Told before the row's menu changes it, which can move it out of the list. */
    onUse: () => void;
    /** Nothing for a picked game. */
    onChangeGame: (() => void) | null;
    /** What is open under the row to change its game. */
    changing: ReactNode;
    fromFile: boolean;
    /** Whether games of the library take what the file says. */
    replacing: boolean;
}) {
    const leftOut = row.kind === "LeftOut";
    const status = importStatuses.find((option) => option.value === row.status);
    const game = row.game;
    const plays = row.imported?.plays ?? 0;
    // A game that is in the library already keeps what it has, unless the player had the file written over it. A pasted
    // list brings only what the review says of all its titles at once.
    const takes = fromFile && !leftOut && (row.kind !== "Owned" || replacing);
    const along = row.imported && takes ? comesAlong(row.imported) : "";
    return (
        <li className="bd-import-row" data-game={game.id} data-key={`game-${game.id}`}>
            <span className="bd-import-row__cover">
                <GameCover game={game} sizes="48px" />
            </span>
            <span className="bd-import-row__text">
                <span className="bd-import-row__name">{game.title}</span>
                <span className="bd-import-row__note">{game.labelValue ?? words.yearUnknown}</span>
                {row.leavesWishlist && <span className="bd-import-row__note">{words.movesFromWishlist}</span>}
                {row.kind === "Owned" && !(replacing && canBeWrittenOver(row)) && (
                    <span className="bd-import-row__note">{words.alreadyYours}</span>
                )}
                {plays > 1 && (
                    <span className="bd-import-row__note">
                        {fromFile ? fileStrings.playsOn(plays) : words.review.onLines(plays)}
                    </span>
                )}
                {typed && (
                    <span className="bd-import-row__note">
                        {fromFile ? fileStrings.inFile(typed) : words.review.inList(typed)}
                    </span>
                )}
                {along && <span className="bd-import-row__note">{along}</span>}
            </span>
            <span className="bd-import-row__status">
                <Icon name={leftOut ? "close" : (status?.icon ?? "library")} size={14} strokeWidth={2} />
                {leftOut ? words.leftOut : status?.name}
            </span>
            {fixed && !onChangeGame ? (
                <span />
            ) : (
                <RowMenu
                    game={game.title}
                    leftOut={leftOut}
                    onStatus={
                        fixed
                            ? null
                            : (value) => {
                                  onUse();
                                  holder.change(game.id, value);
                              }
                    }
                    onPutBack={() => {
                        onUse();
                        holder.putBack(game.id);
                    }}
                    onChangeGame={onChangeGame}
                />
            )}
            {changing}
        </li>
    );
}

/** A title of the list without a game: why, and the search when it can still get one. */
function LostRow({
    title,
    place,
    onSearch,
    searching,
}: {
    title: LostTitle;
    place: string;
    onSearch: () => void;
    searching: ReactNode;
}) {
    return (
        <li className="bd-import-row bd-import-row--lost" data-key={`line-${title.row}`}>
            <span className="bd-import-row__cover" />
            <span className="bd-import-row__text">
                <span className="bd-import-row__name">{title.name}</span>
                <span className="bd-import-row__note">{place}</span>
            </span>
            <span className="bd-import-row__status">
                <Icon name="close" size={14} strokeWidth={2} />
                {words.review.reasons[title.reason]}
            </span>
            {title.question ? (
                <Button aria-label={words.match.searchFor(title.name)} onClick={onSearch}>
                    {words.match.search}
                </Button>
            ) : (
                <span />
            )}
            {searching}
        </li>
    );
}

/** Step 4: every game before it is saved, and the only way to start saving. */
export function ImportReview({ holder, view }: { holder: ImportHolder; view: ImportView }) {
    const app = useApp();
    const [chosen, setChosen] = useState("Add");
    const [limit, setLimit] = useState(PAGE);
    const [query, setQuery] = useState("");
    // The row under which another game is being looked for, by its key.
    const [finding, setFinding] = useState<string | null>(null);
    const closed = useRef<string | null>(null);
    // The game last chosen for a row, to say where it went when that is out of sight.
    const [moved, setMoved] = useState<number | null>(null);
    // The game whose menu was used last, and its place in the list then. No game for a title that got one.
    const used = useRef<{ id: number | null; at: number } | null>(null);
    const list = useRef<HTMLUListElement>(null);
    const listTitle = useRef<HTMLHeadingElement>(null);
    // biome-ignore lint/correctness/useExhaustiveDependencies: [view.rows] is what a used menu or a new game changes.
    useEffect(() => {
        const last = used.current;
        if (!last) return;
        // A new game moves to "Already yours" only once the library was asked about it.
        if (!view.checking) used.current = null;
        if (last.id !== null && list.current?.querySelector(`[data-game="${last.id}"]`)) return;
        const focused = document.activeElement;
        const elsewhere = focused !== document.body && focused !== listTitle.current;
        if (focused && elsewhere && !list.current?.contains(focused)) return;
        // The row left the list with the focus on it: the menu now in its place takes it.
        const menus = list.current?.querySelectorAll<HTMLElement>(".bd-import-menu > button");
        const next = last.id === null ? null : menus?.[Math.min(last.at, menus.length - 1)];
        (next ?? listTitle.current)?.focus();
    }, [view.rows, view.checking]);
    // A search closed without a change gives the focus back to its row.
    useEffect(() => {
        const key = closed.current;
        closed.current = null;
        if (finding === null && key) list.current?.querySelector<HTMLElement>(`[data-key="${key}"] button`)?.focus();
    }, [finding]);
    const draft = listDraft(holder);
    const listed = isListed(view);
    const fromFile = listed && draft.source === "file";
    const lost = lostTitles(view, draft);
    // A file says these things row by row. An answer of Wishlist takes neither.
    const answer = listed ? draft.choices?.statusOfAll : view.status;
    const given = fromFile || answer === "wishlist" ? "" : copyWords(draft.copy);
    const of = (kind: string) => view.rows.filter((row) => row.kind === kind);
    const countOf = (kind: string) => of(kind).length + (kind === "LeftOut" ? lost.length : 0);
    const adding = of("Add");
    const searchable = view.rows.length + lost.length > FEW;
    const shownKinds = kinds.filter((kind) => countOf(kind) > 0);
    const kind = shownKinds.includes(chosen) ? chosen : (shownKinds[0] ?? "Add");
    const sought = searchable ? query.trim() : "";
    const titled = (name: string) => folded(name).includes(folded(sought));
    const all = searchable ? of(kind) : view.rows;
    const rows = all.filter((row) => titled(row.game.title));
    const allLost = searchable && kind !== "LeftOut" ? [] : lost;
    const titles = allLost.filter((title) => titled(title.name));
    const total = rows.length + titles.length;
    const found = () => {
        if (!sought) return "";
        if (total > 0) return words.matches(total, all.length + allLost.length);
        const elsewhere = view.rows.some((row) => titled(row.game.title)) || lost.some((title) => titled(title.name));
        return elsewhere ? words.noTitleHere(sought, words.chips[kind] ?? "") : words.noTitle(sought);
    };

    const open = (key: string) => {
        holder.search.clear();
        setFinding(key);
    };
    const close = (key: string) => {
        closed.current = key;
        setFinding(null);
    };
    const changeGame = (row: ImportRowView, at: number, game: GameCard) => {
        if (game.id === row.game.id) return close(`game-${game.id}`);
        used.current = { id: row.game.id, at };
        setFinding(null);
        setMoved(game.id);
        holder.changeGame(row.game.id, game.id);
    };
    const giveGame = (title: LostTitle, game: GameCard) => {
        used.current = { id: null, at: 0 };
        setFinding(null);
        setMoved(game.id);
        holder.choose(title.row, game.id);
    };
    const gone = searchable && !view.checking ? view.rows.find((row) => row.game.id === moved) : undefined;
    const movedNote =
        gone && gone.kind !== kind ? words.review.movedTo(gone.game.title, words.chips[gone.kind] ?? "") : "";
    const showLeftOut = () => {
        setMoved(null);
        setChosen("LeftOut");
        setQuery("");
        setLimit(PAGE);
        listTitle.current?.scrollIntoView?.({ block: "start" });
        listTitle.current?.focus({ preventScroll: true });
    };
    const tooMany = view.overBy > 0;
    const nothing = adding.length === 0;
    // Games of the library that take what the file says, which are imported too.
    const updating = view.replacing ? view.rows.filter(canBeWrittenOver) : [];
    const sent = [...adding, ...updating];
    const sending = sent.length;
    const leftOut = of("LeftOut").length;
    const allOwned = nothing && leftOut === 0 && lost.length === 0;
    const nothingLead = () => {
        if (leftOut > 0) return of("Owned").length > 0 ? words.nothingMixedLead : words.nothingLead;
        return lost.some((title) => title.question) ? words.review.nothingFoundLead : words.review.nothingAnsweredLead;
    };
    const ownedListLead = fromFile ? fileStrings.review.allOwnedLead : words.review.allOwnedLead;
    const [title, lead] = tooMany
        ? [words.tooManyTitle, words.tooManyLead]
        : sending > 0
          ? [words.ready(sending), words.readyLead]
          : allOwned
            ? [words.allOwnedTitle, listed ? ownedListLead : words.allOwnedLead]
            : [words.nothingTitle, nothingLead()];
    return (
        <>
            <div className="bd-import-head">
                <PageHeading className="bd-import-head__title">{title}</PageHeading>
                <p>{lead}</p>
                {sending > LONG && <p>{words.review.takes(savingMinutes(sending))}</p>}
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
            <div className="bd-import-checks">
                {listed && (
                    <ImportListFacts
                        holder={holder}
                        view={view}
                        draft={draft}
                        lost={lost}
                        leftOut={leftOut}
                        onShowLeftOut={showLeftOut}
                    />
                )}
                {given && (
                    <div className="bd-import-fact">
                        <h2>{words.optional.heading}</h2>
                        <div>
                            <p>{given}</p>
                        </div>
                    </div>
                )}
                {sending > 0 && (
                    <div className="bd-import-fact">
                        <h2>{words.audienceTitle}</h2>
                        <div>
                            {audienceLines(view, sent).map((line) => (
                                <p key={line}>{line}</p>
                            ))}
                        </div>
                        <ButtonLink to={app.routes.settingsPart("Profile")}>{words.change}</ButtonLink>
                    </div>
                )}
            </div>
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
                            aria-label={`${words.chips[option]}, ${words.count(countOf(option))}`}
                            aria-pressed={option === kind}
                            onClick={() => {
                                setMoved(null);
                                setChosen(option);
                                setLimit(PAGE);
                            }}
                        >
                            {option === kind && <Icon name="check" size={16} strokeWidth={2.2} />}
                            {words.chips[option]} <span className="bd-numeral">{words.count(countOf(option))}</span>
                        </button>
                    ))}
                </div>
            )}
            {searchable && (
                <p className={sought ? "bd-import-found" : "bd-visually-hidden"} role="status">
                    {found()}
                </p>
            )}
            {listed && (
                <p className={movedNote ? "bd-import-found" : "bd-visually-hidden"} role="status">
                    {movedNote}
                </p>
            )}
            <ul ref={list} className="bd-import-rows">
                {rows.slice(0, limit).map((row, at) => {
                    const key = `game-${row.game.id}`;
                    const question = listed ? view.questions.find((asked) => asked.choice?.id === row.game.id) : null;
                    const typed = question?.title;
                    return (
                        <Row
                            key={key}
                            holder={holder}
                            row={row}
                            fixed={row.kind === "Owned" && !view.wishlisted.includes(row.game.id)}
                            typed={typed && typed.toLowerCase() !== row.game.title.toLowerCase() ? typed : null}
                            fromFile={fromFile}
                            replacing={view.replacing}
                            onUse={() => {
                                used.current = { id: row.game.id, at };
                            }}
                            onChangeGame={listed ? () => open(key) : null}
                            changing={
                                finding === key && (
                                    <ChangeGame
                                        holder={holder}
                                        name={`bd-import-${key}`}
                                        title={row.game.title}
                                        offered={(question?.games ?? []).filter((game) => game.id !== row.game.id)}
                                        onPick={(game) => changeGame(row, at, game)}
                                        onClose={() => close(key)}
                                    />
                                )
                            }
                        />
                    );
                })}
                {titles.slice(0, Math.max(0, limit - rows.length)).map((title) => {
                    const key = `line-${title.row}`;
                    return (
                        <LostRow
                            key={key}
                            title={title}
                            place={placeName(draft, title.row)}
                            onSearch={() => open(key)}
                            searching={
                                finding === key && (
                                    <ChangeGame
                                        holder={holder}
                                        name={`bd-import-${key}`}
                                        title={title.name}
                                        offered={title.question?.games ?? []}
                                        onPick={(game) => giveGame(title, game)}
                                        onClose={() => close(key)}
                                    />
                                )
                            }
                        />
                    );
                })}
            </ul>
            {total > limit && (
                <div className="bd-import-more">
                    <p>{words.showing(limit, total)}</p>
                    <Button onClick={() => setLimit(limit + PAGE)}>{words.loadMore}</Button>
                </div>
            )}
            {/* With nothing to import no result follows, which is where a file's rows are taken from otherwise. */}
            {fromFile && sending === 0 && (
                <NotImported
                    draft={draft}
                    rows={() => rowsNotImported(holder, view, draft, rowsWithoutGame(view, draft))}
                />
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
                {sending === 0 ? (
                    <ButtonLink to={app.routes.library()} variant="primary">
                        {words.goToLibrary}
                    </ButtonLink>
                ) : (
                    <Button
                        variant="primary"
                        disabled={view.checking || tooMany}
                        onClick={() => {
                            draft.unmatched = lost.length;
                            draft.lost = rowsWithoutGame(view, draft);
                            holder.startImport();
                        }}
                    >
                        {words.importCount(sending)}
                    </Button>
                )}
            </ImportBar>
        </>
    );
}
