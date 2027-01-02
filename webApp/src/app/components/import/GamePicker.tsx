// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { GameCard, ImportHolder, ImportView } from "braindance";
import { useEffect, useRef, useState } from "react";
import { useObservable } from "../../bridge/useObservable";
import { PageHeading } from "../../router/PageHeading";
import { Button } from "../ui/Button";
import { Icon } from "../ui/Icon";
import { FailedSection } from "../ui/SectionNotice";
import { Skeleton } from "../ui/Skeleton";
import "../ui/formControls.css";
import { GameTile } from "./GameTile";
import { ImportBar } from "./ImportBar";
import { importPlatforms, importStrings as words } from "./importStrings";

const SKELETONS = [0, 1, 2, 3, 4, 5];

/** A heading over words that say what did not come, with a way to ask again. */
function Missing({
    title,
    body,
    again,
    onAgain,
}: {
    title: string;
    body: string;
    again?: string;
    onAgain: () => void;
}) {
    return (
        <div className="bd-import-missing" role="alert">
            <h2 className="bd-import-subtitle">{title}</h2>
            <p>{body}</p>
            {again && <Button onClick={onAgain}>{again}</Button>}
        </div>
    );
}

function TileSkeletons() {
    return (
        <ul className="bd-import-grid" aria-hidden="true">
            {SKELETONS.map((tile) => (
                <li key={tile}>
                    <Skeleton className="bd-import-skeleton" />
                </li>
            ))}
        </ul>
    );
}

/** Step 1, the second part: the games of one place, picked by their covers from the popular ones or a search. */
export function GamePicker({ holder, view }: { holder: ImportHolder; view: ImportView }) {
    const search = useObservable(holder.search.state);
    const place = importPlatforms[view.platform ?? "Elsewhere"] ?? importPlatforms.Elsewhere;
    const [onlyPicks, setOnlyPicks] = useState(false);
    // How often Continue was pressed with something missing: each time, focus goes to the message.
    const [asked, setAsked] = useState(0);
    const alert = useRef<HTMLParagraphElement>(null);
    const content = useRef<HTMLDivElement>(null);
    const head = useRef<HTMLDivElement>(null);
    // The tile that was taken back in the view of the picks with the focus on it, and its place then.
    const takenBack = useRef<{ id: number; at: number } | null>(null);
    // Whether the next games were asked for by a press whose answer is still to be seen.
    const askedForMore = useRef(false);
    const moreFailed = useRef<HTMLDivElement>(null);
    const picked = new Set(view.picks.map((game) => game.id));
    const owned = new Set(view.owned);
    const wishlisted = new Set(view.wishlisted);
    const missing = asked > 0 && view.picks.length === 0;
    // Once something is picked, the message is answered. Taking the last pick back does not bring it back.
    if (asked > 0 && view.picks.length > 0) setAsked(0);
    // The view of the picks goes with the last of them, so the next pick does not bring it back.
    if (onlyPicks && view.picks.length === 0) setOnlyPicks(false);
    const failed = search.phase.name === "Failed" || search.more.name === "Failed";
    const popularFailed = view.popularFailed;

    // The failure takes the place of the button that was pressed, and is taller than it, so the bar would cover its
    // lower part and Try again. The root's scroll padding keeps it clear of the bar.
    useEffect(() => {
        if (search.more.name !== "Failed" || !askedForMore.current) return;
        askedForMore.current = false;
        moreFailed.current?.scrollIntoView?.({ block: "nearest" });
    }, [search.more.name]);

    // So does a search's last word, that it failed or found nothing: it comes under the field, where on a phone the bar
    // stands. Only as it comes, so that returning to the page does not move it.
    const lastPhase = useRef(search.phase.name);
    useEffect(() => {
        const phase = search.phase.name;
        if (phase !== lastPhase.current && (phase === "Failed" || phase === "Empty")) {
            content.current?.querySelector(".bd-import-missing")?.scrollIntoView?.({ block: "nearest" });
        }
        lastPhase.current = phase;
    }, [search.phase.name]);

    useEffect(() => {
        if (asked > 0) alert.current?.focus();
    }, [asked]);

    useEffect(() => {
        const last = takenBack.current;
        if (!last || view.picks.some((pick) => pick.id === last.id)) return;
        takenBack.current = null;
        const focused = document.activeElement;
        if (content.current?.contains(focused) && !focused?.matches(":disabled")) return;
        // The tile left with the focus on it: the one now in its place takes it, or else the heading. With the last pick
        // the view of the picks goes too, and what shows instead may have neither, so the page's heading takes it.
        const tiles = content.current?.querySelectorAll<HTMLElement>("input:enabled");
        const next = tiles?.[Math.min(last.at, tiles.length - 1)];
        const heading = content.current?.querySelector<HTMLElement>("#bd-import-covers");
        (next ?? heading ?? head.current?.querySelector("h1"))?.focus();
    }, [view.picks]);

    // What failed for lack of a connection is asked again when it is back.
    useEffect(() => {
        const retry = () => {
            if (failed) holder.search.retry();
            if (popularFailed) holder.loadPopular();
        };
        window.addEventListener("online", retry);
        return () => window.removeEventListener("online", retry);
    }, [holder, failed, popularFailed]);

    const note = (game: GameCard) => {
        if (owned.has(game.id)) return words.inLibrary;
        if (picked.has(game.id)) return words.picked;
        if (wishlisted.has(game.id)) return words.onWishlist;
        return game.labelValue ?? words.yearUnknown;
    };
    const grid = (games: GameCard[]) => (
        <fieldset className="bd-import-group" aria-labelledby="bd-import-covers">
            <ul className="bd-import-grid">
                {games.map((game) => (
                    <GameTile
                        key={game.id}
                        game={game}
                        picked={picked.has(game.id)}
                        owned={owned.has(game.id)}
                        note={note(game)}
                        onToggle={(id) => {
                            if (showPicks && content.current?.contains(document.activeElement)) {
                                takenBack.current = { id, at: view.picks.findIndex((pick) => pick.id === id) };
                            }
                            holder.toggle(id);
                        }}
                    />
                ))}
            </ul>
        </fieldset>
    );
    const heading = (text: string) => (
        <h2 className="bd-import-subtitle" id="bd-import-covers" tabIndex={-1} aria-live="polite">
            {text}
        </h2>
    );

    const popular = () => {
        if (popularFailed) {
            return (
                <Missing
                    title={words.popularFailed}
                    body={words.popularFailedBody}
                    again={words.loadAgain}
                    onAgain={() => holder.loadPopular()}
                />
            );
        }
        return (
            <>
                {heading((view.popularOfAll ? importPlatforms.Elsewhere?.popular : place?.popular) ?? "")}
                {view.popular ? grid(view.popular) : <TileSkeletons />}
            </>
        );
    };

    const results = () => {
        const query = search.query ?? "";
        switch (search.phase.name) {
            case "Loading":
                return (
                    <>
                        {heading(words.searching)}
                        <TileSkeletons />
                    </>
                );
            case "Empty":
                return (
                    <div className="bd-import-missing" aria-live="polite">
                        <h2 className="bd-import-subtitle">{words.noGame(query)}</h2>
                        <p>{words.noGameHint}</p>
                    </div>
                );
            case "Failed":
                return navigator.onLine ? (
                    <Missing
                        title={words.searchFailed}
                        body={words.searchFailedBody}
                        again={words.tryAgain}
                        onAgain={() => holder.search.retry()}
                    />
                ) : (
                    <Missing title={words.offline} body={words.offlineBody} onAgain={() => {}} />
                );
            default:
                return (
                    <>
                        {heading(
                            search.complete
                                ? words.found(search.loadedCount, query)
                                : words.foundSoFar(search.loadedCount),
                        )}
                        {grid(search.games)}
                        {search.more.name === "Failed" ? (
                            <div ref={moreFailed}>
                                <FailedSection
                                    error={search.moreError}
                                    onRetry={() => {
                                        askedForMore.current = true;
                                        holder.search.retry();
                                    }}
                                />
                            </div>
                        ) : (
                            !search.complete && (
                                <div className="bd-import-more">
                                    <Button
                                        busy={search.more.name === "Loading"}
                                        onClick={() => {
                                            askedForMore.current = true;
                                            holder.search.loadMore();
                                        }}
                                    >
                                        {words.loadMore}
                                    </Button>
                                </div>
                            )
                        )}
                    </>
                );
        }
    };

    const showPicks = onlyPicks && view.picks.length > 0;
    return (
        <>
            <div className="bd-import-head" ref={head}>
                <PageHeading className="bd-import-head__title">{place?.title}</PageHeading>
                <p>{place?.lead}</p>
            </div>
            {place?.where && (
                <details className="bd-import-where">
                    <summary>
                        {place.where.question}
                        <Icon name="chevronDown" size={16} strokeWidth={2} />
                    </summary>
                    {place.where.steps.map((step) => (
                        <p key={step}>{step}</p>
                    ))}
                </details>
            )}
            <form
                className="bd-field"
                onSubmit={(event) => {
                    event.preventDefault();
                    holder.search.submit();
                }}
            >
                <label className="bd-field__label" htmlFor="bd-import-search">
                    {words.searchLabel}
                </label>
                <div className="bd-import-search">
                    <Icon name="search" size={18} strokeWidth={1.8} />
                    <input
                        className="bd-field__input"
                        id="bd-import-search"
                        type="search"
                        placeholder={words.searchPlaceholder}
                        autoComplete="off"
                        maxLength={holder.search.maxLength}
                        enterKeyHint="search"
                        value={search.text}
                        onChange={(event) => {
                            setOnlyPicks(false);
                            holder.search.setText(event.target.value);
                        }}
                    />
                </div>
            </form>
            <div ref={content} className="bd-import-games">
                {showPicks ? (
                    <>
                        {heading(words.yourPicks(view.picks.length))}
                        {grid(view.picks)}
                    </>
                ) : search.phase.name === "Idle" ? (
                    popular()
                ) : (
                    results()
                )}
            </div>
            {view.canMatch && (
                <section className="bd-import-faster">
                    <h2 className="bd-import-subtitle">{words.fasterTitle}</h2>
                    <button type="button" className="bd-import-way" onClick={() => holder.openSource("Paste")}>
                        <span className="bd-import-way__text">
                            <span className="bd-import-way__name">{words.pasteWay}</span>
                            <span className="bd-import-way__body">{words.pasteWayBody}</span>
                        </span>
                        <Icon name="chevronRight" size={18} strokeWidth={2} />
                    </button>
                </section>
            )}
            <ImportBar
                status={
                    missing ? (
                        <p ref={alert} tabIndex={-1} role="alert" className="bd-import-alert">
                            <Icon name="alert" size={16} strokeWidth={2} />
                            {words.pickOne}
                        </p>
                    ) : view.picks.length === 0 ? (
                        <p>{words.nothingPicked}</p>
                    ) : (
                        <p>
                            <strong>{words.pickedCount(view.picks.length)}</strong>{" "}
                            <button type="button" className="bd-import-link" onClick={() => setOnlyPicks(!showPicks)}>
                                {showPicks ? words.pickMore : words.seeThem}
                            </button>
                        </p>
                    )
                }
            >
                <Button onClick={() => holder.back()}>{words.back}</Button>
                <Button
                    variant="primary"
                    onClick={() => {
                        if (view.picks.length === 0) setAsked(asked + 1);
                        holder.next();
                    }}
                >
                    {words.continue}
                </Button>
            </ImportBar>
        </>
    );
}
