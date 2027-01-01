// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder } from "braindance";
import { useEffect, useRef, useState } from "react";
import type { Problem, Status } from "../../importFile/messages";
import { PageHeading } from "../../router/PageHeading";
import { Button } from "../ui/Button";
import { Icon } from "../ui/Icon";
import { FileQuestions } from "./FileQuestions";
import { withCopy } from "./givenCopy";
import { ImportBar } from "./ImportBar";
import { importStrings as words } from "./importStrings";
import { listDraft } from "./listDraft";
import { PlatformAndStore } from "./PlatformAndStore";
import { StatusChoices } from "./StatusChoices";
import { useAlive } from "./useAlive";

/** Step 2 for a file or a pasted list: what only the player can say about it. */
export function ImportQuestions({ holder }: { holder: ImportHolder }) {
    const { opened } = listDraft(holder);

    // Without something that was read there is nothing to ask about.
    useEffect(() => {
        if (!opened) holder.back();
    }, [holder, opened]);

    if (!opened) return null;
    return opened.summary.format === "list" ? <ListQuestions holder={holder} /> : <FileQuestions holder={holder} />;
}

/** A list has one thing to ask: where its games go. */
function ListQuestions({ holder }: { holder: ImportHolder }) {
    const draft = listDraft(holder);
    const [choices, setChoices] = useState(draft.choices);
    // How often Continue was pressed with something missing: each time, focus goes to the message.
    const [asked, setAsked] = useState(0);
    const [reading, setReading] = useState(false);
    const alive = useAlive();
    const alert = useRef<HTMLParagraphElement>(null);
    const summary = draft.opened?.summary;
    const status = choices?.statusOfAll ?? null;
    const missing = asked > 0 && status === null;

    useEffect(() => {
        if (asked > 0) alert.current?.focus();
    }, [asked]);

    if (!summary || !choices) return null;
    const total = summary.rows;

    const choose = (value: string) => {
        const next = { ...choices, statusOfAll: value as Status };
        draft.choices = next;
        setChoices(next);
    };

    /** Back to the text, which says what the reader could not do. */
    const giveUp = (problem: Problem) => {
        draft.problem = problem;
        draft.opened = null;
        draft.end();
        holder.back();
    };

    const goOn = async () => {
        if (status === null) {
            setAsked(asked + 1);
            return;
        }
        setReading(true);
        const answer = await draft.reader().rows(choices);
        if (!alive.current) return;
        setReading(false);
        // An answer changed since the press is not in these rows, so nothing is taken and the page stays.
        if (!answer || draft.choices !== choices) return;
        if (answer.type === "problem") return giveUp(answer.problem);
        if (answer.type === "understood") {
            draft.opened = answer;
            draft.choices = answer.choices;
            setChoices(answer.choices);
            return;
        }
        draft.source = "paste";
        // Games for the wishlist are not owned, so they take no platform and no copy.
        draft.rows = status === "wishlist" ? answer.rows : withCopy(answer.rows, draft.copy);
        draft.leftOut = answer.leftOut;
        draft.changed = answer.changed;
        if (!holder.takeRows("paste", draft.rows)) giveUp({ code: "failed" });
    };

    return (
        <>
            <div className="bd-import-head">
                <PageHeading className="bd-import-head__title">{words.question(total)}</PageHeading>
                <p>{words.questionLead}</p>
            </div>
            <section className="bd-import-summary">
                <div>
                    <p className="bd-import-summary__title">{words.pastedSummary(total)}</p>
                    {summary.repeatedLines > 0 && <p>{words.repeatedLines(summary.repeatedLines)}</p>}
                </div>
                <Button onClick={() => holder.back()}>{words.changeList}</Button>
            </section>
            <StatusChoices legend={words.question(total)} selected={status} onSelect={choose} />
            {status !== "wishlist" && <PlatformAndStore holder={holder} />}
            <ImportBar
                status={
                    missing ? (
                        <p ref={alert} tabIndex={-1} role="alert" className="bd-import-alert">
                            <Icon name="alert" size={16} strokeWidth={2} />
                            {words.chooseWhere(total)}
                        </p>
                    ) : (
                        <p>{status === null ? words.oneLeft : words.allAnswered}</p>
                    )
                }
            >
                <Button onClick={() => holder.back()}>{words.back}</Button>
                <Button variant="primary" busy={reading} onClick={goOn}>
                    {words.continue}
                </Button>
            </ImportBar>
        </>
    );
}
