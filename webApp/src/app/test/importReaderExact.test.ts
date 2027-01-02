// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// A value is read right, asked about, or listed as not used, and never read differently without a word. What one input
// shows is a shared case; here is what takes more than one, such as overlapping requests and files written again.

import { afterEach, describe, expect, it, vi } from "vitest";
import { guard, unguard } from "../importFile/formulaGuard";
import type { Choices, ReaderAnswer, ReaderRequest } from "../importFile/messages";
import { createReader } from "../importFile/reader";
import { type ReaderWorker, readerSession } from "../importFile/readerSession";
import { answered, CASES_TODAY, expectAnswer, readerDriver } from "../testing/readerDriver";

const csv = (...lines: string[]) => lines.join("\n");

async function open(content: string, name = "games.csv") {
    const reader = readerDriver();
    const opened = expectAnswer(await reader.openFile(content, name), "opened");
    const rows = async (more: Partial<Choices> = {}) =>
        expectAnswer(
            await reader.send({ type: "rows", choices: answered(opened.choices, more), base: opened.n }),
            "rowsRead",
        );
    return { reader, opened, rows };
}

/** The download of every row of [content], and what reading it again gives. */
async function again(content: string, name: string) {
    const first = await open(content, name);
    const before = await first.rows();
    const asked = before.rows.map((row) => ({ row: row.row, reason: "Not found" }));
    const written = expectAnswer(await first.reader.send({ type: "leftOutFile", rows: asked }), "leftOutText");
    const second = await open(written.text, "left-out.csv");
    return { before, after: await second.rows(), opened: second.opened };
}

afterEach(() => vi.restoreAllMocks());

describe("requests that overlap", () => {
    const content = csv("title,hours,minutes,status", "X,2,120,done");

    it("reads the choices against what the page had, not against an answer it never got", async () => {
        const { reader, opened } = await open(content);
        const moved: Choices = { ...opened.choices, uses: ["title", "unused", "hours", "status"] };
        // The page has no answer to this one when it asks for the rows.
        await reader.send({ type: "understand", choices: moved, base: opened.n });
        const read = expectAnswer(await reader.send({ type: "rows", choices: moved, base: opened.n }), "rowsRead");
        expect(read.rows[0]?.hours).toBe(2);
    });

    it("gives the same after the answer came", async () => {
        const { reader, opened } = await open(content);
        const moved: Choices = { ...opened.choices, uses: ["title", "unused", "hours", "status"] };
        const shown = expectAnswer(
            await reader.send({ type: "understand", choices: moved, base: opened.n }),
            "understood",
        );
        expect(shown.choices.unit).toBe("minutes");
        const read = expectAnswer(
            await reader.send({ type: "rows", choices: shown.choices, base: shown.n }),
            "rowsRead",
        );
        expect(read.rows[0]?.hours).toBe(2);
    });

    it("has the session say which answer the page had last", async () => {
        const sent: ReaderRequest[] = [];
        let hear: (event: { data: ReaderAnswer }) => void = () => {};
        const session = readerSession(
            () =>
                ({
                    addEventListener: (type: string, listener: unknown) => {
                        if (type === "message") hear = listener as typeof hear;
                    },
                    postMessage: (request: ReaderRequest) => void sent.push(request),
                    terminate: () => {},
                }) as ReaderWorker,
        );
        const choices = {} as Choices;
        const answer = (type: "opened" | "understood", n: number) => hear({ data: { type, n } as ReaderAnswer });
        void session.openList("Doom", null);
        answer("opened", 1);
        void session.understand(choices);
        void session.rows(choices);
        // The answer to the overtaken request never reaches the page.
        answer("understood", 2);
        answer("understood", 3);
        void session.rows(choices);
        expect(sent.map((request) => ("base" in request ? request.base : null))).toEqual([null, 1, 1, 3]);
        session.end();
    });

    it("never lets an older open replace a newer one", async () => {
        const posted: ReaderAnswer[] = [];
        const read = createReader(
            (answer) => posted.push(answer),
            () => CASES_TODAY,
        );
        let release = (_: ArrayBuffer) => {};
        const slow = {
            name: "old.csv",
            size: 9,
            slice: () => ({ arrayBuffer: () => new Promise<ArrayBuffer>((done) => (release = done)) }),
        } as unknown as File;
        const older = read({ type: "openFile", n: 1, file: slow });
        await read({ type: "openFile", n: 2, file: new File(["title\nNew"], "new.csv") });
        release(new TextEncoder().encode("title\nOld").buffer as ArrayBuffer);
        await older;
        const newer = posted.find((answer) => answer.n === 2 && answer.type === "opened");
        if (newer?.type !== "opened") throw new Error("the newer file did not open");
        await read({ type: "rows", n: 3, choices: answered(newer.choices), base: 2 });
        const last = posted.at(-1);
        expect(last?.type === "rowsRead" && last.rows.map((row) => row.title)).toEqual(["New"]);
    });

    it("stays ended when the worker fails late", async () => {
        let fail: (event: { preventDefault(): void }) => void = () => {};
        const session = readerSession(
            () =>
                ({
                    addEventListener: (type: string, listener: unknown) => {
                        if (type === "error") fail = listener as typeof fail;
                    },
                    postMessage: () => {},
                    terminate: () => {},
                }) as ReaderWorker,
        );
        void session.openList("Doom", null);
        session.end();
        fail({ preventDefault: () => {} });
        await expect(session.rows({} as Choices)).resolves.toBeNull();
    });
});

describe("bounded memory", () => {
    it("keeps the name of a parent once, however many fields it holds", async () => {
        const parent = "p".repeat(40_000);
        const children = Array.from({ length: 1024 }, (_, at) => `"${at}":1`).join(",");
        const content = `[{"title":"Doom","${parent}":{${children}}}]`;
        const stringify = JSON.stringify;
        let written = 0;
        vi.spyOn(JSON, "stringify").mockImplementation((...args: Parameters<typeof stringify>) => {
            const text = stringify(...args);
            written += text?.length ?? 0;
            return text;
        });
        const answer = await readerDriver().openFile(content, "games.json");
        expect(written).toBeLessThan(2 * content.length);
        expect(expectAnswer(answer, "problem").problem).toEqual({ code: "columns", columns: 1025 });
    });

    it("counts the lines of a long list without keeping them all", async () => {
        const split = String.prototype.split;
        let longest = 0;
        vi.spyOn(String.prototype, "split").mockImplementation(function (this: string, ...args: unknown[]) {
            const parts = split.apply(this, args as never) as string[];
            longest = Math.max(longest, parts.length);
            return parts;
        });
        const lines = expectAnswer(await readerDriver().openList("a\n".repeat(500_000)), "problem");
        const commas = expectAnswer(await readerDriver().openList("a,".repeat(500_000), true), "problem");
        expect([lines.problem, commas.problem]).toEqual([
            { code: "rows", rows: 500_000 },
            { code: "rows", rows: 500_000 },
        ]);
        expect(longest).toBeLessThanOrEqual(5001);
    });
});

describe("what is written is read back the same", () => {
    it("knows its own file whatever the names of its columns hold", async () => {
        const { before, after, opened } = await again('[{"title":"X","a;b;c;d":"e;f;g;h"}]', "games.json");
        expect(opened.summary.columns.map((column) => column.name)).toEqual([
            "title",
            "a;b;c;d",
            "Why it was left out",
        ]);
        expect(after.rows.map((row) => row.title)).toEqual(before.rows.map((row) => row.title));
    });

    it("leaves out the characters that would make its own file another kind", async () => {
        const note = "one\\u0000 two\\ud800\\u0007\\r\\nthree";
        const { before, after } = await again(`[{"title":"X\\u0000Y","notes":"${note}"}]`, "games.json");
        expect(before.rows[0]?.notes).toBe("one two\nthree");
        expect([after.rows[0]?.title, after.rows[0]?.notes]).toEqual([before.rows[0]?.title, before.rows[0]?.notes]);
    });

    it.each([
        ["a guard inside a cell at the limit", `${" ".repeat(9996)}a;=1`],
        ["a guard at the start of a cell at the limit", `=${"1".repeat(9999)}`],
        ["spaces before a formula", "   =1+1"],
    ])("keeps %s", async (_, note) => {
        const { before, after } = await again(`[{"title":"X","notes":${JSON.stringify(note)}}]`, "games.json");
        // The row has another number in the file that was written.
        const listed = (read: typeof after) => read.changed.map(({ kind, example }) => [kind, example]);
        expect([after.rows[0]?.notes, listed(after)]).toEqual([before.rows[0]?.notes, listed(before)]);
    });

    it("does not count another file's guard against the limit", async () => {
        // 10,000 characters behind the apostrophe, so the value is whole.
        const { rows } = await open(csv("title,hours", `X,'${" ".repeat(9998)}-1`));
        expect((await rows()).changed).toEqual([{ kind: "hoursDropped", example: "-1", rows: [2] }]);
    });

    it("guards a formula behind spaces, and takes the guard off whole", () => {
        for (const value of ["  =1+1", " +1", " ' -2", "' =3", "  @x"]) {
            expect(guard(value).startsWith("'"), value).toBe(true);
            expect(unguard(guard(value))).toBe(value);
        }
        expect(guard("  plain")).toBe("  plain");
    });
});

describe("small things", () => {
    it("names the longest playtime after converting to hours", async () => {
        const { opened, reader } = await open(csv("title,hours", "A,1", "B,10h"));
        expect(opened.understanding.longestPlaytime).toEqual({ text: "10h", hours: 10 });
        const minutes = expectAnswer(
            await reader.send({ type: "understand", choices: { ...opened.choices, unit: "minutes" }, base: opened.n }),
            "understood",
        );
        expect(minutes.understanding.longestPlaytime).toEqual({ text: "10h", hours: 10 });
        const bare = await open(csv("title,hours", "A,900", "B,10h"));
        expect(bare.opened.understanding.longestPlaytime).toEqual({ text: "900", hours: 900 });
    });

    it("lists a day with something else than a time behind it", async () => {
        const times = ["10:00", "18:22:10", "10:00:00.000Z", "10:00 PM", "10:00:00 +02:00", "10:00 UTC"];
        const taken = await open(csv("title,finished", ...times.map((time, at) => `G${at},2024-01-05 ${time}`)));
        expect((await taken.rows()).rows.map((row) => row.finishedOn)).toEqual(times.map(() => "2024-01-05"));
        const others = ["123mark", "10:00 remaster", "1", "10h"];
        const listed = await open(csv("title,finished", ...others.map((text, at) => `G${at},2024-01-05 ${text}`)));
        const read = await listed.rows();
        expect(read.rows.map((row) => row.finishedOn)).toEqual(others.map(() => null));
        expect(read.changed.map((note) => [note.kind, note.rows.length])).toEqual([["dateDropped", others.length]]);
    });

    it("counts a store once however often its cell names it", async () => {
        const many = await open(csv("title,store", `Doom,"${"Steam,".repeat(21)}GOG"`));
        expect(many.opened.understanding.stores.map((store) => store.name).sort()).toEqual(["GOG", "Steam"]);
        const names = Array.from({ length: 21 }, (_, at) => `Shop ${at}`).join(",");
        const unknown = await open(csv("title,store", `Doom,"${names}"`));
        expect(unknown.opened.understanding.stores).toHaveLength(1);
    });

    it("numbers only what would be shown as the same", async () => {
        const long = "x".repeat(90);
        const { opened } = await open(csv("title,platform", "A,PS 5", "B,PS_5", `C,${long}a`, `D,${long}b`));
        expect(opened.understanding.platforms.map((platform) => platform.name)).toEqual([
            "PS 5",
            "PS_5",
            "x".repeat(80),
            `${"x".repeat(72)} (2)`,
        ]);
    });

    it("takes `sep=` only with a separator it knows", async () => {
        expect((await open(csv("sep=|", "title|year", "Doom|1993"))).opened.summary.columns).toHaveLength(2);
        const other = await open(csv("sep=~", "title~year", "Doom~1993"));
        expect(other.opened.summary.columns).toHaveLength(1);
    });
});
