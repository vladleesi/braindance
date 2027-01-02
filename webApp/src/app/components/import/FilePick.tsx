// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder } from "braindance";
import { type DragEvent, useEffect, useRef, useState } from "react";
import { MAX_COLUMNS, MAX_FILE_BYTES, MAX_ROWS } from "../../importFile/table";
import { PageHeading } from "../../router/PageHeading";
import { Button } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { bringIntoView } from "./bringIntoView";
import { saveFile } from "./download";
import { fileStrings as words } from "./fileStrings";
import { listDraft, needsTitles, type Refusal, readFile, refuse } from "./listDraft";
import { useAlive } from "./useAlive";

const MEGABYTES = MAX_FILE_BYTES / 1024 / 1024;

/** What the file picker offers. The reader decides by what a file holds, whatever it is called. */
// A ZIP is not read, but is offered so that the page can say which file in it to choose.
const ACCEPTED =
    ".csv,.tsv,.txt,.json,.zip,text/csv,text/comma-separated-values,text/tab-separated-values,text/plain,application/json,application/zip";

const SPREADSHEET = /\.(xlsx?|xlsm|ods|numbers)$/i;
const ZIP = /\.zip$/i;

function refusalWords(refusal: Refusal): { title: string; body: string } {
    if (refusal.code === "several") return words.problems.several(refusal.files);
    if (refusal.code === "folder") return words.problems.folder;
    const { problem, name, size } = refusal;
    // A large ZIP is refused for its size before anyone sees what it is.
    if ((problem.code === "type" || problem.code === "big") && ZIP.test(name)) return words.problems.zip(name);
    switch (problem.code) {
        case "type":
            return SPREADSHEET.test(name) ? words.problems.spreadsheet(name) : words.problems.type(name);
        case "big":
            return words.problems.big(name, size, MEGABYTES);
        case "rows":
            return words.problems.rows(name, problem.rows, MAX_ROWS);
        case "columns":
            return words.problems.columns(name, problem.columns, MAX_COLUMNS);
        case "broken":
            return words.problems.broken(name, problem.line);
        case "slow":
            return words.problems.slow;
        default:
            return words.problems[problem.code](name);
    }
}

/** Whether what is dragged is files, and not text or a link of the page. */
const carriesFiles = (event: { dataTransfer: DataTransfer | null }) =>
    event.dataTransfer?.types.includes("Files") === true;

/** Step 1 for a file: the box that takes it, what is said while it is read, and why one is not taken. */
export function FilePick({ holder, phone }: { holder: ImportHolder; phone: boolean }) {
    const draft = listDraft(holder);
    const [, setRead] = useState(0);
    // How often a file was refused: each time, the message is said again and focus goes to the way on.
    const [refused, setRefused] = useState(draft.refusal ? 1 : 0);
    const [dragging, setDragging] = useState(false);
    const alive = useAlive();
    const input = useRef<HTMLInputElement>(null);
    const box = useRef<HTMLDivElement>(null);
    const message = useRef<HTMLDivElement>(null);
    const redraw = () => {
        if (!alive.current) return;
        setRead((times) => times + 1);
        if (draft.refusal) setRefused((times) => times + 1);
    };

    // A file that was still being read when the page was left and opened again says when it is done.
    // biome-ignore lint/correctness/useExhaustiveDependencies: once, for the reading the page opened with.
    useEffect(() => {
        draft.reading?.then(redraw);
    }, []);

    // A file dropped beside the box would open in the browser and take the page with it.
    useEffect(() => {
        const stay = (event: globalThis.DragEvent) => {
            if (!carriesFiles(event) || box.current?.contains(event.target as Node)) return;
            event.preventDefault();
            if (event.dataTransfer) event.dataTransfer.dropEffect = "none";
        };
        const drop = (event: globalThis.DragEvent) => {
            if (carriesFiles(event)) event.preventDefault();
        };
        window.addEventListener("dragover", stay);
        window.addEventListener("drop", drop);
        return () => {
            window.removeEventListener("dragover", stay);
            window.removeEventListener("drop", drop);
        };
    }, []);

    useEffect(() => {
        if (refused === 0) return;
        // As where an answer is missing: the reason takes the focus, and the button to go on with is next.
        message.current?.focus({ preventScroll: true });
        bringIntoView(message.current);
    }, [refused]);

    const take = (files: ArrayLike<File>) => {
        const file = files[0];
        if (!file) return;
        if (files.length > 1) refuse(holder, draft, { code: "several", files: files.length });
        else readFile(holder, draft, file);
        draft.reading?.then(redraw);
        redraw();
    };

    const over = (event: DragEvent) => {
        if (!carriesFiles(event)) return;
        event.preventDefault();
        event.dataTransfer.dropEffect = "copy";
        setDragging(true);
    };
    const leave = (event: DragEvent) => {
        if (!event.currentTarget.contains(event.relatedTarget as Node | null)) setDragging(false);
    };
    const drop = (event: DragEvent) => {
        event.preventDefault();
        setDragging(false);
        if (event.dataTransfer.items?.[0]?.webkitGetAsEntry?.()?.isDirectory) {
            refuse(holder, draft, { code: "folder" });
            redraw();
        } else take(event.dataTransfer.files);
    };

    const { file, opened, refusal } = draft;
    const reading = draft.reading !== null && file !== null;
    // A file the reader has, whose columns the player has not been shown: it has nothing to take titles from.
    const noTitles = !dragging && file && opened && needsTitles(opened) ? opened : null;
    const problem = dragging
        ? null
        : refusal
          ? refusalWords(refusal)
          : noTitles && file
            ? words.problems.noTitles(file.name, noTitles.summary.columns.length)
            : null;
    // Read and asked about before, and come back to with Back.
    const held = !reading && !noTitles && opened && file && opened.summary.format !== "list" ? file : null;
    const title = dragging
        ? words.letGo
        : reading && file
          ? words.reading(file.name)
          : problem
            ? problem.title
            : phone
              ? words.chooseTitle
              : words.dropTitle;
    const body = dragging ? words.readHere : reading ? words.readingBody : problem ? problem.body : words.dropBody;

    return (
        <>
            {/* The box's words change in place, so what is being done is also said on its own. */}
            <p className="bd-visually-hidden" role="status">
                {reading && file ? words.reading(file.name) : ""}
            </p>
            {/* biome-ignore lint/a11y/noStaticElementInteractions: dropping is a shortcut to the button inside. */}
            <div
                ref={box}
                className={classes("bd-import-drop", dragging && "is-over", problem && "is-refused")}
                onDragEnter={over}
                onDragOver={over}
                onDragLeave={leave}
                onDrop={drop}
            >
                <Icon
                    className="bd-import-drop__icon"
                    name={problem ? "alert" : "download"}
                    size={28}
                    strokeWidth={1.8}
                />
                <div key={refused} ref={message} role={problem ? "alert" : undefined} tabIndex={-1}>
                    <PageHeading className="bd-import-head__title">{title}</PageHeading>
                    <p>{body}</p>
                </div>
                <input
                    ref={input}
                    type="file"
                    // Out of sight as the other inputs that a control beside them stands for.
                    className="bd-visually-hidden"
                    tabIndex={-1}
                    aria-hidden="true"
                    accept={ACCEPTED}
                    onChange={(event) => {
                        const chosen = [...(event.target.files ?? [])];
                        // So that the same file, corrected, can be chosen again.
                        event.target.value = "";
                        take(chosen);
                    }}
                />
                {!dragging && !reading && (
                    <div className="bd-import-actions">
                        {held && (
                            <Button variant="primary" onClick={() => holder.askAboutText()}>
                                {words.open(held.name)}
                            </Button>
                        )}
                        {noTitles && (
                            <Button variant="primary" onClick={() => holder.askAboutText()}>
                                {words.showColumns}
                            </Button>
                        )}
                        <Button
                            variant={held || noTitles ? "secondary" : "primary"}
                            onClick={() => input.current?.click()}
                        >
                            {problem || held ? words.chooseAnother : words.choose}
                        </Button>
                        {!problem && !held && <Button onClick={() => holder.back()}>{words.noFile}</Button>}
                    </div>
                )}
                {!dragging && !reading && !problem && (
                    <p className="bd-import-row__note">{words.limits(MEGABYTES, MAX_ROWS)}</p>
                )}
            </div>
        </>
    );
}

/** Beside the box: what happens to a file, and where one comes from. */
export function FileHelp() {
    const sample = (kind: "CSV" | "JSON") => (
        <Button
            aria-label={words.sample(kind)}
            icon="download"
            onClick={() =>
                kind === "CSV"
                    ? saveFile("braindance-sample.csv", "text/csv;charset=utf-8", words.samples.csv)
                    : saveFile("braindance-sample.json", "application/json", words.samples.json)
            }
        >
            {kind}
        </Button>
    );
    return (
        <aside className="bd-import__promises bd-import-promises">
            {words.promises.map((promise) => (
                <div key={promise.title}>
                    <h2>{promise.title}</h2>
                    <p>{promise.body}</p>
                </div>
            ))}
            <h2>{words.where}</h2>
            <div>
                <h3>{words.tracker.title}</h3>
                <p>{words.tracker.body}</p>
            </div>
            <div>
                <h3>{words.backloggd.title}</h3>
                <p>{words.backloggd.body}</p>
            </div>
            <div>
                <h3>{words.playnite.title}</h3>
                <p>{words.playnite.body}</p>
            </div>
            <div>
                <h3>{words.spreadsheet.title}</h3>
                <p>{words.spreadsheet.body}</p>
                <div className="bd-import-actions">
                    {sample("CSV")}
                    {sample("JSON")}
                </div>
            </div>
        </aside>
    );
}
