// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder, ImportQuestionView, ImportView } from "braindance";
import { useEffect, useRef, useState } from "react";
import { PageHeading } from "../../router/PageHeading";
import { Button } from "../ui/Button";
import { Chip } from "../ui/Chip";
import "../ui/formControls.css";
import { afterPaint } from "./afterPaint";
import { DownloadRows } from "./DownloadRows";
import { rowsBehind } from "./download";
import { fileStrings } from "./fileStrings";
import { GameOption } from "./GameOption";
import { ImportBar } from "./ImportBar";
import { LookUpProgress, useLookUpWhenOnline, useStopWords } from "./ImportLookUp";
import { importStrings as words } from "./importStrings";
import { type ListDraft, listDraft } from "./listDraft";
import { placeName } from "./lostTitles";
import { MatchSearch } from "./MatchSearch";
import { NothingFits } from "./NothingFits";
import { rowFacts } from "./rowWords";
import { useAlive } from "./useAlive";

/** How many titles show at first, and how many more each time. */
const PAGE = 20;
const KINDS = ["choose", "not_found", "unavailable"];

const isOpen = (question: ImportQuestionView) => !question.choice && !question.leftOut;

/** How the page names a title and says where it is: by the lines of a list, or the rows of a file. */
interface Titles {
    /** The title, or its place when the list holds only a game's number. */
    nameOf(question: ImportQuestionView): string;
    lineOf(question: ImportQuestionView): string;
}

function titlesOf(draft: ListDraft): Titles {
    const rows = draft.source === "file" ? new Map(draft.rows.map((row) => [row.row, row])) : null;
    return {
        nameOf: (question) => question.title ?? placeName(draft, question.row),
        lineOf: (question) => {
            const times = question.rows;
            const onMany = draft.source === "file" ? fileStrings.onRows(times) : words.match.onLines(times);
            const row = rows?.get(question.row);
            return [placeName(draft, question.row), times > 1 ? onMany : "", ...(row ? rowFacts(row) : [])]
                .filter(Boolean)
                .join(times > 1 && !row ? ", " : " · ");
        },
    };
}

/** A title that is not the open one: what was answered, and the way to answer. */
function ClosedTitle({
    question,
    titles,
    onOpen,
}: {
    question: ImportQuestionView;
    titles: Titles;
    onOpen: () => void;
}) {
    const choice = question.choice;
    const answer = choice
        ? `${choice.title} (${choice.labelValue ?? words.yearUnknown})`
        : question.leftOut
          ? words.match.leftOut
          : question.result === "choose"
            ? words.match.fits(question.games.length)
            : titles.lineOf(question);
    const name = titles.nameOf(question);
    const action = choice || question.leftOut ? "change" : "choose";
    const label =
        action === "change"
            ? words.match.changeFor(name)
            : question.result === "choose"
              ? words.match.chooseFor(name)
              : words.match.searchFor(name);
    return (
        <div className="bd-import-match__closed">
            <span className="bd-import-option__text">
                <span className="bd-import-row__name">{name}</span>
                <span className="bd-import-row__note">{answer}</span>
            </span>
            <Button aria-label={label} onClick={onOpen}>
                {action === "change"
                    ? words.match.change
                    : question.result === "choose"
                      ? words.match.choose
                      : words.match.search}
            </Button>
        </div>
    );
}

/** The one title being answered: the games that fit it, none of them, or another game found by search. */
function OpenTitle({
    holder,
    question,
    onChoose,
    onNext,
    titles,
}: {
    holder: ImportHolder;
    question: ImportQuestionView;
    /** Takes the game for the title, or none of them with null. */
    onChoose: (gameId: number | null) => void;
    /** Nothing when no other title waits. */
    onNext: (() => void) | null;
    titles: Titles;
}) {
    // A title nothing fits opens on its search.
    const offered = question.result === "choose";
    const [searching, setSearching] = useState(!offered);
    const name = `bd-import-match-${question.row}`;
    const heading = useRef<HTMLHeadingElement>(null);
    const choice = question.choice;
    const games =
        choice && !question.games.some((game) => game.id === choice.id) ? [...question.games, choice] : question.games;

    const search = () => {
        holder.search.clear();
        setSearching(true);
    };

    return (
        <div className="bd-import-match__open">
            <h2 ref={heading} id={`${name}-title`} className="bd-import-subtitle" tabIndex={-1}>
                {titles.nameOf(question)}
            </h2>
            <p className="bd-import-row__note">{titles.lineOf(question)}</p>
            <fieldset className="bd-import-options" aria-labelledby={`${name}-title`}>
                {games.map((game) => (
                    <GameOption
                        key={game.id}
                        name={name}
                        game={game}
                        checked={choice?.id === game.id}
                        onSelect={() => onChoose(game.id)}
                    />
                ))}
                {(offered || choice) && (
                    <label className="bd-import-option bd-import-option--none">
                        <span>{words.match.leaveIt}</span>
                        <input type="radio" name={name} checked={question.leftOut} onChange={() => onChoose(null)} />
                    </label>
                )}
            </fieldset>
            {searching ? (
                <MatchSearch
                    holder={holder}
                    name={`${name}-found`}
                    label={words.match.searchFor(titles.nameOf(question))}
                    onPick={(game) => {
                        onChoose(game.id);
                        setSearching(false);
                        heading.current?.focus();
                    }}
                />
            ) : (
                <Button variant="text" onClick={search}>
                    {words.match.searchAnother}
                </Button>
            )}
            {onNext && (
                <div>
                    <Button onClick={onNext}>{words.match.nextTitle}</Button>
                </div>
            )}
        </div>
    );
}

/** Step 3: the titles the server could not tell the game of. */
export function ImportMatch({ holder, view }: { holder: ImportHolder; view: ImportView }) {
    const of = (kind: string) => view.questions.filter((question) => question.result === kind);
    const kinds = KINDS.filter((kind) => of(kind).length > 0);
    const [chosen, setChosen] = useState<string | null>(null);
    const kind = chosen && kinds.includes(chosen) ? chosen : (kinds[0] ?? "choose");
    const shown = of(kind);
    // The row the player is at. Until there is one, the first title without an answer is open.
    const [at, setAt] = useState<number | null>(null);
    const current =
        shown.find((question) => question.row === at) ?? (kind === "choose" ? shown.find(isOpen) : undefined);
    const [limit, setLimit] = useState(PAGE);
    // How often a title was opened by a press: each time, it is brought into view and takes the focus.
    const [opened, setOpened] = useState(0);
    // Continue was pressed: putting a long list together comes after the button has shown it.
    const [going, setGoing] = useState(false);
    const alive = useAlive();
    const list = useRef<HTMLUListElement>(null);
    const open = view.questions.filter(isOpen);
    const waiting = (result: string) => open.filter((question) => question.result === result).length;
    const toPick = waiting("choose");
    // "To pick" counts what still is to be picked, the other chips all the titles of their kind.
    const inChip = (result: string) => (result === "choose" ? toPick : of(result).length);
    // How many of the titles that fit more than one game the player left out, once none of them waits any more.
    const givenUp =
        toPick === 0 ? view.questions.filter((question) => question.result === "choose" && question.leftOut).length : 0;
    // How many rows have their game without being asked about.
    const asked = view.questions.reduce((rows, question) => rows + question.rows, 0);
    const draft = listDraft(holder);
    const matched = draft.rows.length - asked;
    // What the review will list as left out: every title without a game, and the rows that were never looked up.
    const leftOut = view.questions.filter((question) => !question.choice).length + draft.leftOut.length;
    const titles = titlesOf(draft);
    // Not one title of the file is a game, and no row came with one.
    const nothingFits =
        draft.source === "file" &&
        matched === 0 &&
        view.questions.length > 0 &&
        view.questions.every((question) => question.result === "not_found" && !question.choice);
    const failed = useRef<HTMLParagraphElement>(null);
    // The next title without an answer after the open one, going round to the first.
    const following = current
        ? [...shown.slice(shown.indexOf(current) + 1), ...shown.slice(0, shown.indexOf(current))].find(isOpen)
        : undefined;
    useLookUpWhenOnline(holder, view.stop);
    const stopped = useStopWords(view);
    // Another try may have found the games of all the titles there were.
    const done = view.questions.length === 0;

    // A look-up that stops part way says why above the list, where the bar may cover it after a press below.
    useEffect(() => {
        if (view.stop != null && !view.looking) failed.current?.scrollIntoView?.({ block: "nearest" });
    }, [view.stop, view.looking]);

    useEffect(() => {
        if (opened === 0) return;
        const item = list.current?.querySelector<HTMLElement>(".bd-import-match__open");
        const heading = item?.querySelector<HTMLElement>("h2");
        item?.scrollIntoView?.({ block: "nearest" });
        // A title taller than the window, with its name above it, is not moved by that: the name is brought in too.
        heading?.scrollIntoView?.({ block: "nearest" });
        // A title that opens on its search keeps the cursor there.
        (item?.querySelector<HTMLElement>("input[type=search]") ?? heading)?.focus({ preventScroll: true });
    }, [opened]);

    // An answered title stays open until the player moves on, though it is no longer the first without an answer.
    const choose = (row: number, gameId: number | null) => {
        setAt(row);
        holder.choose(row, gameId);
    };

    const openRow = (row: number) => {
        holder.search.clear();
        setAt(row);
        const place = shown.findIndex((question) => question.row === row);
        if (place >= limit) setLimit(Math.ceil((place + 1) / PAGE) * PAGE);
        setOpened((times) => times + 1);
    };

    const title = done
        ? words.match.doneTitle
        : kind === "choose"
          ? words.match.title
          : kind === "not_found"
            ? words.match.notFoundTitle(shown.length)
            : words.match.unavailableTitle(shown.length);
    const lead = done
        ? words.match.doneLead
        : kind === "choose"
          ? words.match.lead(shown.length, waiting("not_found"), waiting("unavailable"), matched, givenUp)
          : kind === "not_found"
            ? words.match.notFoundLead
            : words.match.unavailableLead;

    return (
        <>
            {nothingFits ? (
                <NothingFits holder={holder} draft={draft} total={view.questions.length} />
            ) : (
                <div className="bd-import-head">
                    <PageHeading className="bd-import-head__title">{title}</PageHeading>
                    <p>{lead}</p>
                </div>
            )}
            {kinds.length > 1 && (
                <div className="bd-import-chips">
                    {kinds.map((option) => (
                        <Chip
                            key={option}
                            selected={option === kind}
                            aria-label={`${words.match.chips[option]}, ${words.count(inChip(option))}`}
                            onClick={() => {
                                holder.search.clear();
                                setChosen(option);
                                setAt(null);
                                setLimit(PAGE);
                            }}
                        >
                            {words.match.chips[option]}{" "}
                            <span className="bd-numeral">{words.count(inChip(option))}</span>
                        </Chip>
                    ))}
                </div>
            )}
            {kind === "unavailable" &&
                (view.looking ? (
                    <div className="bd-import-card">
                        <LookUpProgress asked={view.asked} asks={view.asks} />
                        <Button onClick={() => holder.stopLookUp()}>{words.lookUp.stop}</Button>
                    </div>
                ) : (
                    <>
                        {view.stop != null && (
                            <p ref={failed} role="alert">
                                {stopped.title}. {stopped.body} {stopped.goesOn}
                            </p>
                        )}
                        <div>
                            <Button onClick={() => holder.lookUpAgain()}>{words.match.tryThese(shown.length)}</Button>
                        </div>
                    </>
                ))}
            <ul ref={list} className="bd-import-match">
                {shown.slice(0, limit).map((question) => (
                    <li key={question.row}>
                        {question === current ? (
                            <OpenTitle
                                holder={holder}
                                question={question}
                                onChoose={(gameId) => choose(question.row, gameId)}
                                onNext={following ? () => openRow(following.row) : null}
                                titles={titles}
                            />
                        ) : kind === "unavailable" ? (
                            <div className="bd-import-match__closed">
                                <span className="bd-import-option__text">
                                    <span className="bd-import-row__name">{titles.nameOf(question)}</span>
                                    <span className="bd-import-row__note">{titles.lineOf(question)}</span>
                                </span>
                            </div>
                        ) : (
                            <ClosedTitle question={question} titles={titles} onOpen={() => openRow(question.row)} />
                        )}
                    </li>
                ))}
            </ul>
            {draft.source === "file" && kind === "not_found" && (
                <div>
                    <DownloadRows
                        draft={draft}
                        rows={() =>
                            rowsBehind(
                                draft,
                                shown.filter((question) => !question.choice),
                                () => fileStrings.reasons.notFound,
                            )
                        }
                    />
                </div>
            )}
            {shown.length > limit && (
                <div className="bd-import-more">
                    <p>{words.showing(limit, shown.length)}</p>
                    <Button onClick={() => setLimit(limit + PAGE)}>{words.loadMore}</Button>
                </div>
            )}
            {kind === "choose" && toPick > PAGE && (
                <div>
                    <Button onClick={() => holder.leaveRest()}>{words.match.leaveRest}</Button>
                </div>
            )}
            <ImportBar
                status={
                    open.length === 0 ? (
                        <p>
                            {words.match.allAnswered}
                            {leftOut > 0 && ` ${words.match.leftOutIfGoOn(leftOut)}`}
                        </p>
                    ) : (
                        <p>
                            <strong>
                                {words.match.stillOpen(toPick, waiting("not_found"), waiting("unavailable"))}
                            </strong>{" "}
                            {words.match.leftOutIfGoOn(leftOut)}
                        </p>
                    )
                }
            >
                <Button onClick={() => holder.back()}>{words.back}</Button>
                <Button
                    variant="primary"
                    busy={going}
                    onClick={async () => {
                        setGoing(true);
                        await afterPaint();
                        if (alive.current) holder.next();
                    }}
                >
                    {leftOut === 0 ? words.continue : words.match.continueWithout(leftOut)}
                </Button>
            </ImportBar>
        </>
    );
}
