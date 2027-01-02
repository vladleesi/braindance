// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportedGameView, ImportHolder, ImportView } from "braindance";
import { useState } from "react";
import { Button } from "../ui/Button";
import { columnName } from "./askedOf";
import { fileStrings } from "./fileStrings";
import { importStrings as words } from "./importStrings";
import type { ListDraft } from "./listDraft";
import type { LostTitle } from "./lostTitles";
import { canBeWrittenOver } from "./rowWords";
import { Choices } from "./StatusChoices";

/** More lines than this about what changed are folded away. */
const SHOWN = 2;

/** Everything that did not go in as the file or list wrote it, one line each. */
function changeLines(view: ImportView, draft: ListDraft): string[] {
    const repeated = view.repeated + (draft.opened?.summary.repeatedLines ?? 0);
    const joined = view.rows.filter((row) => (row.imported?.plays ?? 0) > 1).length;
    const games = (what: (imported: ImportedGameView) => boolean) =>
        view.rows.filter((row) => row.imported && what(row.imported)).length;
    const notes = games((game) => game.notesLeftOut);
    const dates = games((game) => game.datesDropped);
    const columns = draft.source === "file" ? (draft.opened?.summary.columns ?? []) : [];
    const summary = draft.opened?.summary;
    const unused = columns.flatMap((_, at) =>
        summary && draft.choices?.uses[at] === "unused" ? [columnName(summary, at)] : [],
    );
    const { review } = fileStrings;
    return [
        repeated > 0 ? words.repeatedLines(repeated) : "",
        joined > 0 ? words.review.joined(joined) : "",
        ...draft.changed.map((note) => review.changes[note.kind](note.rows, note.example)),
        notes > 0 ? review.notesJoined(notes) : "",
        dates > 0 ? review.datesJoined(dates) : "",
        unused.length > 0 ? review.unused(unused) : "",
    ].filter(Boolean);
}

/** The choice for games that are in the library already: they stay, or they take what the file says. */
function KeepOrReplace({ holder, replacing }: { holder: ImportHolder; replacing: boolean }) {
    const [open, setOpen] = useState(false);
    return (
        <>
            <Button aria-expanded={open} onClick={() => setOpen(!open)}>
                {words.change}
            </Button>
            {open && (
                <fieldset className="bd-import-choices bd-import-panel">
                    <legend className="bd-visually-hidden">{fileStrings.review.existing}</legend>
                    <Choices
                        name="bd-import-existing"
                        options={[
                            { value: "keep", name: fileStrings.review.keepMine },
                            { value: "replace", name: fileStrings.review.replace },
                        ]}
                        selected={replacing ? "replace" : "keep"}
                        onSelect={(value) => holder.replaceExisting(value === "replace")}
                    />
                    <p>{fileStrings.review.replaceUndo}</p>
                </fieldset>
            )}
        </>
    );
}

/** What a review of a list says before its games: what is there already, what stays out and what was joined. */
export function ImportListFacts({
    holder,
    view,
    draft,
    lost,
    leftOut,
    onShowLeftOut,
}: {
    holder: ImportHolder;
    view: ImportView;
    draft: ListDraft;
    lost: LostTitle[];
    /** How many games the player took out with their menu. */
    leftOut: number;
    onShowLeftOut: () => void;
}) {
    const owned = view.rows.filter((row) => row.kind === "Owned").length;
    const of = (...reasons: LostTitle["reason"][]) => lost.filter((title) => reasons.includes(title.reason)).length;
    const total = lost.length + leftOut;
    const changes = changeLines(view, draft);
    // Each line wraps on a phone, so a little space tells them apart.
    const said = (
        <div className="bd-import-panel">
            {changes.map((change) => (
                <p key={change}>{change}</p>
            ))}
        </div>
    );
    // Only a file is written over what is there, only a game it says something about, and only when the library could
    // be asked about every game.
    const writable = view.rows.filter(canBeWrittenOver).length;
    const canReplace = draft.source === "file" && writable > 0 && !view.unchecked;
    return (
        <>
            {owned > 0 && (
                <div className="bd-import-fact">
                    <h2>{words.review.ownedTitle}</h2>
                    <div>
                        <p>
                            {view.replacing && writable > 0
                                ? fileStrings.review.replaced(writable)
                                : words.review.owned(owned)}
                        </p>
                    </div>
                    {canReplace && <KeepOrReplace holder={holder} replacing={view.replacing} />}
                </div>
            )}
            {total > 0 && (
                <div className="bd-import-fact">
                    <h2>{words.leftOut}</h2>
                    <div>
                        <p>
                            {words.review.leftOut(total, {
                                notFound: of("notFound"),
                                notLookedUp: of("notLookedUp"),
                                yours: of("yours") + leftOut,
                                unreadable: of("noTitle", "tooManyCells"),
                            })}
                        </p>
                    </div>
                    <Button aria-label={words.review.showLeftOut} onClick={onShowLeftOut}>
                        {words.review.show}
                    </Button>
                </div>
            )}
            {changes.length > 0 && (
                <div className="bd-import-fact">
                    <h2>{words.review.changedTitle}</h2>
                    <div>
                        {changes.length > SHOWN ? (
                            <details>
                                <summary>
                                    {fileStrings.review.changed(changes.length)} {fileStrings.review.details}
                                </summary>
                                {said}
                            </details>
                        ) : (
                            said
                        )}
                    </div>
                </div>
            )}
        </>
    );
}
