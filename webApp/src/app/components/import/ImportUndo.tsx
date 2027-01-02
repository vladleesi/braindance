// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder, ImportUndoView, ImportView } from "braindance";
import { useEffect, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { PageHeading } from "../../router/PageHeading";
import { Button, ButtonLink } from "../ui/Button";
import { Mascot } from "../ui/Mascot";
import { importStrings } from "./importStrings";
import { undoStrings as words } from "./undoStrings";

/** Whether [at] is still ahead, and renders again once it is not. */
function useStillAhead(at: number | null | undefined): boolean {
    const [, setPassed] = useState(0);
    const ahead = at != null && at > Date.now();
    useEffect(() => {
        if (at == null || at <= Date.now()) return;
        const timer = window.setTimeout(() => setPassed(at), at - Date.now());
        return () => window.clearTimeout(timer);
    }, [at]);
    return ahead;
}

function Games({ title, names }: { title: string; names: readonly string[] }) {
    if (names.length === 0) return null;
    // Two editions can carry one name, so a key holds the name and how often it came before.
    const seen = new Map<string, number>();
    const items = names.map((name) => {
        const copy = (seen.get(name) ?? 0) + 1;
        seen.set(name, copy);
        return <li key={`${copy} ${name}`}>{name}</li>;
    });
    return (
        <>
            <p>{title}</p>
            <ul>{items}</ul>
        </>
    );
}

/** The games the undo left alone. The server names only so many. */
function Kept({ undo }: { undo: ImportUndoView }) {
    const others = undo.kept - undo.stayed.length - undo.removed.length;
    return (
        <>
            <Games title={words.stayed(undo.stayed.length)} names={undo.stayed} />
            <Games title={words.removed(undo.removed.length)} names={undo.removed} />
            {others > 0 && <p>{words.others(others)}</p>}
        </>
    );
}

export type UndoPhase = "Running" | "Done" | "Gone" | "Stopped";

export function undoPhase(undo: ImportUndoView): UndoPhase {
    if (undo.running) return "Running";
    if (undo.done) return "Done";
    return undo.unavailable ? "Gone" : "Stopped";
}

/** What an undo says of its cause, when the page knows one. */
function causeOf(undo: ImportUndoView): string {
    if (undo.retryAt != null) return words.wait(undo.retryAt);
    if (undo.stop === "Connection") return importStrings.lostConnection;
    if (undo.stop === "SignedOut") return words.signedOut;
    return undo.stop == null ? "" : importStrings.ourFault;
}

/** The undo of one import, from its progress to what stayed. */
export function ImportUndo({ holder, view, undo }: { holder: ImportHolder; view: ImportView; undo: ImportUndoView }) {
    const app = useApp();
    const waiting = useStillAhead(undo.retryAt);
    const phase = undoPhase(undo);
    // Without the record nobody knows whether the import changed games that were there.
    const onlyAdded = view.recent.find((recent) => recent.id === undo.importId)?.changed === 0;
    const handled = undo.undone + undo.kept;
    const total = handled + undo.remaining;
    // What an answer named can be said of a stopped undo, unless a lost answer leaves that at nothing.
    const counted = undo.answered && !(undo.unsure && undo.undone === 0);
    const title = {
        Running: words.runningTitle,
        Done: words.doneTitle,
        Gone: words.goneTitle,
        Stopped: undo.unsure ? words.maybeTitle : undo.answered ? words.halfTitle : words.unknownTitle,
    }[phase];
    return (
        <div className="bd-import-card">
            <Mascot pose={phase === "Stopped" || phase === "Gone" ? "error" : "still"} size={112} />
            <PageHeading className="bd-import-card__title">{title}</PageHeading>
            {phase === "Running" && (
                <>
                    <p aria-live="polite">
                        {undo.answered && (
                            <>
                                <span className="bd-numeral bd-import-card__count">{importStrings.count(handled)}</span>{" "}
                                {words.ofGames(total)}
                            </>
                        )}
                    </p>
                    {undo.answered && (
                        <progress max={total} value={handled} aria-label={words.progress(handled, total)} />
                    )}
                    <p>{importStrings.keepOpen}</p>
                </>
            )}
            {phase === "Done" && (
                <>
                    <p>{words.done(undo.undone, undo.kept, onlyAdded)}</p>
                    <Kept undo={undo} />
                </>
            )}
            {phase === "Gone" && <p>{words.gone(undo.undone, undo.unsure)}</p>}
            {phase === "Stopped" && (
                <div role="alert">
                    <p>{causeOf(undo)}</p>
                    <p>{counted ? words.half(undo.undone, undo.remaining, onlyAdded, undo.unsure) : words.unknown}</p>
                </div>
            )}
            {phase !== "Running" && (
                <div className="bd-import-card__actions">
                    {phase === "Stopped" ? (
                        <>
                            <Button variant="primary" disabled={waiting} onClick={() => holder.retryUndo()}>
                                {importStrings.tryAgain}
                            </Button>
                            <Button onClick={() => holder.closeUndo()}>{words.keepRest}</Button>
                        </>
                    ) : (
                        <>
                            <ButtonLink to={app.routes.library()} variant="primary">
                                {importStrings.goToLibrary}
                            </ButtonLink>
                            <Button onClick={() => holder.closeUndo()}>{words.again}</Button>
                        </>
                    )}
                </div>
            )}
        </div>
    );
}
