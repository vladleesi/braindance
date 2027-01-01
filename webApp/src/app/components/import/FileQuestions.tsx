// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder } from "braindance";
import { useEffect, useRef, useState } from "react";
import type { Choices, Problem } from "../../importFile/messages";
import { PageHeading } from "../../router/PageHeading";
import { Button } from "../ui/Button";
import { Icon } from "../ui/Icon";
import { afterPaint } from "./afterPaint";
import { asked, columnName } from "./askedOf";
import { bringIntoView } from "./bringIntoView";
import { FileRead, type Refused } from "./FileRead";
import { fileStrings as words } from "./fileStrings";
import { ImportBar } from "./ImportBar";
import { importStrings } from "./importStrings";
import { listDraft, refuse, takeRows } from "./listDraft";
import { Choices as Radios } from "./StatusChoices";
import { useAlive } from "./useAlive";

/** Step 2 for a file: what it leaves unclear, and under that how it was read. */
export function FileQuestions({ holder }: { holder: ImportHolder }) {
    const draft = listDraft(holder);
    const [{ opened, choices }, setRead] = useState({ opened: draft.opened, choices: draft.choices });
    // How often Continue was pressed with something missing: each time, focus goes to the message.
    const [pressed, setPressed] = useState(0);
    const [reading, setReading] = useState(false);
    // The file is being read again, as another app's or as its tracker's.
    const [rereading, setRereading] = useState(false);
    // What a change could not do.
    const [refused, setRefused] = useState<Refused | null>(null);
    const alive = useAlive();
    const alert = useRef<HTMLDivElement>(null);

    useEffect(() => {
        if (pressed === 0) return;
        alert.current?.focus();
        bringIntoView(alert.current);
    }, [pressed]);

    if (!opened || !choices || !draft.file) return null;
    const { summary, understanding } = opened;

    const giveUp = (problem: Problem) => {
        const { name, size } = draft.file ?? { name: "", size: 0 };
        refuse(holder, draft, { code: "problem", problem, name, size });
        holder.back();
    };

    const change = async (wanted: Choices) => {
        draft.choices = wanted;
        setRead({ opened, choices: wanted });
        setRefused(null);
        const answer = await draft.reader().understand(wanted, opened.n);
        if (!answer) return;
        if (answer.type === "problem") return giveUp(answer.problem);
        draft.opened = answer;
        draft.choices = answer.choices;
        if (!alive.current) return;
        setRead({ opened: answer, choices: answer.choices });
        // A file read another way while the page was away has other columns, so nothing the player chose was refused.
        if (answer.summary.from?.used !== opened.summary.from?.used) return;
        const column = wanted.uses.findIndex((use, at) => use !== "unused" && answer.choices.uses[at] !== use);
        const use = wanted.uses[column];
        if (wanted.firstRowIsNames !== answer.choices.firstRowIsNames) {
            setRefused({ at: "firstRow", text: words.read.firstRowStays });
        } else if (use) {
            setRefused({ at: column, text: words.read.cannotUse(columnName(answer.summary, column), words.uses[use]) });
        }
    };

    const readAs = async (asKnown: boolean) => {
        setRereading(true);
        setRefused(null);
        // Rows of a press made before this are of the old reading. Continue takes none once the choices are others.
        draft.choices = { ...choices };
        const answer = await draft.reader().reread(asKnown);
        // A new file ends the reader, and a page that was left takes nothing. What it sends next names the answer it
        // still has, which the reader no longer knows, so it gets this one in its place.
        if (!answer || !alive.current) return;
        if (answer.type === "problem") return giveUp(answer.problem);
        draft.opened = answer;
        draft.choices = answer.choices;
        setRead({ opened: answer, choices: answer.choices });
        setPressed(0);
        setRereading(false);
    };

    const goOn = async () => {
        setReading(true);
        const answer = await draft.reader().rows(choices, opened.n);
        // Taking thousands of rows is long work: the button shows first that it is at it.
        await afterPaint();
        if (!alive.current) return;
        setReading(false);
        // An answer changed since the press is not in these rows, so nothing is taken and the page stays.
        if (!answer || draft.choices !== choices) return;
        if (answer.type === "problem") return giveUp(answer.problem);
        if (answer.type === "understood") {
            draft.opened = answer;
            draft.choices = answer.choices;
            setRead({ opened: answer, choices: answer.choices });
            setPressed(pressed + 1);
            return;
        }
        draft.source = "file";
        draft.rows = answer.rows;
        draft.leftOut = answer.leftOut;
        draft.changed = answer.changed;
        if (!takeRows(holder, draft)) giveUp({ code: "failed" });
    };

    const questions = understanding.questions.map((question) => ({
        ...asked(question, choices, summary),
        answered: question.answered,
    }));
    const open = questions.filter((question) => !question.answered);
    const missing = pressed > 0 && open.length > 0;
    const solo = questions.length === 1 ? questions[0] : undefined;
    const title = solo
        ? solo.title
        : questions.length === 0
          ? words.understood
          : open.length === 0
            ? words.answered
            : words.questions(questions.length);
    const lead = solo
        ? solo.hint
        : questions.length === 0
          ? words.read.lead
          : open.length === 0
            ? words.answeredLead
            : words.understoodRest;
    const { from } = summary;
    const show = (index: number) =>
        document.querySelector<HTMLInputElement>(`input[name="bd-import-ask-${index}"]`)?.focus();

    return (
        <>
            <div className="bd-import-head">
                <PageHeading className="bd-import-head__title">{title}</PageHeading>
                <p>{lead}</p>
            </div>
            <section className="bd-import-summary">
                <Icon name="file" size={20} strokeWidth={1.8} />
                <div>
                    <p className="bd-import-summary__title">{draft.file.name}</p>
                    <p>
                        {from?.used
                            ? words.metaFrom(from.source, summary.rows, draft.file.size)
                            : words.meta(summary.rows, summary.columns.length, draft.file.size)}
                    </p>
                </div>
                <Button onClick={() => holder.back()}>{words.another}</Button>
            </section>
            {missing && (
                <div ref={alert} className="bd-import-notice bd-import-alert" tabIndex={-1} role="alert">
                    <Icon name="alert" size={16} strokeWidth={2} />
                    <div>
                        <strong>{words.stillNeeds(open.length)}</strong>
                        <ul>
                            {questions.map(
                                (question, index) =>
                                    !question.answered && (
                                        <li key={question.key}>
                                            <button
                                                type="button"
                                                className="bd-import-link"
                                                onClick={() => show(index)}
                                            >
                                                {question.miss}
                                            </button>
                                        </li>
                                    ),
                            )}
                        </ul>
                    </div>
                </div>
            )}
            {questions.map((question, index) => {
                const about = `bd-import-ask-${index}-about`;
                const unanswered = `bd-import-ask-${index}-missing`;
                const isMissing = missing && !question.answered;
                const described = [!solo && about, isMissing && unanswered].filter(Boolean).join(" ");
                return (
                    <fieldset
                        key={question.key}
                        className="bd-import-choices bd-import-choices--two"
                        aria-describedby={described || undefined}
                        disabled={rereading}
                    >
                        <legend className={solo ? "bd-visually-hidden" : "bd-import-legend"}>
                            {!solo && (
                                <span className="bd-import-legend__number" aria-hidden="true">
                                    {String(index + 1).padStart(2, "0")}
                                </span>
                            )}
                            {question.title}
                        </legend>
                        {!solo && (
                            <p id={about} className="bd-import-legend__about">
                                {question.hint}
                            </p>
                        )}
                        {isMissing && (
                            <p id={unanswered} className="bd-import-alert">
                                <Icon name="alert" size={16} strokeWidth={2} />
                                {question.miss}
                            </p>
                        )}
                        <Radios
                            name={`bd-import-ask-${index}`}
                            options={question.options}
                            selected={question.selected}
                            onSelect={(value) => change(question.choose(value))}
                        />
                    </fieldset>
                );
            })}
            <p className="bd-visually-hidden" role="status">
                {refused?.text}
            </p>
            <FileRead
                opened={opened}
                choices={choices}
                onChange={change}
                refused={refused}
                onReadAs={readAs}
                rereading={rereading}
            />
            <ImportBar status={<p>{open.length === 0 ? importStrings.allAnswered : words.left(open.length)}</p>}>
                <Button onClick={() => holder.back()}>{importStrings.back}</Button>
                <Button variant="primary" busy={reading || rereading} onClick={goOn}>
                    {importStrings.continue}
                </Button>
            </ImportBar>
        </>
    );
}
