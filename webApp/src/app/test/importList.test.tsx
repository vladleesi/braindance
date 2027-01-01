// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { SearchPhase } from "braindance";
import { describe, expect, it, vi } from "vitest";
import { importStrings as words } from "../components/import/importStrings";
import { listDraft } from "../components/import/listDraft";
import type * as Session from "../importFile/readerSession";
import { type FakeApp, fakeApp, game, searchView } from "../testing/fakes";
import { importQuestion, importView, listedRow } from "../testing/importFakes";
import { renderApp } from "../testing/render";

/** How many workers of a reader were started and ended. */
const started = vi.hoisted(() => vi.fn());
const ended = vi.hoisted(() => vi.fn());

vi.mock("../importFile/readerSession", async (original) => {
    const actual = await original<typeof Session>();
    const { inThreadWorker } = await import("../testing/inThreadReader");
    const start = () => {
        started();
        return inThreadWorker(ended);
    };
    return { readerSession: () => actual.readerSession(start) };
});

const zelda = game(1, "Zelda", null, "2017");
const hades = game(2, "Hades", null, "2020");
const celeste = game(3, "Celeste", null, "2018");

async function open(changes: Parameters<typeof importView>[0], fake: FakeApp = fakeApp()) {
    fake.gameImport.view.set(importView(changes));
    const page = await renderApp("/library/import", fake);
    return { ...page, ...fake.gameImport };
}

const button = (name: string | RegExp) => screen.getByRole("button", { name });
const text = () => document.querySelector("main")?.textContent ?? "";
const titlesField = () => screen.getByRole("textbox", { name: words.paste.label });

/** Types [value] and waits for the count, which rests until the typing stops. */
async function type(value: string) {
    await userEvent.click(titlesField());
    await userEvent.paste(value);
    await act(() => new Promise((done) => setTimeout(done, 600)));
}

/** A search whose answer is [games]. */
const results = (...games: ReturnType<typeof game>[]) => searchView("ce", SearchPhase.Results, games);

describe("The paste page", () => {
    it("says under the field only what the bar does not", async () => {
        const { calls } = await open({ step: "Paste" });
        await type("Zelda\n\nHades\nZelda\n");
        const under = document.querySelector(".bd-import-count")?.textContent;
        expect(under).toBe(`${words.paste.upTo(5000)} ${words.paste.blankLines(1)} ${words.paste.doubleLines(1)}`);
        expect(screen.getByText(words.paste.has(2))).toBeTruthy();
        expect(calls.keepText).toHaveBeenLastCalledWith(true);
    });

    it("says that there is nothing to go on with", async () => {
        const { calls } = await open({ step: "Paste" });
        await userEvent.click(button(words.continue));
        expect(screen.getByRole("alert").textContent).toContain(words.paste.nothing);
        expect(calls.askAboutText).not.toHaveBeenCalled();
    });

    it("asks whether one line with commas is one title, and goes on with the answer", async () => {
        const { calls } = await open({ step: "Paste" });
        await type("Zelda, Hades, Celeste");
        await userEvent.click(button(words.continue));
        expect(screen.getByRole("heading", { name: words.paste.commaTitle })).toBeTruthy();
        expect(calls.askAboutText).not.toHaveBeenCalled();
        await userEvent.click(button(words.paste.split));
        expect(calls.askAboutText).toHaveBeenCalledTimes(1);
    });

    it("asks where the games go with nothing chosen, and sends the lines once that is answered", async () => {
        const { view, calls } = await open({ step: "Paste" });
        await type("Zelda\nHades");
        await userEvent.click(button(words.continue));
        act(() => view.set(importView({ step: "Questions" })));
        const radios = () => screen.getAllByRole<HTMLInputElement>("radio");
        expect(radios().filter((radio) => radio.checked)).toEqual([]);
        await userEvent.click(button(words.continue));
        expect(screen.getByRole("alert").textContent).toContain(words.chooseWhere(2));
        expect(calls.takeRows).not.toHaveBeenCalled();
        await userEvent.click(screen.getByRole("radio", { name: /Backlog/ }));
        await userEvent.click(button(words.continue));
        expect(calls.takeRows).toHaveBeenCalledTimes(1);
        const [source, rows] = calls.takeRows.mock.calls[0] ?? [];
        expect(source).toBe("paste");
        expect(rows).toHaveLength(2);
    });
});

describe("A pasted list that is kept", () => {
    it("is gone, with its reader, when the draft is another account's or a new one", async () => {
        ended.mockClear();
        const { view } = await open({ step: "Paste" });
        await type("Zelda\nHades");
        await userEvent.click(button(words.continue));
        expect(ended).not.toHaveBeenCalled();

        act(() => view.set(importView({ step: "Platform", draft: 1 })));
        act(() => view.set(importView({ step: "Paste", draft: 1 })));

        expect(ended).toHaveBeenCalledTimes(1);
        expect(titlesField()).toHaveProperty("value", "");
    });

    it("does not show once the session has ended", async () => {
        const { view } = await open({ step: "Paste" });
        await type("Zelda\nHades");

        act(() => view.set(importView({ step: "Paste", gate: "SignedOut" })));

        expect(screen.queryByRole("textbox", { name: words.paste.label })).toBeNull();
        expect(text()).not.toContain("Zelda");
    });

    it("keeps where its games go while the text is changed", async () => {
        const { view } = await open({ step: "Paste" });
        const questions = () => act(() => view.set(importView({ step: "Questions" })));
        await type("Zelda");
        await userEvent.click(button(words.continue));
        questions();
        await userEvent.click(screen.getByRole("radio", { name: /Backlog/ }));
        act(() => view.set(importView({ step: "Paste" })));
        await type("\nHades");
        await userEvent.click(button(words.continue));
        questions();

        expect(screen.getByRole("radio", { name: /Backlog/ })).toHaveProperty("checked", true);
    });

    it("is the same input while its text is edited, and another one after a file", async () => {
        const { view, calls, holder } = await open({ step: "Paste" });
        const send = async () => {
            await userEvent.click(button(words.continue));
            act(() => view.set(importView({ step: "Questions" })));
            await userEvent.click(screen.getByRole("radio", { name: /Backlog/ }));
            await userEvent.click(button(words.continue));
            act(() => view.set(importView({ step: "Paste" })));
        };
        await type("Zelda");
        await send();
        await type("\nHades");
        await send();
        // As after rows of a file were sent, with the typed text still there.
        listDraft(holder).input = { name: "games.csv", size: 1 };
        await send();

        expect(calls.takeRows.mock.calls.map((call) => call[2])).toEqual([true, false, true]);
    });

    it("says that 5,001 lines are one too many, already before Continue", async () => {
        started.mockClear();
        const { calls } = await open({ step: "Paste" });
        await type(Array.from({ length: 5001 }, (_, line) => `Game ${line}`).join("\n"));
        expect(screen.getByRole("alert").textContent).toContain(words.paste.tooMany(1));
        expect(document.querySelector(".bd-import-bar__status")?.textContent).toContain(words.paste.over(1));
        await userEvent.click(button(words.continue));
        expect(screen.getByRole("alert").textContent).toContain(words.paste.tooMany(1));
        expect(calls.askAboutText).not.toHaveBeenCalled();
        // The page says no itself: the reader is not started to say it again.
        expect(started).not.toHaveBeenCalled();
    });

    it("lists the rows the reader could not take in the review", async () => {
        const fake = fakeApp();
        listDraft(fake.gameImport.holder).leftOut = [{ row: 9, title: null, reason: "noTitle" }];
        await open({ step: "Review", rows: [listedRow(zelda)] }, fake);
        expect(text()).toContain("1 title: 1 couldn’t be read.");
        await userEvent.click(button(words.review.showLeftOut));
        expect(text()).toContain(words.match.line(9));
        expect(text()).toContain(words.review.reasons.noTitle);
    });
});

describe("The look-up", () => {
    it("goes on by itself once the connection is back, only after losing it", async () => {
        const { view, calls } = await open({ step: "LookingUp", stop: "Player" });
        act(() => void window.dispatchEvent(new Event("online")));
        expect(calls.lookUpAgain).not.toHaveBeenCalled();
        act(() => view.set(importView({ step: "LookingUp", stop: "Connection" })));
        act(() => void window.dispatchEvent(new Event("online")));
        expect(calls.lookUpAgain).toHaveBeenCalledTimes(1);
    });

    it("says when the day's limit lets it go on, and offers to once that time has come", async () => {
        const { view, calls } = await open({ step: "LookingUp" });
        vi.useFakeTimers();
        try {
            act(() => view.set(importView({ step: "LookingUp", stop: "DailyLimit", retryAt: Date.now() + 30_000 })));
            expect(screen.getByRole("heading", { name: words.lookUp.dayTitle })).toBeTruthy();
            expect(words.lookUp.dayTitle).not.toContain("today");
            act(() => vi.advanceTimersByTime(29_000));
            expect(screen.queryByRole("button", { name: words.lookUp.goOn })).toBeNull();
            act(() => vi.advanceTimersByTime(1_000));
        } finally {
            vi.useRealTimers();
        }

        await userEvent.click(button(words.lookUp.goOn));

        expect(calls.lookUpAgain).toHaveBeenCalled();
        expect(screen.getByRole("heading", { name: words.lookUp.dayOverTitle })).toBeTruthy();
        expect(button(words.lookUp.useFound)).toBeTruthy();
    });

    it("says in the list of titles too when the day's limit lets it go on", async () => {
        const retryAt = Date.now() + 3_600_000;
        await open({
            step: "Match",
            stop: "DailyLimit",
            retryAt,
            questions: [importQuestion(4, "Later", "unavailable")],
        });
        expect(screen.getByRole("alert").textContent).toContain(words.lookUp.goOnAfter(retryAt));
    });

    it("can be stopped while it runs, and offers to go on once it has stopped", async () => {
        const { view, calls } = await open({ step: "LookingUp", looking: true, asked: 3, asks: 7 });
        expect(text()).toContain(words.lookUp.progress(3, 7));
        await userEvent.click(button(words.lookUp.stop));
        expect(calls.stopLookUp).toHaveBeenCalled();
        act(() => view.set(importView({ step: "LookingUp", stop: "Player", asked: 3, asks: 7 })));
        await userEvent.click(button(words.lookUp.goOn));
        expect(calls.lookUpAgain).toHaveBeenCalled();
    });
});

describe("Which game did you mean", () => {
    const match = {
        step: "Match",
        questions: [
            importQuestion(2, "Ce", "choose", { games: [celeste, hades] }),
            importQuestion(3, "Zzz", "not_found"),
            importQuestion(4, "Later", "unavailable"),
            importQuestion(5, "Later still", "unavailable"),
        ],
    };

    it("tells apart what was not found and what was not looked up", async () => {
        await open(match);
        const bar = document.querySelector(".bd-import-bar__status")?.textContent;
        expect(bar).toContain(words.match.stillOpen(1, 1, 2));
        expect(bar).toContain("2 titles weren’t looked up.");
        expect(bar).toContain(words.match.leftOutIfGoOn(4));
        expect(text()).not.toContain("matched already");
        expect(button(words.match.continueWithout(4))).toBeTruthy();
    });

    it("says that the titles are left out once the player has left the rest out", async () => {
        const leftOut = [2, 3].map((row) => importQuestion(row, `Ce ${row}`, "choose", { leftOut: true }));
        await open({ step: "Match", questions: [...leftOut, importQuestion(4, "Zzz", "not_found")] });
        expect(text()).toContain("2 titles are left out");
        expect(text()).not.toContain("fit more than one game");
        expect(button(`${words.match.chips.choose}, 0`)).toBeTruthy();
    });

    it("counts in the bar what the review will list as left out", async () => {
        const fake = fakeApp();
        listDraft(fake.gameImport.holder).leftOut = [{ row: 9, title: null, reason: "noTitle" }];
        const questions = [
            importQuestion(2, "Ce", "choose", { leftOut: true }),
            importQuestion(3, "Zzz", "not_found"),
            importQuestion(4, "Zelda", "choose", { choice: zelda }),
        ];
        const { view } = await open({ step: "Match", questions }, fake);
        const bar = () => document.querySelector(".bd-import-bar__status")?.textContent;
        expect(bar()).toContain(words.match.leftOutIfGoOn(3));
        expect(button(words.match.continueWithout(3))).toBeTruthy();

        // Nothing waits for an answer, and two are still left out.
        act(() => view.set(importView({ step: "Match", questions: [questions[0], questions[2]] })));
        expect(bar()).toBe(`${words.match.allAnswered} ${words.match.leftOutIfGoOn(2)}`);
        expect(button(words.match.continueWithout(2))).toBeTruthy();
    });

    it("shows that Continue was taken before it puts a long list together", async () => {
        const { calls } = await open(match);
        fireEvent.click(button(words.match.continueWithout(4)));
        expect(button(words.match.continueWithout(4)).getAttribute("aria-busy")).toBe("true");
        expect(calls.next).not.toHaveBeenCalled();
        await waitFor(() => expect(calls.next).toHaveBeenCalledTimes(1));
    });

    it("starts the search of each title empty", async () => {
        const questions = [importQuestion(2, "Zzz", "not_found"), importQuestion(3, "Qqq", "not_found")];
        const { search } = await open({ step: "Match", questions });
        await userEvent.click(button(words.match.searchFor("Zzz")));
        expect(search.clear).toHaveBeenCalledTimes(1);
        await userEvent.click(button(words.match.nextTitle));
        expect(search.clear).toHaveBeenCalledTimes(2);
    });

    it("says that nothing is left once another try has found every title", async () => {
        await open({ step: "Match" });
        expect(screen.getByRole("heading", { name: words.match.doneTitle })).toBeTruthy();
        expect(text()).not.toContain("0 titles");
        expect(button(words.continue)).toBeTruthy();
    });

    it("takes no game for the player, and takes the one pressed or none", async () => {
        const { calls } = await open(match);
        const radios = screen.getAllByRole<HTMLInputElement>("radio");
        expect(radios).toHaveLength(3);
        expect(radios.filter((radio) => radio.checked)).toEqual([]);
        await userEvent.click(screen.getByRole("radio", { name: /Hades/ }));
        expect(calls.choose).toHaveBeenLastCalledWith(2, 2);
        await userEvent.click(screen.getByRole("radio", { name: words.match.leaveIt }));
        expect(calls.choose).toHaveBeenLastCalledWith(2, null);
    });

    it("offers what the search finds as buttons, as a pick closes the search", async () => {
        const { found, calls } = await open(match);
        await userEvent.click(button(words.match.searchAnother));
        act(() => found.set(results(zelda)));
        const answers = screen.getByRole("list", { name: words.match.searchFor("Ce") });
        expect(within(answers).queryByRole("radio")).toBeNull();
        await userEvent.click(within(answers).getByRole("button", { name: /Zelda/ }));
        expect(calls.choose).toHaveBeenLastCalledWith(2, 1);
        expect(document.querySelector(".bd-import-match__search")).toBeNull();
    });
});

describe("The review of a list", () => {
    const listed = {
        step: "Review",
        rows: [listedRow(zelda, "Add", { plays: 2 }), listedRow(hades, "Owned")],
        questions: [
            importQuestion(4, "Zzz", "not_found"),
            importQuestion(5, "Later", "unavailable"),
            importQuestion(6, "Ce", "choose", { games: [celeste] }),
        ],
    };

    it("says what is there already, what stays out and what was joined", async () => {
        await open(listed);
        expect(text()).toContain(words.review.owned(1));
        expect(text()).toContain("3 titles: 1 wasn’t found, 1 wasn’t looked up, 1 you left out.");
        expect(text()).toContain(words.review.joined(1));
        expect(text()).toContain(words.review.onLines(2));
    });

    it("lists the titles left out, and gives one a game found by the search", async () => {
        const { found, calls } = await open(listed);
        await userEvent.click(button(words.review.showLeftOut));
        const rows = () => [...document.querySelectorAll(".bd-import-row__name")].map((name) => name.textContent);
        expect(rows()).toEqual(["Zzz", "Later", "Ce"]);
        await userEvent.click(button(words.match.searchFor("Zzz")));
        act(() => found.set(results(celeste)));
        await userEvent.click(button(/Celeste/));
        expect(calls.choose).toHaveBeenCalledWith(4, 3);
        expect(document.querySelector(".bd-import-match__search")).toBeNull();
    });

    it("changes the game of a row, also of one in the library already", async () => {
        const { found, calls } = await open(listed);
        await userEvent.click(button(words.rowMenu("Zelda")));
        await userEvent.click(button(words.review.changeGame));
        act(() => found.set(results(celeste)));
        await userEvent.click(button(/Celeste/));
        expect(calls.changeGame).toHaveBeenCalledWith(1, 3);
        await userEvent.click(button(new RegExp(words.chips.Owned ?? "")));
        await userEvent.click(button(words.rowMenu("Hades")));
        expect(screen.queryByRole("button", { name: words.changeStatus })).toBeNull();
        expect(screen.queryByRole("button", { name: words.leaveOut })).toBeNull();
        expect(button(words.review.changeGame)).toBeTruthy();
    });

    it("says where a game went that the player cannot see any more", async () => {
        const other = listedRow(game(9, "Outer Wilds", null, "2019"));
        const rows = [listedRow(zelda), other];
        const { view, found } = await open({ ...listed, rows });
        await userEvent.click(button(words.rowMenu("Zelda")));
        await userEvent.click(button(words.review.changeGame));
        act(() => found.set(results(celeste)));
        await userEvent.click(button(/Celeste/));
        // The library is asked about the new game, and then it turns out to be in it.
        act(() => view.set(importView({ ...listed, rows: [listedRow(celeste), other], checking: true })));
        expect(document.activeElement?.getAttribute("aria-label")).toBe(words.rowMenu("Celeste"));
        act(() => view.set(importView({ ...listed, rows: [listedRow(celeste, "Owned"), other] })));
        expect(text()).toContain(words.review.movedTo("Celeste", "Already yours"));
        expect(document.activeElement?.getAttribute("aria-label")).toBe(words.rowMenu("Outer Wilds"));
    });

    it("shows no list's facts for picked games", async () => {
        // The second one was added elsewhere since it was picked, which the review says on its row only.
        const added = { ...listedRow(game(3, "Ico", null, "2001")), imported: null, kind: "Owned" as const };
        await open({ step: "Review", rows: [{ ...listedRow(zelda), imported: null }, added] });
        expect(text()).not.toContain(words.review.ownedTitle);
        await userEvent.click(button(words.rowMenu("Zelda")));
        expect(screen.queryByRole("button", { name: words.review.changeGame })).toBeNull();
    });

    it("says before a long import how long saving takes", async () => {
        const many = Array.from({ length: 1001 }, (_, at) => listedRow(game(at + 10, `Game ${at}`, null, "2017")));
        const { view } = await open({ step: "Review", rows: many });
        expect(text()).toContain(words.review.takes(1));
        act(() => view.set(importView({ step: "Review", rows: many.slice(0, 1000) })));
        expect(text()).not.toContain("Saving takes");
    });

    it("counts the titles without a game as left out, also after saving", async () => {
        const { view, calls } = await open(listed);
        await userEvent.click(button(words.importCount(1)));
        expect(calls.startImport).toHaveBeenCalled();
        act(() => view.set(importView({ step: "Done", rows: listed.rows, imported: 1, places: [] })));
        const facts = screen.getAllByRole("listitem").map((item) => item.textContent);
        expect(facts).toContain(`3 ${words.wereLeftOut}`);
    });
});
