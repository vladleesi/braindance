// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { LoadStatus, MoreKind, SearchPhase } from "braindance";
import { describe, expect, it, vi } from "vitest";
import { authStrings } from "../components/auth/authStrings";
import { importStrings as words } from "../components/import/importStrings";
import { libraryStrings } from "../components/library/libraryStrings";
import { settingsStrings } from "../components/settings/settingsStrings";
import { strings } from "../strings";
import { type FakeApp, fakeApp, game, searchView, sessionView } from "../testing/fakes";
import { importRow, importView } from "../testing/importFakes";
import { type FakeLibrary, libraryResults, libraryView, overviewView } from "../testing/libraryFakes";
import { media } from "../testing/media";
import { nextPopState, renderApp } from "../testing/render";

const zelda = game(1, "Zelda", null, "2017");
const hades = game(2, "Hades", null, "2020");
const celeste = game(3, "Celeste", null, "2018");

/** The import page as Kotlin's [changes] draw it. */
async function open(changes: Parameters<typeof importView>[0] = {}, fake: FakeApp = fakeApp()) {
    fake.gameImport.view.set(importView(changes));
    const page = await renderApp("/library/import", fake);
    return { ...page, ...fake.gameImport };
}

/** Whether the browser would ask before the tab closes. */
function asksBeforeClosing(): boolean {
    const event = new Event("beforeunload", { cancelable: true });
    window.dispatchEvent(event);
    return event.defaultPrevented;
}

const button = (name: string | RegExp) => screen.getByRole("button", { name });
const dialog = () => screen.queryByRole("dialog");

describe("The ways into the import", () => {
    const address = "/library/import";

    it("are in the library's side column and in an empty library", async () => {
        const fake = fakeApp();
        const openLibrary = fake.app.openLibrary;
        fake.app.openLibrary = ((section) => {
            const library = openLibrary(section) as unknown as FakeLibrary;
            library.state.set(
                libraryView({
                    overview: overviewView({ isEmpty: true }),
                    results: libraryResults({ phase: LoadStatus.Empty }),
                }),
            );
            return library as never;
        }) as typeof fake.app.openLibrary;
        await renderApp("/library", fake);
        const links = screen.getAllByRole("link", { name: strings.importGames });
        expect(links.map((link) => link.getAttribute("href"))).toEqual([address, address]);
        expect(screen.getByRole("heading", { name: libraryStrings.emptyTitle })).toBeTruthy();
    });

    it("include a row in Settings on a phone, for someone signed in", async () => {
        media.desktop = false;
        const fake = fakeApp();
        await renderApp("/settings", fake);
        expect(screen.queryByRole("link", { name: new RegExp(strings.importGames) })).toBeNull();
        act(() => fake.session.set(sessionView({ signedIn: true, label: "Ada" })));
        const row = screen.getByRole("link", { name: new RegExp(strings.importGames) });
        expect(row.getAttribute("href")).toBe(address);
        expect(row.textContent).toContain(settingsStrings.importGamesDetail);
    });
});

describe("The import's first step", () => {
    it("offers six platforms and somewhere else, and no way that does not exist yet", async () => {
        const { calls } = await open();
        const names = ["Steam", "PlayStation", "Xbox", "Nintendo Switch", "Epic Games", "GOG"];
        for (const name of names) expect(button(name)).toBeTruthy();
        expect(screen.getByRole("heading", { name: words.elsewhere })).toBeTruthy();
        expect(document.querySelector("main")?.textContent).not.toMatch(/file|paste|connect|undo/i);
        expect(screen.queryByRole("button", { name: words.leave })).toBeNull();
        await userEvent.click(button("Xbox"));
        expect(calls.choosePlatform).toHaveBeenCalledWith("Xbox");
        expect(calls.show).toHaveBeenCalled();
    });

    it("shows a guest the way to sign in, and nothing to pick", async () => {
        await open({ gate: "Guest" });
        expect(screen.getByRole("heading", { name: words.guestTitle })).toBeTruthy();
        expect(screen.getByRole("link", { name: words.signIn }).getAttribute("href")).toBe("/sign-in");
        expect(screen.queryByRole("button", { name: "Steam" })).toBeNull();
    });

    it("names itself once on a phone, in its one h1, whatever keeps it from picking", async () => {
        media.desktop = false;
        const { view } = await open({ gate: "Guest" });
        for (const gate of ["Guest", "SignedOut", "Closed"]) {
            act(() => view.set(importView({ gate, step: "Pick" })));
            const main = within(screen.getByRole("main"));
            expect(main.getAllByText(words.title)).toHaveLength(1);
            expect(main.getByRole("heading", { level: 1 }).textContent).toBe(words.title);
        }
    });

    it("says after a lost session what is saved and that the picks stay", async () => {
        const { view } = await open({ gate: "SignedOut", step: "Pick", picks: [zelda] });
        expect(screen.getByRole("heading", { name: words.signedOutTitle })).toBeTruthy();
        expect(screen.getByText(words.signedOutUnsaved)).toBeTruthy();
        expect(screen.queryByText("Zelda")).toBeNull();
        act(() =>
            view.set(
                importView({
                    gate: "SignedOut",
                    step: "Saving",
                    total: 424,
                    saved: 268,
                    imported: 268,
                    unsureCount: 100,
                }),
            ),
        );
        expect(
            screen.getByText(
                "268 of 424 games were imported. We don’t know yet about 100 games. " +
                    "Sign in again to save the rest. They stay on this page while it is open.",
            ),
        ).toBeTruthy();
    });

    it("says when imports are switched off, but lets a run that is on or done stay", async () => {
        const { view } = await open({ gate: "Closed" });
        expect(screen.getByRole("heading", { name: words.closedTitle })).toBeTruthy();
        act(() => view.set(importView({ gate: "Closed", step: "Stopped", total: 3 })));
        expect(screen.queryByText(/were imported/)).toBeNull();
        act(() => view.set(importView({ gate: "Closed", step: "Stopped", total: 300, saved: 100, imported: 100 })));
        expect(screen.getByText(/100 of 300 games were imported/)).toBeTruthy();
        act(() => view.set(importView({ gate: "Closed", step: "Saving", total: 3 })));
        expect(screen.getByRole("heading", { name: words.savingTitle })).toBeTruthy();
    });

    it("says that the picks are still there when imports are switched off under a draft", async () => {
        const { view } = await open({ gate: "Closed" });
        expect(screen.queryByText(words.picksKept, { exact: false })).toBeNull();
        act(() => view.set(importView({ gate: "Closed", step: "Stopped", total: 3, picks: [zelda] })));
        expect(screen.getByRole("main").textContent).toContain(`${words.closedBody} ${words.picksKept}`);
    });

    it("offers no saving of games that a stop gave up, once signed out", async () => {
        const done = { gate: "SignedOut", step: "Done", total: 300, saved: 100, imported: 100, unsureCount: 100 };
        await open(done);
        const main = screen.getByRole("main").textContent;
        expect(main).toContain("100 of 300 games were imported. We don’t know yet about 100 games.");
        expect(main).not.toContain("Sign in again to save");
    });

    it("does not say that nothing was saved when every game was in the library already", async () => {
        await open({ gate: "SignedOut", step: "Done", total: 3, saved: 3, unchanged: 3 });
        expect(screen.queryByText(words.signedOutStopped)).toBeNull();
        expect(screen.getByRole("main").textContent).toContain(
            "0 of 3 games were imported. 3 were already in your library.",
        );
    });

    it("promises no picks after an import that was stopped before anything was saved", async () => {
        await open({ gate: "SignedOut", step: "Done", total: 3 });
        expect(screen.getByText(words.signedOutStopped)).toBeTruthy();
        expect(screen.getByRole("main").textContent).not.toMatch(/picks|stay on this page/);
    });

    it("adds up what a run that did not finish did to all the games it was to send", async () => {
        const run = { step: "Stopped", total: 8, saved: 6, imported: 2, unchanged: 1, foundAgain: 1, stop: "Other" };
        const { view } = await open({ ...run, unsureCount: 1 });
        const said =
            "2 of 8 games were imported. 1 was already in your library. " +
            "1 may be from this import, because the connection dropped. 2 didn’t get in. " +
            "We don’t know yet about 1 game.";
        expect(screen.getByRole("alert").textContent).toContain(`${said} The other game is still on this page.`);
        act(() => view.set(importView({ ...run, unsureCount: 1, gate: "SignedOut" })));
        expect(screen.getByRole("main").textContent).toContain(`${said} Sign in again to save the rest.`);
        act(() => view.set(importView({ ...run, unsureCount: 1, gate: "Closed" })));
        expect(screen.getByRole("main").textContent).toContain(said);
        act(() => view.set(importView({ step: "Stopped", total: 2, saved: 1, imported: 1, stop: "Other" })));
        expect(screen.getByRole("alert").textContent).toContain(
            "1 of 2 games was imported. The other game is still on this page.",
        );
    });

    it.each([
        [{ saved: 1, total: 1, unchanged: 1 }, "0 of 1 game was imported. 1 was already in your library."],
        [{ saved: 2, total: 2, unchanged: 2 }, "0 of 2 games were imported. 2 were already in your library."],
        [{ unsureCount: 1, total: 1 }, "We don’t know yet whether your game was imported."],
        [{ unsureCount: 2, total: 2 }, "We don’t know yet whether your 2 games were imported."],
        [{ unsureCount: 20, total: 20 }, "We don’t know yet whether your 20 games were imported."],
        [
            { unsureCount: 1, total: 3 },
            "We don’t know yet whether 1 of your 3 games was imported. The other 2 are still",
        ],
        [
            { saved: 1, imported: 1, unsureCount: 1, total: 2 },
            "1 of 2 games was imported. We don’t know yet about 1 game.",
        ],
    ])("says in whole sentences how far a run of %o got", async (progress, said) => {
        await open({ step: "Stopped", stop: "Connection", ...progress });
        expect(screen.getByRole("alert").textContent).toContain(said);
    });

    it("says of one game left that it stays, once signed out", async () => {
        await open({ gate: "SignedOut", step: "Saving", total: 2, saved: 1, imported: 1 });
        expect(screen.getByRole("main").textContent).toContain(
            "Sign in again to save the other game. It stays on this page while it is open.",
        );
    });
});

describe("Picking by cover", () => {
    const picking = {
        step: "Pick",
        platform: "Switch",
        popular: [zelda, hades, celeste],
        picks: [hades],
        owned: [1],
        wishlisted: [3],
    };

    it("marks what is owned, picked and wished for, and toggles the rest", async () => {
        const { calls } = await open(picking);
        const owned = screen.getByRole("checkbox", { name: /Zelda/ });
        expect(owned).toHaveProperty("disabled", true);
        expect(owned.closest("label")?.textContent).toContain(words.inLibrary);
        const picked = screen.getByRole("checkbox", { name: /Hades/ });
        expect(picked).toHaveProperty("checked", true);
        expect(picked.closest("label")?.textContent).toContain(words.picked);
        const wished = screen.getByRole("checkbox", { name: /Celeste/ });
        expect(wished.closest("label")?.textContent).toContain(words.onWishlist);
        await userEvent.click(wished);
        expect(calls.toggle).toHaveBeenCalledWith(3);
        expect(screen.getByText(words.pickedCount(1))).toBeTruthy();
    });

    it("says where the platform shows the games, and warns about PlayStation tokens", async () => {
        await open({ step: "Pick", platform: "PlayStation" });
        expect(screen.getByText("Where do I see my PlayStation games?")).toBeTruthy();
        expect(screen.getByText(/a token works like a password/)).toBeTruthy();
    });

    it("keeps search when the popular games do not load, and shows its answers", async () => {
        const { calls, found, search } = await open({ step: "Pick", platform: "Steam", popularFailed: true });
        expect(screen.getByRole("heading", { name: words.popularFailed })).toBeTruthy();
        await userEvent.click(button(words.loadAgain));
        expect(calls.loadPopular).toHaveBeenCalledOnce();
        await userEvent.type(screen.getByRole("searchbox", { name: words.searchLabel }), "h");
        expect(search.setText).toHaveBeenCalledWith("h");
        act(() => found.set(searchView("hades", SearchPhase.Results, [hades], { complete: true })));
        expect(screen.getByRole("heading", { name: words.found(1, "hades") })).toBeTruthy();
        expect(screen.getByRole("checkbox", { name: /Hades/ })).toBeTruthy();
        act(() => found.set(searchView("qqqq", SearchPhase.Empty)));
        expect(screen.getByRole("heading", { name: words.noGame("qqqq") })).toBeTruthy();
        act(() => found.set(searchView("hades", SearchPhase.Failed)));
        await userEvent.click(button(words.tryAgain));
        expect(search.retry).toHaveBeenCalledOnce();
    });

    it("names the covers as one group of checkboxes, and announces a list that did not come", async () => {
        const picking = { step: "Pick", platform: "PlayStation" };
        const { view, found } = await open({ ...picking, popular: [zelda, hades] });
        const name = screen.getByRole("heading", { level: 2, name: /popular/i }).textContent ?? "";
        expect(within(screen.getByRole("group", { name })).getAllByRole("checkbox")).toHaveLength(2);
        act(() => view.set(importView({ ...picking, popularFailed: true })));
        expect(screen.getByRole("alert").textContent).toContain(words.popularFailed);
        act(() => view.set(importView(picking)));
        act(() => found.set(searchView("zel", SearchPhase.Failed, [])));
        expect(screen.getByRole("alert").textContent).toContain(words.searchFailed);
    });

    it("says that the next games did not load, and asks for them again", async () => {
        const { found, search } = await open({ step: "Pick", platform: "Steam" });
        const failed = { complete: false, more: LoadStatus.Failed };
        act(() => found.set(searchView("hades", SearchPhase.Results, [hades], failed)));
        expect(screen.queryByRole("button", { name: words.loadMore })).toBeNull();
        await userEvent.click(within(screen.getByRole("alert")).getByRole("button", { name: strings.tryAgain }));
        expect(search.retry).toHaveBeenCalledOnce();
    });

    it("brings the failure of a press on Load more into view, where the bar would cover it", async () => {
        const scrolled = vi.fn();
        Element.prototype.scrollIntoView = function (this: Element, to?: boolean | ScrollIntoViewOptions) {
            scrolled(this.textContent, to);
        };
        try {
            const { found } = await open({ step: "Pick", platform: "Steam" });
            const results = (more: MoreKind) =>
                searchView("hades", SearchPhase.Results, [hades], { complete: false, more });
            act(() => found.set(results(MoreKind.Available)));
            await userEvent.click(button(words.loadMore));
            expect(scrolled).not.toHaveBeenCalled();
            act(() => found.set(results(MoreKind.Failed)));
            expect(scrolled).toHaveBeenCalledWith(expect.stringContaining(strings.tryAgain), { block: "nearest" });
            // And again for the failure of a second try.
            await userEvent.click(button(strings.tryAgain));
            act(() => found.set(results(MoreKind.Loading)));
            act(() => found.set(results(MoreKind.Failed)));
            expect(scrolled).toHaveBeenCalledTimes(2);
        } finally {
            Reflect.deleteProperty(Element.prototype, "scrollIntoView");
        }
    });

    it("brings a search's failure and its empty answer into view as they come, not as the page does", async () => {
        const scrolled = vi.fn();
        Element.prototype.scrollIntoView = function (this: Element) {
            scrolled(this.querySelector("h2")?.textContent);
        };
        try {
            const { found } = await open({ step: "Pick", platform: "Steam" });
            expect(scrolled).not.toHaveBeenCalled();
            act(() => found.set(searchView("zel", SearchPhase.Loading, [])));
            act(() => found.set(searchView("zel", SearchPhase.Failed, [])));
            expect(scrolled).toHaveBeenLastCalledWith(words.searchFailed);
            act(() => found.set(searchView("zelq", SearchPhase.Loading, [])));
            act(() => found.set(searchView("zelq", SearchPhase.Empty, [])));
            expect(scrolled).toHaveBeenLastCalledWith(words.noGame("zelq"));
            expect(scrolled).toHaveBeenCalledTimes(2);
        } finally {
            Reflect.deleteProperty(Element.prototype, "scrollIntoView");
        }
    });

    it("calls the games of all time popular games, not the platform's, when that list did not come", async () => {
        await open({ step: "Pick", platform: "PlayStation", popular: [zelda], popularOfAll: true });
        expect(screen.getByRole("heading", { level: 2, name: "Popular games" })).toBeTruthy();
        expect(screen.queryByRole("heading", { name: "Popular on PlayStation" })).toBeNull();
    });

    it("moves focus to the message on each empty Continue, and not when the last pick is taken back", async () => {
        const picking = { step: "Pick", platform: "Steam", popular: [zelda] };
        const { view } = await open(picking);
        const message = () => screen.getByRole("alert");
        await userEvent.click(button(words.continue));
        expect(document.activeElement).toBe(message());
        await userEvent.click(button(words.continue));
        expect(document.activeElement).toBe(message());
        const tile = screen.getByRole("checkbox", { name: /Zelda/ });
        act(() => view.set(importView({ ...picking, picks: [zelda] })));
        expect(screen.queryByRole("alert")).toBeNull();
        tile.focus();
        act(() => view.set(importView(picking)));
        expect(document.activeElement).toBe(tile);
        expect(screen.queryByRole("alert")).toBeNull();
    });

    it("keeps the focus on a game when the one it was on leaves the view of the picks", async () => {
        const picking = { step: "Pick", platform: "Steam", popular: [celeste] };
        const { view } = await open({ ...picking, picks: [zelda, hades] });
        const tile = (name: RegExp) => screen.getByRole("checkbox", { name });
        await userEvent.click(button(words.seeThem));
        await userEvent.click(tile(/Zelda/));
        act(() => view.set(importView({ ...picking, picks: [hades] })));
        expect(document.activeElement).toBe(tile(/Hades/));
        // The last pick takes its view with it, and the popular games are back.
        await userEvent.click(tile(/Hades/));
        act(() => view.set(importView(picking)));
        expect(document.activeElement).toBe(tile(/Celeste/));
    });

    it("gives the focus to the heading when the last pick leaves and no game shows", async () => {
        const picking = { step: "Pick", platform: "Steam" };
        const { view } = await open({ ...picking, picks: [zelda] });
        await userEvent.click(button(words.seeThem));
        await userEvent.click(screen.getByRole("checkbox", { name: /Zelda/ }));
        act(() => view.set(importView(picking)));
        expect(document.activeElement).toBe(screen.getByRole("heading", { level: 2, name: /popular/i }));
    });

    it("gives the focus to the page heading when the popular games, which show instead, did not come", async () => {
        const picking = { step: "Pick", platform: "Steam", popularFailed: true };
        const { view } = await open({ ...picking, picks: [zelda] });
        await userEvent.click(button(words.seeThem));
        await userEvent.click(screen.getByRole("checkbox", { name: /Zelda/ }));
        act(() => view.set(importView(picking)));
        expect(document.activeElement).toBe(screen.getByRole("heading", { level: 1 }));
    });

    it("passes over a game that cannot be picked when the focus looks for one", async () => {
        const picking = { step: "Pick", platform: "Steam", popular: [celeste, hades], owned: [celeste.id] };
        const { view } = await open({ ...picking, picks: [zelda] });
        await userEvent.click(button(words.seeThem));
        await userEvent.click(screen.getByRole("checkbox", { name: /Zelda/ }));
        act(() => view.set(importView(picking)));
        expect(document.activeElement).toBe(screen.getByRole("checkbox", { name: /Hades/ }));
    });

    it("does not bring the view of the picks back with the next pick", async () => {
        const picking = { step: "Pick", platform: "Steam", popular: [celeste] };
        const { view } = await open({ ...picking, picks: [zelda] });
        await userEvent.click(button(words.seeThem));
        act(() => view.set(importView(picking)));
        act(() => view.set(importView({ ...picking, picks: [celeste] })));
        expect(screen.getByRole("heading", { level: 2, name: /popular/i })).toBeTruthy();
        expect(button(words.seeThem)).toBeTruthy();
    });

    it("says that at least one game is needed", async () => {
        const { calls } = await open({ step: "Pick", platform: "Steam" });
        expect(screen.queryByRole("alert")).toBeNull();
        await userEvent.click(button(words.continue));
        expect(calls.next).toHaveBeenCalledOnce();
        expect(screen.getByRole("alert").textContent).toBe(words.pickOne);
        expect(document.activeElement).toBe(screen.getByRole("alert"));
    });
});

describe("The one question", () => {
    it("offers the six statuses as one choice, and asks for an answer", async () => {
        const { calls } = await open({ step: "Where", picks: [zelda, hades] });
        expect(screen.getByRole("heading", { level: 1, name: words.question(2) })).toBeTruthy();
        const choices = screen.getAllByRole("radio");
        expect(choices).toHaveLength(6);
        await userEvent.click(screen.getByRole("radio", { name: /Backlog/ }));
        expect(calls.answer).toHaveBeenCalledWith("backlog");
        await userEvent.click(button(words.continue));
        expect(screen.getByRole("alert").textContent).toBe(words.chooseWhere(2));
        expect(document.activeElement).toBe(screen.getByRole("alert"));
    });
});

describe("The review", () => {
    const review = {
        step: "Review",
        picks: [zelda, hades, celeste],
        rows: [importRow(zelda), importRow(hades, "wishlist", "Add"), importRow(celeste, "completed", "Owned")],
        collectionAudience: "Everyone",
        wishlistAudience: "OnlyYou",
    };

    it("says how long it can be undone and who will see each kind, and imports on a press only", async () => {
        const { calls } = await open(review);
        expect(screen.getByRole("heading", { level: 1, name: words.ready(2) })).toBeTruthy();
        expect(screen.getByText(words.readyLead)).toBeTruthy();
        expect(screen.queryByRole("button", { name: /undo/i })).toBeNull();
        expect(screen.getByText(words.forCollection(1, words.audience.Everyone ?? ""))).toBeTruthy();
        expect(screen.getByText(words.forWishlist(1, words.audience.OnlyYou ?? ""))).toBeTruthy();
        expect(calls.startImport).not.toHaveBeenCalled();
        await userEvent.click(button(words.importCount(2)));
        expect(calls.startImport).toHaveBeenCalledOnce();
    });

    it("changes one game's status, leaves it out, and moves focus back to its menu", async () => {
        const { calls } = await open(review);
        const menu = button(words.rowMenu("Zelda"));
        await userEvent.click(menu);
        await userEvent.click(button(words.changeStatus));
        await userEvent.click(button("Playing"));
        expect(calls.change).toHaveBeenLastCalledWith(1, "playing");
        expect(document.activeElement).toBe(menu);
        await userEvent.click(menu);
        await userEvent.click(button(words.leaveOut));
        expect(calls.change).toHaveBeenLastCalledWith(1, null);
    });

    it("keeps the menu of a wished for game that is set to stay on the wishlist", async () => {
        const rows = [importRow(zelda), importRow(hades, "wishlist", "Owned"), importRow(celeste, "backlog", "Owned")];
        await open({ step: "Review", picks: [zelda, hades, celeste], rows, wishlisted: [hades.id] });
        expect(button(words.rowMenu("Hades"))).toBeTruthy();
        expect(screen.queryByRole("button", { name: words.rowMenu("Celeste") })).toBeNull();
    });

    it("says when the library could not be checked, and waits while it is being checked", async () => {
        const { view } = await open({ ...review, unchecked: true });
        expect(screen.getByRole("alert").textContent).toBe(words.unchecked);
        act(() => view.set(importView({ ...review, checking: true })));
        expect(button(words.importCount(2))).toHaveProperty("disabled", true);
    });

    it("stops an import past the library's room", async () => {
        const { view } = await open({ ...review, held: 4999, newGames: 2, overBy: 1 });
        expect(screen.getByRole("alert").textContent).toContain(words.pastLimit(5000));
        expect(button(words.importCount(2))).toHaveProperty("disabled", true);
        // The count of new games is Kotlin's, which also decides the block: a row on the wishlist may not be one.
        act(() => view.set(importView({ ...review, held: 5000, newGames: 1, overBy: 1 })));
        expect(screen.getByRole("alert").textContent).toContain(words.pastLimitBody(5000, 1, 1));
    });

    it("offers no import when every game is owned or left out", async () => {
        const { view } = await open({ ...review, rows: [importRow(celeste, "completed", "Owned")] });
        expect(screen.getByRole("heading", { level: 1, name: words.allOwnedTitle })).toBeTruthy();
        expect(screen.queryByRole("button", { name: /^Import \d/ })).toBeNull();
        act(() => view.set(importView({ ...review, rows: [importRow(zelda, "completed", "LeftOut")] })));
        expect(screen.getByRole("heading", { level: 1, name: words.nothingTitle })).toBeTruthy();
        expect(screen.getByText(words.nothingLead)).toBeTruthy();
        const mixed = [importRow(zelda, "completed", "LeftOut"), importRow(celeste, "completed", "Owned")];
        act(() => view.set(importView({ ...review, rows: mixed })));
        expect(screen.getByText(words.nothingMixedLead)).toBeTruthy();
        expect(screen.queryByText(words.nothingLead)).toBeNull();
    });
});

// The design update of 2026-12-30 (spec section 9).
describe("The design of the question and the review", () => {
    const statuses = ["Playing", "Completed", "Backlog", "Paused", "Dropped", "Wishlist"];
    const pokemon = game(4, "Pokémon Snap", null, "2021");
    const review = {
        step: "Review",
        picks: [zelda, hades, celeste, pokemon],
        rows: [importRow(zelda), importRow(hades), importRow(celeste, "completed", "Owned"), importRow(pokemon)],
    };
    const rows = () => [...document.querySelectorAll(".bd-import-row__name")].map((name) => name.textContent);
    const content = () => within(document.querySelector(".bd-import__content") as HTMLElement);
    const field = () => content().getByRole("searchbox", { name: words.findLabel });
    const said = () => content().getByRole("status").textContent;

    it("lists the statuses in the menu's order, in the question and in a row's menu", async () => {
        const { view } = await open({ step: "Where", picks: [zelda] });
        const names = screen.getAllByRole("radio").map((radio) => radio.parentElement?.textContent);
        expect(names.map((name) => statuses.find((status) => name?.startsWith(status)))).toEqual(statuses);
        act(() => view.set(importView(review)));
        await userEvent.click(button(words.rowMenu("Zelda")));
        await userEvent.click(button(words.changeStatus));
        const panel = document.querySelector(".bd-import-menu__panel") as HTMLElement;
        const items = within(panel).getAllByRole("button");
        expect(items.map((item) => item.textContent)).toEqual([...statuses, words.dontImport]);
        expect(document.activeElement).toBe(items[0]);
    });

    it("finds a game by its title whatever its case and accents, under the chosen chip", async () => {
        const { search } = await open(review);
        await userEvent.type(field(), "POKEMON");
        expect(rows()).toEqual(["Pokémon Snap"]);
        expect(said()).toBe(words.matches(1, 3));
        await userEvent.clear(field());
        await userEvent.type(field(), "celeste");
        expect(rows()).toEqual([]);
        expect(said()).toBe(words.noTitleHere("celeste", words.chips.Add ?? ""));
        await userEvent.click(button(`${words.chips.Owned}, 1`));
        expect(rows()).toEqual(["Celeste"]);
        await userEvent.clear(field());
        await userEvent.type(field(), "mario");
        expect(said()).toBe(words.noTitle("mario"));
        expect(search.setText).not.toHaveBeenCalled();
    });

    it("has no search and no chips with three games or fewer, and lists them all", async () => {
        await open({ ...review, rows: review.rows.slice(1) });
        expect(content().queryByRole("searchbox")).toBeNull();
        expect(screen.queryByRole("button", { name: /, \d/ })).toBeNull();
        expect(rows()).toEqual(["Hades", "Celeste", "Pokémon Snap"]);
    });

    it("names each chip with its count", async () => {
        const { view } = await open(review);
        expect(button(`${words.chips.Add}, 3`)).toBeTruthy();
        expect(button(`${words.chips.Owned}, 1`)).toBeTruthy();
        // As the board draws it, more than three games have their chips also when they are all of one kind.
        act(() => view.set(importView({ ...review, rows: review.picks.map((pick) => importRow(pick)) })));
        expect(button(`${words.chips.Add}, 4`)).toBeTruthy();
    });

    it("has one title, a question's own, and no heading before it", async () => {
        await open({ step: "Where", picks: [zelda, hades, celeste] });
        const headings = [...document.querySelectorAll("main h1, main h2, main h3")];
        // The only headings after it belong to what may be left empty.
        expect(headings.map((heading) => `${heading.tagName} ${heading.textContent}`)).toEqual([
            `H1 ${words.question(3)}`,
            `H2 ${words.optional.title}`,
            `H3 ${words.optional.heading}`,
        ]);
        // Nothing of the step is read before it, though the summary of the picks shows above it.
        const following = headings[0]?.compareDocumentPosition(button(words.change)) ?? 0;
        expect(following & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    });
});

describe("The review of many games", () => {
    const pokemon = game(4, "Pokémon Snap", null, "2021");
    const picks = [zelda, hades, celeste, pokemon];
    const rowsAs = (...leftOut: number[]) =>
        picks.map((pick) => importRow(pick, "completed", leftOut.includes(pick.id) ? "LeftOut" : "Add"));
    const review = (...leftOut: number[]) => ({ step: "Review", picks, rows: rowsAs(...leftOut) });
    const menu = (name: string) => button(words.rowMenu(name));

    it("moves focus on when the game it was on leaves the list", async () => {
        const { view } = await open(review(2));
        await userEvent.click(menu("Zelda"));
        await userEvent.click(button(words.leaveOut));
        act(() => view.set(importView(review(1, 2))));
        expect(document.activeElement).toBe(menu("Celeste"));
        await userEvent.click(button(`${words.chips.LeftOut}, 2`));
        await userEvent.click(menu("Hades"));
        await userEvent.click(button(words.putBack));
        act(() => view.set(importView(review(1))));
        expect(document.activeElement).toBe(menu("Zelda"));
    });

    it("gives a menu's first choice the focus", async () => {
        await open(review());
        await userEvent.click(menu("Zelda"));
        expect(document.activeElement).toBe(button(words.changeStatus));
    });

    it("gives the focus to the list title when the last game to add is left out and no menu takes its place", async () => {
        // The others are in the library already: their list shows next, and nothing in it has a menu.
        const rows = (first: string) =>
            picks.map((pick) => importRow(pick, "completed", pick === zelda ? first : "Owned"));
        const { view } = await open({ step: "Review", picks, rows: rows("Add") });
        await userEvent.click(menu("Zelda"));
        await userEvent.click(button(words.leaveOut));
        act(() => view.set(importView({ step: "Review", picks, rows: rows("LeftOut") })));
        expect(screen.queryByRole("button", { name: words.rowMenu("Zelda") })).toBeNull();
        expect(document.activeElement).toBe(screen.getByRole("heading", { level: 2, name: words.yourGames }));
    });

    it("opens a game's menu and its statuses as a sheet on a phone", async () => {
        media.desktop = false;
        const { view, calls } = await open(review());
        await userEvent.click(menu("Zelda"));
        const sheet = () => screen.getByRole("dialog", { name: "Zelda" });
        expect(sheet().classList).toContain("bd-modal__panel--sheet");
        await userEvent.click(within(sheet()).getByRole("button", { name: words.changeStatus }));
        await userEvent.click(within(sheet()).getByRole("button", { name: "Playing" }));
        expect(calls.change).toHaveBeenLastCalledWith(1, "playing");
        expect(dialog()).toBeNull();
        expect(document.activeElement).toBe(menu("Zelda"));
        await userEvent.click(menu("Zelda"));
        await userEvent.click(within(sheet()).getByRole("button", { name: words.leaveOut }));
        act(() => view.set(importView(review(1))));
        expect(dialog()).toBeNull();
        expect(document.activeElement).toBe(menu("Hades"));
    });
});

describe("Saving and after", () => {
    it("shows how far it got", async () => {
        await open({ step: "Saving", total: 424, saved: 200 });
        expect(screen.getByRole("progressbar", { name: words.progress(200, 424) })).toBeTruthy();
        expect(screen.getByText(words.keepOpen)).toBeTruthy();
    });

    it("says that nothing changed only when nothing is saved or unsure", async () => {
        const { view, calls } = await open({ step: "Stopped", total: 424, stop: "Connection" });
        expect(screen.getByRole("heading", { level: 1, name: words.unsavedTitle })).toBeTruthy();
        await userEvent.click(button(words.tryAgain));
        expect(calls.saveRest).toHaveBeenCalledOnce();
        const unsure = { step: "Stopped", total: 424, unsure: [zelda], unsureCount: 1, stop: "Connection" };
        act(() => view.set(importView(unsure)));
        expect(screen.getByRole("heading", { level: 1, name: words.connectionTitle })).toBeTruthy();
        expect(screen.getByRole("alert").textContent).toContain(
            "We don’t know yet whether 1 of your 424 games was imported.",
        );
        await userEvent.click(button(words.stopHere));
        expect(calls.stopHere).toHaveBeenCalledOnce();
    });

    it("calls only the games without an answer the ones still on the page", async () => {
        const stopped = { step: "Stopped", total: 150, saved: 100, imported: 40, unchanged: 60, stop: "Connection" };
        const { view } = await open(stopped);
        expect(screen.getByRole("alert").textContent).toContain(
            "40 of 150 games were imported. 60 were already in your library.",
        );
        expect(screen.getByRole("alert").textContent).toContain("The other 50 are still on this page.");
        act(() => view.set(importView({ ...stopped, unsure: [zelda, hades], unsureCount: 2 })));
        expect(screen.getByRole("alert").textContent).toContain("The other 48 are still on this page.");
        act(() => view.set(importView({ ...stopped, gate: "SignedOut" })));
        expect(screen.getByRole("main").textContent).toContain("Sign in again to save the other 50.");
    });

    it("offers the library first after a day's limit, and says how long the picks stay", async () => {
        const retryAt = new Date(2030, 0, 5, 14, 20).getTime();
        await open({ step: "Stopped", total: 424, saved: 100, imported: 100, stop: "DailyLimit", retryAt });
        const library = within(screen.getByRole("main")).getByRole("link", { name: words.goToLibrary });
        expect(library.className).toContain("bd-button--primary");
        expect(button(words.saveRest).className).not.toContain("bd-button--primary");
        expect(screen.getByRole("alert").textContent).toContain(words.picksStay);
    });

    it("says it was our fault only when it was", async () => {
        const { view } = await open({ step: "Stopped", total: 3, stop: "Other" });
        const alert = () => screen.getByRole("alert").textContent;
        expect(alert()).toContain("Something went wrong on our side.");
        for (const stop of ["Connection", "DailyLimit", "SignedOut"]) {
            act(() => view.set(importView({ step: "Stopped", total: 3, stop })));
            expect(alert()).toContain("Your library hasn’t changed, and your 3 games are still on this page.");
            expect(alert()).not.toContain("our side");
        }
    });

    it("says when the rest can be saved after a day's limit", async () => {
        const retryAt = new Date(2030, 0, 5, 14, 20).getTime();
        await open({ step: "Stopped", total: 424, saved: 100, imported: 100, stop: "DailyLimit", retryAt });
        expect(screen.getByRole("heading", { level: 1, name: words.dayLimitTitle })).toBeTruthy();
        expect(screen.getByRole("alert").textContent).toContain("You can save the rest after 2:20 PM on January 5.");
    });

    it("does not ask again about stopping once the rest is being saved", async () => {
        const { view } = await open({ step: "Saving", total: 3 });
        await userEvent.click(button(words.leave));
        expect(dialog()?.textContent).toContain(words.stopBody);
        act(() => view.set(importView({ step: "Stopped", total: 3, stop: "Connection" })));
        expect(dialog()).toBeNull();
        act(() => view.set(importView({ step: "Saving", total: 3 })));
        expect(dialog()).toBeNull();
    });

    it("says how many games a stop left out", async () => {
        await open({ step: "Done", rows: [importRow(zelda)], imported: 1, notImported: 56 });
        expect(screen.getByText(words.wereNotSent, { exact: false }).textContent).toContain("56");
    });

    const heading = () => within(screen.getByRole("main")).getByRole("heading", { level: 1 }).textContent;
    const under = () => document.querySelector(".bd-import-head p")?.textContent;

    it("says once where the games went when they all went to one place", async () => {
        const rows = [importRow(zelda, "backlog"), importRow(hades, "backlog")];
        const places = [{ status: "backlog", games: 2 }];
        const { view } = await open({ step: "Done", rows, imported: 2, places });
        expect(heading()).toBe("2 games imported");
        expect(under()).toBe("They went to Backlog.");
        expect(facts()).toBeUndefined();
        act(() =>
            view.set(importView({ step: "Done", rows, imported: 1, places: [{ status: "wishlist", games: 1 }] })),
        );
        expect(heading()).toBe("1 game imported");
        expect(under()).toBe("It went to your wishlist.");
    });

    it("gives each place its own line, in the order of the status menu", async () => {
        const places = [
            { status: "wishlist", games: 1 },
            { status: "backlog", games: 10 },
            { status: "playing", games: 2 },
        ];
        const { view } = await open({ step: "Done", rows: [importRow(zelda)], imported: 13, places, already: 3 });
        expect(heading()).toBe("13 games imported");
        expect(under()).toBeUndefined();
        expect(facts()).toBe("2 to Playing10 to Backlog1 to your wishlist3 were already in your library");
        // A game that was updated kept its status, so the one place does not take them all.
        const one = [{ status: "backlog", games: 1 }];
        act(() => view.set(importView({ step: "Done", rows: [importRow(zelda)], imported: 2, places: one })));
        expect(under()).toBeUndefined();
        expect(facts()).toBe("1 to Backlog");
    });

    it("does not say that nothing was added while games have no answer", async () => {
        const rows = [importRow(zelda)];
        const { view } = await open({ step: "Done", rows, unsure: [zelda], unsureCount: 1 });
        expect(screen.getByRole("heading", { level: 1, name: words.doneOpen })).toBeTruthy();
        // A game of a finished import without an answer is one the page gave up on, and will not send.
        expect(screen.getByRole("main").textContent).toContain("We won\u2019t send them again.");
        act(() => view.set(importView({ step: "Done", rows, failed: [{ game: zelda, code: null }] })));
        expect(screen.getByRole("heading", { level: 1, name: words.doneOpen })).toBeTruthy();
        act(() => view.set(importView({ step: "Done", rows, failed: [{ game: zelda, code: "library_full" }] })));
        expect(screen.getByRole("heading", { level: 1, name: words.noneImported })).toBeTruthy();
        act(() => view.set(importView({ step: "Done", rows, saved: 3, already: 3 })));
        expect(screen.getByRole("heading", { level: 1, name: words.noneImported })).toBeTruthy();
        expect(facts()).toBe("3 were already in your library");
    });

    // Which games Kotlin then sends, by their ids, is in `ImportRunTest`.
    const facts = () => document.querySelector(".bd-import-facts")?.textContent;

    it("does not say that games were there before when a lost answer leaves that open", async () => {
        const { view } = await open({ step: "Done", rows: [importRow(zelda)], total: 3, saved: 3, foundAgain: 3 });
        expect(heading()).toBe("Import finished");
        expect(facts()).toBe("3 may be from this import, because the connection dropped");
        expect(screen.getByRole("main").textContent).not.toMatch(/already|No games/);
        act(() => view.set(importView({ step: "Done", rows: [importRow(zelda)], imported: 2, foundAgain: 3 })));
        expect(heading()).toBe("2 games imported");
    });

    it("says one game was there already in the singular", async () => {
        await open({ step: "Done", rows: [importRow(zelda)], total: 1, saved: 1, already: 1 });
        expect(facts()).toBe("1 was already in your library");
    });

    it("sums up the games, and offers the unanswered ones again", async () => {
        const { calls } = await open({
            step: "Done",
            rows: [importRow(zelda), importRow(hades), importRow(celeste, "completed", "LeftOut")],
            imported: 1,
            places: [{ status: "backlog", games: 1 }],
            already: 2,
            failed: [{ game: hades, code: null }],
        });
        expect(screen.getByRole("heading", { level: 1, name: words.doneTitle(1) })).toBeTruthy();
        const main = within(screen.getByRole("main"));
        expect(main.getByText("It went to Backlog.")).toBeTruthy();
        expect(main.getByText(words.wereAlready(2), { exact: false })).toBeTruthy();
        expect(main.getByText(words.noReply)).toBeTruthy();
        await userEvent.click(button(words.tryThemAgain(1)));
        expect(calls.retryPostponed).toHaveBeenCalledOnce();
        await userEvent.click(button(words.importMore));
        expect(calls.leave).toHaveBeenCalledOnce();
    });

    it("says which failed games go again when not all of them can", async () => {
        const { calls } = await open({
            step: "Done",
            rows: [importRow(zelda), importRow(hades)],
            total: 2,
            saved: 2,
            failed: [
                { game: zelda, code: "library_full" },
                { game: hades, code: null },
            ],
        });
        await userEvent.click(button("Try the one with no reply again"));
        expect(calls.retryPostponed).toHaveBeenCalledOnce();
    });
});

describe("Leaving the import", () => {
    it("asks first once something is picked, and keeps everything on Keep going", async () => {
        const { calls, router } = await open({ step: "Where", picks: [zelda] });
        await userEvent.click(button(words.leave));
        expect(dialog()?.textContent).toContain(words.leaveBody);
        await userEvent.click(button(words.keepGoing));
        expect(dialog()).toBeNull();
        expect(calls.leave).not.toHaveBeenCalled();
        await userEvent.click(button(words.leave));
        await userEvent.click(button(words.leaveConfirm));
        expect(calls.leave).toHaveBeenCalledOnce();
        expect(router.getLocation().path).toBe("/library");
    });

    it("goes back one step on the browser's Back, and asks on the covers once something is picked", async () => {
        const { calls, view } = await open({ step: "Review", picks: [zelda], rows: [importRow(zelda)] });
        const back = async () => {
            await act(async () => {
                const popped = nextPopState();
                window.history.back();
                await popped;
            });
        };
        await back();
        expect(calls.back).toHaveBeenCalledOnce();
        expect(window.location.pathname).toBe("/library/import");
        act(() => view.set(importView({ step: "Pick", picks: [zelda] })));
        await back();
        expect(dialog()?.textContent).toContain(words.leaveTitle);
        expect(calls.back).toHaveBeenCalledOnce();
    });

    it("asks to stop while saving, and stops only on the answer", async () => {
        const { calls } = await open({ step: "Saving", picks: [zelda], total: 1 });
        await userEvent.click(button(words.leave));
        expect(dialog()?.textContent).toContain(words.stopTitle);
        await userEvent.click(button(words.stopConfirm));
        expect(calls.stop).toHaveBeenCalledOnce();
        expect(calls.leave).not.toHaveBeenCalled();
    });

    it("asks to stop from the Back button of a phone while saving", async () => {
        media.desktop = false;
        const { calls } = await open({ step: "Saving", picks: [zelda], total: 1 });
        await userEvent.click(button(words.back));
        expect(dialog()?.textContent).toContain(words.stopTitle);
        await userEvent.click(button(words.stopConfirm));
        expect(calls.stop).toHaveBeenCalledOnce();
    });

    const running = { step: "Saving", picks: [zelda, hades], total: 300, saved: 100, imported: 100 };

    it("takes the question to stop away when the run stops under it, and asks nothing in its place", async () => {
        const { view, calls } = await open(running);
        await userEvent.click(button(words.leave));
        expect(dialog()?.textContent).toContain(words.stopTitle);
        act(() => view.set(importView({ ...running, step: "Stopped", stop: "Connection" })));
        expect(dialog()).toBeNull();
        expect(calls.leave).not.toHaveBeenCalled();
        expect(calls.stop).not.toHaveBeenCalled();
    });

    it("takes the question away when the session ends under it", async () => {
        const { view } = await open(running);
        await userEvent.click(button(words.leave));
        act(() => view.set(importView({ ...running, gate: "SignedOut", step: "Stopped", unsureCount: 100 })));
        expect(dialog()).toBeNull();
    });

    it("does not bring back a question that a finished run left open", async () => {
        const { view } = await open(running);
        await userEvent.click(button(words.leave));
        act(() => view.set(importView({ step: "Done", picks: [zelda], total: 1, saved: 1, imported: 1 })));
        expect(dialog()).toBeNull();
        await userEvent.click(button(words.importMore));
        act(() => view.set(importView({ step: "Platform" })));
        expect(dialog()).toBeNull();
    });

    it("has the browser ask before closing only while Kotlin says there is something to lose", async () => {
        const fake = fakeApp();
        let loses = false;
        fake.gameImport.calls.warnsBeforeClosing.mockImplementation(() => loses);
        const { view } = await open({ step: "Platform" }, fake);
        expect(asksBeforeClosing()).toBe(false);
        loses = true;
        act(() => view.set(importView({ step: "Pick", picks: [zelda] })));
        expect(asksBeforeClosing()).toBe(true);
        loses = false;
        expect(asksBeforeClosing()).toBe(false);
        act(() => view.set(importView({ step: "Done" })));
        expect(asksBeforeClosing()).toBe(false);
    });
});

describe("Google sign-in while picks wait", () => {
    const sentence = authStrings.auth.importWarning;

    it("says nothing about an import without hidden picks", async () => {
        await renderApp("/sign-in", fakeApp());
        expect(screen.queryByText(sentence)).toBeNull();
    });

    it("says that the picks would be lost when Kotlin holds hidden picks", async () => {
        const fake = fakeApp();
        fake.gameImport.calls.keepsHiddenPicks.mockReturnValue(true);
        await renderApp("/sign-in", fake);
        expect(screen.getByText(sentence)).toBeTruthy();
    });
});
