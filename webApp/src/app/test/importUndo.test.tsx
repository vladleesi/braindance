// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { importStrings } from "../components/import/importStrings";
import { undoStrings as words } from "../components/import/undoStrings";
import { fakeApp } from "../testing/fakes";
import { importView, recentImport, undoView } from "../testing/importFakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const UNTIL = "2027-01-05T10:00:00Z";

/** The import page as Kotlin's [changes] draw it. */
async function open(changes: Parameters<typeof importView>[0] = {}) {
    const fake = fakeApp();
    fake.gameImport.view.set(importView(changes));
    const page = await renderApp("/library/import", fake);
    const show = (next: Parameters<typeof importView>[0]) => act(() => fake.gameImport.view.set(importView(next)));
    return { ...page, ...fake.gameImport, show };
}

const button = (name: string) => screen.getByRole("button", { name });
const noButton = (name: string) => expect(screen.queryByRole("button", { name })).toBeNull();
const dialog = () => screen.getByRole("dialog");
const main = () => screen.getByRole("main").textContent ?? "";
const heading = () => screen.getByRole("heading", { level: 1 });

describe("Recent imports on the first screen", () => {
    it("offers the last one with the date and what can end it sooner", async () => {
        const recent = [recentImport({ added: 421, createdAt: "2026-12-29T12:00:00.000000Z" })];
        const { calls } = await open({ recent });
        expect(screen.getByText(words.last(421, 0))).toBeTruthy();
        expect(main()).toContain(
            "December 29, 2026. Undo it until January 5, 2027. Very large imports after this one can end that sooner.",
        );
        await userEvent.click(button(words.undo));
        expect(dialog().textContent).toContain(
            "421 games leave your library. Games you changed after the import stay.",
        );
        await userEvent.click(within(dialog()).getByRole("button", { name: words.keep }));
        expect(calls.undoImport).not.toHaveBeenCalled();
        expect(document.activeElement).toBe(button(words.undo));
        await userEvent.click(button(words.undo));
        await userEvent.click(within(dialog()).getByRole("button", { name: words.confirm }));
        expect(calls.undoImport).toHaveBeenCalledExactlyOnceWith("first");
    });

    it("says how many games get back what they had", () => {
        expect(words.ask(421, 31)).toBe(
            "421 games leave your library, and 31 games get back what they had. " +
                "Games you changed after the import stay.",
        );
        expect(words.ask(0, 1)).toBe("1 game gets back what it had. Games you changed after the import stay.");
        expect(words.ask(1, 0)).toBe("1 game leaves your library. Games you changed after the import stay.");
    });

    it("continues an undo that was started, without asking again", async () => {
        const { calls } = await open({ recent: [recentImport({ undoStarted: true })] });
        noButton(words.undo);
        expect(main()).toContain("Its undo isn’t finished.");
        await userEvent.click(button(words.resume));
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(calls.undoImport).toHaveBeenCalledExactlyOnceWith("first");
    });

    it("offers nothing for an import the server lets nobody undo", async () => {
        await open({ recent: [recentImport({ undoUntil: null }), recentImport({ id: "old", undoUntil: null })] });
        noButton(words.undo);
        expect(main()).not.toMatch(/undo/i);
    });

    it("calls only the newest import the last one", async () => {
        const recent = [recentImport({ undoUntil: null }), recentImport({ id: "old", added: 2 })];
        await open({ recent });
        expect(screen.getByText(words.earlier(2, 0))).toBeTruthy();
        expect(screen.queryByText(words.last(2, 0))).toBeNull();
        expect(screen.queryByRole("group")).toBeNull();
    });

    it("folds the earlier ones away", async () => {
        await open({ recent: [recentImport(), recentImport({ id: "old", added: 2 })] });
        expect(screen.getByText(words.last(1, 0))).toBeTruthy();
        expect(screen.getByText(words.more(1)).closest("details")?.open).toBe(false);
    });

    it("stays when imports are switched off", async () => {
        await open({ gate: "Closed", recent: [recentImport()] });
        expect(screen.getByRole("heading", { name: importStrings.closedTitle })).toBeTruthy();
        expect(button(words.undo)).toBeTruthy();
    });
});

describe("The result of an import", () => {
    it("offers its undo only when the page was told it can be undone whole", async () => {
        const { show } = await open({ step: "Done", imported: 3 });
        noButton(words.undo);
        show({ step: "Done", imported: 3, result: recentImport({ added: 3 }) });
        expect(screen.getByText(words.notWanted)).toBeTruthy();
        expect(main()).toContain(`${words.offer(UNTIL)} ${words.keptNote}`);
        expect(button(words.undo)).toBeTruthy();
    });
});

describe("The undo screen", () => {
    const recent = [recentImport({ added: 421 })];

    it("shows how far it got, and takes the whole page", async () => {
        const { show } = await open({ step: "Done", recent, undo: undoView({ running: true }) });
        expect(heading().textContent).toBe(words.runningTitle);
        expect(screen.queryByRole("progressbar")).toBeNull();
        expect(screen.queryByRole("navigation", { name: importStrings.stepsNav })).toBeNull();
        expect(screen.queryByRole("button", { name: importStrings.leave })).toBeNull();
        show({ step: "Done", recent, undo: undoView({ running: true, answered: true, undone: 180, remaining: 241 }) });
        expect(screen.getByRole("progressbar", { name: "180 of 421 games" })).toBeTruthy();
        expect(main()).toContain("of 421 games");
    });

    it("names the games that stayed, and does not say that a removed one did", async () => {
        const done = { answered: true, done: true, undone: 417, kept: 4, stayed: ["Elden Ring", "Hades"] };
        const { calls } = await open({ recent, undo: undoView({ ...done, removed: ["Celeste"] }) });
        expect(heading().textContent).toBe(words.doneTitle);
        expect(main()).toContain("417 games are out of your library again.");
        expect(main()).not.toContain("Everything else");
        const stayed = screen.getByText("2 games stayed, because they changed after the import:");
        expect(stayed.nextElementSibling?.textContent).toBe("Elden RingHades");
        const removed = screen.getByText("You had already removed one game:");
        expect(removed.nextElementSibling?.textContent).toBe("Celeste");
        expect(main()).toContain("1 more game was not taken back, because it was changed or removed after the import.");
        await userEvent.click(button(words.again));
        expect(calls.closeUndo).toHaveBeenCalledOnce();
    });

    it("says that games are as before, not out of the library, when the import changed some", async () => {
        const changed = [recentImport({ changed: 31 })];
        await open({ recent: changed, undo: undoView({ answered: true, done: true, undone: 40 }) });
        expect(main()).toContain("40 games are back as before the import. Everything else is as it was.");
    });

    it("says how far a stopped one got, and goes on or keeps the rest", async () => {
        const stopped = { answered: true, undone: 180, remaining: 241, stop: "Connection" };
        const { calls } = await open({ recent, undo: undoView(stopped) });
        expect(heading().textContent).toBe(words.halfTitle);
        expect(screen.getByRole("alert").textContent).toBe(
            `${importStrings.lostConnection}180 of 421 games are out of your library. ` +
                "The other 241 are still in it. Trying again only takes back the rest.",
        );
        await userEvent.click(button(importStrings.tryAgain));
        expect(calls.retryUndo).toHaveBeenCalledOnce();
        await userEvent.click(button(words.keepRest));
        expect(calls.closeUndo).toHaveBeenCalledOnce();
    });

    it("counts at least what an answer named, and nothing about the rest, once a later one was lost", async () => {
        const lost = { answered: true, unsure: true, undone: 499, remaining: 600, stop: "Connection" };
        const { show } = await open({ recent, undo: undoView(lost) });
        expect(heading().textContent).toBe(words.maybeTitle);
        expect(screen.getByRole("alert").textContent).toBe(
            `${importStrings.lostConnection}At least 499 of 1,099 games are out of your library. ` +
                "Trying again only takes back the rest.",
        );
        const changed = [recentImport({ changed: 31 })];
        show({ recent: changed, undo: undoView({ ...lost, undone: 1 }) });
        expect(main()).toContain("At least 1 of 601 games is back as before. Trying again only takes back the rest.");
        // "At least 0" would say nothing.
        show({ recent, undo: undoView({ ...lost, undone: 0 }) });
        expect(main()).toContain(words.unknown);
        expect(main()).not.toContain("At least");
        show({ recent, undo: undoView({ ...lost, unavailable: true }) });
        expect(main()).toContain("At least 499 games were already taken back.");
        expect(main()).not.toContain(words.maybeGone);
        // The one answer was lost, so games may be gone from the library with nothing to count them by.
        show({ recent, undo: undoView({ unsure: true, unavailable: true }) });
        expect(main()).toContain(`${words.gone(0, false)} ${words.maybeGone}`);
    });

    it("does not say that an undo did not finish when only its answer was lost", async () => {
        const { show } = await open({ recent, undo: undoView({ unsure: true, stop: "Connection" }) });
        expect(heading().textContent).toBe("The undo may not have finished");
        // A refusal before any answer took nothing back.
        show({ recent, undo: undoView({ stop: "Other" }) });
        expect(heading().textContent).toBe(words.unknownTitle);
    });

    it("says of one kept game and of many, past the names, that they were not taken back", () => {
        expect(words.stayed(1)).toBe("One game stayed, because it changed after the import:");
        expect(words.others(64)).toBe(
            "64 more games were not taken back, because they were changed or removed after the import.",
        );
    });

    it("stays on screen when imports are switched off meanwhile", async () => {
        const { show } = await open({ step: "Done", recent, undo: undoView({ running: true }) });
        show({ gate: "Closed", step: "Stopped", recent, undo: undoView({ running: true }) });
        expect(heading().textContent).toBe(words.runningTitle);
        expect(screen.queryByText(importStrings.closedTitle)).toBeNull();
    });

    it("has no Back button on a phone while it runs", async () => {
        media.desktop = false;
        const { show } = await open({ recent, undo: undoView({ running: true }) });
        noButton(importStrings.back);
        show({ recent, undo: undoView({ stop: "Connection" }) });
        expect(button(importStrings.back)).toBeTruthy();
    });

    it("announces how far it got", async () => {
        const at = { running: true, answered: true, undone: 180, remaining: 241 };
        await open({ recent, undo: undoView(at) });
        const count = screen.getByText("180").parentElement;
        expect(count?.getAttribute("aria-live")).toBe("polite");
        expect(count?.textContent).toBe("180 of 421 games");
    });

    it("never says that nothing changed when no answer came", async () => {
        await open({ recent, undo: undoView({ stop: "Connection" }) });
        expect(heading().textContent).toBe(words.unknownTitle);
        expect(main()).toContain(words.unknown);
        expect(main()).not.toContain("hasn’t changed");
    });

    it("waits as long as the server says before it can be tried again", async () => {
        const { show } = await open({ recent });
        vi.useFakeTimers();
        try {
            show({ recent, undo: undoView({ stop: "Other", retryAt: Date.now() + 30_000 }) });
            const retry = () => button(importStrings.tryAgain) as HTMLButtonElement;
            expect(retry().disabled).toBe(true);
            expect(main()).toContain("Too many tries. You can go on after");
            act(() => vi.advanceTimersByTime(30_000));
            expect(retry().disabled).toBe(false);
        } finally {
            vi.useRealTimers();
        }
    });

    it("says what the server can no longer take back, and how much already was", async () => {
        const { show } = await open({ recent, undo: undoView({ unavailable: true }) });
        expect(heading().textContent).toBe(words.goneTitle);
        expect(main()).toContain("Your games stay as they are.");
        expect(main()).not.toContain("taken back");
        noButton(importStrings.tryAgain);
        show({ recent, undo: undoView({ unavailable: true, answered: true, undone: 500, remaining: 100 }) });
        expect(main()).toContain("500 games were already taken back.");
    });

    it("moves focus to the heading of each new screen", async () => {
        const { show } = await open({ recent, undo: undoView({ running: true }) });
        show({ recent, undo: undoView({ stop: "Connection" }) });
        expect(document.activeElement).toBe(heading());
    });

    it("tells Kotlin when the page is left", async () => {
        const { calls, router } = await open({ recent, undo: undoView({ running: true }) });
        await act(async () => router.navigate("/library"));
        expect(calls.leftUndo).toHaveBeenCalledOnce();
    });
});
