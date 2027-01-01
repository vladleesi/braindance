// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The cases both readers have to pass, from core/src/importCases. Each one also checks that no row goes missing.

import { readdirSync, readFileSync } from "node:fs";
import { join, resolve } from "node:path";
import { describe, expect, it } from "vitest";
import type { Choices } from "../importFile/messages";
import { expectAnswer, readerDriver } from "../testing/readerDriver";

const root = resolve(import.meta.dirname, "../../../../core/src/importCases");
const cases = readdirSync(root, { withFileTypes: true })
    .filter((entry) => entry.isDirectory())
    .map((entry) => entry.name);

/** The input of a case: the file in its folder, or what its recipe writes, so that no big file is checked in. */
function inputOf(folder: string): { input: string; content: Uint8Array<ArrayBuffer> } {
    const file = readdirSync(folder).find((name) => name.startsWith("input."));
    if (file) return { input: file, content: new Uint8Array(readFileSync(join(folder, file))) };
    const recipe: { input: string; parts: [text: string, times: number][] } = JSON.parse(
        readFileSync(join(folder, "recipe.json"), "utf8"),
    );
    const text = recipe.parts.map(([part, times]) =>
        Array.from({ length: times }, (_, at) => part.replaceAll("{n}", String(at + 1))).join(""),
    );
    return { input: recipe.input, content: new TextEncoder().encode(text.join("")) };
}

/** Every guess the reader made stands in the answered choices. */
function expectGuessesKept(guessed: Choices, chosen: Choices) {
    for (const [key, value] of Object.entries(guessed)) {
        if (value === null || key === "uses" || key === "words") continue;
        expect(chosen[key as keyof Choices], key).toEqual(value);
    }
    guessed.uses.forEach((use, column) => {
        if (use !== "unused") expect(chosen.uses[column], `column ${column}`).toBe(use);
    });
    for (const [word, status] of guessed.words) {
        if (status !== null) expect(chosen.words).toContainEqual([word, status]);
    }
}

describe("shared import cases", () => {
    it("finds the cases", () => {
        expect(cases.length).toBeGreaterThan(20);
    });

    it.each(cases)("%s", async (name) => {
        const folder = join(root, name);
        const expected = JSON.parse(readFileSync(join(folder, "expected.json"), "utf8"));
        const { input, content } = inputOf(folder);
        const reader = readerDriver();
        const answer =
            input === "input.txt"
                ? await reader.openList(new TextDecoder().decode(content), expected.splitCommas ?? null)
                : await reader.openFile(content, input);
        if (expected.problem) {
            expect(expectAnswer(answer, "problem").problem).toEqual(expected.problem);
            return;
        }
        const opened = expectAnswer(answer, "opened");
        if (expected.opens) {
            const { rows, columns } = opened.summary;
            expect({ rows, columns: columns.length }).toEqual(expected.opens);
            return;
        }
        expect(opened.summary).toEqual(expected.summary);
        // Both ways: what the reader guesses on its own, and what it asks, before the player answered anything.
        expect({ choices: opened.choices, questions: opened.understanding.questions }).toEqual(expected.opened);
        expectGuessesKept(opened.choices, expected.choices);
        const shown = expectAnswer(await reader.send({ type: "understand", choices: expected.choices }), "understood");
        expect(shown.choices).toEqual(expected.choices);
        const read = expectAnswer(await reader.send({ type: "rows", choices: expected.choices }), "rowsRead");
        expect(read.rows).toEqual(expected.rows);
        expect(read.leftOut).toEqual(expected.leftOut);
        expect(read.changed).toEqual(expected.changed);
        expect(read.rows.length + read.leftOut.length).toBe(expected.summary.rows);
        if (expected.download) {
            const request = { type: "leftOutFile", rows: expected.download.rows } as const;
            const written = expectAnswer(await reader.send(request), "leftOutText");
            expect(written.text).toBe(expected.download.text);
        }
    });
});
