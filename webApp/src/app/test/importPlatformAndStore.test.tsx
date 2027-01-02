// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The platform and store a player may give all picked games, or all titles of a pasted list.

import { act, fireEvent, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { fileStrings } from "../components/import/fileStrings";
import { platformChoices } from "../components/import/givenCopy";
import { importStrings as words } from "../components/import/importStrings";
import { listDraft } from "../components/import/listDraft";
import table from "../importFile/platforms.json";
import type * as Session from "../importFile/readerSession";
import { type FakeApp, fakeApp, game } from "../testing/fakes";
import { importView, listedRow } from "../testing/importFakes";
import { renderApp } from "../testing/render";

vi.mock("../importFile/readerSession", async (original) => {
    const actual = await original<typeof Session>();
    const { inThreadWorker } = await import("../testing/inThreadReader");
    return { readerSession: () => actual.readerSession(() => inThreadWorker(() => {})) };
});

const zelda = game(1, "Zelda", null, "2017");
const { optional } = words;
const { close, closeWhat, changeWhat } = fileStrings.read;

async function open(changes: Parameters<typeof importView>[0], fake: FakeApp = fakeApp()) {
    fake.gameImport.view.set(importView(changes));
    const page = await renderApp("/library/import", fake);
    return { ...page, ...fake.gameImport };
}

const button = (name: string) => screen.getByRole("button", { name });
const text = () => document.querySelector("main")?.textContent ?? "";
const platform = () => screen.getByRole<HTMLSelectElement>("combobox", { name: optional.platform });
const store = () => screen.getByRole<HTMLSelectElement>("combobox", { name: optional.ownedOn });
const add = () => button(optional.addWhat(optional.heading));
const where = { step: "Where", picks: [zelda], platform: "PlayStation" } as const;

async function give(platformName: string, storeName: string) {
    await userEvent.selectOptions(platform(), platformName);
    await userEvent.selectOptions(store(), storeName);
}

describe("Platform and store of picked games", () => {
    it("is optional and empty, also after a console was picked", async () => {
        const { calls } = await open(where);
        expect(screen.getByRole("heading", { name: optional.title })).toBeTruthy();
        expect(text()).toContain(optional.lead);
        expect(text()).toContain(optional.empty);
        expect(screen.queryByRole("combobox")).toBeNull();
        expect(add().textContent).toBe(optional.add);
        expect(calls.setPlatformAndCopy).not.toHaveBeenCalled();

        await userEvent.click(add());
        expect(text()).toContain(optional.same);
        expect([platform().value, store().value]).toEqual(["", ""]);
        expect([...platform().options].map((option) => option.textContent).slice(0, 2)).toEqual([
            optional.notSet,
            "PC (Microsoft Windows)",
        ]);
    });

    it("opens and closes with the keyboard and keeps the focus in place", async () => {
        await open(where);
        add().focus();
        await userEvent.keyboard("{Enter}");
        expect(document.activeElement).toBe(platform());
        await userEvent.tab();
        expect(document.activeElement).toBe(store());
        const closing = button(closeWhat(optional.heading));
        expect(closing.textContent).toBe(close);
        expect(closing.getAttribute("aria-expanded")).toBe("true");
        closing.focus();
        await userEvent.keyboard("{Enter}");
        expect(screen.queryByRole("combobox")).toBeNull();
        expect(document.activeElement).toBe(add());
    });

    it("says what was given, keeps it, and passes each value on", async () => {
        const { calls, view } = await open(where);
        await userEvent.click(add());
        await give("PlayStation 5", "PS Store");
        expect(calls.setPlatformAndCopy).toHaveBeenLastCalledWith(167, "digital", ["playstation"]);
        await userEvent.click(button(closeWhat(optional.heading)));
        expect(text()).toContain("PlayStation 5, PS Store");

        act(() => view.set(importView({ step: "Pick", picks: [zelda], platform: "PlayStation" })));
        act(() => view.set(importView(where)));
        const change = button(changeWhat(optional.heading));
        expect(change.textContent).toBe(words.change);
        expect(text()).toContain("PlayStation 5, PS Store");
        await userEvent.click(change);
        expect([platform().value, store().value]).toEqual(["167", "playstation"]);

        await userEvent.selectOptions(platform(), optional.notSet);
        await userEvent.selectOptions(store(), optional.notSet);
        expect(calls.setPlatformAndCopy).toHaveBeenLastCalledWith(null, null, []);
        await userEvent.click(button(closeWhat(optional.heading)));
        expect(add()).toBeTruthy();
    });

    it("passes on the new value of one with the other as it stands, whichever is changed last", async () => {
        const { calls } = await open(where);
        await userEvent.click(add());
        await give("PlayStation 5", "PS Store");
        await userEvent.selectOptions(platform(), "Nintendo Switch");
        expect(calls.setPlatformAndCopy).toHaveBeenLastCalledWith(130, "digital", ["playstation"]);
        await userEvent.selectOptions(store(), "Physical");
        expect(calls.setPlatformAndCopy).toHaveBeenLastCalledWith(130, "physical", []);
        await userEvent.selectOptions(platform(), "PlayStation 4");
        expect(calls.setPlatformAndCopy).toHaveBeenLastCalledWith(48, "physical", []);
    });

    it.each([
        ["Xbox Game Pass", "subscription", ["game_pass"]],
        ["PlayStation Plus", "subscription", ["ps_plus"]],
        ["EA Play", "subscription", ["ea_play"]],
        ["Ubisoft+", "subscription", ["ubisoft_plus"]],
        ["Steam", "digital", ["steam"]],
        ["Another store", "digital", ["other"]],
        ["Physical", "physical", []],
        ["Borrowed", "borrowed", []],
    ])("sends %s as a %s copy", async (name, kind, places) => {
        const { calls } = await open(where);
        await userEvent.click(add());
        await userEvent.selectOptions(store(), name);
        expect(calls.setPlatformAndCopy).toHaveBeenLastCalledWith(null, kind, places);
    });

    it("is not asked about games for the wishlist, and comes back with what was given", async () => {
        const { view } = await open(where);
        await userEvent.click(add());
        await give("PlayStation 5", "PS Store");
        act(() => view.set(importView({ ...where, status: "wishlist" })));
        expect(screen.queryByRole("heading", { name: optional.title })).toBeNull();
        expect(screen.queryByRole("combobox")).toBeNull();
        act(() => view.set(importView({ ...where, status: "backlog" })));
        expect(text()).toContain("PlayStation 5, PS Store");
    });

    it("is empty again for another account or a new draft", async () => {
        const { view } = await open(where);
        await userEvent.click(add());
        await give("PlayStation 5", "PS Store");
        act(() => view.set(importView({ step: "Platform", draft: 1 })));
        act(() => view.set(importView({ ...where, draft: 1 })));
        expect(text()).toContain(optional.empty);
        expect(add()).toBeTruthy();
    });

    it("stays with the picked games when a file is chosen and no list was typed", async () => {
        const { calls, view, holder } = await open(where);
        await userEvent.click(add());
        await give("PlayStation 5", "PS Store");

        act(() => view.set(importView({ step: "File", canMatch: true })));
        const input = document.querySelector<HTMLInputElement>('input[type="file"]') as HTMLInputElement;
        fireEvent.change(input, { target: { files: [new File(["title\nCeleste"], "games.csv")] } });
        await act(() => new Promise((done) => setTimeout(done, 20)));

        expect(calls.setPlatformAndCopy).toHaveBeenLastCalledWith(167, "digital", ["playstation"]);
        expect(listDraft(holder).copy).toEqual({ platformId: 167, store: "playstation" });
    });

    it("offers every platform the reader knows, once", () => {
        const ids = platformChoices.map((choice) => choice.id);
        expect([...ids].sort((a, b) => a - b)).toEqual([...new Set(Object.values(table.names))].sort((a, b) => a - b));
        for (const choice of platformChoices) expect(table.names).toHaveProperty([choice.name], choice.id);
    });
});

describe("Platform and store of a pasted list", () => {
    /** Pastes two titles and shows what is asked about them. */
    async function paste() {
        const page = await open({ step: "Paste" });
        await userEvent.click(screen.getByRole("textbox", { name: words.paste.label }));
        await userEvent.paste("Zelda\nHades");
        await act(() => new Promise((done) => setTimeout(done, 600)));
        await userEvent.click(button(words.continue));
        act(() => page.view.set(importView({ step: "Questions" })));
        return page;
    }

    const answer = (name: RegExp) => userEvent.click(screen.getByRole("radio", { name }));
    /** Opens the page that takes a file, which the view then shows, gives it [file], and waits until it was read. */
    async function chooseFile({ view, holder }: Awaited<ReturnType<typeof paste>>, file: File) {
        act(() => view.set(importView({ step: "File", canMatch: true })));
        const input = document.querySelector<HTMLInputElement>('input[type="file"]') as HTMLInputElement;
        fireEvent.change(input, { target: { files: [file] } });
        await act(() => listDraft(holder).reading ?? Promise.resolve());
    }

    const sent = (calls: Awaited<ReturnType<typeof paste>>["calls"]) =>
        (calls.takeRows.mock.calls.at(-1)?.[1] ?? []) as Record<string, unknown>[];
    const copyOfRows = (rows: Record<string, unknown>[]) =>
        rows.map(({ platformId, ownedKind, ownedPlaces }) => ({ platformId, ownedKind, ownedPlaces }));

    it("sends the lines as they are when nothing is given", async () => {
        const { calls } = await paste();
        await answer(/Backlog/);
        await userEvent.click(button(words.continue));
        const nothing = { platformId: null, ownedKind: null, ownedPlaces: [] };
        expect(copyOfRows(sent(calls))).toEqual([nothing, nothing]);
    });

    it("gives every row what was given", async () => {
        const { calls } = await paste();
        await userEvent.click(add());
        await give("Nintendo Switch", "Physical");
        await answer(/Backlog/);
        await userEvent.click(button(words.continue));
        const given = { platformId: 130, ownedKind: "physical", ownedPlaces: [] };
        expect(copyOfRows(sent(calls))).toEqual([given, given]);
    });

    it("takes nothing given to a list whose text was emptied, and is then another list", async () => {
        const { calls, view } = await paste();
        await userEvent.click(add());
        await give("Nintendo Switch", "Physical");
        await answer(/Backlog/);
        await userEvent.click(button(words.continue));
        const titles = () => screen.getByRole("textbox", { name: words.paste.label });
        const sendAgain = async () => {
            await userEvent.click(button(words.continue));
            act(() => view.set(importView({ step: "Questions" })));
            await userEvent.click(button(words.continue));
            return calls.takeRows.mock.calls.at(-1)?.[2];
        };

        // Edited, it is the same list, and keeps what was given.
        act(() => view.set(importView({ step: "Paste" })));
        await userEvent.type(titles(), "\nCeleste");
        expect(await sendAgain()).toBe(false);
        const given = { platformId: 130, ownedKind: "physical", ownedPlaces: [] };
        expect(copyOfRows(sent(calls))).toEqual([given, given, given]);

        act(() => view.set(importView({ step: "Paste" })));
        await userEvent.clear(titles());
        expect(calls.setPlatformAndCopy).toHaveBeenLastCalledWith(null, null, []);
        await userEvent.type(titles(), "Zelda");
        expect(await sendAgain()).toBe(true);
        const nothing = { platformId: null, ownedKind: null, ownedPlaces: [] };
        expect(copyOfRows(sent(calls))).toEqual([nothing]);
    });

    it("takes nothing given to a list that a file then replaced", async () => {
        const page = await paste();
        const { calls, view, holder } = page;
        await userEvent.click(add());
        await give("Nintendo Switch", "Physical");

        await chooseFile(page, new File(["title\nCeleste"], "games.csv"));
        // The file has opened and asks its questions. It can still be given up.
        expect(listDraft(holder).copy).toEqual({ platformId: 130, store: "physical" });
        act(() => view.set(importView({ step: "Questions", canMatch: true })));
        await answer(/Backlog/);
        await userEvent.click(button(words.continue));
        await act(() =>
            vi.waitFor(() => expect(calls.takeRows).toHaveBeenLastCalledWith("file", expect.any(Array), true)),
        );

        expect(calls.setPlatformAndCopy).toHaveBeenLastCalledWith(null, null, []);
        expect(listDraft(holder).copy).toEqual({ platformId: null, store: null });
    });

    it.each([
        ["is refused", new File([""], "games.csv")],
        ["is given up with Back", new File(["title\nCeleste"], "games.csv")],
    ])("keeps what was given to a list when a file chosen after it %s", async (_, file) => {
        const page = await paste();
        const { calls, view, holder } = page;
        await userEvent.click(add());
        await give("Nintendo Switch", "Physical");

        await chooseFile(page, file);
        // Back from the page that takes a file.
        act(() => view.set(importView({ step: "Pick", canMatch: true })));

        expect(calls.setPlatformAndCopy).toHaveBeenLastCalledWith(130, "physical", []);
        expect(listDraft(holder).copy).toEqual({ platformId: 130, store: "physical" });
    });

    it("gives rows for the wishlist nothing, also when it was chosen afterwards", async () => {
        const { calls, view } = await paste();
        await userEvent.click(add());
        await give("Nintendo Switch", "Physical");
        await answer(/Wishlist/);
        expect(screen.queryByRole("heading", { name: optional.title })).toBeNull();
        await userEvent.click(button(words.continue));
        const nothing = { platformId: null, ownedKind: null, ownedPlaces: [] };
        expect(copyOfRows(sent(calls))).toEqual([nothing, nothing]);
        act(() => view.set(importView({ step: "Review", rows: [listedRow(zelda)] })));
        expect(text()).not.toContain(optional.heading);
    });
});

describe("The review", () => {
    const picked = { ...listedRow(zelda), imported: null };
    const given = { platformId: 167, store: "playstation" } as const;
    const facts = () => [...document.querySelectorAll(".bd-import-fact")].map((fact) => fact.textContent);

    it("says what the picked games take as a fact", async () => {
        const fake = fakeApp();
        listDraft(fake.gameImport.holder).copy = given;
        await open({ step: "Review", rows: [picked], status: "backlog" }, fake);
        expect(facts()).toContain(`${optional.heading}PlayStation 5, PS Store`);
    });

    it("says it of a pasted list too", async () => {
        const fake = fakeApp();
        listDraft(fake.gameImport.holder).copy = given;
        await open({ step: "Review", rows: [listedRow(zelda)] }, fake);
        expect(facts()).toContain(`${optional.heading}PlayStation 5, PS Store`);
    });

    it("says nothing of it for the wishlist, for a file or when nothing was given", async () => {
        const fake = fakeApp();
        const draft = listDraft(fake.gameImport.holder);
        draft.copy = given;
        const { view } = await open({ step: "Review", rows: [picked], status: "wishlist" }, fake);
        expect(text()).not.toContain(optional.heading);

        draft.source = "file";
        act(() => view.set(importView({ step: "Review", rows: [listedRow(zelda)] })));
        expect(text()).not.toContain(optional.heading);

        draft.source = "paste";
        draft.copy = { platformId: null, store: null };
        act(() => view.set(importView({ step: "Review", rows: [listedRow(zelda)], held: 1 })));
        expect(text()).not.toContain(optional.heading);
    });

    it("does not repeat beside each title of a pasted list what it says of all of them", async () => {
        const fake = fakeApp();
        listDraft(fake.gameImport.holder).copy = given;
        const imported = { plays: 1, platformId: 167, ownedKind: "digital", ownedPlaces: ["playstation"] };
        await open({ step: "Review", rows: [listedRow(zelda, "Add", imported)] }, fake);
        expect(facts()).toContain(`${optional.heading}PlayStation 5, PS Store`);
        expect(text()).not.toContain(fileStrings.comesAlong(["PS5", "PS Store"]).slice(0, 12));
    });

    it("does not say that something comes along with a game that keeps what it has", async () => {
        const fake = fakeApp();
        listDraft(fake.gameImport.holder).source = "file";
        const imported = { plays: 1, platformId: 167, ownedPlaces: [] };
        const rows = [listedRow(zelda, "Owned", imported)];
        const comes = fileStrings.comesAlong(["PS5"]);
        const { view } = await open({ step: "Review", rows }, fake);
        expect(text()).not.toContain(comes);

        act(() => view.set(importView({ step: "Review", rows, replacing: true })));
        expect(text()).toContain(comes);

        act(() => view.set(importView({ step: "Review", rows: [listedRow(zelda, "Add", imported)] })));
        expect(text()).toContain(comes);
    });
});
