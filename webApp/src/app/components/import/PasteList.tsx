// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder } from "braindance";
import { useEffect, useRef, useState } from "react";
import type { Problem } from "../../importFile/messages";
import { listLines } from "../../importFile/readList";
import { MAX_ROWS, MAX_TITLE } from "../../importFile/table";
import { PageHeading } from "../../router/PageHeading";
import { Button } from "../ui/Button";
import { Icon } from "../ui/Icon";
import "../ui/formControls.css";
import { nothingGiven } from "./givenCopy";
import { ImportBar } from "./ImportBar";
import { importStrings as words } from "./importStrings";
import { forgetReading, listDraft } from "./listDraft";
import { useAlive } from "./useAlive";

/** How long the typing rests before the titles are counted again. */
const COUNT_AFTER_MS = 500;

/** What the reader will find in the text, counted by its own rules for lines. */
function contents(text: string) {
    const { lines, blank } = listLines(text);
    const different = new Set(lines.map((line) => line.text).filter(Boolean));
    return {
        lines: lines.length,
        titles: different.size,
        blank,
        doubles: lines.length - different.size,
        long: [...different].filter((title) => title.length > MAX_TITLE).length,
    };
}

/** What stopped Continue, in words. */
function said(problem: Problem | { code: "nothing" }): string {
    switch (problem.code) {
        case "nothing":
        case "empty":
            return words.paste.nothing;
        case "rows":
            return words.paste.tooMany(problem.rows - MAX_ROWS);
        case "big":
            return words.paste.tooBig;
        default:
            return words.paste.failed;
    }
}

/** Step 1 for a list: the titles as text, one per line. */
export function PasteList({ holder }: { holder: ImportHolder }) {
    const draft = listDraft(holder);
    const [text, setText] = useState(draft.text);
    const [counted, setCounted] = useState(() => contents(draft.text));
    const [problem, setProblem] = useState<Problem | { code: "nothing" } | null>(draft.problem);
    // How many commas one line has, while the player is asked whether it is one title.
    const [commas, setCommas] = useState<number | null>(null);
    // How often Continue was refused: each time, the message is brought into view and said again.
    const [refused, setRefused] = useState(draft.problem ? 1 : 0);
    const [reading, setReading] = useState(false);
    const alive = useAlive();
    const field = useRef<HTMLTextAreaElement>(null);
    const error = useRef<HTMLParagraphElement>(null);
    const question = useRef<HTMLElement>(null);
    // The limit is on the lines, doubles among them, as the reader counts.
    const over = counted.lines - MAX_ROWS;
    const about = [
        words.paste.upTo(MAX_ROWS),
        counted.blank > 0 ? words.paste.blankLines(counted.blank) : "",
        counted.doubles > 0 ? words.paste.doubleLines(counted.doubles) : "",
        counted.long > 0 ? words.paste.longTitles(counted.long, MAX_TITLE) : "",
    ]
        .filter(Boolean)
        .join(" ");
    const message = over > 0 ? words.paste.tooMany(over) : problem && said(problem);

    useEffect(() => {
        const timer = setTimeout(() => setCounted(contents(text)), COUNT_AFTER_MS);
        return () => clearTimeout(timer);
    }, [text]);

    useEffect(() => {
        draft.problem = null;
    }, [draft]);

    // Both come below the field, where the bar may cover them.
    useEffect(() => {
        if (refused === 0) return;
        field.current?.focus({ preventScroll: true });
        error.current?.scrollIntoView?.({ block: "nearest" });
    }, [refused]);
    useEffect(() => {
        if (commas === null) return;
        question.current?.querySelector<HTMLElement>("h2")?.focus({ preventScroll: true });
        question.current?.scrollIntoView?.({ block: "nearest" });
    }, [commas]);

    const type = (value: string) => {
        // Other text than the reader has: what was read, of this text or of a file, goes. Where the games of a list go
        // stays answered while its text is changed.
        const choices = draft.file ? null : draft.choices;
        forgetReading(draft);
        draft.choices = choices;
        draft.text = value;
        const isHeld = value.trim() !== "";
        // An emptied text ends the list: what comes next is another one, which takes nothing given to this one.
        if (!isHeld) {
            draft.input = null;
            draft.copy = nothingGiven;
            holder.setPlatformAndCopy(null, null, []);
        }
        holder.keepText(isHeld);
        setText(value);
        setProblem(null);
        setCommas(null);
    };

    const refuse = (found: Problem | { code: "nothing" }) => {
        setCounted(contents(text));
        setProblem(found);
        setRefused((times) => times + 1);
    };

    const goOn = async (splitCommas: boolean | null) => {
        // Text that was read and not changed since goes on as it is.
        if (draft.opened?.summary.format === "list") {
            holder.askAboutText();
            return;
        }
        const total = listLines(text).lines.length;
        if (total === 0) return refuse({ code: "nothing" });
        if (total > MAX_ROWS) return refuse({ code: "rows", rows: total });
        setReading(true);
        // A file read before is given up for the list.
        if (draft.file) forgetReading(draft);
        const answer = await draft.reader().openList(text, splitCommas);
        if (!alive.current) return;
        setReading(false);
        if (!answer) return;
        if (answer.type === "problem") {
            draft.end();
            refuse(answer.problem);
            return;
        }
        if (splitCommas === null && answer.summary.commaTitles !== null) {
            setCommas((text.match(/,/g) ?? []).length);
            return;
        }
        draft.opened = answer;
        // Where the games go stays answered while the text is changed.
        const statusOfAll = draft.choices?.statusOfAll ?? answer.choices.statusOfAll;
        draft.choices = { ...answer.choices, statusOfAll };
        holder.askAboutText();
    };

    return (
        <>
            <div className="bd-import-head">
                <PageHeading className="bd-import-head__title">{words.paste.title}</PageHeading>
                <p>{words.paste.lead}</p>
            </div>
            <div className="bd-field">
                <label className="bd-field__label" htmlFor="bd-import-titles">
                    {words.paste.label}
                </label>
                <textarea
                    ref={field}
                    className="bd-field__input bd-import-titles"
                    id="bd-import-titles"
                    rows={10}
                    placeholder={words.paste.placeholder}
                    spellCheck={false}
                    autoComplete="off"
                    autoCapitalize="off"
                    value={text}
                    readOnly={reading}
                    aria-invalid={message ? true : undefined}
                    aria-describedby={
                        message ? "bd-import-titles-count bd-import-titles-error" : "bd-import-titles-count"
                    }
                    onChange={(event) => type(event.target.value)}
                />
                <p id="bd-import-titles-count" className="bd-import-count">
                    {about}
                </p>
                {message && (
                    <p key={refused} ref={error} id="bd-import-titles-error" className="bd-import-alert" role="alert">
                        <Icon name="alert" size={16} strokeWidth={2} />
                        {message}
                    </p>
                )}
            </div>
            {commas !== null && (
                <section ref={question} className="bd-import-summary" aria-labelledby="bd-import-commas">
                    <div>
                        <h2 id="bd-import-commas" className="bd-import-summary__title" tabIndex={-1}>
                            {words.paste.commaTitle}
                        </h2>
                        <p>{words.paste.commaBody(commas)}</p>
                    </div>
                    <div className="bd-import-actions">
                        <Button onClick={() => goOn(true)}>{words.paste.split}</Button>
                        <Button onClick={() => goOn(false)}>{words.paste.keepOne}</Button>
                    </div>
                </section>
            )}
            <ImportBar
                status={
                    counted.lines === 0 ? (
                        <p>{words.paste.empty}</p>
                    ) : over > 0 ? (
                        <p>
                            <strong>{words.paste.over(over)}</strong> {words.paste.overHint(over)}
                        </p>
                    ) : (
                        <p>{words.paste.has(counted.titles)}</p>
                    )
                }
            >
                <Button onClick={() => holder.back()}>{words.back}</Button>
                <Button variant="primary" busy={reading} onClick={() => goOn(null)}>
                    {words.continue}
                </Button>
            </ImportBar>
        </>
    );
}
