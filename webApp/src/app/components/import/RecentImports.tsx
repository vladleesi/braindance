// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder, ImportView, RecentImportView } from "braindance";
import { useState } from "react";
import { Button } from "../ui/Button";
import { Question } from "./Question";
import { undoStrings as words } from "./undoStrings";

/** Starts or continues the undo of [recent]. Starting asks first. */
function UndoButton({ holder, recent }: { holder: ImportHolder; recent: RecentImportView }) {
    const [asked, setAsked] = useState(false);
    const start = () => holder.undoImport(recent.id);
    return (
        <>
            <Button onClick={recent.undoStarted ? start : () => setAsked(true)}>
                {recent.undoStarted ? words.resume : words.undo}
            </Button>
            {asked && (
                <Question
                    title={words.askTitle}
                    body={words.ask(recent.added, recent.changed)}
                    keep={words.keep}
                    confirm={words.confirm}
                    onClose={() => setAsked(false)}
                    onConfirm={() => {
                        setAsked(false);
                        start();
                    }}
                />
            )}
        </>
    );
}

function UndoRow({
    holder,
    recent,
    title,
    body,
}: {
    holder: ImportHolder;
    recent: RecentImportView;
    title: string;
    body: string;
}) {
    return (
        <div className="bd-import-undo">
            <div>
                <p>
                    <strong>{title}</strong>
                </p>
                <p className="bd-import-undo__body">{body}</p>
            </div>
            <UndoButton holder={holder} recent={recent} />
        </div>
    );
}

/** Under the result of an import that can still be undone. */
export function UndoOffer({ holder, result }: { holder: ImportHolder; result: RecentImportView }) {
    const until = result.undoUntil ?? "";
    const body = result.undoStarted ? words.unfinished(until) : `${words.offer(until)} ${words.keptNote}`;
    return <UndoRow holder={holder} recent={result} title={words.notWanted} body={body} />;
}

/** The imports that can still be undone, the newest one first and the others folded away. */
export function RecentImports({ holder, view }: { holder: ImportHolder; view: ImportView }) {
    const open = view.recent.filter((recent) => recent.undoUntil != null);
    const row = (recent: RecentImportView) => {
        const until = recent.undoUntil ?? "";
        const said = recent.undoStarted ? words.unfinished(until) : words.offer(until);
        const title = recent.id === view.recent[0]?.id ? words.last : words.earlier;
        return (
            <UndoRow
                key={recent.id}
                holder={holder}
                recent={recent}
                title={title(recent.added, recent.changed)}
                body={`${words.imported(recent.createdAt)} ${said}`}
            />
        );
    };
    const [first, ...others] = open;
    if (!first) return null;
    return (
        <div className="bd-import-recent">
            {row(first)}
            {others.length > 0 && (
                <details>
                    <summary>{words.more(others.length)}</summary>
                    <div className="bd-import-recent">{others.map(row)}</div>
                </details>
            )}
        </div>
    );
}
