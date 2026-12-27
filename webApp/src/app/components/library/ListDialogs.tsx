// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { ListProblemKey } from "braindance";
import { useId, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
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

/**
 * The New list and Edit list dialog: a name with its counter, and an optional description. [onSubmit] says what is
 * wrong with the values, or returns null when they are on their way, and the dialog closes. Delete, when the list can
 * be deleted, asks for confirmation in a dialog of its own.
 */
export function ListFormDialog({
    initial,
    onSubmit,
    onClose,
    onDelete,
}: {
    initial: { name: string; description: string; isPublic: boolean } | null;
    onSubmit: (name: string, description: string, isPublic: boolean) => ListProblemKey | null;
    onClose: () => void;
    onDelete?: () => void;
}) {
    const app = useApp();
    const titleId = useId();
    const descriptionId = useId();
    const [name, setName] = useState(initial?.name ?? "");
    const [description, setDescription] = useState(initial?.description ?? "");
    const [isPublic, setIsPublic] = useState(initial?.isPublic ?? false);
    const [problem, setProblem] = useState<ListProblemKey | null>(null);
    const visibilityId = useId();
    const nameField = useRef<HTMLInputElement>(null);
    const rules = app.libraryRules;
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
                <div className="bd-list-form__header">
                    <h2 id={titleId} className="bd-list-form__title">
                        {initial ? words.editTitle : words.newTitle}
                    </h2>
                    <IconButton icon="close" label={words.close} tone="filled" size="sm" onClick={onClose} />
                </div>
                <Field
                    ref={nameField}
                    label={words.name}
                    labelAction={<span className="bd-field__counter">{words.counter(name.length, rules.maxName)}</span>}
                    value={name}
                    maxLength={rules.maxName}
                    onChange={(event) => setName(event.target.value)}
                    error={problem === ListProblemKey.Name ? words.nameProblem : undefined}
                    autoComplete="off"
                />
                <div className="bd-field">
                    <div className="bd-field__label-row">
                        <label className="bd-field__label" htmlFor={descriptionId}>
                            {words.description} <span className="bd-field__optional">{words.optional}</span>
                        </label>
                        <span className="bd-field__counter">
                            {words.counter(description.length, rules.maxDescription)}
                        </span>
                    </div>
                    <textarea
                        id={descriptionId}
                        className="bd-list-form__description"
                        value={description}
                        maxLength={rules.maxDescription}
                        rows={3}
                        placeholder={words.descriptionPlaceholder}
                        onChange={(event) => setDescription(event.target.value)}
                    />
                </div>
                <div className="bd-list-form__visibility">
                    <div className="bd-list-form__visibility-text">
                        <span className="bd-list-form__visibility-title">{words.visibility}</span>
                        <span id={visibilityId} className="bd-list-form__visibility-detail">
                            {words.visibilityDetail}
                        </span>
                    </div>
                    <Switch
                        checked={isPublic}
                        onChange={setIsPublic}
                        aria-label={words.visibility}
                        aria-describedby={visibilityId}
                    />
                </div>
                {problem !== null && problem !== ListProblemKey.Name && (
                    <p className="bd-field__error" role="alert">
                        {problemText(problem)}
                    </p>
                )}
                <div className="bd-list-form__actions">
                    {onDelete && (
                        <Button variant="text" className="bd-list-form__delete" onClick={onDelete}>
                            {words.delete}
                        </Button>
                    )}
                    <Button variant="secondary" onClick={onClose}>
                        {words.cancel}
                    </Button>
                    <Button variant="primary" type="submit">
                        {initial ? words.save : words.create}
                    </Button>
                </div>
            </form>
        </Modal>
    );
}

/**
 * Asks before a list is deleted for good. Cancel has the first focus. Delete list is the one danger button in the view,
 * and nothing can undo it, which the text says.
 */
export function DeleteListDialog({
    name,
    onConfirm,
    onCancel,
}: {
    name: string;
    onConfirm: () => void;
    onCancel: () => void;
}) {
    const titleId = useId();
    const bodyId = useId();
    const cancel = useRef<HTMLButtonElement>(null);
    const confirmWords = libraryStrings.confirmDelete;
    return (
        <Modal labelledBy={titleId} onClose={onCancel} initialFocus={cancel} className="bd-list-form">
            <h2 id={titleId} className="bd-list-form__title">
                {confirmWords.title(name)}
            </h2>
            <p id={bodyId} className="bd-list-form__body">
                {confirmWords.body}
            </p>
            <div className="bd-list-form__actions">
                <Button ref={cancel} variant="secondary" onClick={onCancel}>
                    {confirmWords.cancel}
                </Button>
                <Button variant="danger" onClick={onConfirm} aria-describedby={bodyId}>
                    {confirmWords.confirm}
                </Button>
            </div>
        </Modal>
    );
}
