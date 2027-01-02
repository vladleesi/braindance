// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Playnite's export, as the add-on Library Exporter Advanced writes it, read as a known file. Every game here is made
// up. What one file gives is also a shared case; here are the rules one by one.

import { describe, expect, it } from "vitest";
import type { Choices, ImportedRow } from "../importFile/messages";
import { csvFile, PLAYNITE, playnite, playniteRow } from "../testing/knownFileFixtures";
import { answered, expectAnswer, readerDriver } from "../testing/readerDriver";

async function open(content: string) {
    const reader = readerDriver();
    const opened = expectAnswer(await reader.openFile(content, "playnite.csv"), "opened");
    return { reader, opened };
}

/** The rows under the reader's guesses, with every open question answered. */
async function read(content: string, more: Partial<Choices> = {}) {
    const { reader, opened } = await open(content);
    const choices = answered(opened.choices, more);
    const rows = expectAnswer(await reader.send({ type: "rows", choices, base: opened.n }), "rowsRead");
    return { reader, opened, choices, ...rows };
}

const noted = (changed: { kind: string; rows: number[]; example: string }[]) =>
    changed.map(({ kind, rows, example }) => [kind, rows, example]);
const of = <Key extends keyof ImportedRow>(rows: ImportedRow[], key: Key) => rows.map((row) => row[key]);

/** A file of those columns alone, with one game. A column the made-up game has nothing for holds its name. */
const withColumns = (names: string[]) => {
    const game = playniteRow("Lantern Deep");
    return csvFile(names, [Object.fromEntries(names.map((name) => [name, game[name] ?? name]))]);
};

describe("which file is Playnite's", () => {
    it.each([
        ["Completion Status", ["Name", "Platforms", "Sources", "Completion Status"]],
        ["Time Played", ["Time Played", "Sources", "Name", "Platforms"]],
        ["Installed", ["Platforms", "Installed", "Name", "Sources"]],
    ])("is one with Name, Platforms, Sources and %s, in any order", async (_, names) => {
        const { opened } = await open(withColumns(names));
        expect(opened.summary.from).toEqual({ source: "playnite", used: true });
    });

    it.each([
        ["without Name", ["Platforms", "Sources", "Completion Status"]],
        ["without Platforms", ["Name", "Sources", "Completion Status"]],
        ["without Sources", ["Name", "Platforms", "Completion Status"]],
        ["with none of the three others", ["Name", "Platforms", "Sources", "Developers"]],
        ["with Name twice", ["Name", "Name", "Platforms", "Sources", "Installed"]],
        ["with one of the others twice", ["Name", "Platforms", "Sources", "Installed", "Installed"]],
        ["with User Score twice", ["Name", "Platforms", "Sources", "Installed", "User Score", "User Score"]],
        ["in another language", ["Nombre", "Plataformas", "Fuentes", "Estado de finalización"]],
    ])("is not one %s", async (_, names) => {
        const { opened } = await open(withColumns(names));
        expect(opened.summary.from).toBeUndefined();
    });

    it("can be read as another app's, and as Playnite's again", async () => {
        const { reader, opened } = await open(playnite(playniteRow("Lantern Deep", { "Time Played": "7200" })));
        const other = expectAnswer(await reader.send({ type: "reread", asKnown: false }), "opened");
        expect(other.summary.from).toEqual({ source: "playnite", used: false });
        expect(other.summary.columns.map(({ name }) => name)).toEqual(PLAYNITE);
        const again = expectAnswer(await reader.send({ type: "reread", asKnown: true }), "opened");
        expect(again.summary).toEqual(opened.summary);
    });

    it("shows no column for what the export leaves out", async () => {
        const { opened } = await open(withColumns(["Name", "Platforms", "Sources", "Installed"]));
        const names = opened.summary.columns.map(({ name }) => name);
        expect(names).toEqual(["Status", "Platform", "Name", "Sources", "Installed"]);
        expect(opened.choices.uses).not.toContain("hours");
        expect(opened.choices.uses).not.toContain("rating");
        expect(opened.understanding.questions.map(({ kind }) => kind)).toEqual(["statusOfAll"]);
    });
});

describe("Playnite's playtime", () => {
    it("counts seconds, and asks nothing about the unit", async () => {
        const times = ["7200", "5400", "1540800", "0", ""];
        const content = playnite(...times.map((time, at) => playniteRow(`Game ${at}`, { "Time Played": time })));
        const { opened, rows, changed } = await read(content);
        expect(opened.understanding.questions.filter(({ kind }) => kind === "unit")).toEqual([]);
        expect(of(rows, "hours")).toEqual([2, 1.5, 428, null, null]);
        expect(changed).toEqual([]);
    });

    it.each(["1.5", "2h", "1,000", "-3"])("lists %s, which is no whole number of seconds", async (time) => {
        const { rows, changed } = await read(playnite(playniteRow("Lantern Deep", { "Time Played": time })));
        expect(of(rows, "hours")).toEqual([null]);
        expect(noted(changed)).toEqual([["hoursDropped", [2], time]]);
    });
});

describe("Playnite's statuses", () => {
    const file = (...statuses: string[]) =>
        playnite(...statuses.map((status, at) => playniteRow(`Game ${at}`, { "Completion Status": status })));

    it("takes its own as they stand", async () => {
        const content = file("Not Played", "Plan to Play", "Playing", "Beaten", "Completed", "On Hold", "Abandoned");
        const { opened, rows } = await read(content);
        expect(opened.understanding.questions).toEqual([]);
        expect(of(rows, "status")).toEqual([
            "backlog",
            "backlog",
            "playing",
            "completed",
            "completed",
            "paused",
            "dropped",
        ]);
    });

    it("asks once where the played games go", async () => {
        const { opened, rows } = await read(file("Played", "Played"), { played: "dropped" });
        expect(opened.understanding.questions).toMatchObject([{ kind: "played", word: "Played", rows: 2 }]);
        expect(of(rows, "status")).toEqual(["dropped", "dropped"]);
    });

    // A word that other files give a meaning is still the player's own in Playnite.
    it.each(["Replay someday", "Finished", "Wishlist"])("asks about “%s”, which the player made up", async (status) => {
        const { opened } = await open(file(status));
        expect(opened.understanding.questions).toMatchObject([{ kind: "word", word: status, answered: false }]);
    });

    it("takes an empty one for no status", async () => {
        const { opened, rows } = await read(file("", "Completed"));
        expect(opened.understanding.questions).toEqual([]);
        expect(of(rows, "status")).toEqual(["backlog", "completed"]);
        expect(of(rows, "statusFromFile")).toEqual([false, true]);
    });
});

describe("Playnite's sources", () => {
    it("are the stores", async () => {
        const sources = ["Steam", "Epic", "GOG", "Xbox", "Ubisoft Connect", "EA app", "Battle.net", "PlayStation"];
        const content = playnite(...sources.map((source, at) => playniteRow(`Game ${at}`, { Sources: source })));
        const { rows, changed } = await read(content);
        expect(rows.map((row) => [row.ownedKind, ...row.ownedPlaces])).toEqual(
            ["steam", "epic", "gog", "microsoft", "other", "other", "other", "playstation"].map((place) => [
                "digital",
                place,
            ]),
        );
        expect(changed).toEqual([]);
    });

    it("are listed where nobody knows them", async () => {
        const { rows, changed } = await read(playnite(playniteRow("Lantern Deep", { Sources: "Humble" })));
        expect(of(rows, "ownedKind")).toEqual([null]);
        expect(noted(changed)).toEqual([["storeUnknown", [2], "Humble"]]);
    });
});

describe("Playnite's platforms", () => {
    const on = (platforms: string, source = "Steam") =>
        playnite(playniteRow("Lantern Deep", { Platforms: platforms, Sources: source }));

    it.each([
        ["PC (Windows)", 6],
        ["PC (Linux)", 3],
        ["PC (DOS)", 13],
        ["Macintosh", 14],
        ["Microsoft Xbox", 11],
        ["Sony PlayStation", 7],
        ["Sony PlayStation 4", 48],
        ["Microsoft Xbox Series", 169],
        ["Nintendo SNES", 19],
    ])("takes %s", async (platform, id) => {
        const { rows, changed } = await read(on(platform));
        expect(of(rows, "platformId")).toEqual([id]);
        expect(changed).toEqual([]);
    });

    it.each(["Steam", "GOG", "Epic", "Ubisoft Connect", "EA app", "Battle.net"])(
        "takes PC of several for %s, which sells for PC only, and lists the others",
        async (source) => {
            const { rows, changed } = await read(on("Macintosh, PC (Windows), PC (Linux)", source));
            expect(of(rows, "platformId")).toEqual([6]);
            expect(noted(changed)).toEqual([["platformDropped", [2], "Macintosh"]]);
        },
    );

    it.each([
        ["a store that sells for consoles too", "Microsoft Xbox Series, PC (Windows)", "Xbox"],
        ["no store", "Microsoft Xbox Series, PC (Windows)", ""],
        ["no PC among them", "Macintosh, PC (Linux)", "Steam"],
    ])("guesses none of several with %s", async (_, platforms, source) => {
        const { rows, changed } = await read(on(platforms, source));
        expect(of(rows, "platformId")).toEqual([null]);
        expect(noted(changed)).toContainEqual(["platformList", [2], platforms]);
    });

    it("lists a platform nobody knows", async () => {
        const { rows, changed } = await read(on("Atari 2600"));
        expect(of(rows, "platformId")).toEqual([null]);
        expect(noted(changed)).toEqual([["platformUnknown", [2], "Atari 2600"]]);
    });
});

// Kotlin makes one game of the rows of one title: it adds their hours, takes every store, and keeps the platform of the
// last row that has one, so the reader leaves only the platform to be kept.
describe("the rows of one title", () => {
    const game = (more: Record<string, string>) => playniteRow("Lantern Deep", more);

    it("keep the status that says more", async () => {
        const content = playnite(
            game({ "Completion Status": "Beaten" }),
            playniteRow("LANTERN DEEP", { Sources: "GOG" }),
        );
        const { opened, rows, changed } = await read(content);
        expect(opened.understanding.questions).toEqual([]);
        expect(of(rows, "status")).toEqual(["completed", "completed"]);
        expect(noted(changed)).toEqual([["statusPicked", [3], "Not Played"]]);
    });

    it("keep a made-up status only where no other says something", async () => {
        const content = playnite(
            game({ "Completion Status": "Someday" }),
            game({ "Completion Status": "Abandoned", Sources: "GOG" }),
        );
        const { opened, rows, changed } = await read(content);
        expect(opened.understanding.questions).toEqual([]);
        expect(of(rows, "status")).toEqual(["dropped", "dropped"]);
        expect(noted(changed)).toEqual([["statusPicked", [2], "Someday"]]);
    });

    it.each(["Not Played", "Plan to Play"])("keep a made-up status beside %s, and ask what it is", async (unplayed) => {
        const content = playnite(
            game({ "Completion Status": "Endless", "Time Played": "720000" }),
            game({ "Completion Status": unplayed, Sources: "Epic" }),
        );
        const { opened, rows, changed } = await read(content, { words: [["Endless", "playing"]] });
        expect(opened.understanding.questions).toMatchObject([{ kind: "word", word: "Endless", rows: 1 }]);
        expect(of(rows, "status")).toEqual(["playing", "playing"]);
        expect(noted(changed)).toEqual([["statusPicked", [3], unplayed]]);
    });

    it("ask about a game played under no status, whatever a copy not played says", async () => {
        const content = playnite(
            game({ "Completion Status": "", "Time Played": "7200" }),
            game({ "Completion Status": "Not Played", Sources: "Epic" }),
            // Without a status anywhere in the file, the one question for all games is asked instead.
            playniteRow("Orchard Run", { "Completion Status": "Beaten" }),
        );
        const { opened, rows, changed } = await read(content, { played: "dropped" });
        expect(opened.understanding.questions).toMatchObject([{ kind: "played", rows: 1 }]);
        expect(of(rows, "status")).toEqual(["dropped", "dropped", "completed"]);
        expect(noted(changed)).toEqual([["statusPicked", [3], "Not Played"]]);
    });

    it("stay not played where the row without a status was not played either", async () => {
        const content = playnite(
            game({ "Completion Status": "" }),
            game({ "Completion Status": "Not Played", Sources: "Epic", "Time Played": "60" }),
        );
        const { opened, rows } = await read(content);
        expect(opened.understanding.questions).toEqual([]);
        expect(of(rows, "status")).toEqual(["backlog", "backlog"]);
    });

    it("are asked about where one is played again", async () => {
        const content = playnite(
            game({ "Completion Status": "Playing" }),
            game({ "Completion Status": "Beaten", Sources: "GOG" }),
        );
        const { opened } = await open(content);
        expect(opened.understanding.questions).toMatchObject([{ kind: "word", word: "Playing and Beaten", rows: 1 }]);
    });

    // Kotlin drops a row that is like another, so the reader adds the hours up and gives them to one row.
    const pcOn = (store: string, seconds = "3600") => ({ Sources: store, "Time Played": seconds });
    const on = (platforms: string, store: string, seconds = "3600") => ({
        ...pcOn(store, seconds),
        Platforms: platforms,
    });
    const [ps4, ps5, pc] = ["Sony PlayStation 4", "Sony PlayStation 5", "PC (Windows)"];

    it.each([
        ["two stores", [pcOn("Steam"), pcOn("GOG", "7200")], [null, 3]],
        ["two launchers with equal hours", [pcOn("EA app"), pcOn("Ubisoft Connect")], [2, null]],
        ["two platforms of one store", [on(ps4, "PlayStation"), on(ps5, "PlayStation", "7200")], [null, 3]],
        ["two platforms without a store", [on(pc, ""), on(ps4, "", "7200")], [null, 3]],
        ["a copy without a store and one with", [pcOn(""), pcOn("Steam")], [2, null]],
        [
            "three copies of two",
            [on(ps4, "PlayStation"), on(ps5, "PlayStation"), on(ps4, "PlayStation")],
            [2, null, null],
        ],
    ])("add the playtime of %s", async (_, copies, hours) => {
        const { rows } = await read(playnite(...copies.map(game)));
        expect(of(rows, "hours")).toEqual(hours);
    });

    it.each([
        ["one store and platform", [on(pc, "Steam"), on(pc, "Steam", "7200")], [null, 2]],
        ["one store by two names", [pcOn("GOG"), pcOn("GOG.com", "7200")], [null, 2]],
        ["no store on one platform", [on(pc, ""), on(pc, "", "7200")], [null, 2]],
        ["an unknown platform", [on("Atari 2600", "Steam"), on(pc, "Steam", "7200")], [null, 2]],
        ["no platform", [on(pc, "Steam", "7200"), on("", "Steam")], [2, null]],
        // The copy with no platform is one of the two others, and only one of them.
        ["a platform or none", [on("", "Steam", "10800"), on(ps4, "Steam"), on(ps5, "Steam", "7200")], [4, null, null]],
    ])("keep the longer playtime of one copy, by %s", async (_, copies, hours) => {
        const { rows, changed } = await read(playnite(...copies.map(game)));
        expect(of(rows, "hours")).toEqual(hours);
        expect(changed.map(({ kind }) => kind)).toContain("hoursRepeated");
    });

    it("join a note that two copies share once", async () => {
        const content = playnite(
            game({ Notes: "Lovely" }),
            game({ Notes: "Lovely ", Sources: "GOG" }),
            game({ Notes: "Again", Sources: "Epic" }),
        );
        const { rows } = await read(content);
        expect(of(rows, "notes")).toEqual(["Lovely", null, "Again"]);
    });

    it("keep the longer playtime of two in one store, and list the other", async () => {
        const content = playnite(
            game({ "Time Played": "3600", Notes: "Lovely" }),
            game({ "Time Played": "7200", Notes: "Lovely" }),
            game({ "Time Played": "1800", Notes: "Again", Sources: "steam" }),
        );
        const { rows, changed } = await read(content);
        expect(of(rows, "hours")).toEqual([null, 2, null]);
        // The same note once: the rows are no longer alike, so Kotlin would join it twice.
        expect(of(rows, "notes")).toEqual(["Lovely", null, "Again"]);
        expect(noted(changed)).toEqual([["hoursRepeated", [2, 4], "1:00:00"]]);
    });

    const onPs4 = { Platforms: "Sony PlayStation 4", Sources: "PlayStation" };
    const onPc = { Platforms: "PC (Windows)", Sources: "Steam" };

    it.each([
        [
            "the row played longest, whatever the others\u2019 statuses say",
            [
                { ...onPs4, "Time Played": "7200" },
                { ...onPc, "Completion Status": "Beaten" },
            ],
            [48, null],
            [[3], "PC (Windows)"],
        ],
        [
            "the row played longest where it is the last",
            [
                { ...onPc, "Time Played": "60" },
                { ...onPs4, "Time Played": "7200" },
            ],
            [null, 48],
            [[2], "PC (Windows)"],
        ],
        [
            "the row whose status says more where none was played",
            [onPc, { ...onPs4, "Completion Status": "Beaten" }],
            [null, 48],
            [[2], "PC (Windows)"],
        ],
        [
            "the row whose status says more of two played as long",
            [
                { ...onPc, "Time Played": "60" },
                { ...onPs4, "Time Played": "60", "Completion Status": "Playing" },
            ],
            [null, 48],
            [[2], "PC (Windows)"],
        ],
        ["the first row where nothing tells them apart", [onPc, onPs4], [6, null], [[3], "Sony PlayStation 4"]],
    ])("keep the platform of %s, and list another", async (_, rowsOfGame, platforms, [listed, example]) => {
        const { rows, changed } = await read(playnite(...rowsOfGame.map(game)));
        expect(of(rows, "platformId")).toEqual(platforms);
        expect(noted(changed)).toContainEqual(["platformDropped", listed, example]);
    });

    const xbox = { Platforms: "Microsoft Xbox Series, PC (Windows)", Sources: "Xbox" };
    const linux = { Platforms: "PC (Linux)", Sources: "Steam" };

    it("keep no platform where the other rows name none of the longest played row's list, and list both", async () => {
        const { rows, changed } = await read(playnite(game({ ...xbox, "Time Played": "7200" }), game(linux)));
        expect(of(rows, "platformId")).toEqual([null, null]);
        expect(noted(changed)).toContainEqual(["platformDropped", [3], "Linux"]);
        expect(changed).toContainEqual(expect.objectContaining({ kind: "platformList", example: xbox.Platforms }));
    });

    it("keep no platform where the row played longest names one that is unknown", async () => {
        const content = playnite(game({ Platforms: "Atari 2600", "Time Played": "7200" }), game(onPs4), game(onPc));
        const { rows, changed } = await read(content);
        expect(of(rows, "platformId")).toEqual([null, null, null]);
        expect(noted(changed)).toContainEqual(["platformDropped", [3, 4], "Sony PlayStation 4"]);
        expect(noted(changed)).toContainEqual(["platformUnknown", [2], "Atari 2600"]);
    });

    const oneOf = (platforms: string, seconds = "0") => ({ ...xbox, Platforms: platforms, "Time Played": seconds });
    const played = { ...xbox, "Time Played": "7200" };
    const names = ({ changed }: Awaited<ReturnType<typeof read>>) =>
        changed.filter(({ kind }) => kind.startsWith("platform"));

    it.each([
        ["not played", [played, oneOf("PC (Windows)")], [null, 6]],
        ["played less", [oneOf("PC (Windows)", "3600"), played], [6, null]],
        ["on two rows", [played, oneOf("PC (Windows)"), oneOf("PC (Windows)")], [null, 6, 6]],
        ["beside a row that names none", [played, oneOf(""), oneOf("PC (Windows)")], [null, null, 6]],
        ["by the name Playnite gives Linux", [oneOf("Macintosh, PC (Linux)", "7200"), oneOf("PC (Linux)")], [null, 3]],
    ])("take the one platform of a list that another row names, %s, and list no list", async (_, copies, ids) => {
        const result = await read(playnite(...copies.map(game)));
        expect(of(result.rows, "platformId")).toEqual(ids);
        expect(names(result)).toEqual([]);
    });

    it.each([
        ["two of the list", ["PC (Windows)", "Microsoft Xbox Series"]],
        ["one that is not in it", ["Sony PlayStation 4"]],
        ["one of it and one unknown", ["PC (Windows)", "Atari 2600"]],
    ])("keep no platform of a list where the other rows name %s", async (_, others) => {
        const copies = [played, ...others.map((name) => oneOf(name))];
        const result = await read(playnite(...copies.map(game)));
        expect(of(result.rows, "platformId")).toEqual(copies.map(() => null));
        expect(names(result).map(({ kind }) => kind)).toContain("platformList");
    });

    it.each([
        ["holds it", "Microsoft Xbox Series, PC (Windows)", "PC (Windows)", 6, []],
        ["does not hold it", "Microsoft Xbox Series, PC (Windows)", "Sony PlayStation 4", 48, ["platformList"]],
    ])(
        "give the one platform named, before a list that says more of the status and %s, where nobody played",
        async (_, list, one, id, listed) => {
            const content = playnite(
                game({ ...oneOf(list), "Completion Status": "Beaten" }),
                game({ ...oneOf("Atari 2600"), "Completion Status": "Beaten" }),
                game(oneOf(one)),
            );
            const result = await read(content);
            expect(of(result.rows, "platformId")).toEqual([null, null, id]);
            expect(names(result).map(({ kind }) => kind)).toEqual([...listed, "platformUnknown"]);
        },
    );

    it("list no list that holds the platform of the row played longest", async () => {
        const result = await read(playnite(game(oneOf("PC (Windows)", "7200")), game(oneOf(xbox.Platforms))));
        expect(of(result.rows, "platformId")).toEqual([6, null]);
        expect(names(result)).toEqual([]);
    });

    it("keep the platform of a row that names one where nobody played and the first names none", async () => {
        const { rows } = await read(playnite(game({ Platforms: "" }), game(onPs4)));
        expect(of(rows, "platformId")).toEqual([null, 48]);
    });

    it("are not joined with another title's", async () => {
        const content = playnite(
            game({ "Time Played": "3600" }),
            playniteRow("Orchard Run", { "Time Played": "7200", "Completion Status": "Beaten" }),
        );
        const { rows, changed } = await read(content);
        expect(of(rows, "hours")).toEqual([1, 2]);
        expect(of(rows, "status")).toEqual(["backlog", "completed"]);
        expect(changed).toEqual([]);
    });
});

describe("the rest of a Playnite row", () => {
    it("takes the score out of 100 and the notes, and no day from Last Played or Added", async () => {
        const content = playnite(
            playniteRow("Lantern Deep", {
                "User Score": "90",
                Notes: "Played on the train",
                "Last Played": "2026-03-04",
                Added: "2026-01-02",
                Developers: "Made Up Studio",
            }),
        );
        const { opened, rows } = await read(content);
        expect(of(rows, "rating")).toEqual(["love"]);
        expect(of(rows, "notes")).toEqual(["Played on the train"]);
        expect([rows[0]?.startedOn, rows[0]?.finishedOn]).toEqual([null, null]);
        const unused = opened.summary.columns.flatMap(({ name }, at) =>
            opened.choices.uses[at] === "unused" ? [name] : [],
        );
        expect(unused).toEqual(["Developers", "Publishers", "Installed", "Last Played", "Added"]);
    });
});
