// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The files of the trackers the reader knows by their columns: Backloggd, HowLongToBeat and Grouvee. Every game here is
// made up. What one file gives is also a shared case; here are the rules that take more than one input or request.

import { describe, expect, it } from "vitest";
import type { AnswerOf, Choices, ImportedRow } from "../importFile/messages";
import {
    BACKLOGGD,
    backloggd,
    backloggdRow,
    csvFile,
    GROUVEE,
    grouvee,
    grouveeJson,
    grouveeRow,
    HLTB,
    hltb,
    hltbRow,
    quoted,
    shelves,
} from "../testing/knownFileFixtures";
import { answered, expectAnswer, readerDriver } from "../testing/readerDriver";

async function open(content: string, name = "games.csv") {
    const reader = readerDriver();
    const opened = expectAnswer(await reader.openFile(content, name), "opened");
    return { reader, opened };
}

/** The rows under the reader's guesses, with every open question answered. */
async function read(content: string, more: Partial<Choices> = {}, name = "games.csv") {
    const { reader, opened } = await open(content, name);
    const words = opened.choices.words.map(([word, status]): Choices["words"][number] => [word, status ?? "backlog"]);
    const choices = answered(opened.choices, { words, ...more });
    const rows = expectAnswer(await reader.send({ type: "rows", choices, base: opened.n }), "rowsRead");
    return { reader, opened, choices, ...rows };
}

const statuses = (rows: ImportedRow[]) => rows.map((row) => row.status);
/** The words the reader asks about, with how many rows have each. */
const askedWords = (opened: AnswerOf<"opened">) =>
    opened.understanding.questions.flatMap((question) =>
        question.kind === "word" ? [[question.word, question.rows]] : [],
    );
const noted = (changed: AnswerOf<"rowsRead">["changed"]) =>
    changed.map(({ kind, rows, example }) => [kind, rows, example]);

/** Gives every asked word the same answer. */
const allWords = (opened: AnswerOf<"opened">, status: Choices["statusOfAll"]) =>
    opened.choices.words.map(([word, was]): Choices["words"][number] => [word, was ?? status]);

async function asked(content: string) {
    const { opened } = await open(content);
    return askedWords(opened);
}

describe("two different games with one title", () => {
    it.each([
        [
            "Backloggd",
            backloggd(
                backloggdRow(1, "Lantern", { Played: "true" }),
                backloggdRow(2, "Lantern", { "Currently Playing": "true" }),
            ),
        ],
        [
            "Grouvee",
            grouvee(
                grouveeRow(1, "Lantern", { shelves: shelves("Played") }),
                grouveeRow(2, "Lantern", { shelves: shelves("Playing") }),
            ),
        ],
    ])("keep their own statuses in %s, which numbers them", async (_, content) => {
        const { opened } = await open(content);
        expect(askedWords(opened)).toEqual([]);
        expect(opened.understanding.words.map(({ word }) => word).sort()).toEqual(["Played", "Playing"]);
    });
});

describe("HowLongToBeat, which numbers no game", () => {
    // Kotlin makes one library entry of the rows of one title, so the reader takes them for one game too.
    it("counts the rows of one title as one game", async () => {
        const content = hltb(
            hltbRow("Lantern", { Platform: "PC", Completed: "X" }),
            hltbRow("Orchard", { Backlog: "X" }),
            hltbRow("LANTERN", { Platform: "PlayStation 4", Backlog: "X" }),
        );
        expect(await asked(content)).toEqual([]);
        const { rows, changed } = await read(content);
        expect(statuses(rows)).toEqual(["completed", "backlog", "completed"]);
        expect(noted(changed)).toEqual([["statusPicked", [4], "Backlog"]]);
    });

    it("asks about a replay on another platform, and gives both rows the answer", async () => {
        const content = hltb(
            hltbRow("Lantern", { Platform: "PC", Playing: "X" }),
            hltbRow("Lantern", { Platform: "PlayStation 4", Completed: "X" }),
        );
        expect(await asked(content)).toEqual([["Playing and Completed", 1]]);
        const { opened } = await open(content);
        const { rows } = await read(content, { words: allWords(opened, "paused") });
        expect(rows.map((row) => [row.title, row.status, row.platformId])).toEqual([
            ["Lantern", "paused", 6],
            ["Lantern", "paused", 48],
        ]);
    });
});

describe("a game that was played and is being played", () => {
    it.each([
        ["Completed", "Playing and Completed", { Playing: "X", Completed: "X" }],
        ["Retired", "Playing and Retired", { Playing: "X", Retired: "X" }],
    ])("is asked about with %s in one row", async (_, word, columns) => {
        const content = hltb(hltbRow("Lantern", columns));
        expect(await asked(content)).toEqual([[word, 1]]);
        const { opened } = await open(content);
        const { rows } = await read(content, { words: allWords(opened, "paused") });
        expect(statuses(rows)).toEqual(["paused"]);
    });

    it.each([
        ["Playing and Played", grouvee(grouveeRow(1, "Lantern", { shelves: shelves("Playing", "Played") }))],
        ["Playing and Played", backloggd(backloggdRow(1, "Lantern", { "Currently Playing": "true", Played: "true" }))],
        [
            "Playing and Played and mastered",
            backloggd(backloggdRow(1, "Lantern", { "Currently Playing": "true", Played: "true", Mastered: "true" })),
        ],
        [
            "Playing and Played",
            grouvee(grouveeRow(1, "Lantern", { shelves: shelves("Wish List", "Played", "Playing") })),
        ],
    ])("is asked about as %s", async (word, content) => {
        expect(await asked(content)).toEqual([[word, 1]]);
    });

    it("is asked about once for two rows of one game, which then go to the same place", async () => {
        const content = hltb(
            hltbRow("Lantern", { Playing: "X" }),
            hltbRow("Orchard", { Backlog: "X" }),
            hltbRow("lantern", { Platform: "PC", Completed: "X" }),
        );
        expect(await asked(content)).toEqual([["Playing and Completed", 1]]);
        const { opened } = await open(content);
        const { rows, changed } = await read(content, { words: allWords(opened, "completed") });
        expect(statuses(rows)).toEqual(["completed", "backlog", "completed"]);
        expect(changed).toEqual([]);
    });

    it("keeps the status that the list order puts first, and lists the others", async () => {
        const content = hltb(hltbRow("Lantern", { Playing: "X", Backlog: "X" }));
        expect(await asked(content)).toEqual([]);
        const { rows, changed } = await read(content);
        expect(statuses(rows)).toEqual(["playing"]);
        expect(noted(changed)).toEqual([["statusPicked", [2], "Backlog"]]);
    });

    it("is asked about beside a status that stands between them", async () => {
        const content = grouvee(grouveeRow(1, "Lantern", { shelves: shelves("Backlog", "Playing", "Played") }));
        expect(await asked(content)).toEqual([["Playing and Played", 1]]);
        const { changed } = await read(content);
        expect(noted(changed)).toEqual([["statusPicked", [2], "Backlog"]]);
    });
});

describe("reading a file as another app's", () => {
    const content = hltb(hltbRow("Lantern", { Completed: "X", Platform: "PC" }), hltbRow("Orchard", { Backlog: "X" }));

    it("starts from fresh answers, and never applies choices made before", async () => {
        const { reader, opened } = await open(content);
        expect(opened.summary.from).toEqual({ source: "hltb", used: true });
        const again = expectAnswer(await reader.send({ type: "reread", asKnown: false }), "opened");
        expect(again.summary.from).toEqual({ source: "hltb", used: false });
        expect(again.summary.columns.map((column) => column.name)).toEqual(HLTB);

        const old: Choices = { ...opened.choices, statusOfAll: "dropped", longNotes: "leaveOut" };
        const shown = expectAnswer(
            await reader.send({ type: "understand", choices: old, base: opened.n }),
            "understood",
        );
        expect([shown.choices, shown.summary]).toEqual([again.choices, again.summary]);

        const answeredOld = answered(opened.choices);
        const held = await reader.send({ type: "rows", choices: answeredOld, base: opened.n });
        expect(expectAnswer(held, "understood").choices).toEqual(again.choices);
        // From the new answer on, choices are applied again.
        const taken = await reader.send({
            type: "rows",
            choices: answered(again.choices, { statusOfAll: "dropped" }),
            base: held.n,
        });
        expect(statuses(expectAnswer(taken, "rowsRead").rows)).toEqual(["dropped", "dropped"]);
    });

    it("gives no rows to choices made before, even where nothing is left to ask", async () => {
        const { reader, opened } = await open(content);
        await reader.send({ type: "reread", asKnown: false });
        const known = expectAnswer(await reader.send({ type: "reread", asKnown: true }), "opened");
        expect(known.understanding.questions).toEqual([]);
        const choices = answered(opened.choices, { statusOfAll: "dropped" });
        const held = await reader.send({ type: "rows", choices, base: opened.n });
        expect(expectAnswer(held, "understood").choices).toEqual(known.choices);
    });

    it("gives today's reading, and the tracker can be chosen again", async () => {
        const { reader, opened } = await open(content);
        const plain = expectAnswer(await reader.send({ type: "reread", asKnown: false }), "opened");
        // The names alone say nothing about the status, as without this step.
        expect(plain.choices.uses.includes("status")).toBe(false);
        expect(plain.understanding.questions.map((question) => question.kind)).toContain("statusOfAll");
        const known = expectAnswer(await reader.send({ type: "reread", asKnown: true }), "opened");
        expect([known.summary, known.choices, known.understanding]).toEqual([
            opened.summary,
            opened.choices,
            opened.understanding,
        ]);
    });
});

describe("one bad cell", () => {
    const deep = `${"[".repeat(4000)}${"]".repeat(4000)}`;

    it("never refuses the file", async () => {
        const content = grouvee(
            grouveeRow(1, "Lantern", { shelves: deep, dates: deep, platforms: deep }),
            grouveeRow(2, "Orchard", { shelves: "{broken", dates: "{broken", platforms: "{broken" }),
            grouveeRow(3, "Quarry", { shelves: `{"Backlog": {}, "${"x".repeat(10_000)}": {}}` }),
            grouveeRow(4, "Meadow", { shelves: '{"__proto__": {}}' }),
            grouveeRow(5, "Harbor", { dates: `[{"date_started": ${deep}, "platform": ${deep}}]` }),
            grouveeRow(6, "Summit", { shelves: shelves("Backlog") }),
        );
        const { opened, rows } = await read(content);
        expect(rows.map((row) => row.title)).toEqual(["Lantern", "Orchard", "Quarry", "Meadow", "Harbor", "Summit"]);
        expect(rows.at(-1)?.status).toBe("backlog");
        expect(opened.understanding.words.map(({ word }) => word)).toContain("__proto__");
        expect(({} as Record<string, unknown>).date_added).toBeUndefined();
    });

    it("is listed when it holds no dates", async () => {
        const content = grouvee(
            grouveeRow(1, "Lantern", { dates: "{broken" }),
            grouveeRow(2, "Orchard", { dates: "[7]" }),
        );
        const { changed, rows } = await read(content);
        expect(noted(changed)).toEqual([["dateDropped", [2, 3], "{broken"]]);
        expect(rows.map((row) => [row.startedOn, row.finishedOn, row.hours])).toEqual([
            [null, null, null],
            [null, null, null],
        ]);
    });
});

describe("no value is lost without a word", () => {
    it("names the level of completion and Grouvee's statuses as not used", async () => {
        const dates = JSON.stringify([{ date_started: "2025-03-01", level_of_completion: "Main Story" }]);
        const { opened, choices } = await read(grouvee(grouveeRow(1, "Lantern", { dates })));
        const unused = opened.summary.columns.flatMap(({ name }, at) => (choices.uses[at] === "unused" ? [name] : []));
        expect(unused).toEqual(expect.arrayContaining(["level_of_completion", "statuses"]));
        const level = opened.summary.columns.find((column) => column.name === "level_of_completion");
        expect(level?.examples).toEqual(["Main Story"]);
    });

    it("asks about a game mastered but not marked as played", async () => {
        expect(await asked(backloggd(backloggdRow(1, "Lantern", { Mastered: "true" })))).toEqual([["Mastered", 1]]);
    });

    it("lists what HowLongToBeat's times and Backloggd's hours say in another form", async () => {
        const times = await read(hltb(hltbRow("Lantern", { Progress: "5h", Completionist: "1:75:00" })));
        expect(noted(times.changed)).toEqual([["hoursDropped", [2], "5h"]]);
        expect(times.rows[0]?.hours).toBeNull();
        const spent = await read(backloggd(backloggdRow(1, "Lantern", { "Total Hours": "12.5" })));
        expect(noted(spent.changed)).toEqual([["hoursDropped", [2], "12.5"]]);
        expect(spent.rows[0]?.hours).toBeNull();
    });
});

describe("the account of a Grouvee export", () => {
    it("is in no answer and not in the download", async () => {
        const rows = [grouveeRow(1, "Lantern"), grouveeRow(2, "Orchard")];
        const { reader, opened } = await open(grouveeJson(rows), "export.json");
        expect(opened.summary.rows).toBe(2);
        const choices = answered(opened.choices);
        await reader.send({ type: "rows", choices, base: opened.n });
        await reader.send({
            type: "leftOutFile",
            rows: [
                { row: 1, reason: "x" },
                { row: 2, reason: "x" },
            ],
        });
        await reader.send({ type: "reread", asKnown: false });
        expect(JSON.stringify(reader.posted)).not.toContain("sentinel");
    });

    it("is not read when the export has no games", async () => {
        const reader = readerDriver();
        const answer = await reader.openFile(grouveeJson([]), "export.json");
        expect(expectAnswer(answer, "problem").problem).toEqual({ code: "empty" });
    });
});

describe("many shelves of the player's own", () => {
    it("keep the known statuses", async () => {
        const rows = Array.from({ length: 25 }, (_, at) =>
            grouveeRow(at + 1, `Game ${at + 1}`, { shelves: shelves(`Shelf ${at + 1}`) }),
        );
        const content = grouvee(...rows, grouveeRow(99, "Lantern", { shelves: shelves("Backlog") }));
        const { opened, choices } = await read(content);
        expect(choices.uses[0]).toBe("status");
        expect(opened.choices.words).toContainEqual(["Backlog", "backlog"]);
        expect(opened.understanding.words).toHaveLength(26);
    });
});

describe("a file with a needed column missing or twice", () => {
    it.each([
        ["HowLongToBeat without a time", HLTB.filter((name) => name !== "Main Story")],
        ["HowLongToBeat with two titles", [...HLTB, "Title"]],
        ["Backloggd without its address", BACKLOGGD.filter((name) => name !== "Backloggd URL")],
        ["Grouvee without its dates", GROUVEE.filter((name) => name !== "dates")],
        ["Grouvee with two shelves columns", [...GROUVEE, "shelves"]],
    ])("is read the old way: %s", async (_, header) => {
        const content = csvFile(header, [{ Title: "Lantern", name: "Lantern", "Game Name": "Lantern" }]);
        const { opened } = await open(content);
        expect(opened.summary.from).toBeUndefined();
        expect(opened.summary.columns.map((column) => column.name)).toEqual(header);
    });

    it("is known with its columns in another order", async () => {
        const content = csvFile([...HLTB].reverse(), [hltbRow("Lantern", { "Custom-2": "X", Retired: "X" })]);
        const { opened, rows, changed } = await read(content);
        expect(opened.summary.from?.used).toBe(true);
        expect(statuses(rows)).toEqual(["dropped"]);
        // Reversed, no tab stands between Replay and Completed, so the tab is a column that is not used.
        expect(changed).toEqual([]);
        expect(opened.summary.columns.map((column) => column.name)).toContain("Custom-2");
    });

    it("takes a column between Replay and Completed for a list, but not one of the tracker's own", async () => {
        const moved = HLTB.filter((name) => name !== "Progress" && name !== "Speed 100%");
        moved.splice(moved.indexOf("Completed"), 0, "Progress", "Speed 100%", "Couch");
        const content = csvFile(moved, [
            hltbRow("Lantern", { Progress: "3:00:00", "Speed 100%": "1:00:00", Couch: "X", Completed: "X" }),
        ]);
        const { rows, changed } = await read(content);
        expect(rows[0]?.hours).toBe(3);
        expect(noted(changed)).toEqual([["shelfDropped", [2], "Couch"]]);
    });
});

describe("the download of a known file", () => {
    it.each([
        ["Backloggd", "games.csv", backloggd(backloggdRow(1, "Lantern", { Played: "true", Rating: "8" }))],
        ["HowLongToBeat", "games.csv", hltb(hltbRow("Lantern", { Completed: "X", Progress: "2:30:00" }))],
        ["Grouvee", "export.json", grouveeJson([grouveeRow(1, "Lantern", { rating: "4" })])],
    ])("has the file's own columns and is known again: %s", async (_, name, content) => {
        const first = await read(content, {}, name);
        const plain = expectAnswer(await first.reader.send({ type: "reread", asKnown: false }), "opened");
        const again = expectAnswer(await first.reader.send({ type: "reread", asKnown: true }), "opened");
        const asked = first.rows.map((row) => ({ row: row.row, reason: "Not found" }));
        const written = expectAnswer(await first.reader.send({ type: "leftOutFile", rows: asked }), "leftOutText");
        const header = written.text.slice(1).split("\r\n")[0];
        expect(header).toBe(
            [...plain.summary.columns.map((column) => column.name), "Why it was left out"].map(quoted).join(","),
        );
        const second = await read(written.text, {}, "left-out.csv");
        expect(second.opened.summary.from).toEqual(again.summary.from);
        expect(second.rows.map((row) => ({ ...row, row: 0 }))).toEqual(first.rows.map((row) => ({ ...row, row: 0 })));
    });
});

describe("Grouvee's two files", () => {
    it("give equal rows for the same games", async () => {
        const plays = JSON.stringify([
            { date_started: "2025-03-01", date_finished: "None", seconds_played: null, platform: "" },
            { date_started: "2025-01-05", date_finished: "2025-01-09", seconds_played: 216_420 },
        ]);
        const rows = [
            grouveeRow(1, "Lantern", { rating: "5", dates: plays, shelves: shelves("Playing", "Collection") }),
            grouveeRow(2, "Orchard", { review_title: "Fine", review: "Short, but, fine.", shelves: "{}" }),
        ];
        const fromCsv = await read(grouvee(...rows));
        const fromJson = await read(grouveeJson(rows), {}, "export.json");
        const without = (found: ImportedRow[]) => found.map((row) => ({ ...row, row: 0 }));
        expect(without(fromJson.rows)).toEqual(without(fromCsv.rows));
        expect(fromJson.changed.map((note) => note.kind)).toEqual(fromCsv.changed.map((note) => note.kind));
        expect(fromCsv.rows[0]).toMatchObject({
            gameId: 1,
            status: "playing",
            rating: "love",
            hours: 60.1,
            startedOn: "2025-01-05",
            finishedOn: "2025-01-09",
        });
        expect(fromCsv.rows[1]?.notes).toBe("Fine\n\nShort, but, fine.");
        expect(noted(fromCsv.changed)).toContainEqual(["playsJoined", [2], "2"]);
    });
});

describe("a file saved again by a spreadsheet", () => {
    it("is read with TRUE, FALSE and semicolons", async () => {
        const rows = [backloggdRow(1, "Lantern", { "In Backlog": "TRUE", Played: "FALSE" })];
        const { opened } = await open(csvFile(BACKLOGGD, rows, ";"));
        expect(opened.summary.from?.used).toBe(true);
        expect(opened.choices.words).toEqual([["Backlog", "backlog"]]);
    });

    it("asks about a value that says neither", async () => {
        const content = backloggd(backloggdRow(1, "Lantern", { Played: "maybe" }));
        expect(await asked(content)).toEqual([["Played: maybe", 1]]);
    });
});

describe("scores, times and dates", () => {
    it.each([
        ["0", null],
        ["", null],
        ["10", "love"],
        ["7", "like"],
    ])("takes Backloggd's %j out of 10", async (rating, verdict) => {
        const { rows, changed } = await read(backloggd(backloggdRow(1, "Lantern", { Rating: rating })));
        expect([rows[0]?.rating, changed.filter((note) => note.kind === "scoreDropped")]).toEqual([verdict, []]);
    });

    it("lists 11 out of 10", async () => {
        const { rows, changed } = await read(backloggd(backloggdRow(1, "Lantern", { Rating: "11" })));
        expect([rows[0]?.rating, noted(changed)]).toEqual([null, [["scoreDropped", [2], "11/10"]]]);
    });

    it("takes HowLongToBeat's score out of 100 and the longest of its times", async () => {
        const content = hltb(
            hltbRow("Lantern", { Review: "95", Progress: "100:10:10", "Main Story": "2:00:00" }),
            hltbRow("Orchard", { Review: "0", "Main + Sides": "0:00:00", "Completion Date": "2024-02" }),
        );
        const { opened, rows, changed } = await read(content);
        expect(opened.understanding.questions.map((question) => question.kind)).not.toContain("bestScore");
        expect(rows.map((row) => [row.rating, row.hours, row.finishedOn])).toEqual([
            ["love", 100.2, null],
            [null, null, null],
        ]);
        expect(noted(changed)).toEqual([
            ["scoresConverted", [2], "95/100"],
            ["dateDropped", [3], "2024-02"],
        ]);
    });

    it("takes HowLongToBeat's -- for nothing in every column but the title", async () => {
        const empty = { Platform: "--", Storefront: "--", "Start Date": "--", "Completion Date": "--" };
        const { opened, rows, changed } = await read(hltb(hltbRow("--", { ...empty, Completed: "X" })));
        expect([opened.choices.stores, changed]).toEqual([[], []]);
        expect(rows).toMatchObject([
            { title: "--", status: "completed", platformId: null, startedOn: null, finishedOn: null, ownedKind: null },
        ]);
    });

    it("takes Grouvee's score out of 5 without asking", async () => {
        const row = grouveeRow(1, "Lantern", { rating: "4", shelves: shelves("Backlog") });
        const { opened, rows } = await read(grouvee(row));
        expect(opened.understanding.questions).toEqual([]);
        expect(rows[0]?.rating).toBe("like");
    });

    it.each([
        ["12", "30", 12.5],
        ["12", "", 12],
        ["", "45", 0.8],
        ["0", "0", null],
    ])("adds Backloggd's %j hours and %j minutes", async (hours, minutes, total) => {
        const row = backloggdRow(1, "Lantern", { "Total Hours": hours, "Total Minutes": minutes });
        const { rows, changed } = await read(backloggd(row));
        expect([rows[0]?.hours, changed]).toEqual([total, []]);
    });

    it("keeps the first start, the last finish and all the hours of Grouvee's plays", async () => {
        const dates = JSON.stringify([
            { date_started: "2025-03-01", date_finished: "None", seconds_played: 3600 },
            { date_started: "2024-05-05", date_finished: "2024-06-01", seconds_played: 1800 },
            { date_started: "someday", date_finished: "2025-01-01", seconds_played: "long" },
        ]);
        const { rows, changed } = await read(grouvee(grouveeRow(1, "Lantern", { dates })));
        expect(rows[0]).toMatchObject({ startedOn: "2024-05-05", finishedOn: "2025-01-01", hours: 1.5 });
        expect(noted(changed)).toEqual([
            ["playsJoined", [2], "3"],
            ["dateDropped", [2], "someday"],
            ["hoursDropped", [2], "long"],
        ]);
    });
});

describe("a large file", () => {
    it("of 5,000 games with plays is read far within the time the page waits", async () => {
        const dates = JSON.stringify([
            { date_started: "2024-05-05", date_finished: "2024-06-01", seconds_played: 7200, platform: "PC" },
            { date_started: "2025-05-05", date_finished: "None", seconds_played: null },
        ]);
        const rows = Array.from({ length: 5000 }, (_, at) => grouveeRow(at + 1, `Game ${at + 1}`, { dates }));
        const content = grouvee(...rows);
        const started = performance.now();
        const read5000 = await read(content);
        expect(performance.now() - started).toBeLessThan(15_000);
        expect(read5000.rows).toHaveLength(5000);
    });
});

describe("a row without a real game number", () => {
    const numbered = [
        [
            "Backloggd",
            (first: string, second: string) =>
                backloggd(
                    backloggdRow(1, "Lantern", { ID: first, "Currently Playing": "true" }),
                    backloggdRow(2, "Orchard", { ID: second, Played: "true" }),
                ),
        ],
        [
            "Grouvee",
            (first: string, second: string) =>
                grouvee(
                    grouveeRow(1, "Lantern", { igdb_id: first, shelves: shelves("Playing") }),
                    grouveeRow(2, "Orchard", { igdb_id: second, shelves: shelves("Played") }),
                ),
        ],
    ] as const;

    it.each(numbered)("joins no other row in %s", async (_, file) => {
        for (const id of ["None", "0", "-1", "abc", "--", ""]) {
            const { opened } = await open(file(id, id));
            expect([id, askedWords(opened)]).toEqual([id, []]);
            expect(opened.understanding.words.map(({ word }) => word).sort()).toEqual(["Played", "Playing"]);
        }
    });

    it.each(numbered)("is one game in %s however its number is padded", async (_, file) => {
        expect(await asked(file("7", "007"))).toEqual([["Playing and Played", 1]]);
    });
});

describe("a tab of HowLongToBeat that the player named like a status", () => {
    const tabbed = (tab: string, more: Record<string, string>) =>
        csvFile(
            HLTB.map((name) => (name === "Custom Tab" ? tab : name)),
            [hltbRow("Lantern", { [tab]: "X", ...more })],
        );

    it.each(["Now", "playing", "Done", "Played"])("is asked by its name alone: %s", async (tab) => {
        expect(await asked(tabbed(tab, {}))).toEqual([[`${tab} (tab)`, 1]]);
    });

    it.each(["Now", "playing", "Done", "Played"])("is listed beside a real status: %s", async (tab) => {
        const content = tabbed(tab, { Backlog: "X" });
        expect(await asked(content)).toEqual([]);
        const { rows, changed } = await read(content);
        expect(statuses(rows)).toEqual(["backlog"]);
        expect(noted(changed)).toEqual([["shelfDropped", [2], `${tab} (tab)`]]);
    });
});

describe("Backloggd's Replay", () => {
    it("is asked by its name alone", async () => {
        const content = backloggd(backloggdRow(1, "Lantern", { Replay: "true" }));
        expect(await asked(content)).toEqual([["Replay", 1]]);
        const { opened } = await open(content);
        expect(opened.summary.columns.map((column) => column.name)).not.toContain("Replay");
    });

    it("is listed beside a status", async () => {
        const content = backloggd(backloggdRow(1, "Lantern", { Replay: "true", "In Backlog": "true" }));
        const { rows, changed } = await read(content);
        expect(statuses(rows)).toEqual(["backlog"]);
        expect(noted(changed)).toEqual([["shelfDropped", [2], "Replay"]]);
    });

    it("may be missing from the file", async () => {
        const header = BACKLOGGD.filter((name) => name !== "Replay");
        const { opened } = await open(csvFile(header, [backloggdRow(1, "Lantern", { "In Backlog": "true" })]));
        expect(opened.summary.from).toEqual({ source: "backloggd", used: true });
    });
});

describe("one bad play in Grouvee", () => {
    const good = {
        date_started: "2024-01-01",
        date_finished: "2024-01-10",
        seconds_played: 7200,
        platform: "PC",
    };

    it.each([
        ["a date the calendar has not", { date_started: "0000-00-00", date_finished: "2024-02-30" }, "0000-00-00"],
        ["a date before any game", { date_started: "1900-01-01" }, "1900-01-01"],
        ["a date in the future", { date_finished: "2099-01-01" }, "2099-01-01"],
        ["null", null, "["],
        ["a number", 7, "["],
        ["a list", [], "["],
        ["an object for a value", { date_started: {}, seconds_played: {}, platform: {} }, "["],
    ])("keeps the others: %s", async (_, bad, example) => {
        const dates = JSON.stringify([good, bad]);
        const { rows, changed } = await read(grouvee(grouveeRow(1, "Lantern", { dates })));
        const [row] = rows;
        expect([row?.startedOn, row?.finishedOn, row?.hours, row?.platformId]).toEqual([
            "2024-01-01",
            "2024-01-10",
            2,
            6,
        ]);
        const dropped = changed.find(({ kind }) => kind === "dateDropped");
        expect(dropped?.rows).toEqual([2]);
        expect(dropped?.example.startsWith(example)).toBe(true);
        expect(changed.map(({ kind }) => kind)).not.toContain("platformUnknown");
    });
});

describe("the platforms of Grouvee's plays and of its platforms cell", () => {
    const played = (...platforms: string[]) => JSON.stringify(platforms.map((platform) => ({ platform })));
    const held = (...platforms: string[]) => JSON.stringify(Object.fromEntries(platforms.map((name) => [name, {}])));

    it("are read when they are one name", async () => {
        const content = grouvee(grouveeRow(1, "Lantern", { dates: played("PC", "PC"), platforms: held("PC") }));
        const { rows, changed } = await read(content);
        expect(rows.map((row) => row.platformId)).toEqual([6]);
        expect(noted(changed)).not.toContainEqual(expect.arrayContaining(["platformUnknown"]));
    });

    it.each([
        ["the cell says another", played("PC"), held("PlayStation 4"), "PC, PlayStation 4"],
        ["two plays differ", played("PC", "PlayStation 4"), "{}", "PC, PlayStation 4"],
    ])("are listed when %s", async (_, dates, platforms, names) => {
        const { rows, changed } = await read(grouvee(grouveeRow(1, "Lantern", { dates, platforms })));
        expect(rows.map((row) => row.platformId)).toEqual([null]);
        expect(noted(changed)).toContainEqual(["platformUnknown", [2], names]);
    });
});

describe("JSON with a collection that is not Grouvee's", () => {
    it("reads the other list", async () => {
        const content = JSON.stringify({
            export_format_version: 1,
            collection: [],
            games: [{ title: "Wave", status: "Playing" }],
        });
        const { opened, rows } = await read(content, {}, "games.json");
        expect(opened.summary.rows).toBe(1);
        expect(rows.map((row) => [row.title, row.status])).toEqual([["Wave", "playing"]]);
    });

    it.each([
        ["without an account", { export_format_version: 1 }],
        ["with an account", { export_format_version: 1, account: { username: "sentinel-user" } }],
    ])("keeps the fields of an object as columns, %s", async (_, around) => {
        const content = JSON.stringify({ ...around, collection: [{ game: { title: "Wave" }, status: "Playing" }] });
        const { reader, opened } = await open(content, "games.json");
        expect(opened.summary.columns.map((column) => column.name)).toEqual(["game.title", "status"]);
        expect(JSON.stringify(reader.posted)).not.toContain("sentinel");
    });
});

describe("a playtime the player is not sure of", () => {
    it.each([
        ["Backloggd", backloggd(backloggdRow(1, "Lantern", { "Total Hours": "2", "In Backlog": "true" }))],
        ["HowLongToBeat", hltb(hltbRow("Lantern", { "Main Story": "2:00:00", Backlog: "X" }))],
        ["Grouvee", grouvee(grouveeRow(1, "Lantern", { dates: '[{"seconds_played": 7200}]' }))],
    ])("is not saved from %s", async (_, content) => {
        expect((await read(content)).rows.map((row) => row.hours)).toEqual([2]);
        expect((await read(content, { unit: "none" })).rows.map((row) => row.hours)).toEqual([null]);
    });
});

describe("a game on two rows", () => {
    it.each([
        [
            "HowLongToBeat",
            hltb(hltbRow("Lantern", { Playing: "X" }), hltbRow("Lantern", { Completed: "X" })),
            "Playing and Completed",
        ],
        [
            "Backloggd",
            backloggd(
                backloggdRow(7, "Lantern", { "Currently Playing": "true" }),
                backloggdRow(7, "Lantern", { Played: "true" }),
            ),
            "Playing and Played",
        ],
        [
            "Grouvee",
            grouvee(
                grouveeRow(7, "Lantern", { shelves: shelves("Someday") }),
                grouveeRow(7, "Lantern", { shelves: shelves("Someday") }),
            ),
            "Someday",
        ],
    ])("is one game to a question about it in %s", async (_, content, word) => {
        const { opened } = await open(content);
        expect(opened.understanding.questions).toEqual([
            { kind: "word", word, rows: 1, examples: ["Lantern"], answered: false },
        ]);
    });

    it("is one game to the question about Played", async () => {
        const content = hltb(hltbRow("Lantern"), hltbRow("Lantern", { "Custom-2": "X" }));
        const both = backloggd(
            backloggdRow(7, "Lantern", { Played: "true" }),
            backloggdRow(7, "Lantern", { Played: "true" }),
        );
        const { opened } = await open(both);
        expect(opened.understanding.questions).toMatchObject([{ kind: "played", rows: 1, examples: ["Lantern"] }]);
        expect((await open(content)).opened.understanding.questions).toMatchObject([{ rows: 1 }]);
    });

    it("is one game among the other words", async () => {
        const row = (id: number, shelf: string) => grouveeRow(id, `Game ${id}`, { shelves: shelves(shelf) });
        // The three words asked alone stand in two games each, and the fourth in one game on two rows.
        const content = grouvee(
            ...["One", "Two", "Three"].flatMap((shelf, at) => [row(2 * at + 1, shelf), row(2 * at + 2, shelf)]),
            row(7, "Four"),
            row(7, "Four"),
        );
        const { opened } = await open(content);
        expect(opened.understanding.questions.at(-1)).toMatchObject({ kind: "otherWords", rows: 1 });
    });
});

describe("a word that says two things", () => {
    it("has a question of its own, however rare", async () => {
        const row = (id: number, ...names: string[]) => grouveeRow(id, `Game ${id}`, { shelves: shelves(...names) });
        const content = grouvee(
            ...[1, 2].map((id) => row(id, "One")),
            ...[3, 4].map((id) => row(id, "Two")),
            ...[5, 6].map((id) => row(id, "Three")),
            row(7, "Four"),
            row(8, "Playing", "Played"),
        );
        const { opened } = await open(content);
        expect(askedWords(opened).map(([word]) => word)).toEqual(["One", "Two", "Three", "Playing and Played"]);
        expect(opened.understanding.questions.at(-1)).toMatchObject({ kind: "otherWords", words: ["Four"] });
    });
});

describe('"Played and mastered" in another CSV', () => {
    it("is asked about, as every word the reader does not know", async () => {
        const { opened } = await open("title,status\nLantern,Played and mastered");
        expect(askedWords(opened)).toEqual([["Played and mastered", 1]]);
    });
});

describe("a Grouvee export with a game that has no number key", () => {
    const content = () => {
        const parsed = JSON.parse(grouveeJson([grouveeRow(1, "Lantern"), grouveeRow(2, "Orchard")]));
        delete parsed.collection[0].igdb_id;
        return JSON.stringify(parsed);
    };

    it("is read as Grouvee's, with that row as one without a number", async () => {
        const { reader, opened, rows } = await read(content(), {}, "export.json");
        expect(opened.summary.from).toEqual({ source: "grouvee", used: true });
        expect(rows.map((row) => [row.title, row.gameId])).toEqual([
            ["Lantern", null],
            ["Orchard", 2],
        ]);
        expect(JSON.stringify(reader.posted)).not.toContain("sentinel");
    });
});

describe("two rows of one game on no list, one of them with hours", () => {
    const hours = '[{"seconds_played": 7200}]';
    const files = [
        [
            "Backloggd",
            backloggd(
                backloggdRow(7, "Lantern"),
                backloggdRow(7, "Lantern", { "Total Hours": "2" }),
                backloggdRow(8, "Orchard", { "In Backlog": "true" }),
            ),
        ],
        [
            "HowLongToBeat",
            hltb(
                hltbRow("Lantern"),
                hltbRow("Lantern", { "Main Story": "2:00:00" }),
                hltbRow("Orchard", { Backlog: "X" }),
            ),
        ],
        [
            "Grouvee",
            grouvee(
                grouveeRow(7, "Lantern", { shelves: "{}" }),
                grouveeRow(7, "Lantern", { shelves: "{}", dates: hours }),
                grouveeRow(8, "Orchard", { shelves: shelves("Backlog") }),
            ),
        ],
    ] as const;

    it.each(files)("are both left out where the game is, in %s", async (_, content) => {
        const { opened, rows, leftOut } = await read(content, { played: "leaveOut" });
        expect(opened.understanding.questions).toMatchObject([{ kind: "played", rows: 1 }]);
        expect(rows.map((row) => row.title)).toEqual(["Orchard"]);
        expect(leftOut.map((row) => row.row)).toEqual([2, 3]);
    });

    it.each(files)("both take the answer in %s", async (_, content) => {
        const { rows } = await read(content, { played: "paused" });
        expect(statuses(rows)).toEqual(["paused", "paused", "backlog"]);
    });
});

describe("the question where every game goes", () => {
    it("counts games, not rows, in a known file", async () => {
        const { opened } = await open(hltb(hltbRow("Lantern"), hltbRow("Lantern"), hltbRow("Orchard")));
        expect(opened.understanding.questions).toMatchObject([{ kind: "statusOfAll", rows: 2 }]);
    });
});

describe("a row with too many cells", () => {
    it("gives its lists to no other row of its game", async () => {
        const content = `${backloggd(
            backloggdRow(7, "Lantern", { "Currently Playing": "true" }),
            backloggdRow(7, "Lantern", { Played: "true" }),
        )},one too many`;
        const { opened, rows, leftOut } = await read(content);
        expect(askedWords(opened)).toEqual([]);
        expect(statuses(rows)).toEqual(["playing"]);
        expect(leftOut.map((row) => row.reason)).toEqual(["tooManyCells"]);
    });
});

describe("a row without a status in a game that was played", () => {
    // Made-up games: "Wave" has one row with hours and others without, "Sand" has a list.
    const hours = '[{"seconds_played": 3600}]';
    const backloggdFile = (...wave: boolean[]) =>
        backloggd(
            ...wave.map((played) =>
                backloggdRow(7, "Wave", { Review: played ? "" : "omit me", "Total Hours": played ? "1" : "0" }),
            ),
            backloggdRow(8, "Sand", { "In Backlog": "true" }),
        );
    const hltbFile = (...wave: boolean[]) =>
        hltb(
            ...wave.map((played) => hltbRow("Wave", played ? { Progress: "1:00:00" } : { "General Notes": "omit me" })),
            hltbRow("Sand", { Backlog: "X" }),
        );
    const grouveeRows = (...wave: boolean[]) => [
        ...wave.map((played) =>
            grouveeRow(7, "Wave", { shelves: "{}", dates: played ? hours : "[]", review: played ? "" : "omit me" }),
        ),
        grouveeRow(8, "Sand", { shelves: shelves("Backlog") }),
    ];
    const formats = [
        ["Backloggd", backloggdFile, "games.csv"],
        ["HowLongToBeat", hltbFile, "games.csv"],
        ["Grouvee's CSV", (...wave: boolean[]) => grouvee(...grouveeRows(...wave)), "games.csv"],
        ["Grouvee's JSON", (...wave: boolean[]) => grouveeJson(grouveeRows(...wave)), "export.json"],
    ] as const;
    const noStatus = (opened: AnswerOf<"opened">) => [
        ...opened.understanding.words.filter(({ word }) => word === "").map(({ rows }) => rows),
        ...opened.choices.words.filter(([word]) => word === "").map(([, status]) => status),
    ];

    it.each(formats)("is not counted or offered under No status in %s", async (_, file, name) => {
        for (const content of [file(false, true), file(false, false, true), file(true, false)]) {
            const { opened } = await open(content, name);
            expect(noStatus(opened)).toEqual([]);
            expect(opened.understanding.questions).toMatchObject([{ kind: "played", rows: 1 }]);
        }
    });

    it.each(formats)("goes where the Played answer says, and nowhere else, in %s", async (_, file, name) => {
        const content = file(false, true, false);
        const left = await read(content, { played: "leaveOut" }, name);
        expect(left.rows.map((row) => row.title)).toEqual(["Sand"]);
        expect(left.leftOut).toHaveLength(3);
        for (const unit of ["hours", "none"] as const) {
            const { rows } = await read(content, { played: "paused", unit }, name);
            expect(statuses(rows)).toEqual(["paused", "paused", "paused", "backlog"]);
        }
    });

    it.each(formats)("is under No status where no row of the game has hours in %s", async (_, file, name) => {
        const content = file(false, false);
        const { opened } = await open(content, name);
        expect(noStatus(opened)).toEqual([2, "backlog"]);
        const words = opened.choices.words.map(([word, status]): Choices["words"][number] => [
            word,
            word === "" ? "leaveOut" : status,
        ]);
        const { rows, leftOut } = await read(content, { words }, name);
        expect(rows.map((row) => row.title)).toEqual(["Sand"]);
        expect(leftOut).toHaveLength(2);
    });

    it("leaves out only the games without hours where No status is left out", async () => {
        const content = hltb(
            hltbRow("Wave", { Progress: "1:00:00" }),
            hltbRow("Wave"),
            hltbRow("Mist"),
            hltbRow("Sand", { Backlog: "X" }),
        );
        const { opened } = await open(content);
        expect(noStatus(opened)).toEqual([1, "backlog"]);
        const words = opened.choices.words.map(([word, status]): Choices["words"][number] => [
            word,
            word === "" ? "leaveOut" : status,
        ]);
        const { rows, leftOut } = await read(content, { words });
        expect(rows.map((row) => row.title)).toEqual(["Wave", "Wave", "Sand"]);
        expect(leftOut.map((row) => row.title)).toEqual(["Mist"]);
    });

    it.each(formats)("stays under its Played answer after another app and back in %s", async (_, file, name) => {
        const { reader, opened } = await open(file(false, true), name);
        await reader.send({ type: "reread", asKnown: false });
        const back = expectAnswer(await reader.send({ type: "reread", asKnown: true }), "opened");
        expect(noStatus(back)).toEqual([]);
        expect(back.understanding).toEqual(opened.understanding);
    });

    it.each(formats)("is read back the same from the download of %s", async (_, file, name) => {
        // Every row goes into the download, so that it has a list and a played game as the file has.
        const { reader, leftOut, rows: taken } = await read(file(false, true), { played: "leaveOut" }, name);
        const rows = [...leftOut, ...taken].map(({ row }) => ({ row, reason: "x" }));
        const download = expectAnswer(await reader.send({ type: "leftOutFile", rows }), "leftOutText");
        const again = await open(download.text);
        expect(noStatus(again.opened)).toEqual([]);
        expect(again.opened.understanding.questions.map(({ kind }) => kind)).toContain("played");
    });
});

describe("a shelf of the player's own in Grouvee, named like a status", () => {
    const names = ["Now", "playing", "Done", "Finished", "Currently Playing", "played", "Played and mastered"];
    const formats = [
        ["CSV", grouvee, "games.csv"],
        ["JSON", (...rows: Parameters<typeof grouveeJson>[0]) => grouveeJson(rows), "export.json"],
    ] as const;

    describe.each(formats)("in the %s", (_, file, name) => {
        it.each(names)("is asked by its name alone: %s", async (shelf) => {
            const { opened } = await open(file(grouveeRow(1, "Wave", { shelves: shelves(shelf) })), name);
            expect(askedWords(opened)).toEqual([[`${shelf} (shelf)`, 1]]);
        });

        it.each(names)("never takes the place of a real status: %s", async (shelf) => {
            const content = file(grouveeRow(1, "Sand", { shelves: shelves(shelf, "Backlog") }));
            const { opened, rows, changed } = await read(content, {}, name);
            expect(askedWords(opened)).toEqual([]);
            expect(statuses(rows)).toEqual(["backlog"]);
            expect(noted(changed)).toEqual([["shelfDropped", [expect.any(Number)], `${shelf} (shelf)`]]);
        });

        it("keeps that name after another app's reading and back, and in the download", async () => {
            const content = file(grouveeRow(1, "Wave", { shelves: shelves("Now") }));
            const { reader } = await open(content, name);
            await reader.send({ type: "reread", asKnown: false });
            const back = expectAnswer(await reader.send({ type: "reread", asKnown: true }), "opened");
            expect(askedWords(back)).toEqual([["Now (shelf)", 1]]);
            const rows = [{ row: name === "games.csv" ? 2 : 1, reason: "x" }];
            const download = expectAnswer(await reader.send({ type: "leftOutFile", rows }), "leftOutText");
            expect(askedWords((await open(download.text)).opened)).toEqual([["Now (shelf)", 1]]);
        });
    });

    it.each(["Playing", "Played", "Backlog", "Wish List"])("is not what Grouvee's own %s is", async (shelf) => {
        const { opened } = await open(grouvee(grouveeRow(1, "Wave", { shelves: shelves(shelf) })));
        expect(askedWords(opened)).toEqual([]);
    });
});

describe("a name or a word in a known file with a control character in it", () => {
    const formats = [
        ["CSV", grouvee, "games.csv"],
        ["JSON", (...rows: Parameters<typeof grouveeJson>[0]) => grouveeJson(rows), "export.json"],
    ] as const;

    describe.each(formats)("in Grouvee's %s", (_, file, name) => {
        const wave = (more: Record<string, string>) => file(grouveeRow(1, "Wave", more));

        it("is a shelf of the player's own as its clean name is", async () => {
            const { opened } = await open(wave({ shelves: shelves("No\u0001w") }), name);
            expect(askedWords(opened)).toEqual([["Now (shelf)", 1]]);
            const beside = await read(wave({ shelves: shelves("Dropped\u0000", "Backlog") }), {}, name);
            expect(statuses(beside.rows)).toEqual(["backlog"]);
            expect(noted(beside.changed)).toEqual([["shelfDropped", [expect.any(Number)], "Dropped (shelf)"]]);
        });

        it("is the one platform that its clean name is", async () => {
            const platforms = JSON.stringify({ "PC\u0001": {} });
            const { rows, changed } = await read(wave({ platforms, dates: '[{"platform":"PC"}]' }), {}, name);
            expect(rows[0]?.platformId).not.toBeNull();
            expect(noted(changed)).toEqual([]);
        });

        it("keeps the playtime of a play", async () => {
            const dates = JSON.stringify([{ seconds_played: "3600\u0001" }]);
            const { rows, changed } = await read(wave({ dates }), {}, name);
            expect(rows[0]?.hours).toBe(1);
            expect(noted(changed)).toEqual([]);
        });
    });

    it("is a shelf of the player's own where the cell holds no object", async () => {
        const { opened } = await open(grouvee(grouveeRow(1, "Wave", { shelves: "No\u0001w" })));
        expect(askedWords(opened)).toEqual([["Now (shelf)", 1]]);
    });

    it("still says yes on a list", async () => {
        const { rows, changed } = await read(hltb(hltbRow("Wave", { Backlog: "X", Completed: "X\u0001" })));
        expect(statuses(rows)).toEqual(["completed"]);
        expect(noted(changed)).toEqual([["statusPicked", [2], "Backlog"]]);
    });

    it("leaves a score out of the tracker's best", async () => {
        const { opened } = await open(hltb(hltbRow("Wave", { Review: "5\u0001" })));
        expect(opened.understanding.questions.map(({ kind }) => kind)).not.toContain("bestScore");
    });
});

describe("a shelf of the player's own that only looks like Grouvee's once cleaned", () => {
    const names = [
        ["a control character inside", "Play\u0001ing", "Playing"],
        ["a space behind", "Playing ", "Playing"],
        ["two spaces inside", "Wish  List", "Wish List"],
        ["a space before", " Played", "Played"],
        ["a NUL behind", "Backlog\u0000", "Backlog"],
    ] as const;
    const formats = [
        ["CSV", grouvee, "games.csv"],
        ["JSON", (...rows: Parameters<typeof grouveeJson>[0]) => grouveeJson(rows), "export.json"],
    ] as const;

    describe.each(formats)("in the %s", (_, file, name) => {
        const wave = (...on: string[]) => file(grouveeRow(1, "Wave", { shelves: shelves(...on) }));

        it.each(names)("is asked as the player's own with %s", async (_, written, clean) => {
            const { opened } = await open(wave(written), name);
            expect(askedWords(opened)).toEqual([[`${clean} (shelf)`, 1]]);
        });

        it.each(names)("never takes the place of a real status with %s", async (_, written, clean) => {
            for (const [real, status] of [
                ["Backlog", "backlog"],
                ["Wish List", "wishlist"],
            ] as const) {
                const { opened, rows, changed } = await read(wave(written, real), {}, name);
                expect(askedWords(opened)).toEqual([]);
                expect(statuses(rows)).toEqual([status]);
                expect(noted(changed)).toEqual([["shelfDropped", [expect.any(Number)], `${clean} (shelf)`]]);
            }
        });
    });
});
