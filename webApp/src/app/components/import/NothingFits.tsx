// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder } from "braindance";
import { useState } from "react";
import { PageHeading } from "../../router/PageHeading";
import { Button } from "../ui/Button";
import { withUse } from "./askedOf";
import { fileStrings } from "./fileStrings";
import { type ListDraft, refuse } from "./listDraft";
import { useAlive } from "./useAlive";

/** Above the titles of a file when not one of them is a game: the column that was read as the titles may be wrong. */
export function NothingFits({ holder, draft, total }: { holder: ImportHolder; draft: ListDraft; total: number }) {
    const [reading, setReading] = useState(false);
    const alive = useAlive();
    const { opened, choices, file } = draft;
    const column = choices?.uses.indexOf("title") ?? -1;
    // With game numbers the titles are not asked for, and a file of one column has no other.
    const offered = column >= 0 && !choices?.uses.includes("gameId") && (opened?.summary.columns.length ?? 0) > 1;
    const words = fileStrings.nothing;

    // Back from the titles shows the questions, and back from those the page of the file.
    const toFile = () => {
        holder.back();
        holder.back();
    };

    const another = async () => {
        if (!choices || !file) return;
        setReading(true);
        const answer = await draft.reader().understand({ ...choices, uses: withUse(choices.uses, column, "unused") });
        if (!alive.current) return;
        setReading(false);
        if (!answer) return;
        if (answer.type === "problem") {
            refuse(holder, draft, { code: "problem", problem: answer.problem, ...file });
            toFile();
            return;
        }
        draft.opened = answer;
        draft.choices = answer.choices;
        holder.back();
    };

    return (
        <>
            <div className="bd-import-head">
                <PageHeading className="bd-import-head__title">{words.title}</PageHeading>
                <p>{words.body(total, offered)}</p>
            </div>
            <div className="bd-import-actions">
                {offered && (
                    <Button variant="primary" busy={reading} onClick={another}>
                        {words.column}
                    </Button>
                )}
                <Button onClick={toFile}>{words.file}</Button>
            </div>
        </>
    );
}
