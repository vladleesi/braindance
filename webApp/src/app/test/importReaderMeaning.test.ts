// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// What the columns mean: which questions a file leaves open and when, what survives a change, and the edges of every
// value a row takes over.

import { describe, expect, it } from "vitest";
import type { AnswerOf, Choices, Question, Use } from "../importFile/messages";
import { platformIds } from "../importFile/platforms";
import { answered, expectAnswer, readerDriver } from "../testing/readerDriver";

async function open(content: string, name = "games.csv") {
    const reader = readerDriver();
    const opened = expectAnswer(await reader.openFile(content, name), "opened");

    async function understand(more: Partial<Choices>, from: Choices = opened.choices): Promise<AnswerOf<"understood">> {
        return expectAnswer(await reader.send({ type: "understand", choices: { ...from, ...more } }), "understood");
    }

    async function rows(more: Partial<Choices> = {}) {
        const choices = answered(opened.choices, more);
        return expectAnswer(await reader.send({ type: "rows", choices }), "rowsRead");
    }

    return { reader, opened, understand, rows };
}

const kinds = (questions: Question[]) => questions.map((question) => question.kind);
const asked = async (content: string) => kinds((await open(content)).opened.understanding.questions);
const csv = (...lines: string[]) => lines.join("\n");

describe("questions come only under their condition, unanswered", () => {
    it("asks for the titles alone, and keeps the question once it is answered", async () => {
        const file = await open(csv("what,when", "Hades,2024-01-01"));
        expect(file.opened.understanding.questions).toEqual([{ kind: "title", answered: false }]);
        const choices = answered(file.opened.choices, { statusOfAll: null });
        const refused = await file.reader.send({ type: "rows", choices });
        expect(refused.type).toBe("understood");
        const understood = await file.understand({ uses: ["title", "finishedOn"] });
        expect(understood.understanding.questions).toMatchObject([
            { kind: "title", answered: true },
            { kind: "statusOfAll", answered: false, rows: 1 },
        ]);
    });

    it("keeps the title question after its answer once the file was left without titles", async () => {
        const file = await open(csv("title,other", "Hades,Celeste"));
        expect(kinds(file.opened.understanding.questions)).toEqual(["statusOfAll"]);
        const without = await file.understand({ uses: ["unused", "unused"] });
        expect(without.understanding.questions).toEqual([{ kind: "title", answered: false }]);
        const again = await file.understand({ uses: ["unused", "title"] }, without.choices);
        expect(again.understanding.questions).toMatchObject([
            { kind: "title", answered: true },
            { kind: "statusOfAll" },
        ]);
    });

    it("needs no title where there is a game number", async () => {
        expect(await asked(csv("igdb id,status", "113112,done"))).toEqual([]);
    });

    it("counts only the rows that can come in", async () => {
        const file = await open(csv("title", "Hades", "Tiger, Hidden", "Celeste"));
        expect(file.opened.understanding.questions).toMatchObject([{ kind: "statusOfAll", rows: 2 }]);
    });

    it("finds the answer for a word or a store too long to show whole", async () => {
        const long = `status ${"w".repeat(120)}`;
        const file = await open(csv("title,status,store", `Hades,${long},${long}`));
        const read = await file.rows({
            words: file.opened.choices.words.map(([word]) => [word, "dropped"]),
            stores: [[file.opened.understanding.stores[0]?.name ?? "", "gog"]],
        });
        expect(read.rows).toMatchObject([{ status: "dropped", ownedPlaces: ["gog"] }]);
        expect(read.changed).toEqual([]);
    });

    it("asks where all games go when no row has a status", async () => {
        expect(await asked(csv("title", "Hades"))).toEqual(["statusOfAll"]);
        expect(await asked(csv("title,status,hours", "Hades,,12"))).toEqual(["statusOfAll"]);
        expect(await asked(csv("title,status", "Hades,done", "Celeste,"))).toEqual([]);
    });

    it("asks about played games for the word and for hours under an empty status", async () => {
        expect(await asked(csv("title,status,hours", "Hades,done,3", "Celeste,,0"))).toEqual([]);
        const byHours = await open(csv("title,status,hours", "Hades,done,3", "Celeste,,4"));
        expect(byHours.opened.understanding.questions).toEqual([
            { kind: "played", word: "", rows: 1, examples: ["Celeste"], answered: false },
        ]);
        const byWord = await open(csv("title,status,hours", "Hades,Played,", "Celeste,,4"));
        expect(byWord.opened.understanding.questions).toMatchObject([{ kind: "played", word: "Played", rows: 2 }]);
    });

    it("asks about three unknown words alone and the rest together", async () => {
        const words = ["a", "b", "b", "c", "c", "c", "d", "e"];
        const file = await open(csv("title,status", ...words.map((word, at) => `Game ${at},${word}`)));
        expect(file.opened.understanding.questions).toMatchObject([
            { kind: "word", word: "c", rows: 3 },
            { kind: "word", word: "b", rows: 2 },
            { kind: "word", word: "a", rows: 1 },
            { kind: "otherWords", rows: 2, words: ["d", "e"], answered: false },
        ]);
        expect(file.opened.choices.words.every(([, status]) => status === null)).toBe(true);
        const each = file.opened.choices.words.map(([word]) => [word, "dropped"] as [string, "dropped"]);
        const all = await file.understand({ words: each });
        expect(all.understanding.questions.map((question) => question.answered)).toEqual([true, true, true, true]);
    });

    it("counts the unknown words of a column as they are read, spaces before them or not", async () => {
        const rows = Array.from({ length: 21 }, (_, at) => `Game ${at},"${" ".repeat(200)}Word ${at}"`);
        const opened = expectAnswer(await readerDriver().openFile(["title,status", ...rows].join("\n")), "opened");
        expect(opened.choices.uses).toEqual(["title", "unused"]);
    });

    it("takes a column with more than 20 unknown words for no status, also when told to", async () => {
        const rows = (count: number) => Array.from({ length: count }, (_, at) => `Game ${at},word ${at}`);
        expect(await asked(csv("title,status", ...rows(20)))).toContain("otherWords");
        const file = await open(csv("title,status", ...rows(21)));
        expect(file.opened.choices.uses).toEqual(["title", "unused"]);
        expect(kinds(file.opened.understanding.questions)).toEqual(["statusOfAll"]);
        expect((await file.understand({ uses: ["title", "status"] })).choices.uses).toEqual(["title", "unused"]);
    });

    it.each([
        ["1 to 5", ["1", "5"], true],
        ["1 to 10", ["1", "10"], false],
        ["up to 100", ["4", "85"], false],
        ["5 beside a score out of 10", ["5", "4/10"], false],
        ["5 beside a percentage", ["5", "80%"], false],
        ["only scores out of 5", ["4/5", "5/5"], false],
        ["only zeros", ["0", "0"], false],
    ])("asks for the best score only when unsure: %s", async (_, scores, asks) => {
        const file = await open(csv("title,status,rating", ...scores.map((score, at) => `Game ${at},done,${score}`)));
        expect(kinds(file.opened.understanding.questions)).toEqual(asks ? ["bestScore"] : []);
        expect(file.opened.choices.bestScore === null).toBe(asks || scores[0]?.includes("/") === true);
    });

    it.each([
        ["no day settles it", ["03/04/2024"], true],
        ["days settle it both ways", ["13/01/2024", "01/13/2024", "03/04/2024"], true],
        ["a day settles it", ["03/04/2024", "13/01/2024"], false],
        ["both ways, but every day reads one way", ["13/01/2024", "01/13/2024"], false],
        ["dots", ["03.04.2024"], false],
        ["year first", ["2024-04-03"], false],
    ])("asks for the order of day and month only when unsure: %s", async (_, dates, asks) => {
        const lines = dates.map((date, at) => `Game ${at},done,${date}`);
        const file = await open(csv("title,status,finished", ...lines));
        expect(kinds(file.opened.understanding.questions)).toEqual(asks ? ["dateOrder"] : []);
        if (!asks) expect((await file.rows()).changed).toEqual([]);
    });

    it("shows both readings of the day it asks about", async () => {
        const file = await open(csv("title,status,finished", "A,done,05/05/2024", "B,done,03/04/2024"));
        expect(file.opened.understanding.questions).toEqual([
            {
                kind: "dateOrder",
                example: "03/04/2024",
                dayFirst: "2024-04-03",
                monthFirst: "2024-03-04",
                answered: false,
            },
        ]);
    });

    it("asks for the unit of a playtime only without one and over 2,000", async () => {
        expect(await asked(csv("title,status,hours", "A,done,9000"))).toEqual([]);
        expect(await asked(csv("title,status,playtime", "A,done,2000"))).toEqual([]);
        expect(await asked(csv("title,status,playtime", "A,done,2001h"))).toEqual([]);
        expect(await asked(csv("title,status,playtime_seconds", "A,done,9000"))).toEqual([]);
        const file = await open(csv("title,status,playtime", "A,done,2001", "B,done,60"));
        expect(file.opened.understanding.questions).toEqual([{ kind: "unit", example: "2001", answered: false }]);
        expect(file.opened.understanding.longestPlaytime).toEqual({ text: "2001", hours: null });
        const minutes = await file.understand({ unit: "minutes" });
        expect(minutes.understanding.longestPlaytime).toEqual({ text: "2001", hours: 33.35 });
    });

    it("asks about notes over 2,000 characters and not at 2,000", async () => {
        expect(await asked(csv("title,status,notes", `A,done,${"n".repeat(2000)}`))).toEqual([]);
        expect(await asked(csv("title,status,notes", `A,done,${"n".repeat(2001)}`))).toEqual(["longNotes"]);
    });
});

describe("I'm not sure", () => {
    it("takes the games without what could not be read, and lists it", async () => {
        const file = await open(
            csv("title,status,score,finished,playtime,notes", `A,done,4,03/04/2024,3000,${"n".repeat(2001)}`),
        );
        const read = await file.rows({ bestScore: "none", dateOrder: "none", unit: "none", longNotes: "leaveOut" });
        expect(read.rows).toMatchObject([{ rating: null, finishedOn: null, hours: null, notes: null }]);
        expect(read.changed.map((note) => [note.kind, note.rows])).toEqual([
            ["scoreDropped", [2]],
            ["dateDropped", [2]],
            ["hoursDropped", [2]],
            ["noteLeftOut", [2]],
        ]);
    });
});

describe("choices across changes", () => {
    const file = () => open(csv("title,my score,old score,state,other state", "Hades,4,9,Platinum,Shiny"));

    it("keeps answers, and asks again about a column that changed", async () => {
        const games = await file();
        const answeredOnce = await games.understand({ bestScore: 5, words: [["Platinum", "completed"]] });
        const again = await games.understand({}, answeredOnce.choices);
        expect(again.choices).toEqual(answeredOnce.choices);
        const moved = await games.understand(
            { uses: ["title", "unused", "rating", "unused", "status"] },
            answeredOnce.choices,
        );
        expect(moved.choices.bestScore).toBe(10);
        expect(moved.choices.words).toEqual([["Shiny", null]]);
    });

    it("gives each use to one column", async () => {
        const games = await file();
        const uses: Use[] = ["title", "title", "rating", "rating", "status"];
        expect((await games.understand({ uses })).choices.uses).toEqual([
            "title",
            "unused",
            "rating",
            "unused",
            "status",
        ]);
    });

    it("never takes a column of objects, whatever its name", async () => {
        const games = await open('[{"title":"Hades","notes":[{"text":"deep"}]}]', "games.json");
        expect(games.opened.choices.uses).toEqual(["title", "unused"]);
        expect((await games.understand({ uses: ["title", "notes"] })).choices.uses).toEqual(["title", "unused"]);
    });

    it("counts the first row as a game when the names are unticked, and keeps the columns", async () => {
        const games = await open(csv("title,status", "Hades,done"));
        const without = await games.understand({ firstRowIsNames: false });
        expect(without.summary).toMatchObject({ rows: 2, columns: [{ name: "" }, { name: "" }] });
        expect(without.choices.uses).toEqual(["title", "status"]);
        const read = await games.rows({
            firstRowIsNames: false,
            words: [
                ["status", "backlog"],
                ["done", "completed"],
            ],
        });
        expect(read.rows.map((row) => row.title)).toEqual(["title", "Hades"]);
    });

    it("guesses the columns when a first row is said to hold names", async () => {
        const named = await open(csv("title,x", "Hades,y"));
        const off = await named.understand({ firstRowIsNames: false, uses: ["unused", "unused"] });
        const on = await named.understand({ firstRowIsNames: true }, off.choices);
        expect(on.choices.uses).toEqual(["title", "unused"]);
    });

    it("does not take a choice about the names that leaves no rows or one too many", async () => {
        const lines = Array.from({ length: 5000 }, (_, at) => `Game ${at}`);
        const full = await open(csv("title", ...lines));
        const over = await full.understand({ firstRowIsNames: false });
        expect(over.choices.firstRowIsNames).toBe(true);
        expect(over.summary.rows).toBe(5000);
        const one = await open("Hades,PC");
        const none = await one.understand({ firstRowIsNames: true });
        expect(none.choices.firstRowIsNames).toBe(false);
        expect(none.summary.rows).toBe(1);
        expect((await one.understand({ uses: ["title", "platform"] })).summary.rows).toBe(1);
    });
});

describe("a first row that is a game", () => {
    it("is not taken for names because a cell holds a status word that is also a column name", async () => {
        for (const word of ["Finished", "Beaten", "Started"]) {
            const { opened } = await open(csv(`Doom,PC,${word}`, "Quake,PC,Playing"));
            expect(opened.choices.firstRowIsNames, word).toBe(false);
            expect(opened.summary.rows).toBe(2);
        }
        // A day the reader does not take is still no name of a column.
        const dashed = await open(csv("Doom,24-03-15", "Quake,2024-03-04"));
        expect(dashed.opened.choices.firstRowIsNames).toBe(false);
        const named = await open(csv("name,finished", "Doom,"));
        expect(named.opened.choices).toMatchObject({ firstRowIsNames: true, uses: ["title", "finishedOn"] });
    });

    it("is listed when it was taken for names without a known name in it", async () => {
        const file = await open(csv("Doom,Soon,Beaten", "Quake,12,done"));
        expect(file.opened.choices.firstRowIsNames).toBe(true);
        const uses: Use[] = ["title", "hours", "status"];
        expect((await file.rows({ uses })).changed).toEqual([
            { kind: "firstRowAsNames", rows: [1], example: "Doom, Soon, Beaten" },
        ]);
        expect((await file.rows({ uses, firstRowIsNames: false })).changed.map((note) => note.kind)).not.toContain(
            "firstRowAsNames",
        );
        // Once the player has set the switch there is nothing to point out.
        const off = await file.understand({ uses, firstRowIsNames: false });
        const on = await file.understand({ firstRowIsNames: true }, off.choices);
        expect((await file.rows(on.choices)).changed).toEqual([]);
        expect((await (await open(csv("title,x", "Doom,1"))).rows()).changed).toEqual([]);
    });
});

describe("playtimes", () => {
    it("reads the values in the unit the name of the column gives, in English and Spanish", async () => {
        const units: [string, number][] = [
            ["Minutos", 10],
            ["playtime (min)", 10],
            ["playtime mins", 10],
            ["Minute played", 10],
            ["PlaytimeMinutes", 10],
            ["minutesplayed", 10],
            ["playtime (m)", 10],
            ["Time played (secs)", 0.2],
            ["Segundos", 0.2],
            ["Horas", 600],
            ["Hrs", 600],
            ["Hora", 600],
        ];
        for (const [name, hours] of units) {
            const file = await open(csv(`title,${name}`, "Doom,600"));
            // No unit is sent, so the reader takes the one the name gives.
            expect((await file.rows({ uses: ["title", "hours"], unit: null })).rows[0]?.hours, name).toBe(hours);
        }
        // "Admin" and "section" hold the letters of a short word for a unit and are none.
        for (const name of ["Admin hours", "Section hours"]) {
            const file = await open(csv(`title,${name}`, "Doom,600"));
            expect((await file.rows({ uses: ["title", "hours"], unit: null })).rows[0]?.hours, name).toBe(600);
        }
        const spanish = await open(csv("title,Minutos jugados", "Doom,600"));
        expect(spanish.opened.choices).toMatchObject({ uses: ["title", "hours"], unit: "minutes" });
    });

    it("drops a number that groups with a dot in a column that writes decimals with a comma", async () => {
        const file = await open(csv("Juego;Horas", "Doom;48,5", "Quake;1.234", "Hades;2,5", "Celeste;1.234 h"));
        const read = await file.rows();
        expect(read.rows.map((row) => row.hours)).toEqual([48.5, null, 2.5, null]);
        expect(read.changed).toContainEqual({ kind: "hoursDropped", rows: [3, 5], example: "1.234" });
        const english = await open(csv("title,hours", "Doom,1.234", 'Quake,"1,234.5"'));
        expect((await english.rows()).rows.map((row) => row.hours)).toEqual([1.2, null]);
    });

    it("asks about played games only where the playtime holds a digit from 1 to 9", async () => {
        const unplayed = ["-", "N/A", "?", "0", "0.0", "0h 0m", "none", "soon"].map((text, at) => `G${at},,${text}`);
        const file = await open(
            csv("title,status,hours", 'Doom,,"1,234"', "Quake,done,5", "Hades,,1.5h", "Ico,,~40", ...unplayed),
        );
        expect(file.opened.understanding.questions).toEqual([
            { kind: "played", word: "", rows: 3, examples: ["Doom", "Hades", "Ico"], answered: false },
        ]);
        const read = await file.rows({ played: "completed" });
        expect(read.rows.map((row) => row.status)).toEqual([
            "completed",
            "completed",
            "completed",
            "completed",
            ...unplayed.map(() => "backlog"),
        ]);
    });

    it("takes a cell that only says nothing is here for an empty one, and lists nothing", async () => {
        const columns = "title,hours,started,finished,score,platform,store,achievements";
        const nothing = ["-", "–", "—", "N/A", "n/a", "NA", "?", "None", "NULL"];
        const rows = nothing.map((text) => `?,${Array.from({ length: 7 }, () => text).join(",")}`);
        const file = await open(csv(columns, ...rows.map((row, at) => row.replace("?", `?${at}`))));
        const uses: Use[] = [
            "title",
            "hours",
            "startedOn",
            "finishedOn",
            "rating",
            "platform",
            "store",
            "achievements",
        ];
        expect(file.opened.understanding.questions.map((question) => question.kind)).toEqual(["statusOfAll"]);
        expect(file.opened.understanding.stores).toEqual([{ name: "", rows: 9 }]);
        expect(file.opened.understanding.platforms).toEqual([]);
        const read = await file.rows({ uses });
        expect(read.changed).toEqual([]);
        for (const row of read.rows) {
            expect(row).toMatchObject({ hours: null, startedOn: null, finishedOn: null, rating: null });
            expect(row).toMatchObject({ platformId: null, ownedKind: null, allAchievements: false });
        }
    });

    it("keeps the text of a title, a status, and notes that look like nothing", async () => {
        const file = await open(csv("title,status,notes", "?,?,N/A", "None,none,-"));
        expect(file.opened.choices.words.map(([word]) => word)).toEqual(["?", "none"]);
        const read = await file.rows();
        expect(read.rows.map((row) => [row.title, row.notes])).toEqual([
            ["?", "N/A"],
            ["None", "-"],
        ]);
    });
});

describe("what an achievements column says", () => {
    it("lists a value that is neither yes nor no", async () => {
        const file = await open(csv("title,achievements", "Doom,35/50", "Quake,100%", "Hades,no", "A,0", "B,False"));
        const read = await file.rows({ uses: ["title", "achievements"] });
        expect(read.rows.map((row) => row.allAchievements)).toEqual([false, true, false, false, false]);
        expect(read.changed).toEqual([{ kind: "achievementsDropped", rows: [2], example: "35/50" }]);
    });
});

describe("days", () => {
    it("asks for the order only where a date gives two different days", async () => {
        const same = await open(csv("title,finished", "Doom,03/03/2024"));
        expect(kinds(same.opened.understanding.questions)).toEqual(["statusOfAll"]);
        expect((await same.rows()).rows[0]?.finishedOn).toBe("2024-03-03");
        const both = await open(csv("title,finished", "Doom,03/03/2024", "Quake,03/04/2024"));
        expect(both.opened.understanding.questions).toContainEqual(
            expect.objectContaining({ kind: "dateOrder", example: "03/04/2024" }),
        );
    });

    it("does not take a year of two digits between dashes", async () => {
        const file = await open(csv("title,finished", "A,24-03-15", "B,15-03-24", "C,15/03/24", "D,15.03.24"));
        const read = await file.rows();
        expect(read.rows.map((row) => row.finishedOn)).toEqual([null, null, "2024-03-15", "2024-03-15"]);
        expect(read.changed).toEqual([{ kind: "dateDropped", rows: [2, 3], example: "24-03-15" }]);
    });
});

describe("the separator", () => {
    const cells = async (...lines: string[]) =>
        (await open(csv(...lines))).opened.summary.columns.map((column) => column.examples);

    it("is the semicolon where it fits as well as the comma and every comma stands in a number", async () => {
        expect(await cells("Doom;48,5", "Quake;3,2")).toEqual([
            ["Doom", "Quake"],
            ["48,5", "3,2"],
        ]);
    });

    it("stays the semicolon where the commas are inside quotes", async () => {
        expect(await cells('Doom;"good, fun"', 'Quake;"fast, loud"')).toEqual([
            ["Doom", "Quake"],
            ["good, fun", "fast, loud"],
        ]);
    });

    it("is the comma where one fits as well and a comma stands anywhere else", async () => {
        expect(await cells("Doom,PC;PS5", "Quake,PC;Xbox")).toEqual([
            ["Doom", "Quake"],
            ["PC;PS5", "PC;Xbox"],
        ]);
        for (const line of ["Doom 2,PC;x", "Doom,2;x", "Doom,;x"]) {
            expect((await cells(line, line)).at(0), line).toEqual([line.split(",")[0], line.split(",")[0]]);
        }
    });
});

describe("answers about a column that changed", () => {
    it("asks again about played, the other words, and long notes", async () => {
        const rows = ["a", "b", "c", "d", "e"].map((word, at) => `G${at},${word},played,${"x".repeat(2001)},y`);
        const file = await open(csv("title,status,state2,notes,x", ...rows, "G5,played,a,,z"));
        const first = await file.understand({ played: "dropped", otherWords: "paused", longNotes: "leaveOut" });
        const same = await file.understand({}, first.choices);
        expect(same.choices).toEqual(first.choices);
        const moved = await file.understand({ uses: ["title", "unused", "status", "unused", "notes"] }, first.choices);
        expect(moved.choices).toMatchObject({ played: null, otherWords: null, longNotes: null });
        const answeredAnew = await file.understand(
            { uses: ["title", "unused", "status", "unused", "notes"], played: "playing" },
            first.choices,
        );
        expect(answeredAnew.choices.played).toBe("playing");
    });

    it("guesses again after the first-row switch, and keeps what the player chose", async () => {
        const content = csv("Alpha,88", "Beta,4", "Gamma,3");
        const file = await open(content);
        const taken = await file.understand({ uses: ["title", "rating"] });
        expect(taken.choices.bestScore).toBe(100);
        const named = await file.understand({ firstRowIsNames: true }, taken.choices);
        expect(named.choices.bestScore).toBeNull();
        expect(kinds(named.understanding.questions)).toContain("bestScore");

        const again = await open(content);
        const guessed = await again.understand({ uses: ["title", "rating"] });
        const chosen = await again.understand({ bestScore: 5 }, guessed.choices);
        const switched = await again.understand({ firstRowIsNames: true }, chosen.choices);
        expect(switched.choices.bestScore).toBe(5);
    });
});

describe("the kind of file", () => {
    it("goes by what the file holds, and by its name only where JSON does not parse", async () => {
        const format = async (content: string, name: string) => (await open(content, name)).opened.summary.format;
        expect(await format(`${" ".repeat(2000)}[{"title":"Hades"}]`, "games.csv")).toBe("json");
        expect(await format("[Game],status\nHades,done", "games.csv")).toBe("csv");
        expect(await format("title\nHades", "games.json")).toBe("csv");
        const reader = readerDriver();
        const answer = expectAnswer(await reader.openFile("[Game],status\nHades,done", "g.json"), "problem");
        expect(answer.problem).toEqual({ code: "broken", line: null });
    });
});

describe("a list of one line with commas", () => {
    it("asks, and reads the line again with the answer", async () => {
        const reader = readerDriver();
        const unasked = expectAnswer(await reader.openList("Hades, Celeste"), "opened");
        expect(unasked.summary).toMatchObject({ rows: 1, commaTitles: 2 });
        const split = expectAnswer(await reader.openList("Hades, Celeste", true), "opened");
        expect(split.summary).toMatchObject({ rows: 2, commaTitles: null });
        const whole = expectAnswer(await reader.openList("Hades, Celeste", false), "opened");
        expect(whole.summary).toMatchObject({ rows: 1, commaTitles: null });
    });
});

describe("the first row", () => {
    it.each([
        ["a known name", ["Name,whatever", "Hades,x"], true],
        ["text above numbers", ["Thing,Minutes spent", "Hades,12"], true],
        ["text above days", ["Thing,When", "Hades,2024-01-01", "Celeste,"], true],
        ["a cell that says nothing above numbers", ["Doom,-,N/A", "Quake,12,30"], false],
        ["a game above games", ["Hades,good", "Celeste,fine"], false],
        ["a unit in the plural above text", ["Doom,Minute(s)", "Quake,1h"], false],
        ["a plural unit beside a name", ["Title,Minute(s)", "Hades,1h"], true],
        ["a year above years", ["1942,1984", "2048,2001"], false],
        ["one row", ["Hades,PC"], false],
    ])("holds names or not: %s", async (_, lines, names) => {
        expect((await open(csv(...lines))).opened.choices.firstRowIsNames).toBe(names);
    });

    it("takes columns by their names, whatever the case, accents, and joining", async () => {
        const names =
            "GAME_TITLE,Igdb-ID,System,Play Status,Puntuación," +
            "Time Played (seconds),Date_Started,Beaten,Review,Owned On";
        const file = await open(csv(names, "Hades,1,PC,done,8,60,2024-01-01,2024-01-02,x,Steam"));
        expect(file.opened.choices.uses).toEqual([
            "title",
            "gameId",
            "platform",
            "status",
            "rating",
            "hours",
            "startedOn",
            "finishedOn",
            "notes",
            "store",
        ]);
        expect(file.opened.choices.unit).toBe("seconds");
    });

    it("never takes id, edition, or achievements, and only the first of two names", async () => {
        const file = await open(csv("id,title,name,edition,achievements", "1,Hades,Hades,GOTY,yes"));
        expect(file.opened.choices.uses).toEqual(["unused", "title", "unused", "unused", "unused"]);
    });
});

describe("values", () => {
    async function values(column: string, ...cells: string[]) {
        const lines = cells.map((cell, at) => `Game ${at},done,"${cell.replaceAll('"', '""')}"`);
        const file = await open(csv(`title,status,${column}`, ...lines));
        return file.rows();
    }

    it("knows a platform with its maker in front, or written with other spaces, without a name for each", () => {
        const written = ["Microsoft Windows", "Mac OS", "PS One", "Sega Genesis", "Sega Mega Drive", "PS VR", "PS VR2"];
        expect(platformIds(written)).toEqual([6, 14, 7, 29, 29, 165, 390]);
    });

    it("knows the status words of each status", async () => {
        const table = {
            playing: ["Playing", "currently_playing", "now", "In-Progress", "started", "replaying", "ongoing"],
            completed: ["completed", "Complete", "finished", "beaten", "beat", "DONE"],
            backlog: ["backlog", "unplayed", "never played", "not started", "to play", "plan to play", "owned"],
            paused: ["paused", "on hold", "shelved"],
            dropped: ["dropped", "abandoned", "retired", "quit"],
            wishlist: ["wishlist", "wish list", "wishlisted", "want", "wanted"],
        };
        for (const [status, words] of Object.entries(table)) {
            const file = await open(csv("title,status", ...words.map((word) => `Game,${word}`)));
            expect(file.opened.understanding.questions, status).toEqual([]);
            expect(new Set((await file.rows()).rows.map((row) => row.status))).toEqual(new Set([status]));
        }
    });

    it("turns a score into a verdict, halves up", async () => {
        const read = await values("score", "10", "9", "8,4", "8.5", "7", "6.5", "5", "4.4", "1", "0", "11/10");
        expect(read.rows.map((row) => row.rating)).toEqual([
            "love",
            "love",
            "like",
            "love",
            "like",
            "like",
            "mixed",
            "not_for_me",
            "not_for_me",
            null,
            null,
        ]);
        expect(read.changed.map((note) => [note.kind, note.rows.length])).toEqual([
            ["scoresConverted", 9],
            ["scoreDropped", 1],
        ]);
    });

    it("reads hours in each way of writing them, with one decimal", async () => {
        const read = await values(
            "hours",
            ...["48.5", "48,5", "102h", "12h 30m", "12:30", "102:30:00", "45 min", "1 hour", "99999.9"],
        );
        expect(read.rows.map((row) => row.hours)).toEqual([48.5, 48.5, 102, 12.5, 12.5, 102.5, 0.8, 1, 99999.9]);
        const refused = ["100000", "-3", "a while", "1,234", "12:75", "0.01", "3 days"];
        const dropped = await values("hours", ...refused);
        expect(dropped.rows.every((row) => row.hours === null)).toBe(true);
        expect(dropped.changed).toEqual([{ kind: "hoursDropped", rows: [2, 3, 4, 5, 6, 7, 8], example: "100000" }]);
    });

    it("takes whole days from 1970 to tomorrow, as written", async () => {
        const read = await values(
            "finished",
            ...["1970-01-01", "2026-12-31", "2024-02-29T23:59:59Z", "2024/3/4 1:02 PM", "1.2.99"],
        );
        expect(read.rows.map((row) => row.finishedOn)).toEqual([
            "1970-01-01",
            "2026-12-31",
            "2024-02-29",
            "2024-03-04",
            "1999-02-01",
        ]);
        const refused = ["1969-12-31", "2027-01-01", "2023-02-29", "2024-03", "March 4, 2024", "2024-13-01", "x"];
        const dropped = await values("finished", ...refused);
        expect(dropped.rows.every((row) => row.finishedOn === null)).toBe(true);
        expect(dropped.changed[0]?.rows).toHaveLength(refused.length);
    });

    it("keeps a game number from 1 to what an Int holds", async () => {
        const file = await open(
            csv("igdb id,title,status", "2147483647,A,done", "2147483648,B,done", "0,,done", "1.5,C,done"),
        );
        const read = await file.rows();
        expect(read.rows.map((row) => row.gameId)).toEqual([2147483647, null, null]);
        expect(read.leftOut).toEqual([{ row: 4, title: null, reason: "noTitle" }]);
        expect(read.changed).toEqual([{ kind: "gameIdDropped", rows: [3, 5], example: "2147483648" }]);
    });

    it("cuts a title at 200 and never through a character", async () => {
        const read = await (await open(csv("title,status", `${"t".repeat(199)}🎮tail,done`))).rows();
        expect(read.rows[0]?.title).toBe("t".repeat(199));
    });

    it("cleans a title to one line and keeps the lines of notes", async () => {
        const title = "A\u0007 \t\n B\ud800";
        const notes = " one\r\ntwo\rx\ty\u009f\udc00 ";
        const json = JSON.stringify([{ title, status: "done", notes }]);
        const read = await (await open(json, "games.json")).rows();
        expect(read.rows[0]).toMatchObject({ title: "A B", notes: "one\ntwo\nx\ty" });
    });

    it.each([
        ["Steam", "digital", ["steam"]],
        ["Steam, Game Pass", "digital", ["steam"]],
        ["GOG|Epic;Steam / gog", "digital", ["gog", "epic", "steam"]],
        ["Game Pass, EA Play", "subscription", ["game_pass", "ea_play"]],
        ["PS Plus, Disc", "physical", []],
        ["Cartridge", "physical", []],
        ["borrowed", "borrowed", []],
        ["Humble", null, []],
    ])("reads the copy of %s", async (cell, kind, places) => {
        const read = await values("store", cell);
        expect(read.rows[0]).toMatchObject({ ownedKind: kind, ownedPlaces: places });
    });

    it("lists a store that gives way to a better copy named in the same cell", async () => {
        const file = await open(
            csv(
                "title,status,store",
                'A,done,"Disc, Humble"',
                'B,done,"Borrowed, Disc"',
                'C,done,"PS Plus, GOG, Borrowed"',
                'D,done,"Steam, GOG"',
                'E,done,"Steam, Disc"',
            ),
        );
        const read = await file.rows();
        expect(read.changed.filter((note) => note.kind === "storeDropped")).toEqual([
            { kind: "storeDropped", rows: [3, 4, 6], example: "Borrowed" },
        ]);
        // The player keeping no copy for a store is an answer, not something lost.
        const kept = await file.rows({ stores: [["Disc", "none"]] });
        expect(kept.changed.find((note) => note.kind === "storeDropped")?.rows).toEqual([4]);
    });

    it("takes what the player says a store is, the empty one too", async () => {
        const file = await open(csv("title,status,store", "A,done,Humble", "B,done,", "C,done,Steam"));
        expect(file.opened.understanding.stores).toEqual([
            { name: "Humble", rows: 1 },
            { name: "", rows: 1 },
            { name: "Steam", rows: 1 },
        ]);
        const read = await file.rows({
            stores: [
                ["Humble", "other"],
                ["", "physical"],
                ["Steam", "none"],
            ],
        });
        expect(read.rows.map((row) => [row.ownedKind, row.ownedPlaces])).toEqual([
            ["digital", ["other"]],
            ["physical", []],
            [null, []],
        ]);
        expect(read.changed).toEqual([]);
    });

    it("takes all achievements only from a column the player points to", async () => {
        const lines = ["yes", "TRUE", "100%", "Platinum", "mastered", "no", "12/40", ""];
        const file = await open(csv("title,status,achievements", ...lines.map((cell) => `A,done,${cell}`)));
        expect((await file.rows()).rows.some((row) => row.allAchievements)).toBe(false);
        const read = await file.rows({ uses: ["title", "status", "achievements"] });
        expect(read.rows.map((row) => row.allAchievements)).toEqual([
            true,
            true,
            true,
            true,
            true,
            false,
            false,
            false,
        ]);
    });

    it("says what the file holds", async () => {
        const file = await open(
            csv("title,status,platform,score,hours", "A,done,PC,10,5", "B,done,pc,7,30", "C,,Amiga,2,"),
        );
        expect(file.opened.understanding).toMatchObject({
            words: [
                { word: "done", rows: 2 },
                { word: "", rows: 1 },
            ],
            platforms: [
                { name: "PC", rows: 2, known: true },
                { name: "Amiga", rows: 1, known: false },
            ],
            verdicts: { love: 1, like: 1, mixed: 0, not_for_me: 1 },
            longestPlaytime: { text: "30", hours: 30 },
        });
    });
});

describe("nothing is lost silently", () => {
    it("has every value it does not take in a list, in a left-out row, or in an unused column", async () => {
        const lines = Array.from(
            { length: 40 },
            (_, at) =>
                `T${at},done,mark-r${at},mark-h${at},mark-d${at},mark-p${at},mark-s${at},mark-g${at},mark-u${at}`,
        );
        const file = await open(csv("title,status,score,hours,finished,platform,store,igdb id,extra", ...lines));
        const read = await file.rows();
        expect(read.rows.length).toBe(40);
        expect(read.changed.map((note) => [note.kind, note.rows.length])).toEqual([
            ["scoreDropped", 40],
            ["dateDropped", 40],
            ["hoursDropped", 40],
            ["gameIdDropped", 40],
            ["platformUnknown", 40],
            ["storeUnknown", 40],
        ]);
        expect(file.opened.choices.uses.at(-1)).toBe("unused");
    });
});

describe("a column named for hours and minutes", () => {
    it.each(["Hours:Minutes", "Hours & minutes"])("reads the cells of %s that say their unit", async (name) => {
        const file = await open(csv(`title,${name}`, "Doom,12:30", "Quake,3h 20m", "Hades,45", "Ico,600"));
        expect(file.opened.choices.uses).toEqual(["title", "hours"]);
        // Neither unit is what a plain number counts, so none is guessed and none is asked about.
        expect(file.opened.choices.unit).toBeNull();
        expect(kinds(file.opened.understanding.questions)).toEqual(["statusOfAll"]);
        const read = await file.rows({ unit: null });
        expect(read.rows.map((row) => row.hours)).toEqual([12.5, 3.3, null, null]);
        expect(read.changed).toEqual([{ kind: "hoursDropped", rows: [4, 5], example: "45" }]);
    });
});

describe("a store name with a slash", () => {
    it("is one name where the slash is of an empty marker that shares its part with a name", async () => {
        const file = await open(
            csv("title,store", "Doom,Steam N/A GOG", "Quake,Steam/N/A/GOG", 'Hades,"Steam, n/a"', "Ico,N/A"),
        );
        expect(file.opened.understanding.stores).toEqual([
            { name: "Steam", rows: 2 },
            { name: "Steam N/A GOG", rows: 1 },
            { name: "GOG", rows: 1 },
            { name: "", rows: 1 },
        ]);
    });
});

describe("a platform cell that names several platforms", () => {
    it("is listed as several, and a name that is unknown as unknown", async () => {
        const file = await open(csv("title,platform", 'Doom,"PS4, PC"', "Quake,Big One", 'Ico,"Big One, Small One"'));
        const { changed } = await file.rows();
        expect(changed).toEqual([
            { kind: "platformList", rows: [2, 4], example: "PS4, PC" },
            { kind: "platformUnknown", rows: [3], example: "Big One" },
        ]);
    });
});
