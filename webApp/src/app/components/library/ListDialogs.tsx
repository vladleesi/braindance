// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type ListHeaderView, ListProblemKey, type ListSaveView } from "braindance";
import { type ReactNode, type RefObject, useEffect, useId, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { strings } from "../../strings";
import { Button, IconButton } from "../ui/Button";
import { Field } from "../ui/Field";
import { Modal } from "../ui/Modal";
import { Switch } from "../ui/Switch";
import { libraryStrings } from "./libraryStrings";

const words = libraryStrings.form;

function problemText(problem: ListProblemKey): string {
    switch (problem) {
        case ListProblemKey.Name:
            return words.nameProblem;
        case ListProblemKey.Description:
            return words.descriptionProblem;
        case ListProblemKey.AtLimit:
            return words.atLimit;
        default:
            return words.notAvailable;
    }
}

/** The fields a form touched. A field the player left alone is null, and Kotlin never sends it. */
export interface ListDraft {
    name: string | null;
    description: string | null;
    isPublic: boolean | null;
}

/** Saves [draft] for the list as the form [saved] it, and calls [done] with how it ended. */
export type ListSaver = (saved: ListHeaderView, draft: ListDraft, done: (result: ListSaveView) => void) => void;

/** What an unsuccessful save tells the player, in the words of its state. A save that saved has none. */
export function saveNotice(result: ListSaveView, draft: ListDraft): string | null {
    const { problem } = result;
    if (problem == null) return null;
    switch (problem) {
        case ListProblemKey.Changed:
            // A list that changed after the switch was moved to private is private now, which the form says first.
            return draft.isPublic === false ? words.changedPrivate : words.changed;
        case ListProblemKey.Unknown:
            return words.unknown;
        case ListProblemKey.TooManyRequests:
            return strings.libraryNotice.tooManyRequests;
        case ListProblemKey.Refused:
            return strings.libraryNotice.unavailable;
        case ListProblemKey.NotAvailable:
            return strings.libraryNotice.listGone;
        default:
            return problemText(problem);
    }
}

/** The name, description and visibility rows that the New and Edit dialogs share. */
function ListFields({
    name,
    description,
    isPublic,
    onName,
    onDescription,
    onPublic,
    nameField,
    nameError,
    nameNote,
    descriptionNote,
    visibilityNote,
    readOnly = false,
}: {
    name: string;
    description: string;
    isPublic: boolean;
    onName: (name: string) => void;
    onDescription: (description: string) => void;
    onPublic: (isPublic: boolean) => void;
    nameField: RefObject<HTMLInputElement | null>;
    nameError?: string | undefined;
    nameNote?: string | undefined;
    descriptionNote?: string | undefined;
    visibilityNote?: string | undefined;
    readOnly?: boolean;
}) {
    const app = useApp();
    const descriptionId = useId();
    const descriptionNoteId = useId();
    const visibilityId = useId();
    const visibilityNoteId = useId();
    const rules = app.libraryRules;
    return (
        <>
            <Field
                ref={nameField}
                label={words.name}
                labelAction={<span className="bd-field__counter">{words.counter(name.length, rules.maxName)}</span>}
                value={name}
                maxLength={rules.maxName}
                readOnly={readOnly}
                onChange={(event) => onName(event.target.value)}
                error={nameError}
                hint={nameNote}
                autoComplete="off"
            />
            <div className="bd-field">
                <div className="bd-field__label-row">
                    <label className="bd-field__label" htmlFor={descriptionId}>
                        {words.description} <span className="bd-field__optional">{words.optional}</span>
                    </label>
                    <span className="bd-field__counter">{words.counter(description.length, rules.maxDescription)}</span>
                </div>
                <textarea
                    id={descriptionId}
                    className="bd-list-form__description"
                    value={description}
                    maxLength={rules.maxDescription}
                    readOnly={readOnly}
                    rows={3}
                    placeholder={words.descriptionPlaceholder}
                    aria-describedby={descriptionNote ? descriptionNoteId : undefined}
                    onChange={(event) => onDescription(event.target.value)}
                />
                {descriptionNote && (
                    <div id={descriptionNoteId} className="bd-field__hint">
                        {descriptionNote}
                    </div>
                )}
            </div>
            <div className="bd-list-form__visibility">
                <div className="bd-list-form__visibility-text">
                    <span className="bd-list-form__visibility-title">{words.visibility}</span>
                    <span id={visibilityId} className="bd-list-form__visibility-detail">
                        {words.visibilityDetail}
                    </span>
                    {visibilityNote && (
                        <span id={visibilityNoteId} className="bd-list-form__visibility-detail">
                            {visibilityNote}
                        </span>
                    )}
                </div>
                <Switch
                    checked={isPublic}
                    onChange={onPublic}
                    disabled={readOnly}
                    aria-label={words.visibility}
                    aria-describedby={visibilityNote ? `${visibilityId} ${visibilityNoteId}` : visibilityId}
                />
            </div>
        </>
    );
}

function FormHeader({ titleId, title, onClose }: { titleId: string; title: string; onClose: () => void }) {
    return (
        <div className="bd-list-form__header">
            <h2 id={titleId} className="bd-list-form__title">
                {title}
            </h2>
            <IconButton icon="close" label={words.close} tone="filled" size="sm" onClick={onClose} />
        </div>
    );
}

/**
 * The New list dialog: a name with its counter, an optional description, and the visibility. [onSubmit] says what is
 * wrong with the values, or returns null when they are on their way, and the dialog closes.
 */
export function ListFormDialog({
    onSubmit,
    onClose,
}: {
    onSubmit: (name: string, description: string, isPublic: boolean) => ListProblemKey | null;
    onClose: () => void;
}) {
    const titleId = useId();
    const [name, setName] = useState("");
    const [description, setDescription] = useState("");
    const [isPublic, setIsPublic] = useState(false);
    const [problem, setProblem] = useState<ListProblemKey | null>(null);
    const nameField = useRef<HTMLInputElement>(null);
    const submit = () => {
        const result = onSubmit(name, description, isPublic);
        setProblem(result);
        if (result === null) onClose();
    };
    return (
        <Modal labelledBy={titleId} onClose={onClose} initialFocus={nameField} className="bd-list-form">
            <form
                onSubmit={(event) => {
                    event.preventDefault();
                    submit();
                }}
            >
                <FormHeader titleId={titleId} title={words.newTitle} onClose={onClose} />
                <ListFields
                    name={name}
                    description={description}
                    isPublic={isPublic}
                    onName={setName}
                    onDescription={setDescription}
                    onPublic={setIsPublic}
                    nameField={nameField}
                    nameError={problem === ListProblemKey.Name ? words.nameProblem : undefined}
                />
                {problem !== null && problem !== ListProblemKey.Name && (
                    <p className="bd-field__error" role="alert">
                        {problemText(problem)}
                    </p>
                )}
                <div className="bd-list-form__actions">
                    <Button variant="secondary" onClick={onClose}>
                        {words.cancel}
                    </Button>
                    <Button variant="primary" type="submit">
                        {words.create}
                    </Button>
                </div>
            </form>
        </Modal>
    );
}

/** The word a saved visibility is told in. */
const visibilityWord = (isPublic: boolean) => (isPublic ? libraryStrings.listPublic : libraryStrings.listPrivate);

/**
 * The Edit list dialog. It stays open until the server answers, and what was typed stays whatever the answer is. It
 * keeps what the list looked like when it opened ([header], and the list as Kotlin last reported it) and only the
 * fields the player touched, which Kotlin saves after reading the list. [onClose] closes it while a save goes on, and
 * [onLate] hears how a save ended after that. Delete asks inside this dialog, so the typed text is still there when
 * the question is answered with Cancel.
 */
export function EditListDialog({
    header,
    save,
    onClose,
    onLate,
    onDelete,
}: {
    header: ListHeaderView;
    save: ListSaver;
    onClose: () => void;
    onLate: (result: ListSaveView, draft: ListDraft) => void;
    onDelete: () => void;
}) {
    const titleId = useId();
    const questionId = useId();
    const bodyId = useId();
    const [saved, setSaved] = useState(header);
    const [draft, setDraft] = useState<ListDraft>({ name: null, description: null, isPublic: null });
    const [saving, setSaving] = useState(false);
    // The list as the form showed it when the save began, which is what a changed list is told apart from.
    const [outcome, setOutcome] = useState<{
        id: number;
        result: ListSaveView;
        was: ListHeaderView;
        sent: ListDraft;
    } | null>(null);
    const [asking, setAsking] = useState(false);
    const nameField = useRef<HTMLInputElement>(null);
    const deleteButton = useRef<HTMLButtonElement>(null);
    const keepForm = useRef<HTMLButtonElement>(null);
    // Set by the first press of Save, so a second one is stopped here and never reaches Kotlin.
    const sending = useRef(false);
    const open = useRef(true);
    const announced = useRef(0);
    useEffect(() => {
        open.current = true;
        return () => {
            open.current = false;
        };
    }, []);
    // The question takes the focus, and the Delete button has it back when the question is answered with Cancel.
    const asked = useRef(false);
    useEffect(() => {
        if (asking) {
            asked.current = true;
            keepForm.current?.focus();
        } else if (asked.current) {
            deleteButton.current?.focus();
        }
    }, [asking]);

    const shownName = draft.name ?? saved.name;
    const shownDescription = draft.description ?? saved.description ?? "";
    const shownPublic = draft.isPublic ?? saved.isPublic;
    const changed = outcome?.result.problem === ListProblemKey.Changed ? outcome.result : null;
    const now = changed?.now;

    const submit = () => {
        if (sending.current) return;
        if (draft.name === null && draft.description === null && draft.isPublic === null) {
            onClose();
            return;
        }
        sending.current = true;
        setSaving(true);
        setOutcome(null);
        const sent = draft;
        const was = saved;
        save(was, sent, (result) => {
            sending.current = false;
            if (!open.current) {
                onLate(result, sent);
                return;
            }
            setSaving(false);
            if (result.problem === null) {
                onClose();
                return;
            }
            // What the list holds now is what the next save compares with, and the typed text stays.
            if (result.now) setSaved(result.now);
            announced.current += 1;
            setOutcome({ id: announced.current, result, was, sent });
        });
    };

    const notice = outcome ? saveNotice(outcome.result, outcome.sent) : null;
    const nameRejected = outcome?.result.problem === ListProblemKey.Name;
    let nameNote: string | undefined;
    let descriptionNote: string | undefined;
    let visibilityNote: string | undefined;
    const was = outcome?.was;
    if (changed && now && was) {
        if (now.name !== was.name) nameNote = words.savedNow(now.name);
        if ((now.description ?? "") !== (was.description ?? "")) {
            descriptionNote = now.description ? words.savedNow(now.description) : words.savedNowNoDescription;
        }
        // The switch Kotlin has just turned off is not a difference.
        if (outcome.sent.isPublic !== false && now.isPublic !== was.isPublic) {
            visibilityNote = words.savedNow(visibilityWord(now.isPublic));
        }
    }

    return (
        <Modal
            labelledBy={asking ? questionId : titleId}
            onClose={asking ? () => setAsking(false) : onClose}
            initialFocus={nameField}
            className="bd-list-form"
        >
            {asking ? (
                <>
                    <h2 id={questionId} className="bd-list-form__title">
                        {libraryStrings.confirmDelete.title(saved.name)}
                    </h2>
                    <p id={bodyId} className="bd-list-form__body">
                        {libraryStrings.confirmDelete.body}
                    </p>
                    <div className="bd-list-form__actions">
                        <Button ref={keepForm} variant="secondary" onClick={() => setAsking(false)}>
                            {libraryStrings.confirmDelete.cancel}
                        </Button>
                        <Button variant="danger" onClick={onDelete} aria-describedby={bodyId}>
                            {libraryStrings.confirmDelete.confirm}
                        </Button>
                    </div>
                </>
            ) : (
                <form
                    onSubmit={(event) => {
                        event.preventDefault();
                        submit();
                    }}
                >
                    <FormHeader titleId={titleId} title={words.editTitle} onClose={onClose} />
                    <ListFields
                        name={shownName}
                        description={shownDescription}
                        isPublic={shownPublic}
                        onName={(name) => setDraft((was) => ({ ...was, name }))}
                        onDescription={(description) => setDraft((was) => ({ ...was, description }))}
                        onPublic={(isPublic) => setDraft((was) => ({ ...was, isPublic }))}
                        nameField={nameField}
                        nameError={nameRejected ? words.nameProblem : undefined}
                        nameNote={nameNote}
                        descriptionNote={descriptionNote}
                        visibilityNote={visibilityNote}
                        readOnly={saving}
                    />
                    {outcome && notice && !nameRejected && <Notice key={outcome.id}>{notice}</Notice>}
                    <div className="bd-list-form__actions">
                        <Button
                            ref={deleteButton}
                            variant="text"
                            className="bd-list-form__delete"
                            disabled={saving}
                            onClick={() => setAsking(true)}
                        >
                            {words.delete}
                        </Button>
                        <Button variant="secondary" onClick={onClose}>
                            {words.cancel}
                        </Button>
                        <Button variant="primary" type="submit">
                            {saving ? words.saving : words.save}
                        </Button>
                    </div>
                </form>
            )}
        </Modal>
    );
}

/** A problem with the whole form, announced when it appears, and again when the same one is shown again. */
function Notice({ children }: { children: ReactNode }) {
    return (
        <p className="bd-field__error" role="alert">
            {children}
        </p>
    );
}
