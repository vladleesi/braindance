// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import "../ui/formControls.css";
import "./gameLog.css";
import type { GameLogForm, GameLogHolder, GameLogView } from "braindance";
import { type RefObject, type SyntheticEvent, useEffect, useId, useRef, useState } from "react";
import { useObservable } from "../../bridge/useObservable";
import { strings } from "../../strings";
import { usePhoneLayout } from "../browse/PageParts";
import { Button, IconButton } from "../ui/Button";
import { classes } from "../ui/classes";
import { FallbackImage } from "../ui/FallbackImage";
import { FallbackPlate } from "../ui/FallbackPlate";
import { Icon } from "../ui/Icon";
import { Loader } from "../ui/Loader";
import { Modal } from "../ui/Modal";
import { usePublishedHeight } from "../ui/usePublishedHeight";
import { statusIcons } from "./CardParts";
import { EditorSelect } from "./EditorSelect";
import { gameLogStrings, type LogProblemName } from "./gameLogStrings";
import { libraryStrings } from "./libraryStrings";
import { LogIcon, type VerdictName } from "./logIcons";

const words = gameLogStrings;

const VERDICTS: VerdictName[] = ["NotForMe", "Mixed", "Liked", "Loved"];

/** The statuses a game of the collection takes, by the server's name. */
const STATUSES = [
    ["playing", "Playing"],
    ["completed", "Completed"],
    ["backlog", "Backlog"],
    ["paused", "Paused"],
    ["dropped", "Dropped"],
] as const;

/** A choice of a list that stands for no value. */
const NONE = "none";

/** The base game, which the shared rules keep as no edition. */
const BASE_GAME = "base";

/**
 * The log editor of the game a page shows: a dialog on a computer and a sheet on a phone, on screen while [holder]'s
 * editor is not closed. Kotlin holds the draft and its rules. Closing with changes asks first, in the same dialog.
 */
export default function GameLogEditor({
    holder,
    opener,
    fallbackFocus,
}: {
    holder: GameLogHolder;
    /** The button that opened the editor, which takes the focus back. */
    opener: HTMLElement | null;
    /** What takes the focus when the opener has left the page, as after the game is removed. */
    fallbackFocus: RefObject<HTMLElement | null>;
}) {
    const view = useObservable(holder.state);
    const phone = usePhoneLayout();
    const titleId = useId();
    const questionId = useId();
    const bodyId = useId();
    const content = useRef<HTMLDivElement>(null);
    if (view.kind === "Closed") return null;
    const form = view.form;
    const asking = form?.confirmingDiscard === true;
    // A half typed date has no value to keep, so only its field knows that something was typed.
    const halfTyped = () =>
        [...(content.current?.querySelectorAll<HTMLInputElement>('input[type="date"]') ?? [])].some(
            (date) => date.validity.badInput,
        );
    const close = () => holder.close(halfTyped());
    return (
        <Modal
            labelledBy={asking ? questionId : titleId}
            onClose={close}
            initialFocus="dialog"
            restoreFocus={() => (opener?.isConnected ? opener : fallbackFocus.current)?.focus({ preventScroll: true })}
            sheet={phone}
            className="bd-log"
            busy={view.kind === "Opening"}
        >
            {form && asking && (
                <Question
                    holder={holder}
                    removes={form.removes}
                    saveUnknown={form.saveUnknown}
                    titleId={questionId}
                    bodyId={bodyId}
                />
            )}
            {/* The form stays in place under the question, so that nothing typed or half typed is lost. */}
            <div ref={content} className="bd-log__content" hidden={asking}>
                <Header view={view} titleId={titleId} onClose={close} />
                {view.kind === "Opening" && (
                    <div className="bd-log__state" role="status">
                        <Loader />
                        <span className="bd-visually-hidden">{words.loading}</span>
                    </div>
                )}
                {view.kind === "Failed" && (
                    <div className="bd-log__state">
                        <p role="alert">{view.problem === "Network" ? strings.errors.Network : words.loadFailed}</p>
                        <Button onClick={() => holder.retry()}>{libraryStrings.picker.retry}</Button>
                    </div>
                )}
                {form && (
                    <Fields
                        holder={holder}
                        form={form}
                        problem={view.problem as LogProblemName | undefined}
                        onClose={close}
                        onRemove={() => holder.remove(halfTyped())}
                    />
                )}
            </div>
        </Modal>
    );
}

function Header({ view, titleId, onClose }: { view: GameLogView; titleId: string; onClose: () => void }) {
    const plate = <FallbackPlate seed={view.name ?? ""} className="bd-log__cover" />;
    return (
        <div className="bd-log__head">
            {view.coverUrl ? (
                <FallbackImage
                    className="bd-log__cover"
                    src={view.coverUrl}
                    alt=""
                    width={42}
                    height={56}
                    fallback={plate}
                />
            ) : (
                plate
            )}
            <h2 id={titleId} className="bd-log__title">
                <span className="bd-log__caption">{words.caption}</span>
                <span className="bd-log__name">{view.name}</span>
            </h2>
            <IconButton icon="close" label={libraryStrings.form.close} tone="filled" size="sm" onClick={onClose} />
        </div>
    );
}

function Question({
    holder,
    removes,
    saveUnknown,
    titleId,
    bodyId,
}: {
    holder: GameLogHolder;
    removes: boolean;
    saveUnknown: boolean;
    titleId: string;
    bodyId: string;
}) {
    const keep = useRef<HTMLButtonElement>(null);
    useEffect(() => keep.current?.focus(), []);
    const asked = removes
        ? { title: words.removeTitle, body: words.removeBody, answer: words.removeConfirm }
        : saveUnknown
          ? { title: words.unsureTitle, body: words.unsureBody, answer: words.close }
          : { title: words.discardTitle, body: words.discardBody, answer: words.discard };
    return (
        <div className="bd-log__question">
            <h2 id={titleId} className="bd-log__question-title">
                {asked.title}
            </h2>
            <p id={bodyId}>{asked.body}</p>
            <div className="bd-log__answers">
                <Button ref={keep} onClick={() => holder.keepEditing()}>
                    {words.keepEditing}
                </Button>
                <Button variant="danger" onClick={() => holder.discard()} aria-describedby={bodyId}>
                    {asked.answer}
                </Button>
            </div>
        </div>
    );
}

function Fields({
    holder,
    form,
    problem,
    onClose,
    onRemove,
}: {
    holder: GameLogHolder;
    form: GameLogForm;
    problem: LogProblemName | undefined;
    onClose: () => void;
    onRemove: () => void;
}) {
    const hours = useRef<HTMLInputElement>(null);
    const started = useRef<HTMLInputElement>(null);
    const finished = useRef<HTMLInputElement>(null);
    // A date half typed has no value to keep, so only the field knows it, and a save stops here.
    const [halfTyped, setHalfTyped] = useState<"started" | "finished" | null>(null);
    const [attempt, setAttempt] = useState(0);
    const verdictHintId = useId();
    const hoursId = useId();
    const hoursNoteId = useId();
    const awardId = useId();
    const awardHintId = useId();
    const notesId = useId();
    const notesHintId = useId();
    const problemId = useId();
    const foot = useRef<HTMLDivElement>(null);
    const message = useRef<HTMLParagraphElement>(null);
    usePublishedHeight(foot, "--bd-log-foot-height");

    // A save that a field stopped leaves the focus on it, at each press of Save.
    useEffect(() => {
        if (attempt === 0) return;
        const field =
            problem === "Hours"
                ? hours
                : problem === "StartOutOfRange"
                  ? started
                  : problem === "FinishOutOfRange" || problem === "FinishBeforeStart"
                    ? finished
                    : null;
        field?.current?.focus();
    }, [problem, attempt]);

    const save = () => {
        const bad = (["started", "finished"] as const).find(
            (name) => (name === "started" ? started : finished).current?.validity.badInput,
        );
        setHalfTyped(bad ?? null);
        if (bad) {
            (bad === "started" ? started : finished).current?.focus();
            return;
        }
        setAttempt((was) => was + 1);
        holder.save();
    };

    const startProblem =
        halfTyped === "started" ? "HalfTypedDate" : problem === "StartOutOfRange" ? problem : undefined;
    const finishProblem =
        halfTyped === "finished"
            ? "HalfTypedDate"
            : problem === "FinishOutOfRange" || problem === "FinishBeforeStart"
              ? problem
              : undefined;
    const hoursProblem = problem === "Hours" ? problem : undefined;
    const formProblem = problem && !hoursProblem && !startProblem && !finishProblem ? problem : undefined;

    // Where the buttons do not stick, the message is brought into view at each attempt. Where they do, it is in view
    // with them, and scrolling would only move the form.
    // biome-ignore lint/correctness/useExhaustiveDependencies: [attempt] is a press, which asks for the message again.
    useEffect(() => {
        if (!formProblem || !foot.current || getComputedStyle(foot.current).position === "sticky") return;
        message.current?.scrollIntoView?.({ block: "nearest" });
    }, [formProblem, attempt]);
    const award = form.platinum ? words.platinum : words.allAchievements;
    const subscription = form.copyKind === "Subscription";
    // The game left the collection elsewhere: what was typed can be read and copied, and nothing can be changed.
    const gone = problem === "NotInCollection";

    return (
        <form
            className="bd-log__form"
            noValidate
            onSubmit={(event) => {
                event.preventDefault();
                save();
            }}
            // A held Enter repeats the press. After a refused save the repeat would send over what the message asks the
            // player to look at.
            onKeyDown={(event) => {
                const inText = event.target instanceof HTMLTextAreaElement;
                if (event.key === "Enter" && event.repeat && !inText) event.preventDefault();
            }}
        >
            <div className="bd-log__body">
                <fieldset className="bd-log__fieldset bd-log__choices" disabled={gone}>
                    <fieldset className="bd-log__group bd-log__fieldset" aria-describedby={verdictHintId}>
                        <legend className="bd-visually-hidden">{words.verdict}</legend>
                        <div className="bd-log__label-row">
                            <span className="bd-log__label" aria-hidden="true">
                                {words.verdict}
                            </span>
                            <span id={verdictHintId} className="bd-log__hint">
                                {words.clearVerdict}
                            </span>
                        </div>
                        <div className="bd-log__verdicts">
                            {VERDICTS.map((verdict) => (
                                <button
                                    key={verdict}
                                    type="button"
                                    className="bd-log__verdict"
                                    aria-pressed={form.verdict === verdict}
                                    onClick={() => holder.setVerdict(verdict)}
                                >
                                    <LogIcon name={verdict} />
                                    {words.verdicts[verdict]}
                                </button>
                            ))}
                        </div>
                    </fieldset>

                    <div className="bd-log__grid">
                        <Edition holder={holder} form={form} />
                        <EditorSelect
                            label={words.status}
                            value={statusLabel(form.status)}
                            icon={statusIcon(form.status)}
                            options={STATUSES.map(([key, name]) => ({
                                key,
                                label: strings.libraryNotice.status[name],
                                selected: form.status === key,
                            }))}
                            onPick={(status) => holder.setStatus(status)}
                        />
                        <EditorSelect
                            label={words.copy}
                            value={form.copyKind ? words.copyKinds[form.copyKind as CopyKindName] : words.notSet}
                            options={[
                                { key: NONE, label: words.notSet, selected: !form.copyKind },
                                ...Object.entries(words.copyKinds).map(([key, label]) => ({
                                    key,
                                    label,
                                    selected: form.copyKind === key,
                                })),
                            ]}
                            onPick={(kind) => {
                                // Kotlin clears a kind that is chosen again.
                                if (kind === NONE) {
                                    if (form.copyKind) holder.chooseCopyKind(form.copyKind);
                                } else if (kind !== form.copyKind) holder.chooseCopyKind(kind);
                            }}
                        />
                        {form.places.length > 0 && (
                            <EditorSelect
                                label={subscription ? words.includedIn : words.ownedOn}
                                value={
                                    form.chosenPlaces.map((place) => words.places[place as PlaceName]).join(", ") ||
                                    words.notSet
                                }
                                multiple
                                options={form.places.map((place) => ({
                                    key: place,
                                    label: words.places[place as PlaceName],
                                    selected: form.chosenPlaces.includes(place),
                                }))}
                                onPick={(place) => holder.togglePlace(place)}
                            />
                        )}
                        <PlayedOn holder={holder} form={form} />
                        <div className="bd-log__field">
                            <label className="bd-log__label" htmlFor={hoursId}>
                                {words.hours}
                            </label>
                            <div className="bd-log__box">
                                <input
                                    ref={hours}
                                    id={hoursId}
                                    className="bd-field__input bd-log__input"
                                    inputMode="decimal"
                                    autoComplete="off"
                                    maxLength={8}
                                    value={form.hours}
                                    aria-invalid={hoursProblem ? true : undefined}
                                    aria-describedby={hoursNoteId}
                                    onChange={(event) => holder.setHours(event.target.value)}
                                />
                                <span className="bd-log__unit" aria-hidden="true">
                                    {words.hoursUnit}
                                </span>
                            </div>
                            <Note id={hoursNoteId} problem={hoursProblem}>
                                {form.mainStoryHours != null ? words.mainStory(form.mainStoryHours) : null}
                            </Note>
                        </div>
                        <DateField
                            label={words.started}
                            clear={words.clearStarted}
                            field={started}
                            value={form.startedOn}
                            min={form.firstDay}
                            latest={() => form.lastDay}
                            problem={startProblem}
                            onChange={(day) => {
                                setHalfTyped(null);
                                holder.setStartedOn(day);
                            }}
                        />
                        <DateField
                            label={words.finished}
                            clear={words.clearFinished}
                            field={finished}
                            value={form.finishedOn}
                            min={form.firstDay}
                            latest={() => form.lastDay}
                            problem={finishProblem}
                            onChange={(day) => {
                                setHalfTyped(null);
                                holder.setFinishedOn(day);
                            }}
                        />
                    </div>

                    <div className="bd-log__group">
                        <div className="bd-log__label-row">
                            <span id={awardId} className="bd-log__label">
                                {words.achievements}
                            </span>
                            <span id={awardHintId} className="bd-log__hint">
                                {award.hint}
                            </span>
                        </div>
                        <button
                            type="button"
                            role="switch"
                            className="bd-log__award"
                            aria-checked={form.allAchievements}
                            aria-label={award.name}
                            onClick={() => holder.setAllAchievements(!form.allAchievements)}
                        >
                            <LogIcon name="trophy" size={20} />
                            <span className="bd-log__award-word">{award.word}</span>
                            {/* An empty box while off and a bare tick while on, so that the two differ without their colours. */}
                            <span className="bd-log__tick" aria-hidden="true">
                                {form.allAchievements && <Icon name="check" size={18} strokeWidth={2.4} />}
                            </span>
                        </button>
                    </div>
                </fieldset>

                <div className="bd-log__group">
                    <div className="bd-log__label-row">
                        <label className="bd-log__label" htmlFor={notesId}>
                            {words.notes}
                        </label>
                        <span id={notesHintId} className="bd-log__hint">
                            {words.notesPrivate}
                        </span>
                    </div>
                    <textarea
                        id={notesId}
                        className="bd-field__input bd-log__notes"
                        rows={3}
                        maxLength={form.notesLimit}
                        value={form.notes}
                        readOnly={form.saving || gone}
                        aria-describedby={notesHintId}
                        onChange={(event) => holder.setNotes(event.target.value)}
                    />
                    <span className="bd-log__counter">
                        {libraryStrings.form.counter(form.notes.length, form.notesLimit)}
                    </span>
                </div>
            </div>

            {/* The message stays with the buttons, so that it is on screen whenever they can be pressed. */}
            <div ref={foot} className="bd-log__foot">
                {formProblem && (
                    <p key={attempt} ref={message} id={problemId} className="bd-log__problem" role="alert">
                        {words.problems[formProblem]}
                    </p>
                )}
                <div className="bd-log__actions">
                    {!gone && (
                        <Button variant="text" className="bd-log__remove" onClick={onRemove}>
                            {words.remove}
                        </Button>
                    )}
                    <Button onClick={onClose}>{gone ? words.close : words.cancel}</Button>
                    {!gone && (
                        <Button
                            variant="primary"
                            type="submit"
                            busy={form.saving}
                            // The second click of a double click comes before the conflict the first one brought was
                            // read, and would send over what it asks the player to look at. While the save itself is
                            // still running, the holder takes no second one.
                            onClick={(event) => {
                                if (event.detail > 1 && formProblem === "ChangedElsewhere") event.preventDefault();
                            }}
                        >
                            {form.saving ? words.saving : words.save}
                        </Button>
                    )}
                </div>
            </div>
        </form>
    );
}

type CopyKindName = keyof typeof words.copyKinds;
type PlaceName = keyof typeof words.places;

function statusName(status: string | null | undefined) {
    return STATUSES.find(([key]) => key === status)?.[1];
}

function statusLabel(status: string | null | undefined): string {
    const name = statusName(status);
    return name ? strings.libraryNotice.status[name] : words.notSet;
}

function statusIcon(status: string | null | undefined) {
    const name = statusName(status);
    return name ? statusIcons[name] : undefined;
}

/** The edition: a choice when the game has editions, its name on an edition's own page, and nothing otherwise. */
function Edition({ holder, form }: { holder: GameLogHolder; form: GameLogForm }) {
    if (form.edition) {
        return (
            <div className="bd-log__field">
                <span className="bd-log__label">{words.edition}</span>
                <span className="bd-log__fixed">{form.edition.name}</span>
            </div>
        );
    }
    if (!form.editions) return null;
    const unlisted = form.unlistedEditionId;
    const options = [
        { key: BASE_GAME, label: words.baseGame },
        ...form.editions.map((edition) => ({
            key: edition.id,
            // Editions that share a name are told apart by their years.
            label: edition.year == null ? edition.name : `${edition.name} (${edition.year})`,
        })),
        ...(unlisted ? [{ key: unlisted, label: words.unlistedEdition }] : []),
    ];
    const chosen = form.editionId ?? BASE_GAME;
    return (
        <EditorSelect
            label={words.edition}
            value={options.find((option) => option.key === chosen)?.label ?? words.baseGame}
            options={options.map((option) => ({ ...option, selected: option.key === chosen }))}
            onPick={(key) => holder.setEdition(key === BASE_GAME ? null : key)}
        />
    );
}

function PlayedOn({ holder, form }: { holder: GameLogHolder; form: GameLogForm }) {
    const chosen = form.platforms.find((platform) => platform.id === form.platformId);
    const unlisted = form.platformId != null && !chosen;
    if (form.platforms.length === 0 && !unlisted) return null;
    return (
        <EditorSelect
            label={words.playedOn}
            value={chosen?.name ?? (unlisted ? words.unlistedPlatform : words.notSet)}
            options={[
                { key: NONE, label: words.notSet, selected: form.platformId == null },
                ...form.platforms.map((platform) => ({
                    key: String(platform.id),
                    label: platform.name,
                    selected: platform.id === form.platformId,
                })),
                ...(unlisted ? [{ key: String(form.platformId), label: words.unlistedPlatform, selected: true }] : []),
            ]}
            onPick={(key) => {
                // Kotlin clears a platform that is chosen again.
                const id = key === NONE ? form.platformId : Number(key);
                if (id != null && (key === NONE || id !== form.platformId)) holder.setPlatform(id);
            }}
        />
    );
}

/** The line under a field: what is wrong with it, or else its hint. It is there even when empty, to be announced. */
function Note({
    id,
    problem,
    children,
}: {
    id: string;
    problem: LogProblemName | undefined;
    children?: string | null;
}) {
    return (
        <span id={id} className={classes("bd-log__note", problem && "is-problem")} role={problem ? "alert" : undefined}>
            {problem ? words.problems[problem] : children}
        </span>
    );
}

function DateField({
    label,
    clear,
    field,
    value,
    min,
    latest,
    problem,
    onChange,
}: {
    label: string;
    clear: string;
    field: RefObject<HTMLInputElement | null>;
    value: string;
    min: string;
    /** The last day to take, asked again when the field is reached: the day can have changed since it was drawn. */
    latest: () => string;
    problem: LogProblemName | undefined;
    onChange: (day: string) => void;
}) {
    const id = useId();
    const noteId = useId();
    const refresh = (event: SyntheticEvent<HTMLInputElement>) => {
        event.currentTarget.max = latest();
    };
    return (
        <div className="bd-log__field">
            <div className="bd-log__label-row">
                <label className="bd-log__label" htmlFor={id}>
                    {label}
                </label>
                {(value || problem === "HalfTypedDate") && (
                    <button
                        type="button"
                        className="bd-log__clear"
                        aria-label={clear}
                        onClick={() => {
                            // A half typed date is not in the value, so only the field can drop it.
                            if (field.current) field.current.value = "";
                            field.current?.focus();
                            onChange("");
                        }}
                    >
                        {words.clear}
                    </button>
                )}
            </div>
            <input
                ref={field}
                id={id}
                type="date"
                className={classes("bd-field__input", "bd-log__input", !value && "is-empty")}
                min={min}
                max={latest()}
                onFocus={refresh}
                onPointerDown={refresh}
                value={value}
                aria-invalid={problem ? true : undefined}
                aria-describedby={noteId}
                onChange={(event) => onChange(event.target.value)}
            />
            <Note id={noteId} problem={problem} />
        </div>
    );
}
