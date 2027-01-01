// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder, ImportView } from "braindance";
import { useApp } from "../../bridge/AppContext";
import { PageHeading } from "../../router/PageHeading";
import { Button, ButtonLink } from "../ui/Button";
import { DownloadRows } from "./DownloadRows";
import { rowsNotImported } from "./download";
import { fileStrings } from "./fileStrings";
import { importStatuses, importStrings as words } from "./importStrings";
import { type ListDraft, listDraft } from "./listDraft";
import { UndoOffer } from "./RecentImports";

/** The rows of a file that did not come in, to take away and put right. */
function NotImported({ holder, view, draft }: { holder: ImportHolder; view: ImportView; draft: ListDraft }) {
    const rows = () => rowsNotImported(holder, view, draft);
    const total = rows().length;
    if (total === 0) return null;
    return (
        <section className="bd-import-failed">
            <h2 className="bd-import-subtitle">{fileStrings.notIn(total)}</h2>
            <p>{fileStrings.notInBody}</p>
            <DownloadRows draft={draft} rows={rows} />
        </section>
    );
}

/** What the import did. */
export function ImportDone({ holder, view }: { holder: ImportHolder; view: ImportView }) {
    const app = useApp();
    // With the titles of a list that had no game.
    const draft = listDraft(holder);
    const leftOut = view.rows.filter((row) => row.kind === "LeftOut").length + draft.unmatched;
    const datesDropped = view.rows.filter((row) => row.kind === "Add" && row.imported?.datesDropped).length;
    const again = view.failed.filter((row) => row.code == null).length;
    // The page says what this import did, never what the library holds now: the player may have changed it since.
    // While some games may still get in, "no games were imported" would say too much, and so it would for a game that
    // may be from this import.
    const open = view.unsure.length > 0 || again > 0;
    const noTitle = open ? words.doneOpen : view.foundAgain > 0 ? words.finished : words.noneImported;
    const title = view.imported > 0 ? words.doneTitle(view.imported) : noTitle;
    const places = importStatuses.flatMap((option) => view.places.filter((place) => place.status === option.value));
    // One place that took every imported game is said under the title, and several are a line each.
    const only = places.length === 1 && places[0]?.games === view.imported ? places[0] : undefined;
    const facts = [
        ...(only ? [] : places.map((place) => ({ total: place.games, label: words.toPlace(place.status) }))),
        { total: view.updated, label: fileStrings.updated },
        { total: datesDropped, label: fileStrings.datesDropped },
        { total: view.already, label: words.wereAlready(view.already) },
        { total: view.foundAgain, label: words.foundAgain },
        { total: leftOut, label: words.wereLeftOut },
        { total: view.notImported, label: words.wereNotSent },
        { total: view.failed.length, label: words.didNotGetIn },
    ].filter((fact) => fact.total > 0);
    return (
        <>
            <div className="bd-import-head">
                <PageHeading className="bd-import-head__title">{title}</PageHeading>
                {only && <p>{words.wentTo(only.status, only.games)}</p>}
            </div>
            {facts.length > 0 && (
                <ul className="bd-import-facts">
                    {facts.map((fact) => (
                        <li key={fact.label}>
                            <span className="bd-numeral">{words.count(fact.total)}</span> {fact.label}
                        </li>
                    ))}
                </ul>
            )}
            <div className="bd-import-actions bd-import-actions--end">
                <ButtonLink to={app.routes.library()} variant="primary">
                    {words.goToLibrary}
                </ButtonLink>
                <Button onClick={() => holder.leave()}>{words.importMore}</Button>
            </div>
            {view.result && <UndoOffer holder={holder} result={view.result} />}
            {/* The page keeps a file's rows also when picked games are imported after it was looked at. */}
            {draft.source === "file" && view.rows.every((row) => row.imported) && (
                <NotImported holder={holder} view={view} draft={draft} />
            )}
            {view.unsure.length > 0 && (
                <section className="bd-import-failed">
                    <p>{words.unsureTitle}</p>
                    <ul>
                        {view.unsure.map((game) => (
                            <li key={game.id}>{game.title}</li>
                        ))}
                    </ul>
                </section>
            )}
            {view.failed.length > 0 && (
                <section className="bd-import-failed">
                    <h2 className="bd-import-subtitle">{words.failedTitle(view.failed.length)}</h2>
                    {again > 0 && (
                        <Button onClick={() => holder.retryPostponed()}>
                            {again === view.failed.length ? words.tryThemAgain(again) : words.tryUnanswered(again)}
                        </Button>
                    )}
                    <ul>
                        {view.failed.map((row) => (
                            <li key={row.game.id}>
                                <span>{row.game.title}</span>
                                <span>
                                    {row.code == null
                                        ? words.noReply
                                        : (words.failedReasons[row.code] ?? words.notAdded)}
                                </span>
                            </li>
                        ))}
                    </ul>
                </section>
            )}
        </>
    );
}
