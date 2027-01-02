// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder, ImportView } from "braindance";
import { useApp } from "../../bridge/AppContext";
import { PageHeading } from "../../router/PageHeading";
import { Button, ButtonLink } from "../ui/Button";
import { Mascot } from "../ui/Mascot";
import { fileStrings } from "./fileStrings";
import { importStrings as words } from "./importStrings";
import { listDraft } from "./listDraft";
import { isListed } from "./lostTitles";

/** The games going into the library, batch by batch. */
export function ImportSaving({ view }: { view: ImportView }) {
    return (
        <div className="bd-import-card">
            <Mascot pose="still" size={112} />
            <PageHeading className="bd-import-card__title">{words.savingTitle}</PageHeading>
            <p aria-live="polite">
                <span className="bd-numeral bd-import-card__count">{words.count(view.saved)}</span>{" "}
                {words.progressUnit(view.total)}
            </p>
            <progress max={view.total} value={view.saved} aria-label={words.progress(view.saved, view.total)} />
            <p>{words.keepOpen}</p>
        </div>
    );
}

/** What a run that saved nothing says, naming its cause when the title does not. */
function unsaved(view: ImportView): string {
    // No cause for the day's limit, which the title names, nor for a session, which is back when this shows.
    const causes: Record<string, string> = { Connection: words.lostConnection, DailyLimit: "", SignedOut: "" };
    const cause = causes[view.stop ?? ""] ?? words.ourFault;
    return [cause, words.unchanged(view.total)].filter(Boolean).join(" ");
}

/** A run that could not go on: what is in the library, what is still here, and the ways on. */
export function ImportStopped({
    holder,
    view,
    onLeave,
}: {
    holder: ImportHolder;
    view: ImportView;
    onLeave: () => void;
}) {
    const app = useApp();
    const nothingSaved = view.saved === 0 && view.unsureCount === 0;
    const dayLimit = view.stop === "DailyLimit";
    const title = dayLimit
        ? words.dayLimitTitle
        : nothingSaved
          ? words.unsavedTitle
          : view.stop === "Connection"
            ? words.connectionTitle
            : words.stoppedTitle;
    const listStays = listDraft(holder).source === "file" ? fileStrings.review.listStays : words.review.listStays;
    return (
        <div className="bd-import-card">
            <Mascot pose="error" size={112} />
            <PageHeading className="bd-import-card__title">{title}</PageHeading>
            <div role="alert">
                <p>{nothingSaved ? unsaved(view) : words.stopped(view)}</p>
                {dayLimit && view.retryAt != null && <p>{words.saveAfter(view.retryAt)}</p>}
                {dayLimit && <p>{isListed(view) ? listStays : words.picksStay}</p>}
            </div>
            <div className="bd-import-card__actions">
                {/* The day's limit lets nothing more in today, so the way on is the library. */}
                {dayLimit && (
                    <ButtonLink to={app.routes.library()} variant="primary">
                        {words.goToLibrary}
                    </ButtonLink>
                )}
                <Button variant={dayLimit ? "secondary" : "primary"} onClick={() => holder.saveRest()}>
                    {nothingSaved ? words.tryAgain : words.saveRest}
                </Button>
                {nothingSaved ? (
                    <Button onClick={onLeave}>{words.leave}</Button>
                ) : (
                    <Button onClick={() => holder.stopHere()}>{words.stopHere}</Button>
                )}
            </div>
        </div>
    );
}
