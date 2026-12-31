// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder, ImportView } from "braindance";
import { useEffect, useRef, useState } from "react";
import { PageHeading } from "../../router/PageHeading";
import { Button } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { ImportBar } from "./ImportBar";
import { importStatuses, importStrings as words } from "./importStrings";

/** How many of the picked games the summary names. */
const NAMED = 3;

/** Step 2: one answer for where all picked games go. */
export function WhereQuestion({ holder, view }: { holder: ImportHolder; view: ImportView }) {
    // How often Continue was pressed with something missing: each time, focus goes to the message.
    const [asked, setAsked] = useState(0);
    const alert = useRef<HTMLParagraphElement>(null);
    const total = view.picks.length;
    const missing = asked > 0 && view.status == null;
    const titles = view.picks.slice(0, NAMED).map((game) => game.title);

    useEffect(() => {
        if (asked > 0) alert.current?.focus();
    }, [asked]);

    return (
        <>
            <div className="bd-import-head">
                <PageHeading className="bd-import-head__title">{words.question(total)}</PageHeading>
                <p>{words.questionLead}</p>
            </div>
            <section className="bd-import-summary">
                <div>
                    <p className="bd-import-summary__title">{words.pickedSummary(total)}</p>
                    <p>{total > NAMED ? `${titles.join(", ")}…` : titles.join(", ")}</p>
                </div>
                <Button onClick={() => holder.back()}>{words.change}</Button>
            </section>
            <fieldset className="bd-import-choices">
                <legend className="bd-visually-hidden">{words.question(total)}</legend>
                {importStatuses.map((option) => (
                    <label
                        key={option.value}
                        className={classes("bd-import-choice", view.status === option.value && "is-selected")}
                    >
                        <input
                            type="radio"
                            name="bd-import-where"
                            checked={view.status === option.value}
                            onChange={() => holder.answer(option.value)}
                        />
                        <span>
                            <span className="bd-import-choice__name">{option.name}</span>
                            <span className="bd-import-choice__hint">{option.hint}</span>
                        </span>
                    </label>
                ))}
            </fieldset>
            <ImportBar
                status={
                    missing ? (
                        <p ref={alert} tabIndex={-1} role="alert" className="bd-import-alert">
                            <Icon name="alert" size={16} strokeWidth={2} />
                            {words.chooseWhere(total)}
                        </p>
                    ) : (
                        <p>{view.status == null ? words.oneLeft : words.allAnswered}</p>
                    )
                }
            >
                <Button onClick={() => holder.back()}>{words.back}</Button>
                <Button
                    variant="primary"
                    onClick={() => {
                        if (view.status == null) setAsked(asked + 1);
                        holder.next();
                    }}
                >
                    {words.continue}
                </Button>
            </ImportBar>
        </>
    );
}
