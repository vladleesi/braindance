// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The download of the rows that did not come in: no spreadsheet runs anything in it, and it imports again with the
// same values.

import { describe, expect, it } from "vitest";
import { guard, unguard, unguardInside } from "../importFile/formulaGuard";
import type { Choices } from "../importFile/messages";
import { answered, expectAnswer, readerDriver } from "../testing/readerDriver";

const REASON = "Not found";

/** Opens [content], asks for the rows, and downloads those of them that [rows] names, or all. */
async function download(content: string, name = "games.csv", more: Partial<Choices> = {}, rows?: number[]) {
    const reader = readerDriver();
    const opened = expectAnswer(await reader.openFile(content, name), "opened");
    const choices = answered(opened.choices, more);
    const read = expectAnswer(await reader.send({ type: "rows", choices }), "rowsRead");
    const numbers = rows ?? [...read.rows, ...read.leftOut].map((row) => row.row);
    const answer = await reader.send({ type: "leftOutFile", rows: numbers.map((row) => ({ row, reason: REASON })) });
    return { ...read, choices, text: expectAnswer(answer, "leftOutText").text };
}

/** Rows as they read back, without their numbers, which are the new file's. */
const values = (rows: { row: number }[]) => rows.map(({ row: _, ...value }) => value);

const TRIGGERS = ["=1+1", "+1", "-1", "@x", "＝1", "＋1", "－1", "＠x", "'=kept", "''-kept", "'plain"];

/**
 * What a spreadsheet set to [separator] sees: a quote opens a quoted part only at the start of a cell, what follows the
 * closing quote belongs to the cell, and a lone line feed ends a row too.
 */
function cellsSeen(text: string, separator: string): string[] {
    const cells: string[] = [];
    for (let at = 0; at < text.length; at++) {
        let value = "";
        if (text[at] === '"') {
            for (at++; at < text.length; at++) {
                if (text[at] === '"' && text[at + 1] !== '"') {
                    at++;
                    break;
                }
                if (text[at] === '"') at++;
                value += text[at];
            }
        }
        while (at < text.length && text[at] !== separator && text[at] !== "\n" && text[at] !== "\r") {
            value += text[at++];
        }
        cells.push(value);
    }
    return cells;
}

const FORMULA = /^[\t\r\n]*[=+\-@＝＋－＠]/;
const PIECES = ["=", "+", "-", "@", "'", '"', ",", ";", "\t", "|", "\n", "\r\n", "\r", " ", "a", "1", "＝", "＠"];

/** Seeded, so a failure repeats. */
function randomValues(count: number): string[] {
    let state = 7;
    const next = (limit: number) => {
        state = (Math.imul(state, 1_664_525) + 1_013_904_223) >>> 0;
        return Math.floor((state / 2 ** 32) * limit);
    };
    return Array.from({ length: count }, () =>
        Array.from({ length: 1 + next(10) }, () => PIECES[next(PIECES.length)]).join(""),
    );
}

describe("the guard", () => {
    it("comes off again whole, whatever the value", () => {
        for (const value of randomValues(20_000)) {
            expect(unguardInside(unguard(guard(value))), JSON.stringify(value)).toBe(value);
        }
    });

    it("leaves no formula in any cell a spreadsheet may make of the file, with any separator", async () => {
        const values = randomValues(4000);
        const given = ['x;"=1+1;', 'a;"=1', "nice\n=1+1\nend", "- good\n- bad", "a\r=1", 'a\n"+1', 'a|"@x', 'a\t"-1'];
        const rows = [...given, ...values].map((value, at) => ({ title: `T${at}${value}`, notes: value, x: value }));
        const first = await download(JSON.stringify(rows), "games.json");
        for (const separator of [",", ";", "\t", "|"]) {
            const run = cellsSeen(first.text.slice(1), separator).filter((cell) => FORMULA.test(cell));
            expect(run.slice(0, 3), separator).toEqual([]);
        }
        const second = await download(first.text);
        expect(second.rows.map((row) => row.notes)).toEqual(first.rows.map((row) => row.notes));
        expect(second.rows.map((row) => row.title)).toEqual(first.rows.map((row) => row.title));
    });

    it("takes no time that grows with the square of a cell full of quotes and apostrophes", () => {
        for (const value of [`;${"'".repeat(1_000_000)}`, ';"'.repeat(500_000), ";'".repeat(500_000)]) {
            expect(unguardInside(unguard(guard(value)))).toBe(value);
        }
    });
});

describe("the download", () => {
    it("is UTF-8 with a mark, with the reason last", async () => {
        const { text } = await download('title,extra\n"Say ""hi"", Bob",2', "games.csv", {}, [2]);
        expect(text).toBe('\ufefftitle,extra,Why it was left out\r\n"Say ""hi"", Bob",2,Not found\r\n');
    });

    it("quotes a cell only for a separator, a quote, a line break, or a space or apostrophe at an end", async () => {
        const quoted = ["a,b", "a;b", "a\tb", "a|b", 'a"b', "a\nb", "a\rb", " a", "a ", "a'", "'a"];
        const plain = ["a b", "a'b", "a-b", "a.b:c"];
        const json = JSON.stringify([...quoted, ...plain].map((notes) => ({ title: "T", notes })));
        const { text } = await download(json, "games.json");
        const cells = [...quoted.map((cell) => `"${cell.replaceAll('"', '""')}"`), ...plain];
        expect(text).toBe(
            `\ufefftitle,notes,Why it was left out\r\n${cells.map((cell) => `T,${cell},Not found\r\n`).join("")}`,
        );
    });

    it("leaves no formula behind any separator a spreadsheet may split at, and reads back the same", async () => {
        const notes = ["a;=1", "a,+1", "a\t-1", "a|@x", "a;'=1", "a;\t=1", ";=1", "\t=1", "a;＝1;;=2", "a,-b,'+c"];
        const json = JSON.stringify(notes.map((value) => ({ title: "T", notes: value })));
        const first = await download(json, "games.json");
        for (const piece of first.text.slice(1).split(/[,;\t|]|\r\n/)) {
            expect(piece).not.toMatch(/^"?[=+\-@＝＋－＠]/);
        }
        const second = await download(first.text);
        expect(values(second.rows)).toEqual(values(first.rows));
        expect(second.rows.map((row) => row.notes)).toEqual(first.rows.map((row) => row.notes));
    });

    it("takes no apostrophe from inside a cell of a file that is not its own", async () => {
        const { rows } = await download("title,notes\nA,\"x;'=1 and y,'-2\"");
        expect(rows[0]?.notes).toBe("x;'=1 and y,'-2");
    });

    it("quotes a first name that would make the file look like a web page or JSON", async () => {
        for (const name of ["<b>", "{a}", "[a]"]) {
            const first = await download(JSON.stringify([{ [name]: "x", title: "Hades" }]), "games.json");
            expect(first.text.slice(1, 3)).toBe(`"${name[0]}`);
            const second = await download(first.text);
            expect(second.rows.map((row) => row.title)).toEqual(["Hades"]);
        }
    });

    it("says in the reason that a cell was cut", async () => {
        const { text } = await download(`title,notes\nA,${"n".repeat(10_001)}\nB,short`, "games.csv", {
            longNotes: "shorten",
        });
        expect(text).toContain(`A,${"n".repeat(10_000)},"Not found (a cell was cut at 10,000 characters)"\r\n`);
        expect(text).toContain("B,short,Not found\r\n");
    });

    it("puts an apostrophe before whatever a spreadsheet would run, in names and in cells", async () => {
        const cells = TRIGGERS.map((value) => `"${value}","done"`).join("\n");
        const { text } = await download(`=title,status\n${cells}`, "games.csv", { uses: ["title", "status"] });
        const written = text.slice(1).trimEnd().split("\r\n");
        expect(written[0]).toBe('"\'=title",status,Why it was left out');
        for (const line of written) {
            for (const cell of line.split(",")) {
                expect(cell, line).not.toMatch(/^"?[=+\-@\t\r\n＝＋－＠]/);
            }
        }
        const led = await download('title,notes\nA,"\tone"\nB,"\ntwo"');
        expect(led.text).toContain('A,"\'\tone"');
        expect(led.text).toContain('B,"\'\ntwo"');
    });

    it("imports again with the same values", async () => {
        const header = "title,status,rating,hours,platform,started,finished,notes,store,igdb id,achievements,mine";
        const lines = [
            'Hades,completed,8,48.5,PC,2024-01-05,2024-02-10,"- first\nsecond",Steam,113112,yes,=A1',
            '=Formula,playing,3/5,12:30,PS5,,,"\'=odd",Disc,,,',
            "'Allo,wishlist,,,,,,+1,,,,",
        ];
        const first = await download([header, ...lines].join("\n"));
        const second = await download(first.text);
        expect(second.choices.uses).toEqual([...first.choices.uses, "unused"]);
        expect(values(second.rows)).toEqual(values(first.rows));
        expect(second.leftOut).toEqual([]);
    });

    it("imports again from a file with as many columns as a file may have, its own reason column aside", async () => {
        const keys = ["title", ...Array.from({ length: 99 }, (_, at) => `c${at}`)];
        const cells = keys.map((key) => `${key} of Hades`);
        const files = [
            [`${keys.join(",")}\n${cells.join(",")}`, "games.csv"],
            [JSON.stringify([Object.fromEntries(keys.map((key, at) => [key, cells[at]]))]), "games.json"],
            [`${keys.join(",")}\n${cells.join(",")},one too many\n${cells.join(",")}\n${cells.join(",")}`, "games.csv"],
        ] as const;
        for (const [content, name] of files) {
            const first = await download(content, name);
            const second = await download(first.text);
            // The download's reason column is past the last one, so it is not a column to take anything from.
            expect(second.choices.uses).toHaveLength(100);
            expect(second.rows.map((row) => row.title)).toEqual(
                [...first.rows, ...first.leftOut].map(() => "title of Hades"),
            );
        }
        // Only that column, and only where the download puts it.
        const names = [...keys, "Why it was left out", "one more"].join(",");
        const answer = await readerDriver().openFile(`${names}\n${cells.join(",")},x,y`);
        expect(expectAnswer(answer, "problem").problem).toEqual({ code: "columns", columns: 102 });
    });

    it("names the columns a file did not name, so it reads again the same", async () => {
        const uses = ["title", "hours", "unused"] as const;
        const bare = "Hades,90,x\nCeleste,30,y";
        for (const unit of ["hours", "minutes", "seconds"] as const) {
            const first = await download(bare, "games.csv", { uses: [...uses], unit });
            const second = await download(first.text);
            expect(second.choices.firstRowIsNames).toBe(true);
            expect(second.choices.uses.slice(0, 2)).toEqual(["title", "hours"]);
            expect(second.choices.unit).toBe(unit);
            expect(values(second.rows)).toEqual(values(first.rows));
        }
        const { text } = await download(bare, "games.csv", { uses: [...uses], unit: "none" });
        expect(text).toContain("title,playtime,column 3,Why it was left out");
    });

    it("gives a pasted list a title column", async () => {
        const reader = readerDriver();
        expectAnswer(await reader.openList("Hades\nCeleste"), "opened");
        const answer = await reader.send({ type: "leftOutFile", rows: [{ row: 2, reason: "Not found" }] });
        expect(expectAnswer(answer, "leftOutText").text).toBe(
            "\ufefftitle,Why it was left out\r\nCeleste,Not found\r\n",
        );
    });

    it("keeps the extra cells of a row that was too wide", async () => {
        const { text } = await download("title,status\nTiger, Hidden,done\nA,done\nB,done", "games.csv", {}, [2]);
        expect(text).toBe('\ufefftitle,status,column 3,Why it was left out\r\nTiger," Hidden",done,Not found\r\n');
    });

    it("says that cells are missing where a row is wider than the file can hold", async () => {
        const content = `title,status\nA,done\nB,done\nC,done${",x".repeat(150)}\nD,done,${"y".repeat(10_001)}`;
        const { text } = await download(`${content}\nE,done\nF,done`, "games.csv", {}, [4, 5]);
        expect(text).toContain(",Not found (cells past column 100 are missing)\r\n");
        expect(text).toContain('"Not found (a cell was cut at 10,000 characters)"\r\n');
    });

    it("has the title whole where the row cut it, and the columns of JSON", async () => {
        const long = "t".repeat(300);
        const json = JSON.stringify([{ title: long, more: { a: [1, 2], b: { c: 1 } } }]);
        const { rows, text } = await download(json, "games.json");
        expect(rows[0]?.title).toHaveLength(200);
        expect(text).toContain("title,more.a,more.b,Why it was left out");
        expect(text).toContain(`${long},"1, 2","{""c"":1}",Not found`);
    });

    it("skips a row number the file does not have", async () => {
        const { text } = await download("title\nHades", "games.csv", {}, [99]);
        expect(text).toBe("\ufefftitle,Why it was left out\r\n");
    });
});
