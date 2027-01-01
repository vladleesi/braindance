// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Each question a file can need, as the page shows it: its words, its answers, and what an answer changes.

import type { Choices, Question, StatusChoice, Summary } from "../../importFile/messages";
import { MAX_NOTES } from "../../importFile/table";
import { fileStrings as words } from "./fileStrings";
import { importStatuses } from "./importStrings";

const { ask } = words;

export interface Asked {
    key: string;
    title: string;
    hint: string;
    /** What to say when Continue finds no answer. */
    miss: string;
    options: { value: string; name: string; hint?: string }[];
    selected: string | null;
    choose(value: string): Choices;
}

/** "2024-04-03" as "April 3, 2024", the same in every time zone. */
export const dayName = (day: string) =>
    new Intl.DateTimeFormat("en-US", { month: "long", day: "numeric", year: "numeric", timeZone: "UTC" }).format(
        new Date(day),
    );

const unsure = (hint: string) => ({ value: "none", name: ask.unsure, hint });

const leaveOut = (rows: number) => ({ value: "leaveOut", name: ask.leaveOut(rows), hint: ask.leaveOutHint });

/** The name of the verdict a score of [highest] becomes when [best] is the most one can give. */
function verdictOf(highest: number, best: number): string {
    const points = Math.floor((highest * 10) / best + 0.5 + 1e-9);
    const { verdictNames } = words;
    if (points >= 9) return verdictNames.love;
    if (points >= 7) return verdictNames.like;
    return points >= 5 ? verdictNames.mixed : verdictNames.not_for_me;
}

/** The columns with [use] at [column] and nowhere else. */
export const withUse = (uses: Choices["uses"], column: number, use: Choices["uses"][number]): Choices["uses"] =>
    uses.map((held, at) => (at === column ? use : held === use && use !== "unused" ? "unused" : held));

/** The column's own name, or its place when it has none. */
export const columnName = (summary: Summary, column: number) =>
    summary.columns[column]?.name || words.read.columnName(column);

export function asked(question: Question, choices: Choices, summary: Summary): Asked {
    switch (question.kind) {
        case "title": {
            const column = choices.uses.indexOf("title");
            return {
                key: "title",
                title: ask.title.title,
                hint: ask.title.hint,
                miss: ask.title.miss,
                options: summary.columns.map((held, at) => ({
                    value: String(at),
                    name: ask.title.column(columnName(summary, at)),
                    hint: held.examples.join(", "),
                })),
                selected: column < 0 ? null : String(column),
                choose: (value) => ({ ...choices, uses: withUse(choices.uses, Number(value), "title") }),
            };
        }
        case "statusOfAll":
            return {
                key: "statusOfAll",
                title: ask.status.title(question.rows),
                hint: ask.allHint,
                miss: ask.status.miss,
                options: importStatuses,
                selected: choices.statusOfAll,
                choose: (value) => ({ ...choices, statusOfAll: value as StatusChoice }),
            };
        case "played":
        case "word": {
            const isPlayed = question.kind === "played";
            // In a known file the word is one of its lists, which the reader knows and has no status for.
            const strange = summary.from?.used ? ask.word.noStatus : ask.word.unknown;
            const why = !isPlayed ? strange : question.word ? ask.word.unfinished : ask.word.hours;
            return {
                key: `${question.kind} ${question.word}`,
                title: question.word ? ask.word.title(question.word, question.rows) : ask.word.byHours(question.rows),
                hint: [why, ask.word.some(question.examples)].filter(Boolean).join(" "),
                miss: ask.word.miss(question.word, question.rows),
                options: [
                    // A game that was played is not one to wish for.
                    ...importStatuses.filter((status) => !isPlayed || status.value !== "wishlist"),
                    leaveOut(question.rows),
                ],
                selected: isPlayed
                    ? choices.played
                    : (choices.words.find(([word]) => word === question.word)?.[1] ?? null),
                choose: (value) =>
                    isPlayed
                        ? { ...choices, played: value as StatusChoice }
                        : {
                              ...choices,
                              words: choices.words.map(([word, status]) => [
                                  word,
                                  word === question.word ? (value as StatusChoice) : status,
                              ]),
                          },
            };
        }
        case "otherWords":
            return {
                key: "otherWords",
                title: ask.others.title(question.words.length, question.rows),
                hint: ask.others.some(question.words),
                miss: ask.others.miss,
                options: [...importStatuses, leaveOut(question.rows)],
                selected: choices.otherWords,
                choose: (value) => ({ ...choices, otherWords: value as StatusChoice }),
            };
        case "bestScore":
            return {
                key: "bestScore",
                title: ask.score.title,
                hint: ask.score.hint(question.highest),
                miss: ask.score.miss,
                options: [
                    ...[5, 10, 100].map((best) => ({
                        value: String(best),
                        name: String(best),
                        hint: ask.score.becomes(question.highest, verdictOf(question.highest, best)),
                    })),
                    unsure(ask.score.unsure),
                ],
                selected: choices.bestScore === null ? null : String(choices.bestScore),
                choose: (value) => ({
                    ...choices,
                    bestScore: value === "none" ? value : (Number(value) as Choices["bestScore"]),
                }),
            };
        case "dateOrder":
            return {
                key: "dateOrder",
                title: ask.date.title(question.example),
                hint: ask.date.hint,
                miss: ask.date.miss,
                options: [
                    { value: "day", name: dayName(question.dayFirst), hint: ask.date.dayFirst },
                    { value: "month", name: dayName(question.monthFirst), hint: ask.date.monthFirst },
                    unsure(ask.date.unsure),
                ],
                selected: choices.dateOrder,
                choose: (value) => ({ ...choices, dateOrder: value as Choices["dateOrder"] }),
            };
        case "unit":
            return {
                key: "unit",
                title: ask.unit.title,
                hint: ask.unit.hint(question.example),
                miss: ask.unit.miss,
                options: [
                    ...Object.entries(words.read.units).map(([value, name]) => ({ value, name })),
                    unsure(ask.unit.unsure),
                ],
                selected: choices.unit,
                choose: (value) => ({ ...choices, unit: value as Choices["unit"] }),
            };
        case "longNotes":
            return {
                key: "longNotes",
                title: ask.notes.title(question.rows),
                hint: ask.notes.hint(MAX_NOTES, question.examples),
                miss: ask.notes.miss(question.rows),
                options: [
                    { value: "shorten", name: ask.notes.shorten, hint: ask.notes.shortenHint(MAX_NOTES) },
                    { value: "leaveOut", name: ask.notes.leaveOut(question.rows), hint: ask.notes.leaveOutHint },
                ],
                selected: choices.longNotes,
                choose: (value) => ({ ...choices, longNotes: value as Choices["longNotes"] }),
            };
    }
}
