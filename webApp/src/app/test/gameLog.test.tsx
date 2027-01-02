// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeAll, describe, expect, it, vi } from "vitest";
import { gameLogStrings as words } from "../components/library/gameLogStrings";
import { cssAt } from "../testing/cssAt";
import { gameApp } from "../testing/gameApp";
import { GameLibraryKind } from "../testing/libraryFakes";
import { type fakeGameLog, logView, openLog } from "../testing/logFakes";
import { renderApp } from "../testing/render";

afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
});

/** Whether the editor's code was asked for. */
const editorCode = vi.hoisted(() => ({ loads: 0 }));

vi.mock("../components/library/GameLogEditor", (original) => {
    editorCode.loads += 1;
    return original();
});

type Log = ReturnType<typeof fakeGameLog>;

/** The page of a game in the collection, with its log. */
async function page(): Promise<Log> {
    const fake = gameApp(GameLibraryKind.InCollection, "Playing");
    await renderApp("/games/42", fake);
    return fake.games[0]?.log as Log;
}

/** The page with the editor open on [view]. */
async function editor(view = openLog()) {
    const log = await page();
    act(() => log.state.set(view));
    const dialog = await screen.findByRole("dialog");
    return { log, dialog };
}

describe("The log's line on a game's page", () => {
    // First in the file, before anything else could have loaded the code.
    it("loads the editor's code ahead when the pointer reaches the line", async () => {
        const log = await page();
        act(() => log.line.set({ verdict: null, hours: null, platform: null }));
        expect(editorCode.loads).toBe(0);
        await userEvent.hover(screen.getByRole("button", { name: words.add }));
        await act(() => vi.dynamicImportSettled());
        expect(editorCode.loads).toBe(1);
    });

    it("asks for what is missing while nothing is filled in, and opens the editor", async () => {
        const log = await page();
        act(() => log.line.set({ verdict: null, hours: null, platform: null }));
        await userEvent.click(screen.getByRole("button", { name: words.add }));
        expect(log.open).toHaveBeenCalledOnce();
    });

    it("says what is filled in, in one line", async () => {
        const log = await page();
        act(() => log.line.set({ verdict: "Loved", hours: "42", platform: null }));
        const line = screen.getByRole("button", { name: words.edit("Loved it \u00B7 42 h") });
        expect(line.textContent).toBe("Loved it \u00B7 42 h");
    });

    it("is not there for a game outside the collection", async () => {
        await renderApp("/games/42", gameApp(GameLibraryKind.NotInLibrary));
        expect(screen.queryByRole("button", { name: words.add })).toBeNull();
    });

    it("says Saved once for each save", async () => {
        const log = await page();
        act(() => log.state.set(logView({ savedCount: 1 })));
        expect(await screen.findByText(words.saved)).toBeTruthy();
    });
});

describe("The log editor", () => {
    // The editor loads its code on first use. Loaded before, no test waits for it on a busy machine.
    beforeAll(() => vi.importActual("../components/library/GameLogEditor"));

    it("is a dialog named by the game, with every control named", async () => {
        const { dialog } = await editor();
        expect(dialog.getAttribute("aria-labelledby")).toBeTruthy();
        expect(screen.getByRole("dialog", { name: `${words.caption}Hades` })).toBeTruthy();
        for (const control of within(dialog).getAllByRole("button")) {
            const name = control.getAttribute("aria-label") ?? control.textContent;
            expect(name, control.className).toBeTruthy();
        }
        expect(within(dialog).getByRole("textbox", { name: words.hours })).toBeTruthy();
        expect(within(dialog).getByRole("textbox", { name: words.notes })).toBeTruthy();
        expect(within(dialog).getByLabelText(words.started)).toBeTruthy();
        expect(within(dialog).getByLabelText(words.finished)).toBeTruthy();
    });

    it("sends nothing over another device's value on the second click of the double click that showed it", async () => {
        const { log, dialog } = await editor();
        const save = () => within(dialog).getByRole("button", { name: words.save });
        fireEvent.click(save(), { detail: 1 });
        // The first click's answer is quicker than the second click.
        act(() => log.state.set(openLog({}, { problem: "ChangedElsewhere" })));
        fireEvent.click(save(), { detail: 2 });
        expect(log.save).toHaveBeenCalledOnce();
        // A press made after reading it goes through.
        fireEvent.click(save(), { detail: 1 });
        expect(log.save).toHaveBeenCalledTimes(2);
    });

    it("saves what was corrected, also when the browser counts the press as a second click", async () => {
        const { log, dialog } = await editor(openLog({}, { problem: "Hours" }));
        act(() => log.state.set(openLog({ hours: "12" })));
        fireEvent.click(within(dialog).getByRole("button", { name: words.save }), { detail: 2 });
        expect(log.save).toHaveBeenCalledOnce();
    });

    it("saves nothing more while Enter is held, and leaves the lines of Notes alone", async () => {
        const { dialog } = await editor();
        const save = within(dialog).getByRole("button", { name: words.save });
        const notes = within(dialog).getByRole("textbox", { name: words.notes });
        // False means the press was cancelled, so no click or line follows it.
        expect(fireEvent.keyDown(save, { key: "Enter", repeat: true })).toBe(false);
        expect(fireEvent.keyDown(save, { key: "Enter" })).toBe(true);
        expect(fireEvent.keyDown(notes, { key: "Enter", repeat: true })).toBe(true);
    });

    it("calls the private text Notes, says who sees it, and never says Review", async () => {
        const { dialog } = await editor();
        const notes = within(dialog).getByRole("textbox", { name: words.notes });
        expect(words.notes).toBe("Notes");
        const described = notes.getAttribute("aria-describedby") ?? "";
        expect(document.getElementById(described)?.textContent).toBe("Only you can see this");
        expect(dialog.textContent).not.toMatch(/review/i);
        expect(JSON.stringify(words)).not.toMatch(/review/i);
    });

    it("marks the chosen verdict and passes a press on", async () => {
        const { log, dialog } = await editor(openLog({ verdict: "Liked" }));
        const liked = within(dialog).getByRole("button", { name: words.verdicts.Liked });
        expect(liked.getAttribute("aria-pressed")).toBe("true");
        await userEvent.click(within(dialog).getByRole("button", { name: words.verdicts.Loved }));
        expect(log.setVerdict).toHaveBeenCalledWith("Loved");
    });

    it("names the top award by the platform played on", async () => {
        const { log, dialog } = await editor(openLog({ platinum: true }));
        const award = within(dialog).getByRole("switch", { name: words.platinum.name });
        expect(award.getAttribute("aria-checked")).toBe("false");
        await userEvent.click(award);
        expect(log.setAllAchievements).toHaveBeenCalledWith(true);
        act(() => log.state.set(openLog({ platinum: false, allAchievements: true })));
        expect(within(dialog).getByRole("switch", { name: words.allAchievements.name })).toBeTruthy();
    });

    it("opens a field's list, picks from it, and keeps Escape to the list", async () => {
        const { log, dialog } = await editor();
        const status = within(dialog).getByRole("button", { name: `${words.status} Playing` });
        await userEvent.click(status);
        const list = within(dialog).getByRole("listbox", { name: words.status });
        expect(within(list).getAllByRole("option")).toHaveLength(5);
        expect(document.activeElement?.textContent).toBe("Playing");

        await userEvent.keyboard("{Escape}");
        expect(within(dialog).queryByRole("listbox")).toBeNull();
        expect(document.activeElement).toBe(status);
        expect(log.close).not.toHaveBeenCalled();

        await userEvent.click(status);
        await userEvent.keyboard("{ArrowDown}{Enter}");
        expect(log.setStatus).toHaveBeenCalledWith("completed");
        expect(within(dialog).queryByRole("listbox")).toBeNull();

        await userEvent.keyboard("{Escape}");
        expect(log.close).toHaveBeenCalledOnce();
    });

    it("ticks several places and closes the list with Done", async () => {
        const { log, dialog } = await editor(openLog({ copyKind: "Digital", chosenPlaces: ["Gog"] }));
        await userEvent.click(within(dialog).getByRole("button", { name: `${words.ownedOn} GOG` }));
        const list = within(dialog).getByRole("listbox", { name: words.ownedOn });
        expect(list.getAttribute("aria-multiselectable")).toBe("true");
        await userEvent.click(within(list).getByRole("option", { name: "Steam" }));
        expect(log.togglePlace).toHaveBeenCalledWith("Steam");
        await userEvent.click(within(dialog).getByRole("button", { name: words.done }));
        expect(within(dialog).queryByRole("listbox")).toBeNull();
    });

    it("says Included in for a subscription and has no place field for a copy without places", async () => {
        const { log, dialog } = await editor(openLog({ copyKind: "Subscription", places: ["GamePass"] }));
        expect(within(dialog).getByRole("button", { name: `${words.includedIn} ${words.notSet}` })).toBeTruthy();
        act(() => log.state.set(openLog({ copyKind: "Borrowed", places: [] })));
        expect(within(dialog).queryByRole("button", { name: new RegExp(words.includedIn) })).toBeNull();
        expect(within(dialog).queryByRole("button", { name: new RegExp(words.ownedOn) })).toBeNull();
    });

    it("offers the base game, the editions, and an edition no longer listed", async () => {
        const editions = [
            { id: "11", name: "Deluxe Edition", year: 2019 },
            { id: "12", name: "Ultimate Edition", year: null },
        ];
        const { log, dialog } = await editor(openLog({ editions, editionId: "99", unlistedEditionId: "99" }));
        await userEvent.click(
            within(dialog).getByRole("button", { name: `${words.edition} ${words.unlistedEdition}` }),
        );
        const list = within(dialog).getByRole("listbox", { name: words.edition });
        expect(
            within(list)
                .getAllByRole("option")
                .map((option) => option.textContent),
        ).toEqual([words.baseGame, "Deluxe Edition (2019)", "Ultimate Edition", words.unlistedEdition]);
        await userEvent.click(within(list).getByRole("option", { name: words.baseGame }));
        expect(log.setEdition).toHaveBeenCalledWith(null);
    });

    it("shows the edition of an edition's page as text, and no row without editions", async () => {
        const { log, dialog } = await editor(openLog({ edition: { id: "11", name: "Deluxe Edition", year: null } }));
        expect(within(dialog).getByText("Deluxe Edition")).toBeTruthy();
        expect(within(dialog).queryByRole("button", { name: new RegExp(words.edition) })).toBeNull();
        act(() => log.state.set(openLog()));
        expect(within(dialog).queryByText(words.edition)).toBeNull();
    });

    it("says nothing under an empty date, which the field's own pattern shows", async () => {
        const { dialog } = await editor();
        for (const label of [words.started, words.finished]) {
            const field = within(dialog).getByLabelText(label, { selector: "input" });
            const described = field.getAttribute("aria-describedby") ?? "";
            expect(document.getElementById(described)?.textContent).toBe("");
        }
    });

    it("shows the top award off as an empty box and on as a tick, which a screen reader hears too", async () => {
        const { log, dialog } = await editor(openLog({ platinum: true }));
        const award = () => within(dialog).getByRole("switch", { name: words.platinum.name });
        const tick = () => award().querySelector(".bd-log__tick") as HTMLElement;
        expect(award().getAttribute("aria-checked")).toBe("false");
        expect(tick().querySelector("svg")).toBeNull();
        act(() => log.state.set(openLog({ platinum: true, allAchievements: true })));
        expect(award().getAttribute("aria-checked")).toBe("true");
        expect(tick().querySelector("svg")).toBeTruthy();
    });

    it("says couldn't, as the app's other messages do", () => {
        expect(JSON.stringify(words)).not.toMatch(/could not/i);
    });

    it("hints at the main story only when its length is known", async () => {
        const { log, dialog } = await editor();
        expect(within(dialog).queryByText(/Main story/)).toBeNull();
        act(() => log.state.set(openLog({ mainStoryHours: 18 })));
        expect(within(dialog).getByText(words.mainStory(18))).toBeTruthy();
    });

    it.each([
        ["Hours", words.hours],
        ["StartOutOfRange", words.started],
        ["FinishOutOfRange", words.finished],
        ["FinishBeforeStart", words.finished],
    ] as const)("puts the problem %s at its field, which takes the focus", async (problem, label) => {
        const { log, dialog } = await editor();
        const field = within(dialog).getByLabelText(label, { selector: "input" });
        await userEvent.click(within(dialog).getByRole("button", { name: words.save }));
        expect(log.save).toHaveBeenCalledOnce();
        act(() => log.state.set(openLog({}, { problem })));
        await waitFor(() => expect(document.activeElement).toBe(field));
        expect(field.getAttribute("aria-invalid")).toBe("true");
        const described = field.getAttribute("aria-describedby") ?? "";
        expect(document.getElementById(described)?.textContent).toBe(words.problems[problem]);
    });

    it("stops a save on a half typed date, at that field", async () => {
        const { log, dialog } = await editor();
        const finished = within(dialog).getByLabelText(words.finished, { selector: "input" });
        Object.defineProperty(finished, "validity", { value: { badInput: true }, configurable: true });
        await userEvent.click(within(dialog).getByRole("button", { name: words.save }));
        expect(log.save).not.toHaveBeenCalled();
        expect(document.activeElement).toBe(finished);
        expect(within(dialog).getByRole("alert").textContent).toBe(words.problems.HalfTypedDate);
    });

    it("passes a picked day on as it is, and clears it", async () => {
        const { log, dialog } = await editor();
        const started = within(dialog).getByLabelText(words.started, { selector: "input" });
        expect(started.getAttribute("max")).toBe("2026-12-30");
        fireEvent.change(started, { target: { value: "2026-12-14" } });
        expect(log.setStartedOn).toHaveBeenCalledWith("2026-12-14");
        act(() => log.state.set(openLog({ startedOn: "2026-12-14" })));
        await userEvent.click(within(dialog).getByRole("button", { name: words.clearStarted }));
        expect(log.setStartedOn).toHaveBeenLastCalledWith("");
    });

    it.each(["ChangedElsewhere", "Network", "TooManyRequests", "Unavailable", "OlderServer", "Refused"] as const)(
        "announces %s over the buttons and stays open",
        async (problem) => {
            const { dialog } = await editor(openLog({}, { problem }));
            expect(within(dialog).getByRole("alert").textContent).toBe(words.problems[problem]);
        },
    );

    it("asks before discarding, over a form that keeps what was typed", async () => {
        const { log, dialog } = await editor(openLog({ notes: "Draft" }));
        const notes = within(dialog).getByRole("textbox", { name: words.notes });
        await userEvent.click(within(dialog).getByRole("button", { name: words.cancel }));
        expect(log.close).toHaveBeenCalledOnce();
        act(() => log.state.set(openLog({ notes: "Draft", confirmingDiscard: true })));

        expect(screen.getByRole("dialog", { name: words.discardTitle })).toBeTruthy();
        const keep = screen.getByRole("button", { name: words.keepEditing });
        await waitFor(() => expect(document.activeElement).toBe(keep));
        expect(notes.isConnected).toBe(true);
        expect(screen.queryByRole("button", { name: words.save })).toBeNull();
        // Focus stays in the question, over the hidden form.
        await userEvent.tab();
        await userEvent.tab();
        expect(document.activeElement).toBe(keep);

        await userEvent.click(screen.getByRole("button", { name: words.discard }));
        expect(log.discard).toHaveBeenCalledOnce();
    });

    it("asks about the removal itself when the game has unsaved changes", async () => {
        const { log } = await editor(openLog({ notes: "Draft", confirmingDiscard: true, removes: true }));
        const question = screen.getByRole("dialog", { name: words.removeTitle });
        expect(within(question).getByText(words.removeBody)).toBeTruthy();
        expect(within(question).queryByRole("button", { name: words.discard })).toBeNull();
        await userEvent.click(within(question).getByRole("button", { name: words.removeConfirm }));
        expect(log.discard).toHaveBeenCalledOnce();
    });

    it("saves once from the button, and removes the game", async () => {
        const { log, dialog } = await editor();
        await userEvent.click(within(dialog).getByRole("button", { name: words.save }));
        expect(log.save).toHaveBeenCalledOnce();
        await userEvent.click(within(dialog).getByRole("button", { name: words.remove }));
        expect(log.remove).toHaveBeenCalledOnce();
    });

    it("offers to try again when the log could not be read", async () => {
        const { log, dialog } = await editor(logView({ kind: "Failed", name: "Hades", problem: "Unavailable" }));
        expect(within(dialog).getByRole("alert").textContent).toBe(words.loadFailed);
        await userEvent.click(within(dialog).getByRole("button", { name: "Try again" }));
        expect(log.retry).toHaveBeenCalledOnce();
    });

    it("keeps what was typed for a game removed elsewhere, to copy, with nothing left to press but Close", async () => {
        const { log, dialog } = await editor(openLog({ notes: "Mine" }, { problem: "NotInCollection" }));
        expect(within(dialog).getByRole("alert").textContent).toBe(words.problems.NotInCollection);
        const notes = within(dialog).getByRole("textbox", { name: words.notes }) as HTMLTextAreaElement;
        expect(notes.value).toBe("Mine");
        expect(notes.readOnly).toBe(true);
        expect(notes.matches(":disabled")).toBe(false);
        expect(within(dialog).queryByRole("button", { name: words.save })).toBeNull();
        expect(within(dialog).queryByRole("button", { name: words.remove })).toBeNull();
        for (const name of [words.verdicts.Loved, `${words.status} Playing`]) {
            expect(within(dialog).getByRole("button", { name }).matches(":disabled"), name).toBe(true);
        }
        // There is nothing to cancel any more.
        expect(within(dialog).queryByRole("button", { name: words.cancel })).toBeNull();
        // The header's cross is named Close too, but only this button shows the word.
        await userEvent.click(within(dialog).getByText(words.close));
        expect(log.close).toHaveBeenCalledOnce();
    });

    it("says it is unclear whether the changes were saved before it closes", async () => {
        const { log } = await editor(openLog({ saveUnknown: true, confirmingDiscard: true }));
        const question = screen.getByRole("dialog", { name: words.unsureTitle });
        expect(within(question).getByText(words.unsureBody)).toBeTruthy();
        expect(within(question).queryByRole("button", { name: words.discard })).toBeNull();
        await userEvent.click(within(question).getByRole("button", { name: words.close }));
        expect(log.discard).toHaveBeenCalledOnce();
    });

    it("counts a half typed date as a change when it closes or removes", async () => {
        const { log, dialog } = await editor();
        await userEvent.click(within(dialog).getByRole("button", { name: words.cancel }));
        expect(log.close).toHaveBeenLastCalledWith(false);
        const finished = within(dialog).getByLabelText(words.finished, { selector: "input" });
        Object.defineProperty(finished, "validity", { value: { badInput: true }, configurable: true });
        await userEvent.click(within(dialog).getByRole("button", { name: words.cancel }));
        expect(log.close).toHaveBeenLastCalledWith(true);
        await userEvent.keyboard("{Escape}");
        expect(log.close).toHaveBeenCalledTimes(3);
        expect(log.close).toHaveBeenLastCalledWith(true);
        await userEvent.click(within(dialog).getByRole("button", { name: words.remove }));
        expect(log.remove).toHaveBeenLastCalledWith(true);
    });

    it("takes the new day as the last one right after midnight", async () => {
        let today = "2026-12-30";
        const view = openLog();
        Object.defineProperty(view.form, "lastDay", { get: () => today });
        const { dialog } = await editor(view);
        const started = within(dialog).getByLabelText(words.started, { selector: "input" });
        today = "2026-12-31";
        fireEvent.focus(started);
        expect(started.getAttribute("max")).toBe("2026-12-31");
    });

    it("brings the chosen option of a list into view", async () => {
        const shown: (string | null)[] = [];
        Element.prototype.scrollIntoView = function (this: Element) {
            shown.push(this.textContent);
        };
        try {
            const { dialog } = await editor(openLog({ status: "dropped" }));
            await userEvent.click(within(dialog).getByRole("button", { name: `${words.status} Dropped` }));
            expect([...new Set(shown)]).toEqual(["Dropped"]);
        } finally {
            Reflect.deleteProperty(Element.prototype, "scrollIntoView");
        }
    });

    it("draws the keyboard ring on the options of a list, which take focus from code", () => {
        const css = cssAt("components/library/gameLog.css");
        expect(css(1440, ".bd-log-menu__option:focus-visible", "outline")).toBe("2px solid var(--bd-focus)");
    });

    it("draws every field with the edges of the app's text fields, and none of its own", async () => {
        const { dialog } = await editor(openLog({ copyKind: "Digital" }));
        const fields = [
            ...within(dialog).getAllByRole("textbox"),
            within(dialog).getByLabelText(words.started, { selector: "input" }),
            within(dialog).getByLabelText(words.finished, { selector: "input" }),
            within(dialog).getByRole("button", { name: `${words.status} Playing` }),
            within(dialog).getByRole("button", { name: `${words.ownedOn} ${words.notSet}` }),
        ];
        for (const field of fields) expect(field.classList.contains("bd-field__input"), field.className).toBe(true);
        const sheet = readFileSync(resolve(import.meta.dirname, "../components/library/gameLog.css"), "utf8");
        for (const [, selectors, body] of sheet.matchAll(/([^{}]+)\{([^{}]*)\}/g)) {
            if (!/\.bd-log__(select|input|notes)\b/.test(selectors ?? "")) continue;
            expect(body, selectors).not.toMatch(/(?:^|[;\s])(border|border-color|box-shadow|background):/);
        }
    });

    it("clears the copy and the platform with Not set, and keeps what is picked again", async () => {
        const { log, dialog } = await editor(openLog({ copyKind: "Borrowed", places: [], platformId: 6 }));
        const pick = async (field: string, value: string, option: string) => {
            await userEvent.click(within(dialog).getByRole("button", { name: `${field} ${value}` }));
            await userEvent.click(within(dialog).getByRole("option", { name: option }));
        };
        const copy = words.copyKinds.Borrowed;
        await pick(words.copy, copy, copy);
        await pick(words.playedOn, "PC (Microsoft Windows)", "PC (Microsoft Windows)");
        expect(log.chooseCopyKind).not.toHaveBeenCalled();
        expect(log.setPlatform).not.toHaveBeenCalled();
        await pick(words.copy, copy, words.notSet);
        await pick(words.playedOn, "PC (Microsoft Windows)", words.notSet);
        // Kotlin clears a choice that is made again.
        expect(log.chooseCopyKind).toHaveBeenCalledWith("Borrowed");
        expect(log.setPlatform).toHaveBeenCalledWith(6);
    });

    it("gives the focus back to the line when it closes", async () => {
        const log = await page();
        act(() => log.line.set({ verdict: null, hours: null, platform: null }));
        const line = screen.getByRole("button", { name: words.add });
        line.focus();
        act(() => log.state.set(openLog()));
        await screen.findByRole("dialog");
        act(() => log.state.set(logView()));
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(document.activeElement).toBe(line);
    });
});
