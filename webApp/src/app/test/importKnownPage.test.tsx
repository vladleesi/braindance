// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The import page with the file of a tracker the reader knows. Every game here is made up.

import { act, fireEvent, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { afterPaint } from "../components/import/afterPaint";
import { fileStrings } from "../components/import/fileStrings";
import { importStrings as words } from "../components/import/importStrings";
import { listDraft } from "../components/import/listDraft";
import type { ImportedRow } from "../importFile/messages";
import type * as Session from "../importFile/readerSession";
import { fakeApp, game } from "../testing/fakes";
import { importView, listedRow } from "../testing/importFakes";
import {
    csvFile,
    GROUVEE,
    grouveeJson,
    grouveeRow,
    hltb,
    hltbRow,
    playnite,
    playniteRow,
    shelves,
} from "../testing/knownFileFixtures";
import { renderApp } from "../testing/render";

/** The answers of the reader that are held back, to press things before they come. */
const held = vi.hoisted(() => ({ on: false, answers: [] as (() => void)[] }));

vi.mock("../importFile/readerSession", async (original) => {
    const actual = await original<typeof Session>();
    const { inThreadWorker } = await import("../testing/inThreadReader");
    const worker = () => {
        const real = inThreadWorker(() => {});
        const add = real.addEventListener.bind(real) as (type: string, hear: (event: unknown) => void) => void;
        real.addEventListener = ((type: string, hear: (event: unknown) => void) =>
            add(type, (event) => {
                if (held.on) held.answers.push(() => hear(event));
                else hear(event);
            })) as typeof real.addEventListener;
        return real;
    };
    return { readerSession: () => actual.readerSession(worker) };
});

beforeEach(() => {
    held.on = false;
    held.answers = [];
});

async function open(changes: Parameters<typeof importView>[0]) {
    const fake = fakeApp();
    fake.gameImport.view.set(importView({ canMatch: true, ...changes }));
    const page = await renderApp("/library/import", fake);
    return { ...page, ...fake.gameImport };
}

type Page = Awaited<ReturnType<typeof open>>;

const button = (name: string | RegExp) => screen.getByRole("button", { name });
const main = () => document.querySelector("main")?.textContent ?? "";
const fileInput = () => document.querySelector<HTMLInputElement>('input[type="file"]') as HTMLInputElement;
const show = (page: Page, changes: Parameters<typeof importView>[0]) =>
    act(() => page.view.set(importView({ canMatch: true, ...changes })));
const settle = () => act(() => new Promise((done) => setTimeout(done, 20)));

async function release() {
    held.on = false;
    await act(async () => {
        for (const answer of held.answers.splice(0)) answer();
    });
    await settle();
}

async function choose(file: File) {
    fireEvent.change(fileInput(), { target: { files: [file] } });
    await settle();
}

async function ask(content: string, name = "games.csv") {
    const page = await open({ step: "File" });
    await choose(new File([content], name));
    show(page, { step: "Questions" });
    return page;
}

async function goOn() {
    await userEvent.click(button(words.continue));
    await settle();
    await act(afterPaint);
    await settle();
}

const sentRows = (page: Page) => (page.calls.takeRows.mock.calls.at(-1)?.[1] ?? []) as ImportedRow[];
const source = () => screen.getByRole("combobox", { name: fileStrings.read.from });
const openSource = () => userEvent.click(button(fileStrings.read.changeWhat(fileStrings.read.from)));

const file = hltb(hltbRow("Lantern", { Completed: "X", Platform: "PC" }), hltbRow("Orchard", { Backlog: "X" }));

describe("A file of a tracker the reader knows", () => {
    it("is named by its tracker, and comes in without a question", async () => {
        const page = await ask(file);
        expect(main()).toContain("From HowLongToBeat, 2 rows, ");
        expect(main()).toContain("HowLongToBeat. We know its columns.");
        await goOn();
        expect(sentRows(page).map((row) => row.status)).toEqual(["completed", "backlog"]);
    });

    it("can be read as another app's, and as its tracker's again", async () => {
        await ask(file);
        await openSource();
        expect(main()).toContain(fileStrings.read.startOver);
        await userEvent.selectOptions(source(), "other");
        await settle();
        expect(main()).toContain(fileStrings.read.otherApp);
        expect(main()).toContain(fileStrings.meta(2, 33, new File([file], "").size));
        expect(main()).toContain(fileStrings.ask.status.title(2));
        await userEvent.selectOptions(source(), "known");
        await settle();
        expect(main()).toContain("HowLongToBeat. We know its columns.");
        expect(main()).toContain("From HowLongToBeat, 2 rows, ");
    });

    it("starts the answers over when it is read another way", async () => {
        const page = await ask(hltb(hltbRow("Lantern", { Playing: "X", Completed: "X" })));
        await userEvent.click(screen.getByRole("radio", { name: /^Paused/ }));
        await settle();
        await openSource();
        await userEvent.selectOptions(source(), "other");
        await settle();
        await userEvent.selectOptions(source(), "known");
        await settle();
        const radios = screen.getAllByRole("radio") as HTMLInputElement[];
        expect(radios.filter((radio) => radio.checked)).toEqual([]);
        expect(listDraft(page.holder).choices?.words).toContainEqual(["Playing and Completed", null]);
    });

    it("takes no press and no answer while it is read again", async () => {
        const page = await ask(file);
        await openSource();
        held.on = true;
        await userEvent.selectOptions(source(), "other");
        expect(source()).toHaveProperty("disabled", true);
        // The frames a press waits for come only when the test says so, however fast the machine is.
        vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
        try {
            fireEvent.click(button(words.continue));
            await settle();
            await release();
            vi.advanceTimersToNextFrame();
            vi.advanceTimersToNextFrame();
            await settle();
        } finally {
            vi.useRealTimers();
        }
        expect(page.calls.takeRows).not.toHaveBeenCalled();
        expect(source()).toHaveProperty("disabled", false);
        expect(main()).toContain(fileStrings.read.otherApp);
        // The columns the choices are about are now the file's own.
        expect(listDraft(page.holder).choices?.uses).toHaveLength(33);
    });

    it("takes no rows of a press that came before the file was read again", async () => {
        const page = await ask(file);
        await openSource();
        vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
        try {
            // The rows are put together, and the page waits for its frames to take them.
            fireEvent.click(button(words.continue));
            await settle();
            held.on = true;
            fireEvent.change(source(), { target: { value: "other" } });
            vi.advanceTimersToNextFrame();
            vi.advanceTimersToNextFrame();
            await settle();
        } finally {
            vi.useRealTimers();
        }
        expect(page.calls.takeRows).not.toHaveBeenCalled();
        await release();
        expect(main()).toContain(fileStrings.read.otherApp);
    });

    it("keeps the file as it was when the page is left before the answer", async () => {
        const page = await ask(file);
        await openSource();
        held.on = true;
        await userEvent.selectOptions(source(), "other");
        const before = listDraft(page.holder).opened;
        show(page, { step: "File" });
        await release();
        expect(listDraft(page.holder).opened).toBe(before);
    });

    /** Asks for another reading, and leaves the page and returns before it has come. */
    async function leaveWhileReadAgain(page: Page, value: "known" | "other") {
        held.on = true;
        await userEvent.selectOptions(source(), value);
        show(page, { step: "File" });
        await release();
        show(page, { step: "Questions" });
    }

    const replayed = hltb(hltbRow("Lantern", { Playing: "X", Completed: "X" }));

    it("applies no answer made for the reading before, when it comes back to the page", async () => {
        const page = await ask(replayed);
        await openSource();
        await leaveWhileReadAgain(page, "other");
        await userEvent.click(screen.getByRole("radio", { name: /^Paused/ }));
        await settle();
        const { choices, opened } = listDraft(page.holder);
        // The page now shows the reading the reader has, with the guesses for its columns.
        expect(opened?.summary.from).toEqual({ source: "hltb", used: false });
        expect(choices?.uses[0]).toBe("title");
        expect(main()).toContain(fileStrings.ask.status.title(1));
    });

    it("says nothing of a column nobody touched, when it comes back to the page", async () => {
        const page = await ask(replayed);
        await openSource();
        await leaveWhileReadAgain(page, "other");
        await userEvent.click(screen.getByRole("radio", { name: /^Paused/ }));
        await settle();
        expect(main()).not.toContain("can’t be used as");
    });

    it("takes no rows of choices for the reading before, when it comes back to the page", async () => {
        const page = await ask(file);
        await openSource();
        await userEvent.selectOptions(source(), "other");
        await settle();
        await userEvent.click(screen.getByRole("radio", { name: /^Backlog/ }));
        await settle();
        await leaveWhileReadAgain(page, "known");
        await goOn();
        expect(page.calls.takeRows).not.toHaveBeenCalled();
        expect(main()).toContain("HowLongToBeat. We know its columns.");
    });

    it("drops the answer for a file that another took the place of", async () => {
        const page = await ask(file);
        await openSource();
        held.on = true;
        await userEvent.selectOptions(source(), "other");
        await settle();
        // The answer has come and is held, until after the second file is read.
        expect(held.answers).toHaveLength(1);
        held.on = false;
        show(page, { step: "File" });
        await choose(new File(["title\nHarbor"], "second.csv"));
        await release();
        expect(listDraft(page.holder).opened?.summary.columns.map((column) => column.name)).toEqual(["title"]);
    });

    it("offers only hours or none for the playtime a tracker wrote, which no other unit would change", async () => {
        await ask(hltb(hltbRow("Lantern", { Completed: "X", "Main Story": "10:00:00", "Speed Any%": "5" })));
        const change = (title: string) => userEvent.click(button(fileStrings.read.changeWhat(title)));
        const { hours, minutes, seconds } = fileStrings.read.units;
        const offered = () => {
            const counts = screen.getByRole<HTMLSelectElement>("combobox", { name: fileStrings.read.counts });
            return [...counts.options].map((option) => option.textContent);
        };
        await change(fileStrings.read.playtime);
        expect(offered()).toEqual([hours, fileStrings.ask.unsure]);

        // A column of the file's own may hold bare numbers, so it is asked what they count.
        await change(fileStrings.read.columns);
        await userEvent.selectOptions(screen.getByRole("combobox", { name: "Speed Any%" }), "hours");
        await settle();
        await change(fileStrings.read.playtime);
        expect(offered()).toEqual([hours, minutes, seconds, fileStrings.ask.unsure]);
    });

    it("offers every unit for a column of the file\u2019s own that is named like the one it wrote", async () => {
        const row = grouveeRow(1, "Lantern", { shelves: shelves("Backlog"), Playtime: "90" });
        await ask(csvFile([...GROUVEE, "Playtime"], [row]));
        const change = (title: string) => userEvent.click(button(fileStrings.read.changeWhat(title)));
        const { hours, minutes, seconds } = fileStrings.read.units;

        await change(fileStrings.read.columns);
        // The column the reader wrote comes first, and the file's own last.
        const own = screen.getAllByRole("combobox", { name: "Playtime" }).at(-1) as HTMLElement;
        await userEvent.selectOptions(own, "hours");
        await settle();
        await change(fileStrings.read.playtime);
        const counts = screen.getByRole<HTMLSelectElement>("combobox", { name: fileStrings.read.counts });
        expect([...counts.options].map((option) => option.textContent)).toEqual([
            hours,
            minutes,
            seconds,
            fileStrings.ask.unsure,
        ]);
    });

    it("says of a list without a status that Braindance has none like it", async () => {
        await ask(hltb(hltbRow("Lantern", { Replay: "X" })));
        expect(main()).toContain(fileStrings.ask.word.noStatus);
        expect(main()).not.toContain(fileStrings.ask.word.unknown);
    });

    it("says what it did not keep, in the review", async () => {
        const dates = JSON.stringify([{ date_started: "2025-01-01" }, { date_started: "2025-02-01" }]);
        const page = await ask(
            grouveeJson([grouveeRow(1, "Lantern", { shelves: shelves("Backlog", "Playing", "Collection"), dates })]),
            "export.json",
        );
        await goOn();
        show(page, { step: "Review", rows: [listedRow(game(1, "Lantern", null, "2020"))] });
        expect(main()).toContain("A game has one status, so a second one isn’t kept, such as “Backlog” (row 1).");
        expect(main()).toContain("Shelves and lists that aren’t a status aren’t kept, such as “Collection” (row 1).");
        expect(main()).toContain(
            "Some games were played more than once. They keep the first start, the last finish and all the hours, " +
                "where those can be taken (row 1).",
        );
        expect(main()).not.toContain("sentinel");
    });
});

describe("A ZIP file", () => {
    const zipped = "PK\u0003\u0004made-up";

    it("is said to be one, with what to choose from it", async () => {
        await open({ step: "File" });
        await choose(new File([zipped], "export.zip", { type: "application/zip" }));
        expect(main()).toContain("This is a ZIP file");
        expect(main()).toContain(
            "Open “export.zip” and choose the CSV file inside. From Grouvee that is “collection.csv”.",
        );
    });

    it("can be chosen, which a spreadsheet still cannot", async () => {
        await open({ step: "File" });
        expect(fileInput().accept.split(",")).toContain(".zip");
        await choose(new File([zipped], "games.xlsx"));
        expect(main()).toContain(fileStrings.problems.spreadsheet("games.xlsx").title);
    });

    it("is explained beside Backloggd's way to a file", async () => {
        await open({ step: "File" });
        expect(main()).toContain(fileStrings.where);
        expect(main()).toContain(fileStrings.backloggd.body);
        expect(main()).toContain("We didn’t make it.");
    });
});

describe("Playnite's file", () => {
    const launchers = playnite(
        playniteRow("Lantern", { Sources: "Ubisoft Connect", "Time Played": "7200" }),
        playniteRow("Lantern", { Sources: "Ubisoft Connect", "Time Played": "3600" }),
        playniteRow("Orchard", { Sources: "EA app", Platforms: "Macintosh, PC (Windows)" }),
    );

    it("is explained, with the two fields to turn on", async () => {
        await open({ step: "File" });
        expect(main()).toContain("Add “Library Exporter Advanced” to Playnite. We didn’t make it.");
        expect(main()).toContain("turn on “Completion Status” and “Time Played”, which are off at first.");
        expect(main()).toContain("Then choose “Export all games”.");
        expect(main()).toContain(
            "Find “Open export window” in Playnite’s main menu, under Extensions, Library Exporter Advanced.",
        );
    });

    it("is named, and counts the names of one store of ours together", async () => {
        await ask(launchers);
        expect(main()).toContain("From Playnite, 3 rows, ");
        expect(main()).toContain("Playnite. We know its columns.");
        expect(main()).toContain("Another store 3");
    });

    it("says which playtime and platform are not kept", async () => {
        const page = await ask(launchers);
        await goOn();
        expect(sentRows(page).map((row) => row.hours)).toEqual([2, null, null]);
        show(page, { step: "Review" });
        expect(main()).toContain(
            "The same copy listed twice keeps its longer playtime. The other isn’t added, such as “1:00:00” (row 3).",
        );
        expect(main()).toContain(
            "A game keeps one platform at most, so some aren’t kept, such as “Macintosh” (row 4).",
        );
    });
});
