// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, fireEvent, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { afterPaint } from "../components/import/afterPaint";
import { rowsNotImported } from "../components/import/download";
import { fileStrings } from "../components/import/fileStrings";
import { importStrings as words } from "../components/import/importStrings";
import { listDraft } from "../components/import/listDraft";
import type { ImportedRow } from "../importFile/messages";
import type * as Session from "../importFile/readerSession";
import { type FakeApp, fakeApp, game } from "../testing/fakes";
import { importQuestion, importView, listedRow } from "../testing/importFakes";
import { renderApp } from "../testing/render";

/** How many workers of a reader were ended. */
const ended = vi.hoisted(() => vi.fn());

vi.mock("../importFile/readerSession", async (original) => {
    const actual = await original<typeof Session>();
    const { inThreadWorker } = await import("../testing/inThreadReader");
    return { readerSession: () => actual.readerSession(() => inThreadWorker(ended)) };
});

const zelda = game(1, "Zelda", null, "2017");

async function open(changes: Parameters<typeof importView>[0], fake: FakeApp = fakeApp()) {
    fake.gameImport.view.set(importView({ canMatch: true, ...changes }));
    const page = await renderApp("/library/import", fake);
    return { ...page, ...fake.gameImport };
}

type Page = Awaited<ReturnType<typeof open>>;

const button = (name: string | RegExp) => screen.getByRole("button", { name });
const main = () => document.querySelector("main")?.textContent ?? "";
const heading = () => screen.getByRole("heading", { level: 1 }).textContent;
const fileInput = () => document.querySelector<HTMLInputElement>('input[type="file"]') as HTMLInputElement;
const show = (page: Page, changes: Parameters<typeof importView>[0]) =>
    act(() => page.view.set(importView({ canMatch: true, ...changes })));

/** The reader answers in microtasks, after the file's bytes have been read. */
const settle = () => act(() => new Promise((done) => setTimeout(done, 20)));

async function choose(...files: File[]) {
    fireEvent.change(fileInput(), { target: { files } });
    await settle();
}

/** The questions page of a file with [content]. */
async function ask(content: string, name = "games.csv") {
    const page = await open({ step: "File" });
    await choose(new File([content], name));
    expect(page.calls.askAboutText).toHaveBeenCalled();
    show(page, { step: "Questions" });
    return page;
}

async function goOn() {
    await userEvent.click(button(words.continue));
    await settle();
    // What a press starts comes after the page has drawn that it was taken.
    await act(afterPaint);
    await settle();
}

const sentRows = (page: Page) => (page.calls.takeRows.mock.calls.at(-1)?.[1] ?? []) as ImportedRow[];

describe("Where a file comes in", () => {
    it("is offered only while the server can find its games", async () => {
        const page = await open({ step: "Platform", canMatch: false });
        expect(screen.queryByRole("button", { name: new RegExp(fileStrings.way) })).toBeNull();
        show(page, { step: "Platform" });
        await userEvent.click(button(new RegExp(fileStrings.way)));
        expect(page.calls.openSource).toHaveBeenCalledWith("File");
    });
});

describe("A file that is not taken", () => {
    const columns = Array.from({ length: 101 }, (_, at) => `c${at}`).join(",");
    const refused: [string, File[], string, RegExp][] = [
        ["two files", [new File(["a"], "a.csv"), new File(["b"], "b.csv")], "several", /2 files/],
        ["over 5 MB", [new File(["a".repeat(5 * 1024 * 1024 + 1)], "a.csv")], "big", /5 MB/],
        ["a zip by another name", [new File(["PK\u0003\u0004abc"], "a.csv")], "type", /a\.csv/],
        ["a web page", [new File(["<html></html>"], "a.csv")], "type", /a\.csv/],
        ["an empty file", [new File([""], "a.csv")], "empty", /a\.csv/],
        ["5,001 rows", [new File([`title\n${"a\n".repeat(5001)}`], "a.csv")], "rows", /5,001/],
        ["101 columns", [new File([`${columns}\n${columns}`], "a.csv")], "columns", /101/],
        ["a quote left open", [new File(['title\n"Zelda'], "a.csv")], "broken", /line 2/],
        ["a repeated key", [new File(['[{"title":"a","title":"b"}]'], "a.json")], "repeated", /same name twice/],
    ];

    it.each(refused)("says why it did not take %s, and ends the reader", async (_, files, __, said) => {
        ended.mockClear();
        const page = await open({ step: "File" });
        await choose(...files);
        expect(screen.getByRole("alert").textContent).toMatch(said);
        expect(page.calls.askAboutText).not.toHaveBeenCalled();
        // Several files are refused before any reader starts.
        expect(ended.mock.calls.length).toBe(files.length > 1 ? 0 : 1);
        expect(button(fileStrings.chooseAnother)).toBeTruthy();
        // The reason has the focus, so that it is read from its first line, and the button is the next thing.
        expect(document.activeElement).toBe(screen.getByRole("alert"));
        await userEvent.tab();
        expect(document.activeElement).toBe(button(fileStrings.chooseAnother));
    });

    it("lets the next file in after one that was refused", async () => {
        const page = await open({ step: "File" });
        await choose(new File([""], "a.csv"));
        await choose(new File(["title\nZelda"], "b.csv"));
        expect(screen.queryByRole("alert")).toBeNull();
        expect(page.calls.askAboutText).toHaveBeenCalledTimes(1);
    });

    it("shows its columns when none of them looks like titles", async () => {
        const page = await open({ step: "File" });
        await choose(new File(["a,b\nZelda,3\nHades,5"], "a.csv"));
        expect(page.calls.askAboutText).not.toHaveBeenCalled();
        await userEvent.click(button(fileStrings.showColumns));
        expect(page.calls.askAboutText).toHaveBeenCalledTimes(1);
    });
});

describe("The questions about a file", () => {
    it("are none when the file says everything", async () => {
        const page = await ask("title,status\nZelda,completed");
        expect(heading()).toBe(fileStrings.understood);
        expect(screen.queryByRole("radio")).toBeNull();
        await goOn();
        expect(sentRows(page)).toMatchObject([{ title: "Zelda", status: "completed" }]);
    });

    it("answer nothing for the player, and keep the answers for Back", async () => {
        const page = await ask("title,rating\nZelda,4\nHades,5");
        const radios = () => screen.getAllByRole<HTMLInputElement>("radio");
        expect(radios().filter((radio) => radio.checked)).toEqual([]);
        await userEvent.click(screen.getByRole("radio", { name: /Backlog/ }));
        show(page, { step: "File" });
        show(page, { step: "Questions" });
        expect(radios().filter((radio) => radio.checked).length).toBe(1);
    });

    it("name each missing answer apart from the others", async () => {
        const page = await ask("title,status\nZelda,100%\nHades,Played");
        await goOn();
        expect(page.calls.takeRows).not.toHaveBeenCalled();
        const alert = screen.getByRole("alert", { name: "" });
        const links = [...alert.querySelectorAll("button")].map((link) => link.textContent);
        expect(links).toHaveLength(2);
        expect(new Set(links).size).toBe(2);
        expect(links.join(" ")).toContain("100%");
        expect(links.join(" ")).toContain("Played");
    });
});

describe("A file none of whose titles is a game", () => {
    const content = "name,slug,status\nZelda,zzq,completed\nHades,qqz,completed";
    const lost = [importQuestion(2, "Zelda", "not_found"), importQuestion(3, "Hades", "not_found")];

    async function lookedUp(questions = lost) {
        const page = await ask(content);
        await goOn();
        show(page, { step: "Match", questions });
        return page;
    }

    it("says so, and asks for another column of titles", async () => {
        const page = await lookedUp();
        expect(heading()).toBe(fileStrings.nothing.title);
        expect(main()).toContain(fileStrings.nothing.body(2, true));
        await userEvent.click(button(fileStrings.nothing.column));
        await settle();
        expect(page.calls.back).toHaveBeenCalledTimes(1);
        show(page, { step: "Questions" });
        expect(heading()).toBe(fileStrings.ask.title.title);
        expect(screen.getAllByRole<HTMLInputElement>("radio").filter((radio) => radio.checked)).toEqual([]);
    });

    it("goes back to the page of the file for another one", async () => {
        const page = await lookedUp();
        await userEvent.click(button(fileStrings.nothing.file));
        // Back from Match shows the questions, and back from those the page of the file.
        expect(page.calls.back).toHaveBeenCalledTimes(2);
    });

    it("still lets each title be searched", async () => {
        await lookedUp();
        expect(button(words.match.searchFor("Zelda"))).toBeTruthy();
    });

    it("is not said once one title has a game, or a row got its game unasked", async () => {
        const chosen = [importQuestion(2, "Zelda", "not_found", { choice: zelda }), lost[1]];
        const page = await lookedUp(chosen as typeof lost);
        expect(heading()).not.toBe(fileStrings.nothing.title);
        show(page, { step: "Match", questions: [lost[1]] });
        expect(heading()).not.toBe(fileStrings.nothing.title);
    });
});

describe("The review of a file", () => {
    /** A row of a game in the library that the file says something about, as Kotlin tells it. */
    const owned = (held = zelda, bringsSomething = true) => listedRow(held, "Owned", { plays: 1, bringsSomething });

    async function review(content: string, rows = [owned()]) {
        const page = await ask(content);
        await goOn();
        show(page, { step: "Review", rows });
        return page;
    }

    const hades = game(2, "Hades", null, "2020");
    const kept = () => screen.queryAllByText(words.alreadyYours).length;

    it("offers to replace also what brings only a platform", async () => {
        const page = await ask("title,platform\nZelda,PC");
        await userEvent.click(screen.getByRole("radio", { name: /Backlog/ }));
        await settle();
        await goOn();
        expect(sentRows(page)).toMatchObject([{ platformId: 6, statusFromFile: false }]);
        show(page, { step: "Review", rows: [owned()] });
        expect(screen.getByRole("button", { name: words.change })).toBeTruthy();
    });

    it("offers no replacing when nothing it has would go to a game in the library", async () => {
        await review("title,status\nZelda,completed\nHades,completed", [
            owned(zelda, false),
            listedRow(hades, "LeftOut"),
        ]);
        expect(screen.queryByRole("button", { name: words.change })).toBeNull();
    });

    it("offers no replacing when the library could not be asked about every game", async () => {
        const page = await review("title,status\nZelda,completed");
        expect(screen.getByRole("button", { name: words.change })).toBeTruthy();
        show(page, { step: "Review", rows: [owned()], unchecked: true });
        expect(screen.queryByRole("button", { name: words.change })).toBeNull();
    });

    it("says who sees the games that are written over, beside those added", async () => {
        const wished = { ...listedRow(hades), status: "wishlist" };
        const shelves = { step: "Review", collectionAudience: "Everyone", wishlistAudience: "OnlyYou" } as const;
        const forCollection = words.forCollection(1, words.audience.Everyone ?? "");
        const page = await review("title,status\nZelda,completed\nHades,wishlist");
        show(page, { ...shelves, rows: [owned(), wished] });
        expect(screen.queryByText(forCollection)).toBeNull();

        show(page, { ...shelves, rows: [owned(), wished], replacing: true });
        expect(screen.getByText(forCollection)).toBeTruthy();
        expect(screen.getByText(words.forWishlist(1, words.audience.OnlyYou ?? ""))).toBeTruthy();

        // Also when nothing is added.
        show(page, { ...shelves, rows: [owned()], replacing: true });
        expect(screen.getByText(words.audience.Everyone ?? "")).toBeTruthy();
    });

    it("counts for Import only the games Kotlin will send", async () => {
        const page = await review("title\nZelda\nHades");
        show(page, { step: "Review", rows: [owned(zelda, false), listedRow(hades, "LeftOut")], replacing: true });

        expect(screen.queryByRole("button", { name: words.importCount(1) })).toBeNull();
        expect(screen.getByRole("link", { name: words.goToLibrary })).toBeTruthy();
        expect(heading()).toBe(words.nothingTitle);
    });

    it("says of each game in the library whether the file is written over it", async () => {
        const rows = [owned(zelda), owned(hades, false)];
        const page = await review("title,notes\nZelda,mine\nHades,", rows);
        expect(kept()).toBe(2);
        expect(heading()).toBe(words.allOwnedTitle);

        show(page, { step: "Review", rows, replacing: true });

        expect(kept()).toBe(1);
        expect(main()).toContain(fileStrings.review.replaced(1));
        // Something is saved, so nothing says that nothing changes.
        expect(heading()).toBe(words.ready(1));
        expect(main()).not.toContain(fileStrings.review.allOwnedLead);
        expect(button(words.importCount(1))).toBeTruthy();
    });

    it("has every game that is sent in its title, also beside one that is left out", async () => {
        const page = await review("title,notes\nZelda,mine\nHades,");
        show(page, { step: "Review", rows: [owned(), listedRow(hades, "LeftOut")], replacing: true });

        expect(heading()).toBe(words.ready(1));
        expect(button(words.importCount(1))).toBeTruthy();
    });

    it("says how long saving takes by every game that is sent", async () => {
        const many = Array.from({ length: 1001 }, (_, at) => owned(game(at + 10, `Game ${at}`, null, "2017")));
        const page = await review("title,notes\nZelda,mine");
        show(page, { step: "Review", rows: many, replacing: true });
        expect(main()).toContain(words.review.takes(1));
    });

    it("tells Kotlin which rows are of another file or list than the ones before", async () => {
        const page = await ask("title,status\nZelda,completed");
        const isNewInput = () => page.calls.takeRows.mock.calls.map((call) => call[2]);
        await goOn();
        // The same file again, after going back.
        show(page, { step: "Match" });
        show(page, { step: "Questions" });
        await goOn();
        expect(isNewInput()).toEqual([true, false]);

        show(page, { step: "File" });
        await choose(new File(["title,status\nZelda,completed"], "games.csv"));
        show(page, { step: "Questions" });
        await goOn();
        expect(isNewInput()).toEqual([true, false, true]);
    });

    it("offers to replace what is in the library, and says that an undo brings it back", async () => {
        const page = await review("title,status,notes,hours\nZelda,completed,mine,5");
        await userEvent.click(screen.getByRole("button", { name: words.change }));
        expect(screen.getByText(fileStrings.review.replaceUndo)).toBeTruthy();
        await userEvent.click(screen.getByRole("radio", { name: fileStrings.review.replace }));
        expect(page.calls.replaceExisting).toHaveBeenCalledWith(true);
    });

    it("says which columns it did not use", async () => {
        const page = await review("title,status,wobble\nZelda,completed,x");
        expect(main()).toContain(fileStrings.review.unused(["wobble"]));
        expect(listDraft(page.holder).source).toBe("file");
    });
});

/** What the page hands to the browser to keep, as text. */
async function saved(press: () => Promise<void>): Promise<string[]> {
    const kept: Blob[] = [];
    const { createObjectURL, revokeObjectURL } = URL;
    URL.createObjectURL = (blob) => {
        kept.push(blob as Blob);
        return "blob:kept";
    };
    URL.revokeObjectURL = () => {};
    const click = vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {});
    try {
        await press();
        await settle();
    } finally {
        URL.createObjectURL = createObjectURL;
        URL.revokeObjectURL = revokeObjectURL;
        click.mockRestore();
    }
    return Promise.all(
        kept.map(
            (blob) =>
                new Promise<string>((done) => {
                    const reader = new FileReader();
                    reader.onload = () => done(String(reader.result));
                    reader.readAsText(blob);
                }),
        ),
    );
}

describe("The rows that did not come in", () => {
    const content = "title,status\nZelda,completed\nHades,completed\nCeleste,completed\nZelda,completed";

    /** The result of an import of [content], and the download of what did not get in. */
    async function result(changes: Parameters<typeof importView>[0], fake: Partial<Page["calls"]> = {}) {
        const page = await ask(content);
        await goOn();
        Object.assign(page.holder, fake);
        show(page, { step: "Done", ...changes });
        return page;
    }

    const download = async (rows: number) =>
        (await saved(() => userEvent.click(button(fileStrings.download(rows)))))[0] ?? "";

    it("hold every row of a game that was never sent or was refused", async () => {
        // Rows 2 and 5 are Zelda, 3 is Hades, 4 is Celeste.
        const gameRows = vi.fn(() => [2, 1, 3, 2, 4, 3, 5, 1]);
        const page = await result(
            { failed: [{ game: game(2, "Hades", null, "2020"), code: "game_not_found" }] },
            { gameRows: gameRows as never, notSent: vi.fn(() => [1]) },
        );
        const text = await download(3);

        const rejected = fileStrings.reasons.rejected(words.failedReasons.game_not_found as string);
        const lines = text.split("\r\n").filter(Boolean).slice(1);
        expect(lines.map((line) => line.split(",")[0])).toEqual(["Zelda", "Hades", "Zelda"]);
        expect(lines[0]).toContain(fileStrings.reasons.notSent);
        expect(lines[1]).toContain(rejected);
        // However many games there are, the rows are asked for once each time they are put together.
        gameRows.mockClear();
        rowsNotImported(page.holder, page.holder.state.get(), listDraft(page.holder));
        expect(gameRows).toHaveBeenCalledTimes(1);
    });

    it("are not offered once picked games were imported in the file’s place", async () => {
        const picked = { ...listedRow(zelda), imported: null };
        const gameRows = vi.fn(() => [2, 1]);
        await result({ rows: [picked] }, { gameRows: gameRows as never, notSent: vi.fn(() => [1]) });

        expect(screen.queryByText(fileStrings.notInBody)).toBeNull();
    });

    it("can be taken away when the answers left every one out, before anything is imported", async () => {
        const page = await ask("title,status\nZelda,someday\nHades,someday");
        await userEvent.click(screen.getByRole("radio", { name: new RegExp(fileStrings.ask.leaveOut(2)) }));
        await settle();
        await goOn();
        expect(sentRows(page)).toEqual([]);
        Object.assign(page.holder, { gameRows: vi.fn(() => []), notSent: vi.fn(() => []) });
        show(page, { step: "Review", rows: [] });

        // The button says "these", so it stands under words that say which rows, whatever list is above.
        const section = button(fileStrings.download(2)).closest("section");
        expect(section?.textContent).toContain(fileStrings.notIn(2));
        const lines = (await download(2)).split("\r\n").filter(Boolean).slice(1);
        expect(lines.map((line) => line.split(",")[0])).toEqual(["Zelda", "Hades"]);
        for (const line of lines) expect(line).toContain(fileStrings.reasons.answer);
    });

    it("say when their file could not be made", async () => {
        const page = await result({}, { gameRows: vi.fn(() => [2, 1]) as never, notSent: vi.fn(() => [1]) });
        const draft = listDraft(page.holder);
        draft.reader = () => ({ leftOutFile: async () => ({ type: "problem" }) }) as never;

        await userEvent.click(button(fileStrings.download(1)));
        await settle();

        expect(screen.getByRole("alert").textContent).toContain(fileStrings.downloadFailed);
    });
});

describe("A change made while the page is busy", () => {
    const content = "title,status\nZelda,100%\nHades,completed";

    it("is not lost to a press of Continue that came before it", async () => {
        const page = await ask(content);
        const [first, second] = screen.getAllByRole<HTMLInputElement>("radio");
        await userEvent.click(first as HTMLInputElement);
        await settle();

        // The page stays busy until two frames are drawn. Here they come only when the test says so.
        vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
        try {
            fireEvent.click(button(words.continue));
            // The page shows that it is at work before the rows are put together.
            expect(page.calls.takeRows).not.toHaveBeenCalled();
            await settle();
            expect(button(words.continue).className).toContain("is-busy");
            fireEvent.click(second as HTMLInputElement);
            await settle();
            vi.advanceTimersToNextFrame();
            vi.advanceTimersToNextFrame();
            await settle();
            expect(button(words.continue).className).not.toContain("is-busy");
        } finally {
            vi.useRealTimers();
        }

        expect(page.calls.takeRows).not.toHaveBeenCalled();
        await goOn();
        expect(page.calls.takeRows).toHaveBeenCalledTimes(1);
    });

    it("keeps both of two answers given one right after the other", async () => {
        await ask("title,status,rating\nZelda,100%,4\nHades,Played,5");
        const sets = () => [...document.querySelectorAll("fieldset.bd-import-choices")];
        const radios = (at: number) => [...(sets()[at]?.querySelectorAll<HTMLInputElement>("input") ?? [])];

        fireEvent.click(radios(0)[0] as HTMLInputElement);
        fireEvent.click(radios(1)[0] as HTMLInputElement);
        await settle();

        expect(radios(0)[0]?.checked).toBe(true);
        expect(radios(1)[0]?.checked).toBe(true);
    });
});

describe("A file that comes while another is held", () => {
    it("ends the reader of the one before", async () => {
        const page = await open({ step: "File" });
        await choose(new File(["title\nFirst"], "first.csv"));
        ended.mockClear();
        await choose(new File(["title\nSecond"], "second.csv"));
        expect(ended).toHaveBeenCalledTimes(1);
        expect(listDraft(page.holder).file?.name).toBe("second.csv");
    });

    it("is not opened by the browser when it is dropped beside the box", async () => {
        await open({ step: "File" });
        const dropped = new Event("drop", { bubbles: true, cancelable: true });
        Object.assign(dropped, { dataTransfer: { types: ["Files"], files: [] } });
        document.body.dispatchEvent(dropped);
        expect(dropped.defaultPrevented).toBe(true);
    });
});

describe("A file where every cell has its own mark", () => {
    // Text cells carry a mark of their own. Cells that are read as something else have a value no other row has.
    const table = [
        ["name", "status", "hours", "notes", "store", "mine", "other"],
        ["Mark-T1", "completed", "11", "Mark-N1", "Steam", "Mark-A1", "Mark-B1"],
        ["Mark-T2", "zzword", "12", "Mark-N2", "Steam", "Mark-A2", "Mark-B2"],
        ["Mark-T3", "dropped", "Mark-H3", "Mark-N3", "Mark-S3", "Mark-A3", "Mark-B3"],
        ["Mark-T4", "paused", "14", "Mark-N4", "Steam", "Mark-A4", "Mark-B4"],
        ["", "completed", "15", "Mark-N5", "Steam", "Mark-A5", "Mark-B5"],
        ["Mark-T6", "completed", "16", "Mark-N6", "Steam", "Mark-A6", "Mark-B6"],
    ];

    it("sends each mark, lists it, or puts it in the download", async () => {
        const page = await ask(table.map((cells) => cells.join(",")).join("\n"));
        await userEvent.click(screen.getByRole("radio", { name: /Leave it out/ }));
        await settle();
        await goOn();
        const rows = sentRows(page);
        const draft = listDraft(page.holder);

        show(page, { step: "Review", rows: [listedRow(zelda)] });
        const review = main();
        await userEvent.click(button(words.importCount(1)));
        show(page, { step: "Done", imported: 1 });
        const [download = ""] = await saved(() => userEvent.click(button(fileStrings.download(2))));

        const sent = JSON.stringify(rows);
        const changes = JSON.stringify(draft.changed);
        for (const mark of table.flat().filter((cell) => cell.startsWith("Mark-"))) {
            const column = table[0]?.[table.find((cells) => cells.includes(mark))?.indexOf(mark) ?? -1] ?? "";
            const notUsed = ["mine", "other"].includes(column) && review.includes(column);
            expect([sent, changes, download].some((held) => held.includes(mark)) || notUsed, mark).toBe(true);
        }
        expect(review).toContain(fileStrings.review.unused(["mine", "other"]));
        // The rows that did not come in are there with every cell of theirs, the columns that are not used too.
        for (const cell of [...(table[2] ?? []), "Mark-N5", "Mark-A5", "Mark-B5"]) expect(download).toContain(cell);
        expect(rows.map((row) => row.hours)).toEqual([11, null, 14, 16]);
    });
});

describe("The sample files", () => {
    it.each(["CSV", "JSON"])("come in as %s with no question to answer", async (kind) => {
        const page = await open({ step: "File" });
        const [content = ""] = await saved(() => userEvent.click(button(fileStrings.sample(kind))));
        await choose(new File([content], `braindance-sample.${kind.toLowerCase()}`));
        show(page, { step: "Questions" });
        expect(heading()).toBe(fileStrings.understood);
        await goOn();
        expect(sentRows(page).map((row) => row.title)).toEqual(["The Witcher 3: Wild Hunt", "Hades", "Gris"]);
        // A score out of ten becomes a verdict, which the review says. Nothing else changes.
        expect(listDraft(page.holder).changed.map((note) => note.kind)).toEqual(["scoresConverted"]);
    });
});

describe("How we read your file", () => {
    it("takes the column the player points to", async () => {
        const page = await ask("name,other,status\nZelda,Hades,completed");
        await userEvent.click(button(fileStrings.read.changeWhat(fileStrings.read.columns)));
        await userEvent.selectOptions(screen.getByRole("combobox", { name: /other/ }), "title");
        await settle();
        await goOn();
        expect(sentRows(page)).toMatchObject([{ title: "Hades", status: "completed" }]);
    });
});

describe("A change the file cannot take", () => {
    const openColumns = () => userEvent.click(button(fileStrings.read.changeWhat(fileStrings.read.columns)));

    it("says so beside the column, which may be far below the questions", async () => {
        const titles = Array.from({ length: 21 }, (_, at) => `Game ${at},x`).join("\n");
        await ask(`title,other\n${titles}`);
        await openColumns();
        await userEvent.selectOptions(screen.getByRole("combobox", { name: "title" }), "status");
        await settle();
        const column = screen.getByRole("combobox", { name: "title" }).closest("li");
        expect(column?.textContent).toContain(fileStrings.read.cannotUse("title", fileStrings.uses.status));
        // Read out too, by a part of the page that was there before the words were.
        const live = screen.getAllByRole("status").map((status) => status.textContent);
        expect(live).toContain(fileStrings.read.cannotUse("title", fileStrings.uses.status));
    });

    it("says beside the box why the first row stays", async () => {
        await ask(`title\n${"Game\n".repeat(5000)}`);
        await openColumns();
        await userEvent.click(screen.getByRole("checkbox", { name: fileStrings.read.firstRow }));
        await settle();
        const box = screen.getByRole("checkbox", { name: fileStrings.read.firstRow });
        expect(box).toHaveProperty("checked", true);
        expect(box.closest("label")?.nextElementSibling?.textContent).toBe(fileStrings.read.firstRowStays);
    });
});

describe("The file while the page is left or another takes its place", () => {
    it("takes the second of two files chosen one after the other", async () => {
        const page = await open({ step: "File" });
        fireEvent.change(fileInput(), { target: { files: [new File(["title\nFirst"], "first.csv")] } });
        fireEvent.change(fileInput(), { target: { files: [new File(["title\nSecond"], "second.csv")] } });
        await settle();
        expect(page.calls.askAboutText).toHaveBeenCalledTimes(1);
        expect(listDraft(page.holder).file?.name).toBe("second.csv");
    });

    it("is given up with its reader by Back from its page", async () => {
        const page = await open({ step: "File" });
        await choose(new File(["title\nZelda"], "a.csv"));
        ended.mockClear();
        show(page, { step: "Platform" });
        expect(ended).toHaveBeenCalledTimes(1);
        expect(listDraft(page.holder).file).toBeNull();
    });

    it("is gone, with its reader, when the draft is another account's", async () => {
        const page = await ask("title\nMark-Title");
        ended.mockClear();
        show(page, { step: "Platform", draft: 1 });
        expect(ended).toHaveBeenCalledTimes(1);
        expect(listDraft(page.holder)).toMatchObject({ file: null, opened: null, rows: [] });
        expect(main()).not.toContain("games.csv");
    });

    it("does not show once the session has ended, and is said to be kept", async () => {
        const page = await ask("title\nMark-Title");
        show(page, { step: "Questions", gate: "SignedOut" });
        expect(main()).toContain(fileStrings.signedOutList);
        expect(main()).not.toContain("games.csv");
        expect(main()).not.toContain("Mark-Title");
    });
});
