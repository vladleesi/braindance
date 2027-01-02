// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type ReactNode, type Ref, useEffect, useRef, useState } from "react";
import type { AnswerOf, Choices, StatusChoice, StoreChoice, Use } from "../../importFile/messages";
import { Button } from "../ui/Button";
import { Icon } from "../ui/Icon";
import "../ui/formControls.css";
import { columnName, withUse } from "./askedOf";
import { fileStrings as words } from "./fileStrings";
import { importStatuses } from "./importStrings";

const { read } = words;

type Read = AnswerOf<"opened" | "understood">;

function Select({
    label,
    value,
    options,
    onChange,
    disabled,
    ref,
}: {
    label: string;
    value: string;
    options: [value: string, name: string][];
    onChange: (value: string) => void;
    disabled: boolean;
    ref?: Ref<HTMLSelectElement>;
}) {
    return (
        <select
            ref={ref}
            className="bd-field__input"
            disabled={disabled}
            aria-label={label}
            value={value}
            onChange={(event) => onChange(event.target.value)}
        >
            {options.map(([option, name]) => (
                <option key={option} value={option}>
                    {name}
                </option>
            ))}
        </select>
    );
}

/** One thing of the file and what it goes to here. */
function Line({ name, about, children }: { name: string; about: string; children: ReactNode }) {
    return (
        <li>
            <span className="bd-import-option__text">
                <span className="bd-import-row__name">{name}</span>
                <span className="bd-import-row__note">{about}</span>
            </span>
            {children}
        </li>
    );
}

/** A change the file could not take: of the check box of the first row, or of the column in that place. */
export interface Refused {
    at: number | "firstRow";
    text: string;
}

interface Fact {
    key: string;
    title: string;
    text: string;
    /** What Change opens, or nothing when there is nothing to change. */
    panel: ReactNode;
}

const statusOptions = (selected: string | null): [string, string][] => [
    ...(selected === null ? [["", read.choose] as [string, string]] : []),
    ...importStatuses.map((status): [string, string] => [status.value, status.name]),
    ["leaveOut", read.leftOut],
];

const statusName = (value: StatusChoice | null) =>
    value === "leaveOut" ? read.leftOut : importStatuses.find((status) => status.value === value)?.name;

/** What the facts need to change how a file is read. */
interface Changing {
    onChange: (next: Choices) => void;
    refused: Refused | null;
    /** Reads the file as its tracker's, or by the names of its columns alone. */
    onReadAs: (asKnown: boolean) => void;
    /** While the file is read again, no answer can be changed. */
    rereading: boolean;
    sourceSelect: Ref<HTMLSelectElement>;
}

/** How the reader took the file's words, scores, hours, stores and columns, with a way to change each. */
function facts(
    { summary, understanding }: Read,
    choices: Choices,
    { onChange, refused, onReadAs, rereading, sourceSelect }: Changing,
): Fact[] {
    // Said where the control is that was just used: the questions above it may fill more than the window.
    const why = (at: Refused["at"]) => refused?.at === at && <p className="bd-import-alert">{refused.text}</p>;
    const { uses } = choices;
    const found: Fact[] = [];
    const has = (use: Use) => uses.includes(use);
    const open = (kind: string) =>
        understanding.questions.some((question) => question.kind === kind && !question.answered);

    const { from } = summary;
    if (from) {
        found.push({
            key: "source",
            title: read.from,
            text: from.used ? read.known(from.source) : read.otherApp,
            panel: (
                <>
                    <div className="bd-field">
                        <span className="bd-field__label" aria-hidden="true">
                            {read.from}
                        </span>
                        <Select
                            ref={sourceSelect}
                            label={read.from}
                            value={from.used ? "known" : "other"}
                            options={[
                                ["known", words.sources[from.source]],
                                ["other", read.anotherApp],
                            ]}
                            onChange={(value) => onReadAs(value === "known")}
                            disabled={rereading}
                        />
                    </div>
                    <p>{read.startOver}</p>
                </>
            ),
        });
    }

    if (has("status") && understanding.words.length > 0) {
        const taken = understanding.words.map(({ word, rows }) => {
            const entry = choices.words.find(([held]) => held === word);
            const status = entry ? (entry[1] ?? choices.otherWords) : choices.played;
            const change = (value: string) => {
                const chosen = value as StatusChoice;
                onChange(
                    entry
                        ? {
                              ...choices,
                              words: choices.words.map(([held, was]) => [held, held === word ? chosen : was]),
                          }
                        : { ...choices, played: chosen },
                );
            };
            return { word: word || read.noStatus, rows, status, change };
        });
        found.push({
            key: "words",
            title: read.statuses,
            text: taken
                .flatMap(({ word, status }) => {
                    const name = statusName(status);
                    return name ? [read.goes(word, name)] : [];
                })
                .join(", "),
            panel: (
                <ul className="bd-import-map">
                    {taken.map(({ word, rows, status, change }) => (
                        <Line key={word} name={word} about={read.rows(rows)}>
                            <Select
                                label={word}
                                value={status ?? ""}
                                options={statusOptions(status)}
                                onChange={change}
                                disabled={rereading}
                            />
                        </Line>
                    ))}
                </ul>
            ),
        });
    }

    if (has("rating")) {
        const best = choices.bestScore;
        const { verdicts } = understanding;
        const text =
            typeof best === "number"
                ? read.outOf(best)
                : best === "none"
                  ? read.noVerdicts
                  : open("bestScore")
                    ? read.notChosen
                    : read.ownScale;
        found.push({
            key: "scores",
            title: read.scores,
            text,
            panel: best !== null && (
                <>
                    <div className="bd-field">
                        <span className="bd-field__label" aria-hidden="true">
                            {read.scoresOutOf}
                        </span>
                        <Select
                            label={read.scoresOutOf}
                            value={String(best)}
                            options={[
                                ...["5", "10", "100"].map((n): [string, string] => [n, n]),
                                ["none", words.ask.unsure],
                            ]}
                            onChange={(value) =>
                                onChange({
                                    ...choices,
                                    bestScore: value === "none" ? value : (Number(value) as Choices["bestScore"]),
                                })
                            }
                            disabled={rereading}
                        />
                    </div>
                    {verdicts && (
                        <ul>
                            {(["love", "like", "mixed", "not_for_me"] as const).map((verdict) => (
                                <li key={verdict}>
                                    {read.ranges[verdict]} {words.verdictNames[verdict]}: {read.rows(verdicts[verdict])}
                                </li>
                            ))}
                        </ul>
                    )}
                    <p>{read.halves}</p>
                </>
            ),
        });
    }

    if (has("hours")) {
        // What a tracker wrote as the playtime says what it counts, so no other unit changes what comes in.
        const written = understanding.writtenPlaytime;
        const unit = written && choices.unit !== "none" ? "hours" : choices.unit;
        const longest = understanding.longestPlaytime;
        const text =
            unit === "none"
                ? read.noHours
                : unit
                  ? read.inUnit(read.units[unit].toLowerCase())
                  : open("unit")
                    ? read.notChosen
                    : read.ownUnit;
        found.push({
            key: "hours",
            title: read.playtime,
            text:
                longest?.hours && unit !== "none"
                    ? `${text} ${read.longest(longest.text, Math.round(longest.hours * 10) / 10)}`
                    : text,
            panel: unit !== null && (
                <div className="bd-field">
                    <span className="bd-field__label" aria-hidden="true">
                        {read.counts}
                    </span>
                    <Select
                        label={read.counts}
                        value={unit}
                        options={[
                            ...Object.entries(written ? { hours: read.units.hours } : read.units),
                            ["none", words.ask.unsure],
                        ]}
                        onChange={(value) => onChange({ ...choices, unit: value as Choices["unit"] })}
                        disabled={rereading}
                    />
                </div>
            ),
        });
    }

    if (has("store")) {
        const held = new Map(choices.stores);
        const named = understanding.stores.filter((store) => store.name);
        const without = understanding.stores.find((store) => !store.name)?.rows ?? 0;
        const options = Object.entries(words.stores) as [string, string][];
        // Several names of the file can be one store here, such as two launchers that are both "Another store".
        const totals = new Map<string, number>();
        for (const { name, rows } of named) {
            const place = held.get(name);
            const shown = place && place !== "none" ? words.stores[place] : name;
            totals.set(shown, (totals.get(shown) ?? 0) + rows);
        }
        found.push({
            key: "stores",
            title: read.stores,
            text: [
                [...totals].map(([name, rows]) => read.storeCount(name, rows)).join(", "),
                without > 0 ? read.noStore(without) : "",
            ]
                .filter(Boolean)
                .join(". "),
            panel: named.length > 0 && (
                <ul className="bd-import-map">
                    {named.map(({ name, rows }) => (
                        <Line
                            key={name}
                            name={name}
                            about={held.has(name) ? read.rows(rows) : `${read.rows(rows)}. ${read.unknownStore}`}
                        >
                            <Select
                                label={name}
                                value={held.get(name) ?? "none"}
                                options={options}
                                onChange={(value) => {
                                    const place = value as StoreChoice;
                                    onChange({
                                        ...choices,
                                        stores: [...held.set(name, place)],
                                    });
                                }}
                                disabled={rereading}
                            />
                        </Line>
                    ))}
                </ul>
            ),
        });
    }

    const unused = summary.columns.flatMap((_, at) => (uses[at] === "unused" ? [columnName(summary, at)] : []));
    const total = summary.columns.length;
    found.push({
        key: "columns",
        title: read.columns,
        text: unused.length === 0 ? read.usedAll(total) : read.used(total - unused.length, total, unused),
        panel: (
            <>
                {/* A known file is known by its first row, so there is nothing to say about it. */}
                {summary.format === "csv" && !from?.used && (
                    <label className="bd-import-check">
                        <input
                            type="checkbox"
                            checked={choices.firstRowIsNames}
                            disabled={rereading}
                            onChange={(event) => onChange({ ...choices, firstRowIsNames: event.target.checked })}
                        />
                        {read.firstRow}
                    </label>
                )}
                {why("firstRow")}
                <ul className="bd-import-map">
                    {summary.columns.map((column, at) => (
                        <Line
                            // biome-ignore lint/suspicious/noArrayIndexKey: a column is its place in the file.
                            key={at}
                            name={columnName(summary, at)}
                            about={column.examples.join(", ")}
                        >
                            <Select
                                label={columnName(summary, at)}
                                value={uses[at] ?? "unused"}
                                options={Object.entries(words.uses)}
                                onChange={(value) => onChange({ ...choices, uses: withUse(uses, at, value as Use) })}
                                disabled={rereading}
                            />
                            {why(at)}
                        </Line>
                    ))}
                </ul>
            </>
        ),
    });
    return found;
}

/** What needs no answer: how the file was read, closed until the player wants to look. */
export function FileRead({
    opened,
    choices,
    onChange,
    refused,
    onReadAs,
    rereading,
}: {
    opened: Read;
    choices: Choices;
} & Omit<Changing, "sourceSelect">) {
    const [changing, setChanging] = useState<string | null>(null);
    const sourceSelect = useRef<HTMLSelectElement>(null);
    const wasRereading = useRef(false);

    // A select that was turned off loses the focus, which goes back to it once the file is read.
    useEffect(() => {
        const lost = document.activeElement === document.body;
        if (wasRereading.current && !rereading && lost) sourceSelect.current?.focus();
        wasRereading.current = rereading;
    }, [rereading]);
    return (
        <details className="bd-import-read">
            <summary>
                <h2 className="bd-import-subtitle">{read.title}</h2>
                <span className="bd-import-row__note">{read.lead}</span>
                <Icon className="bd-import-read__turn" name="chevronDown" size={18} strokeWidth={2} />
            </summary>
            {facts(opened, choices, { onChange, refused, onReadAs, rereading, sourceSelect }).map(
                ({ key, title, text, panel }) => {
                    const isOpen = changing === key;
                    return (
                        <div key={key} className="bd-import-fact">
                            <h3>{title}</h3>
                            <div>
                                <p>{text}</p>
                            </div>
                            {panel && (
                                <Button
                                    aria-label={isOpen ? read.closeWhat(title) : read.changeWhat(title)}
                                    aria-expanded={isOpen}
                                    onClick={() => setChanging(isOpen ? null : key)}
                                >
                                    {isOpen ? read.close : read.change}
                                </Button>
                            )}
                            {panel && isOpen && <div className="bd-import-panel">{panel}</div>}
                        </div>
                    );
                },
            )}
        </details>
    );
}
