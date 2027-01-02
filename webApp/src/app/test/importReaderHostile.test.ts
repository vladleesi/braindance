// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Files made to break the reader: over each limit, never closed, one huge line, deep and wide JSON, names that mean
// something to JavaScript, strange bytes, and random input. Each ends in a table or a known problem.

import { describe, expect, it } from "vitest";
import type { Problem, ReaderAnswer } from "../importFile/messages";
import { answered, expectAnswer, readerDriver } from "../testing/readerDriver";

const MB = 1024 * 1024;

async function problemOf(content: string | Uint8Array<ArrayBuffer>, name = "games.csv"): Promise<Problem> {
    return expectAnswer(await readerDriver().openFile(content, name), "problem").problem;
}

async function rowsOf(content: string | Uint8Array<ArrayBuffer>, name = "games.csv") {
    const reader = readerDriver();
    const opened = expectAnswer(await reader.openFile(content, name), "opened");
    const read = expectAnswer(await reader.send({ type: "rows", choices: answered(opened.choices) }), "rowsRead");
    return { opened, ...read };
}

const titles = (count: number) => `title\n${Array.from({ length: count }, (_, at) => `Game ${at + 1}`).join("\n")}`;

function bytes(...values: number[]): Uint8Array<ArrayBuffer> {
    return new Uint8Array(values);
}

describe("limits", () => {
    it("takes 5,000 rows and names the true number for one over", async () => {
        const { rows } = await rowsOf(titles(5000));
        expect(rows).toHaveLength(5000);
        expect(await problemOf(titles(5001))).toEqual({ code: "rows", rows: 5001 });
        expect(await problemOf(titles(7312))).toEqual({ code: "rows", rows: 7312 });
    });

    it("counts rows without column names too", async () => {
        const bare = Array.from({ length: 5001 }, (_, at) => `Game ${at},${at}`).join("\n");
        expect(await problemOf(bare)).toEqual({ code: "rows", rows: 5001 });
    });

    it("counts the items of JSON, and names too many of them before too many columns", async () => {
        const items = (count: number) => Array.from({ length: count }, (_, at) => ({ title: `Game ${at}` }));
        expectAnswer(await readerDriver().openFile(JSON.stringify(items(5000)), "games.json"), "opened");
        const wide = Object.fromEntries(Array.from({ length: 101 }, (_, at) => [`k${at}`, at]));
        const over = JSON.stringify([wide, ...items(5000)]);
        expect(await problemOf(over, "games.json")).toEqual({ code: "rows", rows: 5001 });
    });

    it("counts the lines of a list before the repeated ones are dropped", async () => {
        const answer = await readerDriver().openList("Hades\n".repeat(5001));
        expect(expectAnswer(answer, "problem").problem).toEqual({ code: "rows", rows: 5001 });
    });

    it("takes a file of 5 MB and refuses one byte more", async () => {
        const reader = readerDriver();
        const atLimit = `title\n${"a".repeat(5 * MB - "title\n".length)}`;
        expectAnswer(await reader.openFile(atLimit), "opened");
        expect(await problemOf(`${atLimit}a`)).toEqual({ code: "big" });
    });

    it("refuses by the file's size before reading it, and by what it read whatever the size said", async () => {
        const big = new File(["x"], "games.csv");
        Object.defineProperty(big, "size", { value: 5 * MB + 1 });
        let read = false;
        Object.defineProperty(big, "slice", {
            value: () => {
                read = true;
                return new Blob([]);
            },
        });
        const answer = await readerDriver().send({ type: "openFile", file: big });
        expect(expectAnswer(answer, "problem").problem).toEqual({ code: "big" });
        expect(read).toBe(false);
        const liar = new File([`title\n${"a".repeat(5 * MB)}`], "games.csv");
        Object.defineProperty(liar, "size", { value: 10 });
        const second = await readerDriver().send({ type: "openFile", file: liar });
        expect(expectAnswer(second, "problem").problem).toEqual({ code: "big" });
    });

    it("takes 100 columns and names the number for more", async () => {
        const line = (count: number, value: string) => Array.from({ length: count }, () => value).join(",");
        const fits = `title,${line(99, "extra")}\nHades,${line(99, "x")}`;
        const { opened } = await rowsOf(fits);
        expect(opened.summary.columns).toHaveLength(100);
        const over = `title,${line(100, "extra")}\nHades,${line(100, "x")}`;
        expect(await problemOf(over)).toEqual({ code: "columns", columns: 101 });
    });

    it("takes 100 columns of JSON and names the number for more", async () => {
        const item = (count: number) => Object.fromEntries(Array.from({ length: count }, (_, at) => [`k${at}`, at]));
        expectAnswer(await readerDriver().openFile(JSON.stringify([item(100)]), "games.json"), "opened");
        expect(await problemOf(JSON.stringify([item(100), { more: 1 }]), "games.json")).toEqual({
            code: "columns",
            columns: 101,
        });
    });

    it("keeps at most 10,000 characters of a cell, and a note that long is asked about", async () => {
        const reader = readerDriver();
        const opened = expectAnswer(await reader.openFile(`title,notes\nHades,${"n".repeat(20_000)}`), "opened");
        expect(opened.understanding.questions).toContainEqual(
            expect.objectContaining({ kind: "longNotes", rows: 1, examples: ["Hades"] }),
        );
        const spaces = `title,notes\nHades,"${" ".repeat(10_000)}the end"`;
        const padded = expectAnswer(await readerDriver().openFile(spaces), "opened");
        expect(padded.understanding.questions).toContainEqual(expect.objectContaining({ kind: "longNotes" }));
    });

    it("takes a list of 5,000 lines and 1 MB, and names what is over", async () => {
        const lines = (count: number) => Array.from({ length: count }, (_, at) => `Game ${at}`).join("\n");
        expect(expectAnswer(await readerDriver().openList(lines(5000)), "opened").summary.rows).toBe(5000);
        const over = expectAnswer(await readerDriver().openList(`${lines(5001)}\n\n`), "problem");
        expect(over.problem).toEqual({ code: "rows", rows: 5001 });
        const big = expectAnswer(await readerDriver().openList("é".repeat(MB / 2 + 1)), "problem");
        expect(big.problem).toEqual({ code: "big" });
    });
});

describe("broken and hostile text", () => {
    it("says on which line a quote was never closed", async () => {
        expect(await problemOf('title,notes\nHades,ok\nCeleste,"never\ncloses\n')).toEqual({
            code: "broken",
            line: 3,
        });
        expect(await problemOf('sep=;\ntitle;notes\n"Hades')).toEqual({ code: "broken", line: 3 });
    });

    it("reads one line of 5 MB, with and without separators, without freezing", async () => {
        const started = performance.now();
        const reader = readerDriver();
        const one = expectAnswer(await reader.openFile("a".repeat(5 * MB)), "opened");
        expect(one.summary.rows).toBe(1);
        expect(await problemOf("a,".repeat(MB * 2))).toEqual({ code: "columns", columns: 2 * MB });
        expect(await problemOf(",".repeat(5 * MB))).toEqual({ code: "empty" });
        expect(await problemOf(`title\n"${'""'.repeat(2 * MB)}`)).toEqual({ code: "broken", line: 2 });
        expectAnswer(await readerDriver().openFile(`title\n"${'""'.repeat(2 * MB)}"`), "opened");
        // Far above what it takes, so that only a way through the text that grows faster than it does can fail here.
        expect(performance.now() - started).toBeLessThan(20_000);
    }, 30_000);

    it("refuses JSON nested over 20 deep or with over a million values before parsing it", async () => {
        const nested = (depth: number) => `[{"title":"Hades","deep":${"[".repeat(depth)}${"]".repeat(depth)}}]`;
        expectAnswer(await readerDriver().openFile(nested(18), "games.json"), "opened");
        expect(await problemOf(nested(19), "games.json")).toEqual({ code: "broken", line: null });
        expect(await problemOf("[".repeat(5 * MB), "games.json")).toEqual({ code: "broken", line: null });
        const wide = `[{"title":"Hades","wide":[${"1,".repeat(1_000_000)}1]}]`;
        expect(await problemOf(wide, "games.json")).toEqual({ code: "broken", line: null });
    });

    it("does not count brackets and commas inside JSON strings", async () => {
        const text = JSON.stringify([{ title: `${"[{,".repeat(40)} \\" [`, status: "completed" }]);
        const { rows } = await rowsOf(text, "games.json");
        expect(rows).toHaveLength(1);
    });

    it("says where JSON breaks off", async () => {
        expect(await problemOf('[\n{"title":"Hades"},\n{"title":"Cel', "games.json")).toEqual({
            code: "broken",
            line: 3,
        });
        expect(await problemOf('[{"title":"Hades",}]', "games.json")).toEqual({ code: "broken", line: null });
    });

    it("treats names that mean something to JavaScript as plain text", async () => {
        const names = ["__proto__", "constructor", "toString", "hasOwnProperty", "valueOf"];
        const csv = `title,status,platform,store,${names.join(",")}\n${names
            .map((name) => `${name},${name},${name},${name},${name},${name},${name},${name},${name}`)
            .join("\n")}`;
        const { rows, changed, opened } = await rowsOf(csv);
        expect(rows.map((row) => row.title)).toEqual(names);
        expect(opened.summary.columns.map((column) => column.name)).toContain("__proto__");
        expect(changed.find((note) => note.kind === "platformUnknown")?.rows).toHaveLength(5);
        expect(changed.find((note) => note.kind === "storeUnknown")?.rows).toHaveLength(5);
        const json = `[{"__proto__":{"polluted":"yes"},"constructor":"c","title":"Hades"}]`;
        const read = await rowsOf(json, "games.json");
        expect(read.rows.map((row) => row.title)).toEqual(["Hades"]);
        expect(read.opened.summary.columns.map((column) => column.name)).toEqual([
            "__proto__.polluted",
            "constructor",
            "title",
        ]);
        expect(({} as Record<string, unknown>).polluted).toBeUndefined();
    });

    it("keeps markup and formulas as text", async () => {
        const { rows } = await rowsOf('title,notes\n"<img src=x onerror=alert(1)>","=HYPERLINK(""x"")"');
        expect(rows[0]?.title).toBe("<img src=x onerror=alert(1)>");
        expect(rows[0]?.notes).toBe('=HYPERLINK("x")');
    });
});

describe("encodings and kinds", () => {
    const text = "title,notes\nPokémon,Déjà vu";

    function utf16(little: boolean): Uint8Array<ArrayBuffer> {
        const out = new Uint8Array(2 + text.length * 2);
        const view = new DataView(out.buffer);
        view.setUint16(0, 0xfeff, little);
        for (let at = 0; at < text.length; at++) view.setUint16(2 + at * 2, text.charCodeAt(at), little);
        return out;
    }

    it.each([
        ["UTF-8 with a mark", new Uint8Array([0xef, 0xbb, 0xbf, ...new TextEncoder().encode(text)])],
        ["UTF-16 little end first", utf16(true)],
        ["UTF-16 big end first", utf16(false)],
        ["Windows-1252", new Uint8Array([...text].map((char) => char.charCodeAt(0)))],
    ])("reads %s", async (_, content) => {
        const { rows, opened } = await rowsOf(content);
        expect(opened.summary.columns.map((column) => column.name)).toEqual(["title", "notes"]);
        expect(rows.map((row) => [row.title, row.notes])).toEqual([["Pokémon", "Déjà vu"]]);
    });

    it.each([
        ["a ZIP, which an Excel file is", bytes(0x50, 0x4b, 0x03, 0x04, 1, 2)],
        ["a PDF", bytes(0x25, 0x50, 0x44, 0x46, 0x2d)],
        ["an old Excel file", bytes(0xd0, 0xcf, 0x11, 0xe0, 0xa1)],
        ["a page", new TextEncoder().encode("  \n<!DOCTYPE html>")],
        ["a byte of zero", bytes(0x61, 0x00, 0x62)],
    ])("refuses %s", async (_, content) => {
        expect(await problemOf(content)).toEqual({ code: "type" });
    });

    it("refuses JSON that is not one list of objects, and nothing is lost without a word", async () => {
        for (const content of [
            '["Hades"]',
            '[{"title":"Hades"},"Celeste"]',
            '{"a":[{"title":"Hades"}],"b":[{"title":"Celeste"}]}',
            '{"title":"Hades"}',
        ]) {
            expect(await problemOf(content, "games.json"), content).toEqual({ code: "type" });
        }
        for (const content of ["[]", '{"games":[]}', "[null]", "[{}]"]) {
            expect(await problemOf(content, "games.json"), content).toEqual({ code: "empty" });
        }
    });

    it("says that nothing is in an empty file", async () => {
        for (const content of ["", "  \n\n ", ",,,\n,,,", "title,status\n"]) {
            expect(await problemOf(content), JSON.stringify(content)).toEqual({ code: "empty" });
        }
        const list = expectAnswer(await readerDriver().openList(" \n \n"), "problem");
        expect(list.problem).toEqual({ code: "empty" });
    });
});

describe("errors", () => {
    const MARK = "secret-title-7f3a";

    it("posts a code and never the text of an error", async () => {
        const reader = readerDriver(() => {
            throw new Error(MARK);
        });
        const answer = await reader.openFile(`title,finished\n${MARK},2024-01-01`);
        expect(expectAnswer(answer, "problem").problem).toEqual({ code: "failed" });
        expect(JSON.stringify(reader.posted)).not.toContain(MARK);
    });

    it("says that a file it cannot read is unreadable", async () => {
        const file = new File(["title"], "games.csv");
        Object.defineProperty(file, "slice", {
            value: () => ({ arrayBuffer: () => Promise.reject(new Error(MARK)) }),
        });
        const reader = readerDriver();
        const answer = await reader.send({ type: "openFile", file });
        expect(expectAnswer(answer, "problem").problem).toEqual({ code: "unreadable" });
        expect(JSON.stringify(reader.posted)).not.toContain(MARK);
    });

    it("answers a request before any file with a code", async () => {
        const answer = await readerDriver().send({ type: "leftOutFile", rows: [] });
        expect(expectAnswer(answer, "problem").problem).toEqual({ code: "failed" });
    });
});

describe("random input", () => {
    // A seeded generator, so a failure repeats.
    function random(seed: number) {
        let state = seed;
        return (below: number) => {
            state = (Math.imul(state, 1_664_525) + 1_013_904_223) >>> 0;
            return Math.floor((state / 0x1_0000_0000) * below);
        };
    }

    const PIECES = [
        ",",
        ";",
        "\t",
        "|",
        '"',
        '""',
        "\n",
        "\r",
        "\r\n",
        " ",
        "[",
        "]",
        "{",
        "}",
        ":",
        "sep=",
        "title",
        "status",
        "notes",
        "hours",
        "rating",
        "platform",
        "store",
        "started",
        "finished",
        "igdb id",
        "completed",
        "played",
        "leave",
        "PC",
        "Xbox",
        "Steam",
        "1",
        "12:30",
        "03/04/2024",
        "2024-01-01",
        "8/10",
        "95%",
        "=",
        "'",
        "-",
        "<",
        "é",
        "\u0000",
        "\u0007",
        "\ud800",
        "\udc00",
        "🎮",
        "__proto__",
        "null",
        "true",
        "\\",
        "%PDF",
        "PK",
    ];

    const KNOWN = ["type", "big", "empty", "unreadable", "rows", "columns", "broken", "repeated"];

    function check(answer: ReaderAnswer, input: string): boolean {
        if (answer.type === "problem") {
            expect(KNOWN, input).toContain(answer.problem.code);
            return false;
        }
        expect(answer.type, input).toBe("opened");
        return true;
    }

    it("ends 10,000 random inputs in a table or a known problem, and every row accounted for", async () => {
        const next = random(20261230);
        const started = performance.now();
        let tables = 0;
        for (let run = 0; run < 10_000; run++) {
            const input = Array.from({ length: next(60) }, () => PIECES[next(PIECES.length)]).join("");
            const reader = readerDriver();
            const format = next(4);
            const answer =
                format === 0
                    ? await reader.openList(input, [null, true, false][next(3)] ?? null)
                    : await reader.openFile(format === 1 ? `[{"title":${JSON.stringify(input)}}]` : input, "games");
            if (!check(answer, JSON.stringify(input))) continue;
            tables += 1;
            const opened = expectAnswer(answer, "opened");
            const choices = answered(opened.choices, {
                uses: opened.choices.uses.map((use, at) => (at === 0 ? "title" : use)),
                firstRowIsNames: next(2) === 0 ? opened.choices.firstRowIsNames : !opened.choices.firstRowIsNames,
            });
            let read = await reader.send({ type: "rows", choices });
            // Another first row can bring words that were not there, which are asked about.
            if (read.type === "understood") {
                read = await reader.send({ type: "rows", choices: answered(read.choices) });
            }
            if (read.type === "problem") {
                expect(KNOWN, JSON.stringify(input)).toContain(read.problem.code);
                continue;
            }
            const rows = expectAnswer(read, "rowsRead");
            const shown = await reader.send({ type: "understand", choices: answered(choices) });
            const summary = expectAnswer(shown, "understood").summary;
            expect(rows.rows.length + rows.leftOut.length, JSON.stringify(input)).toBe(summary.rows);
            const all = [...rows.rows, ...rows.leftOut].map((row) => row.row);
            expect(new Set(all).size, JSON.stringify(input)).toBe(all.length);
            const asked = all.map((row) => ({ row, reason: "why" }));
            expectAnswer(await reader.send({ type: "leftOutFile", rows: asked }), "leftOutText");
        }
        expect(tables).toBeGreaterThan(2000);
        expect(performance.now() - started).toBeLessThan(60_000);
    }, 90_000);
});
