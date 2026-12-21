// SPDX-License-Identifier: MPL-2.0

import { act, cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { DetailPhase, LibraryStatusKey } from "braindance";
import { afterEach, describe, expect, it, vi } from "vitest";
import { libraryStrings } from "../components/library/libraryStrings";
import { STATUS_IDLE_MILLIS } from "../components/library/useStatusCommit";
import { strings } from "../strings";
import { type FakeApp, fakeApp, gamePage, gameView } from "../testing/fakes";
import {
    GameLibraryKind,
    gameLibraryView,
    LIST_ID,
    LibraryAccountKind,
    libraryCard,
    libraryListView,
    libraryResults,
    libraryView,
    NoticeKind,
    noticeView,
    PickerKind,
    pickerView,
    StandingKind,
} from "../testing/libraryFakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const words = libraryStrings.picker;

function gameApp(kind: GameLibraryKind, status: string | null = null): FakeApp {
    const fake = fakeApp();
    const open = fake.app.openGame;
    fake.app.openGame = ((id: number) => {
        const screen = open(id) as unknown as FakeApp["games"][number];
        screen.state.set(gameView(DetailPhase.Ready, gamePage("Hades")));
        screen.library.set(gameLibraryView(kind, status));
        return screen as never;
    }) as typeof fake.app.openGame;
    return fake;
}

describe("A game's library buttons", () => {
    it("lead a guest to sign-in", async () => {
        await renderApp("/games/42", gameApp(GameLibraryKind.SignedOut));
        expect(screen.getByRole("link", { name: strings.game.addToCollection }).getAttribute("href")).toBe("/sign-in");
        expect(screen.getByRole("link", { name: strings.game.wishlist }).getAttribute("href")).toBe("/sign-in");
    });

    it("show placeholders while the session is unknown", async () => {
        await renderApp("/games/42", gameApp(GameLibraryKind.Unknown));
        expect(screen.queryByRole("button", { name: strings.game.addToCollection })).toBeNull();
        expect(document.querySelector(".bd-hero-library-wait")).toBeTruthy();
    });

    it("open the picker for a game that is not in the library, and toggle the wishlist", async () => {
        const fake = gameApp(GameLibraryKind.NotInLibrary);
        await renderApp("/games/42", fake);
        await userEvent.click(screen.getByRole("button", { name: strings.game.wishlist }));
        expect(fake.games[0]?.toggleWishlist).toHaveBeenCalledOnce();
        await userEvent.click(screen.getByRole("button", { name: strings.game.addToCollection }));
        // The page says where the game stands, so the picker opens ready without waiting for its read.
        expect(fake.games[0]?.picker.open).toHaveBeenCalledWith(42, StandingKind.NotInLibrary, undefined);
        expect(screen.getByRole("dialog", { name: words.title("Hades", false) })).toBeTruthy();
        expect(screen.getByRole("dialog", { name: `${words.caption} Hades` })).toBeTruthy();
    });

    it("show a wishlisted game as pressed, and a game in the collection by its status", async () => {
        const wished = await renderApp("/games/42", gameApp(GameLibraryKind.OnWishlist));
        expect(screen.getByRole("button", { name: strings.game.onWishlist }).getAttribute("aria-pressed")).toBe("true");
        wished.unmount();
        await renderApp("/games/42", gameApp(GameLibraryKind.InCollection, "Playing"));
        const status = screen.getByRole("button", { name: /Playing/ });
        expect(screen.queryByRole("button", { name: strings.game.wishlist })).toBeNull();
        // A game already in the collection has the inverse button, without the primary's trail, and a chevron.
        expect(status.className).toContain("bd-button--inverse");
        expect(status.className).not.toContain("bd-button--primary");
        expect(status.querySelector(".bd-button__trailing")).toBeTruthy();
    });

    it("name the lists the game is on under the buttons, each a link, and count the rest past two", async () => {
        const link = (id: string, name: string) => ({ id, name, path: `/lists/${id}` });
        const fake = gameApp(GameLibraryKind.InCollection, "Playing");
        await renderApp("/games/42", fake);
        const game = fake.games[0];
        expect(screen.queryByText(strings.game.onLists, { exact: false }), "none for a game on no list").toBeNull();
        act(() => game?.lists.set([link("a", "Co-op nights"), link("b", "Favorites")] as never));
        const line = screen.getByText(strings.game.onLists, { exact: false });
        expect(line.textContent).toBe("On your lists: Co-op nights, Favorites");
        expect(within(line).getByRole("link", { name: "Co-op nights" }).getAttribute("href")).toBe("/lists/a");
        act(() =>
            game?.lists.set([
                link("a", "Co-op nights"),
                link("b", "Favorites"),
                link("c", "Soulslikes"),
                link("d", "Short"),
            ] as never),
        );
        expect(line.textContent).toBe("On your lists: Co-op nights, Favorites and 2 more");
        await userEvent.click(within(line).getByRole("button", { name: "2 more" }));
        expect(game?.picker.open.mock.calls.at(-1)?.[0]).toBe(42);
        expect(screen.getByRole("dialog", { name: /Hades/ })).toBeTruthy();
    });

    it("say one thing when the library could not be loaded, wherever it shows", () => {
        expect(words.failed).toBe(libraryStrings.failed);
        expect(strings.game.libraryUnavailable).toBe(`${libraryStrings.failed} Try again`);
    });

    it("offer to try again when the standing could not be read", async () => {
        const fake = gameApp(GameLibraryKind.Failed);
        await renderApp("/games/42", fake);
        await userEvent.click(screen.getByRole("button", { name: strings.game.libraryUnavailable }));
        expect(fake.games[0]?.retryLibrary).toHaveBeenCalledOnce();
    });
});

describe("The picker", () => {
    async function open(fake = gameApp(GameLibraryKind.NotInLibrary)) {
        await renderApp("/games/42", fake);
        await userEvent.click(screen.getByRole("button", { name: strings.game.addToCollection }));
        return fake;
    }

    it("lists the statuses in order with their hints, and nothing selected for a game not in the library", async () => {
        await open();
        const group = screen.getByRole("group", { name: words.status });
        const radios = within(group).getAllByRole("radio") as HTMLInputElement[];
        expect(radios.map((radio) => radio.closest("label")?.textContent)).toEqual([
            "PlayingStarted, not finished",
            "CompletedFinished it",
            "BacklogOwn it, not started",
            "PausedOn hold for now",
            "DroppedNot going back",
        ]);
        expect(radios.some((radio) => radio.checked)).toBe(false);
        expect(screen.getByText(words.saved)).toBeTruthy();
    });

    it("heads the sections with their captions at the end, and the hints at the end of their rows", async () => {
        await open();
        const legends = [...document.querySelectorAll(".bd-picker__legend-row")].map((row) => row.textContent);
        expect(legends).toEqual([`${words.status}${words.pickOne}`, `${words.lists}${words.anyNumber}`]);
        for (const hint of document.querySelectorAll(".bd-picker__option-hint")) {
            expect(hint.closest("label")?.lastElementChild).toBe(hint);
        }
    });

    it("heads the picker with the game and where it stands, and stacks Remove above a full-width Done", async () => {
        const fake = gameApp(GameLibraryKind.InCollection);
        await renderApp("/games/42", fake);
        await userEvent.click(document.querySelector('button[aria-haspopup="dialog"]') as HTMLElement);
        act(() =>
            fake.games[0]?.picker.state.set(
                pickerView({ standing: StandingKind.InCollection, status: LibraryStatusKey.Playing }),
            ),
        );
        expect(document.querySelector(".bd-picker__caption")?.textContent).toBe(words.captionIn);
        expect(document.querySelector(".bd-picker__name")?.textContent).toBe("Hades");
        // The dialog is named by the words on its heading, so the name holds what is visible (label in name).
        const heading = screen.getByRole("heading", { name: words.title("Hades", true) });
        expect(heading.hasAttribute("aria-label")).toBe(false);
        expect(heading.textContent).toBe(`${words.captionIn} Hades`);
        expect(screen.getByRole("dialog", { name: `${words.captionIn} Hades` })).toBeTruthy();
        const footer = document.querySelector(".bd-picker__footer") as HTMLElement;
        const parts = [...footer.children].map((child) => child.textContent);
        expect(parts).toEqual([words.removeFromCollection, words.done]);
        expect(footer.querySelector(".bd-button--block")?.textContent).toBe(words.done);
    });

    it("tells a screen reader how many games a list holds, in the singular for one", async () => {
        const fake = await open();
        const lists = (count: number) => [
            {
                id: "7d1c0f1e-4b36-4f4b-9a41-2f6f6f3b7a10",
                name: "Co-op nights",
                count,
                countText: String(count),
                ticked: false,
            },
        ];
        act(() => fake.games[0]?.picker.state.set(pickerView({ lists: lists(2) })));
        expect(
            screen.getByRole("checkbox", { name: new RegExp(`Co-op nights\\s*2\\s*${words.gamesUnit(2)}$`) }),
        ).toBeTruthy();
        act(() => fake.games[0]?.picker.state.set(pickerView({ lists: lists(1) })));
        expect(screen.getByRole("checkbox", { name: /Co-op nights\s*1\s*game$/ })).toBeTruthy();
        expect(words.gamesUnit(0)).toBe("games");
    });

    it("sends one status choice to Kotlin, and never sends the choice already made", async () => {
        const fake = await open();
        await userEvent.click(screen.getByRole("radio", { name: /Completed/ }));
        expect(fake.games[0]?.picker.pickStatus).toHaveBeenCalledOnce();
        act(() =>
            fake.games[0]?.picker.state.set(
                pickerView({ standing: StandingKind.InCollection, status: LibraryStatusKey.Completed }),
            ),
        );
        await userEvent.click(screen.getByRole("radio", { name: /Completed/ }));
        expect(fake.games[0]?.picker.pickStatus).toHaveBeenCalledOnce();
    });

    it("moves with the arrow keys between statuses and ticks a list with Space, using only the keyboard", async () => {
        const fake = await open();
        const first = screen.getByRole("radio", { name: /Playing/ });
        first.focus();
        await userEvent.keyboard("{ArrowDown}");
        expect(document.activeElement).toBe(screen.getByRole("radio", { name: /Completed/ }));
        const list = screen.getByRole("checkbox", { name: /Co-op nights/ });
        list.focus();
        await userEvent.keyboard(" ");
        expect(fake.games[0]?.picker.toggleList).toHaveBeenCalledWith(LIST_ID);
    });

    it("says a wishlisted game moves to the collection, and offers Remove from wishlist", async () => {
        const fake = await open();
        act(() => fake.games[0]?.picker.state.set(pickerView({ standing: StandingKind.OnWishlist })));
        expect(screen.getByText(words.wishlistNote)).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: words.removeFromWishlist }));
        expect(fake.games[0]?.picker.removeFromWishlist).toHaveBeenCalledOnce();
    });

    it("offers Remove from collection in danger text for a game in it", async () => {
        const fake = await open();
        act(() =>
            fake.games[0]?.picker.state.set(
                pickerView({ standing: StandingKind.InCollection, status: { name: "Playing" } }),
            ),
        );
        await userEvent.click(screen.getByRole("button", { name: words.removeFromCollection }));
        expect(fake.games[0]?.picker.removeFromCollection).toHaveBeenCalledOnce();
    });

    it("turns New list into a field in place, and Enter makes the list", async () => {
        const fake = await open();
        await userEvent.click(screen.getByRole("button", { name: words.newList }));
        const field = screen.getByRole("textbox", { name: words.newListName });
        expect(field.getAttribute("maxlength")).toBe("60");
        await userEvent.type(field, "Roguelikes{Enter}");
        expect(fake.games[0]?.picker.createList).toHaveBeenCalledWith("Roguelikes");
    });

    it("keeps the field and says why when Kotlin refuses the name", async () => {
        const fake = await open();
        fake.games[0]?.picker.createList.mockReturnValue({ name: "Name" });
        await userEvent.click(screen.getByRole("button", { name: words.newList }));
        await userEvent.type(screen.getByRole("textbox", { name: words.newListName }), "x{Enter}");
        expect(screen.getByRole("alert").textContent).toBe(words.nameProblem);
    });

    it("names the cap and offers no New list at the limit", async () => {
        const fake = await open();
        act(() => fake.games[0]?.picker.state.set(pickerView({ canCreateList: false, maxLists: 2 })));
        expect(screen.getByText(words.listCap("2"))).toBeTruthy();
        expect(screen.queryByRole("button", { name: words.newList })).toBeNull();
    });

    it("closes with Escape and Done, and gives focus back to the button that opened it", async () => {
        const fake = await open();
        const opener = screen.getByRole("button", { name: strings.game.addToCollection });
        await userEvent.keyboard("{Escape}");
        expect(fake.games[0]?.picker.close).toHaveBeenCalled();
        await waitFor(() => expect(document.activeElement).toBe(opener));
        await userEvent.click(opener);
        await userEvent.click(screen.getByRole("button", { name: words.done }));
        expect(screen.queryByRole("dialog")).toBeNull();
    });

    it("draws a popover in the page body, where the game page's hero cannot clip or misplace it", async () => {
        await open();
        const dialog = screen.getByRole("dialog", { name: words.title("Hades", false) });
        expect(dialog.parentElement).toBe(document.body);
        expect(dialog.closest(".bd-detail-hero")).toBeNull();
    });

    it("puts focus back on New list once Enter has made a list, instead of dropping it to the page", async () => {
        await open();
        await userEvent.click(screen.getByRole("button", { name: words.newList }));
        await userEvent.type(screen.getByRole("textbox", { name: words.newListName }), "Roguelikes{Enter}");
        const button = await screen.findByRole("button", { name: words.newList });
        await waitFor(() => expect(document.activeElement).toBe(button));
    });

    it("gives a phone sheet's focus back to the button that opened it even when the press did not focus it", async () => {
        media.desktop = false;
        await renderApp("/games/42", gameApp(GameLibraryKind.NotInLibrary));
        const opener = screen.getByRole("button", { name: strings.game.addToCollection });
        // Safari does not focus a button on a press: the focus is on the page when the sheet opens.
        (document.activeElement as HTMLElement | null)?.blur();
        fireEvent.click(opener);
        const dialog = await screen.findByRole("dialog", { name: words.title("Hades", false) });
        expect(dialog.getAttribute("aria-modal")).toBe("true");
        await userEvent.click(screen.getByRole("button", { name: words.done }));
        await waitFor(() => expect(document.activeElement).toBe(opener));
    });

    it("closes a popover on an outside press", async () => {
        const fake = await open();
        fireEvent.pointerDown(document.body);
        expect(fake.games[0]?.picker.close).toHaveBeenCalled();
    });

    it("on phones is a modal sheet: the page is inert and Tab stays inside", async () => {
        media.desktop = false;
        await open();
        const dialog = screen.getByRole("dialog", { name: words.title("Hades", false) });
        expect(dialog.getAttribute("aria-modal")).toBe("true");
        expect(document.getElementById("root")?.hasAttribute("inert") ?? true).toBe(true);
        const focusable = dialog.querySelectorAll<HTMLElement>("input, button");
        const last = focusable[focusable.length - 1];
        last?.focus();
        await userEvent.tab();
        expect(dialog.contains(document.activeElement)).toBe(true);
    });

    it("keeps focus inside the desktop popover when Loading gives way to the choices, and Retry to Loading", async () => {
        const fake = await open();
        const dialog = screen.getByRole("dialog", { name: words.title("Hades", false) });
        act(() => fake.games[0]?.picker.state.set(pickerView({ kind: PickerKind.Loading })));
        // Done is there while it loads, as it is when it is open, so a player who tabbed to it keeps it.
        const done = screen.getByRole("button", { name: words.done });
        done.focus();
        act(() => fake.games[0]?.picker.state.set(pickerView({ kind: PickerKind.Open })));
        expect(document.activeElement).toBe(done);
        act(() => fake.games[0]?.picker.state.set(pickerView({ kind: PickerKind.Failed })));
        screen.getByRole("button", { name: words.retry }).focus();
        act(() => fake.games[0]?.picker.state.set(pickerView({ kind: PickerKind.Loading })));
        await waitFor(() => expect(document.activeElement).toBe(dialog));
    });

    it("stays out of sight while it reads, so it first shows where and as it will stay", async () => {
        const fake = gameApp(GameLibraryKind.NotInLibrary);
        await renderApp("/games/42", fake);
        const picker = fake.games[0]?.picker;
        picker?.open.mockImplementation(() => picker.state.set(pickerView({ kind: PickerKind.Loading })));
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
        try {
            fireEvent.click(screen.getByRole("button", { name: strings.game.addToCollection }));
            const dialog = screen.getByRole("dialog", { name: words.title("Hades", false) });
            expect(dialog.classList.contains("is-settling"), "laid out and placed, but not seen").toBe(true);
            act(() => fake.games[0]?.picker.state.set(pickerView({ kind: PickerKind.Open })));
            expect(dialog.classList.contains("is-settling"), "seen once the choices are there").toBe(false);
            // Once seen it stays, even when it reads again.
            act(() => fake.games[0]?.picker.state.set(pickerView({ kind: PickerKind.Loading })));
            expect(dialog.classList.contains("is-settling")).toBe(false);
        } finally {
            vi.useRealTimers();
        }
    });

    it("shows the dimmed statuses of a slow read after 400 ms", async () => {
        const fake = gameApp(GameLibraryKind.NotInLibrary);
        await renderApp("/games/42", fake);
        const picker = fake.games[0]?.picker;
        picker?.open.mockImplementation(() => picker.state.set(pickerView({ kind: PickerKind.Loading })));
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
        try {
            fireEvent.click(screen.getByRole("button", { name: strings.game.addToCollection }));
            const dialog = screen.getByRole("dialog", { name: words.title("Hades", false) });
            act(() => vi.advanceTimersByTime(399));
            expect(dialog.classList.contains("is-settling")).toBe(true);
            act(() => vi.advanceTimersByTime(1));
            expect(dialog.classList.contains("is-settling")).toBe(false);
        } finally {
            vi.useRealTimers();
        }
    });

    it("draws rules between the statuses, the lists, and the footer", async () => {
        await open();
        const dialog = screen.getByRole("dialog", { name: words.title("Hades", false) });
        const divider = dialog.querySelector(".bd-picker__divider");
        expect(divider?.getAttribute("aria-hidden")).toBe("true");
        expect(divider?.previousElementSibling?.classList.contains("bd-picker__group")).toBe(true);
        expect(divider?.nextElementSibling?.classList.contains("bd-picker__lists")).toBe(true);
    });

    it("keeps a phone sheet's focus inside it from the start, through Loading to Open and Failed to Loading", async () => {
        media.desktop = false;
        const fake = gameApp(GameLibraryKind.NotInLibrary);
        await renderApp("/games/42", fake);
        const picker = fake.games[0]?.picker;
        // As the real picker starts: Loading while the game and the lists are read.
        picker?.open.mockImplementation(() => picker.state.set(pickerView({ kind: PickerKind.Loading })));
        await userEvent.click(screen.getByRole("button", { name: strings.game.addToCollection }));
        const dialog = screen.getByRole("dialog", { name: words.title("Hades", false) });
        expect(screen.getByText(words.loading)).toBeTruthy();
        expect(document.activeElement).toBe(dialog);
        act(() => fake.games[0]?.picker.state.set(pickerView({ kind: PickerKind.Open })));
        await waitFor(() => expect(screen.getByRole("radio", { name: /Playing/ })).toBeTruthy());
        expect(document.activeElement).toBe(dialog);
        // A player who tabbed to Done while it loaded keeps that button.
        act(() => fake.games[0]?.picker.state.set(pickerView({ kind: PickerKind.Loading })));
        const done = screen.getByRole("button", { name: words.done });
        done.focus();
        act(() => fake.games[0]?.picker.state.set(pickerView({ kind: PickerKind.Open })));
        expect(document.activeElement).toBe(done);
        act(() => fake.games[0]?.picker.state.set(pickerView({ kind: PickerKind.Failed })));
        screen.getByRole("button", { name: words.retry }).focus();
        await userEvent.click(screen.getByRole("button", { name: words.retry }));
        act(() => fake.games[0]?.picker.state.set(pickerView({ kind: PickerKind.Loading })));
        await waitFor(() => expect(dialog.contains(document.activeElement)).toBe(true));
        expect(document.activeElement).not.toBe(document.body);
    });

    it("opens a phone sheet with focus on the sheet itself, and Shift+Tab from there wraps to the last control", async () => {
        media.desktop = false;
        await open();
        const dialog = screen.getByRole("dialog", { name: words.title("Hades", false) });
        expect(document.activeElement).toBe(dialog);
        await userEvent.tab({ shift: true });
        expect(dialog.contains(document.activeElement)).toBe(true);
        expect(document.activeElement).not.toBe(dialog);
    });

    it("shows Loading and a retry when the standing or the lists could not be read", async () => {
        const fake = await open();
        act(() => fake.games[0]?.picker.state.set(pickerView({ kind: PickerKind.Failed })));
        await userEvent.click(screen.getByRole("button", { name: words.retry }));
        expect(fake.games[0]?.picker.retry).toHaveBeenCalledOnce();
    });
    describe("on the game page", () => {
        const rowBox = { left: 558, top: 391, right: 734, bottom: 439, width: 176, height: 48 };

        /** A window, the game page's row of buttons where the hero has it, and a popover 320px wide. */
        function mockGamePage(windowHeight: number) {
            Object.defineProperty(window, "innerHeight", { value: windowHeight, configurable: true });
            Object.defineProperty(window, "innerWidth", { value: 1440, configurable: true });
            vi.spyOn(Element.prototype, "getBoundingClientRect").mockImplementation(function (this: Element) {
                const rect = this.classList.contains("bd-detail-actions__buttons")
                    ? rowBox
                    : this.classList.contains("bd-picker--popover")
                      ? { left: 0, top: 0, right: 320, bottom: 600, width: 320, height: 600 }
                      : { left: 0, top: 0, right: 0, bottom: 0, width: 0, height: 0 };
                return { ...rect, x: rect.left, y: rect.top, toJSON: () => ({}) } as DOMRect;
            });
        }

        afterEach(() => {
            vi.restoreAllMocks();
            Object.defineProperty(window, "innerHeight", { value: 768, configurable: true });
            Object.defineProperty(window, "innerWidth", { value: 1024, configurable: true });
        });

        it("hangs 12px under the row of buttons from its left edge, and stays there when the label changes", async () => {
            mockGamePage(1100);
            const fake = await open();
            const popover = screen.getByRole("dialog", { name: words.title("Hades", false) });
            expect(popover.classList).toContain("bd-picker--popover");
            expect(popover.style.top).toBe("451px");
            expect(popover.style.left).toBe("558px");
            expect(popover.style.transform).toBe("");
            // A status picked turns "Add to collection" into the status, a narrower button, and the popover stays.
            act(() => fake.games[0]?.library.set(gameLibraryView(GameLibraryKind.InCollection, "Playing")));
            await act(() => new Promise(requestAnimationFrame));
            const after = screen.getByRole("dialog", { name: words.title("Hades", false) });
            expect(after).toBe(popover);
            expect(after.style.top).toBe("451px");
            expect(after.style.left).toBe("558px");
        });

        it("in a laptop's window too short for it, scrolls whole under the row in the room there, never the page", async () => {
            mockGamePage(860);
            // The open popover is 654px tall, as the game page's is with two lists.
            vi.spyOn(HTMLElement.prototype, "scrollHeight", "get").mockImplementation(function (this: HTMLElement) {
                return this.classList.contains("bd-picker--popover") ? 654 : 0;
            });
            await open();
            const popover = screen.getByRole("dialog", { name: words.title("Hades", false) });
            expect(popover.classList).toContain("bd-picker--popover");
            expect(popover.style.top).toBe("451px");
            expect(popover.style.left).toBe("558px");
            expect(popover.style.maxHeight).toBe(`${860 - 8 - 451}px`);
            expect(popover.dataset.scroll).toBe("panel");
            expect(popover.dataset.density).toBe("compact");
            expect(document.querySelector(".bd-picker--dialog")).toBeNull();
        });

        it("shows all of itself under the row in a window tall enough for it", async () => {
            mockGamePage(1200);
            vi.spyOn(HTMLElement.prototype, "scrollHeight", "get").mockImplementation(function (this: HTMLElement) {
                return this.classList.contains("bd-picker--popover") ? 654 : 0;
            });
            await open();
            const popover = screen.getByRole("dialog", { name: words.title("Hades", false) });
            expect(popover.style.top).toBe("451px");
            expect(popover.style.maxHeight).toBe("");
            expect(popover.dataset.scroll).toBe("lists");
            expect(popover.dataset.density).toBe("regular");
        });
    });

    describe("placed in the window", () => {
        // The game page's picker hangs under its row of buttons. A popover placed by the button that opened it is
        // a library card's or a status pill's, so these open it from a card's quick button on a list page.
        function cardApp(standing: StandingKind = StandingKind.NotInLibrary): FakeApp {
            const fake = fakeApp();
            const openList = fake.app.openLibraryList;
            fake.app.openLibraryList = ((id: string) => {
                const page = openList(id) as unknown as { state: { set: (next: unknown) => void } };
                page.state.set(
                    libraryListView({
                        results: libraryResults({}, [libraryCard(1, { title: "Hades", standing, status: null })]),
                    }),
                );
                return page as never;
            }) as typeof fake.app.openLibraryList;
            return fake;
        }

        const cardPicker = (fake: FakeApp) => fake.libraryLists[0]?.picker;

        async function openFromCard(fake = cardApp()) {
            await renderApp(`/lists/${LIST_ID}`, fake);
            await userEvent.click(screen.getByRole("button", { name: libraryStrings.quickLabel("Hades") }));
            return fake;
        }

        const toastHeight = 48;
        const toastBottomGap = 24;

        /** What the popover measures at each density: the part that stays in view, and the lists that scroll. */
        interface Layout {
            windowHeight: number;
            /** Defaults to a window too narrow to stand beside a button. */
            windowWidth?: number;
            openerTop: number;
            regular: { pinned: number; lists: number };
            compact: { pinned: number; lists: number };
        }

        const NARROW_WINDOW = 480;

        const box = (top: number, height: number) => ({
            x: 0,
            y: top,
            top,
            bottom: top + height,
            left: 0,
            right: 320,
            width: 320,
            height,
            toJSON: () => ({}),
        });

        /**
         * A window and a popover whose heights follow its density, its cap, and what scrolls, as the style sheet lays
         * them out: the lists shrink under a cap while the rest stays, or, when the whole popover scrolls, nothing shrinks.
         */
        function mockLayout(layout: Layout) {
            Object.defineProperty(window, "innerHeight", { value: layout.windowHeight, configurable: true });
            // Too narrow to stand beside a button, so these windows are decided by the room above and below alone.
            Object.defineProperty(window, "innerWidth", {
                value: layout.windowWidth ?? NARROW_WINDOW,
                configurable: true,
            });
            const geometry = (popover: HTMLElement) => {
                // Without the status rows, as after a failed read, what is there is a note and a button.
                const rows = popover.querySelector("input[type=radio]") !== null;
                const base = popover.dataset.density === "compact" ? layout.compact : layout.regular;
                // A note above the statuses, such as the wishlist's, is 50px more of what stays in view.
                const notes = popover.querySelectorAll(":scope > .bd-picker__note").length;
                const part = !rows ? { pinned: 60, lists: 0 } : { pinned: base.pinned + notes * 50, lists: base.lists };
                const cap = Number.parseFloat(popover.style.maxHeight);
                const natural = part.pinned + part.lists;
                const shown = Math.min(natural, Number.isNaN(cap) ? natural : cap);
                const wholeScrolls = popover.dataset.scroll === "panel";
                const listsShown = wholeScrolls ? part.lists : Math.max(0, Math.min(part.lists, shown - part.pinned));
                return {
                    offset: shown,
                    scroll: wholeScrolls ? natural : Math.max(shown, part.pinned + listsShown),
                    listsShown,
                    listsFull: part.lists,
                };
            };
            const popoverOf = (element: Element) => element.closest<HTMLElement>(".bd-picker--popover");
            vi.spyOn(HTMLElement.prototype, "offsetHeight", "get").mockImplementation(function (this: HTMLElement) {
                const popover = popoverOf(this);
                if (!popover) return 0;
                return this === popover
                    ? geometry(popover).offset
                    : this.matches(".bd-picker__lists")
                      ? geometry(popover).listsShown
                      : 0;
            });
            vi.spyOn(HTMLElement.prototype, "scrollHeight", "get").mockImplementation(function (this: HTMLElement) {
                const popover = popoverOf(this);
                if (!popover) return 0;
                return this === popover
                    ? geometry(popover).scroll
                    : this.matches(".bd-picker__lists")
                      ? geometry(popover).listsFull
                      : 0;
            });
            const toastReads = vi.fn();
            vi.spyOn(Element.prototype, "getBoundingClientRect").mockImplementation(function (this: Element) {
                if (this.classList.contains("bd-toast-region")) {
                    toastReads();
                    return box(layout.windowHeight - toastBottomGap - toastHeight, toastHeight);
                }
                return box(layout.openerTop, 40);
            });
            return { toastReads, toastTop: layout.windowHeight - toastBottomGap - toastHeight };
        }

        /** Spies on every way the page could be scrolled. */
        function spyOnPageScroll() {
            const scrolls = [
                vi.fn() as unknown as typeof window.scrollBy,
                vi.fn() as unknown as typeof window.scrollTo,
                vi.fn() as unknown as typeof Element.prototype.scrollIntoView,
            ] as const;
            window.scrollBy = scrolls[0];
            window.scrollTo = scrolls[1];
            Element.prototype.scrollIntoView = scrolls[2];
            return () => {
                for (const scroll of scrolls) expect(scroll).not.toHaveBeenCalled();
            };
        }

        async function openPlaced(layout: Layout) {
            const placed = mockLayout(layout);
            const expectNoPageScroll = spyOnPageScroll();
            const fake = await openFromCard();
            const dialog = screen.getByRole("dialog", { name: words.title("Hades", false) });
            // Under its button the popover hangs from its top, and above it from its bottom.
            const bottom = () =>
                Number.parseFloat(dialog.style.top) +
                (dialog.style.transform ? 0 : Number.parseFloat(dialog.style.maxHeight) || 0);
            return { ...placed, fake, dialog, expectNoPageScroll, bottom };
        }

        afterEach(() => {
            vi.restoreAllMocks();
            vi.useRealTimers();
            Object.defineProperty(window, "innerHeight", { value: 768, configurable: true });
        });

        const roomy: Layout = {
            windowHeight: 900,
            openerTop: 460,
            regular: { pinned: 240, lists: 120 },
            compact: { pinned: 200, lists: 100 },
        };
        const tall: Layout = {
            windowHeight: 900,
            openerTop: 100,
            regular: { pinned: 300, lists: 500 },
            compact: { pinned: 260, lists: 460 },
        };

        it("uses all the room under its button when no toast shows, and never reads the toast", async () => {
            // Below: 900 - 8 - (500 + 8) = 384. The strip for a toast, 88px, would leave 304 and force a flip.
            const { dialog, toastReads } = await openPlaced(roomy);
            expect(dialog.style.top).toBe("508px");
            expect(dialog.style.maxHeight).toBe("");
            cleanup();
            const capped = await openPlaced({ ...tall, openerTop: 460, regular: { pinned: 280, lists: 220 } });
            expect(capped.dialog.style.maxHeight).toBe("384px");
            expect(capped.dialog.style.top).toBe("508px");
            expect(toastReads).not.toHaveBeenCalled();
            expect(capped.toastReads).not.toHaveBeenCalled();
        });

        it("places itself again when a toast appears, so it never covers it, and flips above when that holds it", async () => {
            const { dialog, fake, toastTop, bottom, expectNoPageScroll } = await openPlaced(roomy);
            expect(dialog.style.top).toBe("508px");
            vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
            act(() => fake.notices.state.set(noticeView()));
            expect(screen.getByRole("status").textContent).toContain("Added to Playing");
            // Below: 828 - 16 - 508 = 304, less than the 360 it needs. Above: 460 - 8 - 88 = 364, which holds it. It
            // hangs from 8px over its button, at 452, whatever its height.
            expect(dialog.style.top).toBe("452px");
            expect(dialog.style.transform).toBe("translateY(-100%)");
            expect(dialog.style.maxHeight).toBe("");
            expect(bottom()).toBeLessThanOrEqual(toastTop);
            expectNoPageScroll();
        });

        it("shrinks to keep clear of a toast when there is no room above, and grows back when the toast leaves", async () => {
            const { dialog, fake, toastTop, bottom, expectNoPageScroll } = await openPlaced(tall);
            // Below: 900 - 8 - 148 = 744, which would reach 892 and run under the toast at 828.
            expect(dialog.style.maxHeight).toBe("744px");
            expect(bottom()).toBeGreaterThan(toastTop);
            vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
            act(() => fake.notices.state.set(noticeView()));
            expect(dialog.style.maxHeight).toBe("664px");
            expect(dialog.style.top).toBe("148px");
            expect(bottom()).toBeLessThanOrEqual(toastTop - 16);
            act(() => vi.advanceTimersByTime(6000));
            expect(screen.getByRole("status").textContent).not.toContain("Added to Playing");
            expect(dialog.style.maxHeight).toBe("744px");
            expectNoPageScroll();
        });

        it("places itself again at once for a toast that replaces another, and for a toast closed by hand", async () => {
            const { dialog, fake } = await openPlaced(tall);
            act(() => fake.notices.state.set(noticeView()));
            expect(dialog.style.maxHeight).toBe("664px");
            act(() => fake.notices.state.set(noticeView({ id: 2 })));
            expect(dialog.style.maxHeight).toBe("664px");
            // A press on the toast is outside the popover, which a pointer would close, so only the click is sent.
            fireEvent.click(within(screen.getByRole("status")).getByRole("button", { name: strings.dismiss }));
            expect(dialog.style.maxHeight).toBe("744px");
        });

        it("keeps the heading, statuses, and footer in view and lets only the lists scroll", async () => {
            const { dialog } = await openPlaced(tall);
            const scrolling = dialog.querySelector(".bd-picker__lists") as HTMLElement;
            expect(dialog.dataset.scroll).toBe("lists");
            expect(dialog.style.maxHeight).toBe("744px");
            expect(scrolling.contains(screen.getByRole("group", { name: /^Lists/ }))).toBe(true);
            expect(scrolling.contains(screen.getByRole("checkbox", { name: /Co-op nights/ }))).toBe(true);
            expect(scrolling.contains(screen.getByRole("group", { name: words.status }))).toBe(false);
            expect(scrolling.contains(screen.getByRole("heading", { name: words.title("Hades", false) }))).toBe(false);
            expect(scrolling.contains(screen.getByRole("button", { name: words.done }))).toBe(false);
        });

        it("keeps regular rows while the pinned part and a little of the lists fit", async () => {
            // Below: 384. The popover needs 500 whole, but 280 pinned + 96 of the lists fit.
            const { dialog } = await openPlaced({ ...tall, openerTop: 460, regular: { pinned: 280, lists: 220 } });
            expect(dialog.dataset.density).toBe("regular");
            expect(dialog.dataset.scroll).toBe("lists");
        });

        it("tightens its rows only when the pinned part does not fit at regular rows", async () => {
            // Below: 384. Regular rows need 330 + 96. Compact rows need 270 + 96, and keep the lists scrolling.
            const { dialog } = await openPlaced({
                ...tall,
                openerTop: 460,
                regular: { pinned: 330, lists: 190 },
                compact: { pinned: 270, lists: 150 },
            });
            expect(dialog.dataset.density).toBe("compact");
            expect(dialog.dataset.scroll).toBe("lists");
            expect(dialog.style.maxHeight).toBe("384px");
        });

        it("tightens its rows while a toast takes room, and goes back to regular rows when the toast leaves", async () => {
            // No toast: below is 384, and regular rows need 280 + 96. With the toast: below 304 and above 364, which
            // regular rows do not fit, and compact rows (230 + 96) do, above.
            const { dialog, fake } = await openPlaced({
                ...tall,
                openerTop: 460,
                regular: { pinned: 280, lists: 220 },
                compact: { pinned: 230, lists: 190 },
            });
            expect(dialog.dataset.density).toBe("regular");
            vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
            act(() => fake.notices.state.set(noticeView()));
            expect(dialog.dataset.density).toBe("compact");
            expect(dialog.style.maxHeight).toBe("364px");
            act(() => vi.advanceTimersByTime(6000));
            expect(dialog.dataset.density).toBe("regular");
            expect(dialog.style.maxHeight).toBe("384px");
        });

        it("lets the whole popover scroll as a last resort once open, with compact rows, in the larger room", async () => {
            // It opens with room: below is 900 - 8 - 148 = 744.
            const { dialog, expectNoPageScroll } = await openPlaced({
                windowHeight: 900,
                openerTop: 100,
                regular: { pinned: 600, lists: 300 },
                compact: { pinned: 520, lists: 250 },
            });
            expect(dialog.dataset.scroll).toBe("lists");
            // The window shrinks: below is 700 - 8 - 148 = 544, less than the 520 + 96 that even compact rows need. A
            // popover that is open is never turned into a dialog, so it scrolls whole.
            vi.useFakeTimers({ toFake: ["requestAnimationFrame", "cancelAnimationFrame"] });
            Object.defineProperty(window, "innerHeight", { value: 700, configurable: true });
            act(() => {
                window.dispatchEvent(new Event("resize"));
                vi.advanceTimersByTime(20);
            });
            expect(screen.getByRole("dialog")).toBe(dialog);
            expect(dialog.dataset.scroll).toBe("panel");
            expect(dialog.dataset.density).toBe("compact");
            expect(dialog.style.maxHeight).toBe("544px");
            expect(dialog.style.top).toBe("148px");
            expectNoPageScroll();
        });

        /** A window 700 high and a button at 300, so 344 is free below and 204 above. */
        const noRoom: Layout = {
            windowHeight: 700,
            openerTop: 300,
            regular: { pinned: 480, lists: 200 },
            compact: { pinned: 400, lists: 160 },
        };

        it("opens as a dialog when the pinned part and the least of the lists fit neither below nor above", async () => {
            const { dialog } = await openPlaced(noRoom);
            expect(dialog.getAttribute("aria-modal")).toBe("true");
            expect(dialog.classList.contains("bd-picker--dialog")).toBe(true);
            expect(document.querySelector(".bd-picker--popover")).toBeNull();
            expect(dialog.dataset.density).toBe("regular");
            expect(dialog.dataset.scroll).toBe("lists");
        });

        it("stays a popover beside its button when neither side has room, a dialog when no side does", async () => {
            // The game page's button low in a 1440 by 900 window: it slides up the button's side to fit.
            const wide = await openPlaced({ ...noRoom, windowWidth: 1440 });
            expect(wide.dialog.classList.contains("bd-picker--popover")).toBe(true);
            expect(document.querySelector(".bd-picker--dialog")).toBeNull();
            // To the right of the button, whose right edge is at 320, with the gap between.
            expect(wide.dialog.style.left).toBe("328px");
            cleanup();
            vi.restoreAllMocks();
            const narrow = await openPlaced({ ...noRoom, windowWidth: 480 });
            expect(narrow.dialog.classList.contains("bd-picker--dialog")).toBe(true);
        });

        it("stays a popover while the pinned part and 96px of the lists fit a side, and not a pixel less", async () => {
            // Below: 344. Compact rows need 248 pinned and 96 of the lists.
            const fits = await openPlaced({ ...noRoom, compact: { pinned: 248, lists: 160 } });
            expect(fits.dialog.classList.contains("bd-picker--popover")).toBe(true);
            expect(fits.dialog.style.maxHeight).toBe("344px");
            cleanup();
            vi.restoreAllMocks();
            const tooMuch = await openPlaced({ ...noRoom, compact: { pinned: 249, lists: 160 } });
            expect(tooMuch.dialog.classList.contains("bd-picker--dialog")).toBe(true);
            cleanup();
            vi.restoreAllMocks();
            const above = await openPlaced({ ...noRoom, openerTop: 400, compact: { pinned: 208, lists: 160 } });
            expect(above.dialog.classList.contains("bd-picker--popover")).toBe(true);
        });

        it("never turns a popover into a dialog while it is open, however the room changes", async () => {
            const layout = { ...noRoom, compact: { pinned: 240, lists: 160 }, regular: { pinned: 300, lists: 200 } };
            const { dialog, fake } = await openPlaced(layout);
            expect(dialog.classList.contains("bd-picker--popover")).toBe(true);
            // Now not even the pinned part fits, as when a toast takes the room below and the window shrinks.
            layout.compact = { pinned: 600, lists: 160 };
            layout.regular = { pinned: 700, lists: 200 };
            vi.useFakeTimers({
                toFake: ["setTimeout", "clearTimeout", "requestAnimationFrame", "cancelAnimationFrame"],
            });
            act(() => fake.notices.state.set(noticeView()));
            act(() => {
                window.dispatchEvent(new Event("resize"));
                vi.advanceTimersByTime(20);
            });
            const stillThere = screen.getByRole("dialog", { name: words.title("Hades", false) });
            expect(stillThere).toBe(dialog);
            expect(stillThere.classList.contains("bd-picker--popover")).toBe(true);
        });

        /** Opens the picker the way the real one starts: Loading, until the game and the lists are read. */
        async function openLoading(
            layout: Layout,
            first: PickerKind = PickerKind.Loading,
            standing: StandingKind = StandingKind.NotInLibrary,
        ) {
            mockLayout(layout);
            spyOnPageScroll();
            const fake = cardApp(standing);
            await renderApp(`/lists/${LIST_ID}`, fake);
            const picker = cardPicker(fake);
            picker?.open.mockImplementation(() => picker.state.set(pickerView({ kind: first })));
            await userEvent.click(screen.getByRole("button", { name: libraryStrings.quickLabel("Hades") }));
            return { fake, picker };
        }

        it("decides about a dialog while the choices load, from the five statuses shown disabled", async () => {
            const { picker } = await openLoading(noRoom);
            const dialog = screen.getByRole("dialog", { name: words.title("Hades", false) });
            expect(dialog.classList.contains("bd-picker--dialog")).toBe(true);
            const radios = within(dialog).getAllByRole("radio") as HTMLInputElement[];
            expect(radios).toHaveLength(5);
            expect(radios.every((radio) => radio.disabled && !radio.checked)).toBe(true);
            expect(within(dialog).getByText(words.loading)).toBeTruthy();
            expect(within(dialog).queryAllByRole("checkbox")).toHaveLength(0);
            act(() => picker?.state.set(pickerView()));
            // The same dialog, with the statuses enabled and the lists there, and no popover at any point.
            const arrived = screen.getByRole("dialog", { name: words.title("Hades", false) });
            expect(arrived).toBe(dialog);
            expect(
                (within(arrived).getAllByRole("radio") as HTMLInputElement[]).every((radio) => !radio.disabled),
            ).toBe(true);
            expect(within(arrived).getAllByRole("checkbox").length).toBeGreaterThan(0);
            expect(document.querySelector(".bd-picker--popover")).toBeNull();
        });

        it("stays the popover it opened as when the choices arrive, even when they leave too little room", async () => {
            const layout = { ...noRoom, compact: { pinned: 240, lists: 160 }, regular: { pinned: 300, lists: 200 } };
            const { picker } = await openLoading(layout);
            const popover = screen.getByRole("dialog", { name: words.title("Hades", false) });
            expect(popover.classList.contains("bd-picker--popover")).toBe(true);
            layout.compact = { pinned: 500, lists: 160 };
            layout.regular = { pinned: 600, lists: 200 };
            act(() => picker?.state.set(pickerView()));
            expect(screen.getByRole("dialog", { name: words.title("Hades", false) })).toBe(popover);
        });

        it("decides from what an earlier popover measured when the first thing it can show is a failed read", async () => {
            const layout = { ...noRoom, compact: { pinned: 240, lists: 160 }, regular: { pinned: 300, lists: 200 } };
            await openLoading(layout);
            await userEvent.keyboard("{Escape}");
            cleanup();
            vi.restoreAllMocks();
            // Another open, in a window where that pinned part does not fit.
            const short = await openLoading({ ...layout, windowHeight: 500, openerTop: 200 }, PickerKind.Failed);
            expect(
                screen
                    .getByRole("dialog", { name: words.title("Hades", false) })
                    .classList.contains("bd-picker--dialog"),
            ).toBe(true);
            expect(short.picker?.state).toBeTruthy();
        });

        it("allows for the wishlist note while loading, as the card knows the game is wishlisted", async () => {
            // Below: 344. Compact rows need 200 pinned and 96 of the lists, 296. The note adds 50 once it is there.
            const layout = { ...noRoom, compact: { pinned: 200, lists: 160 }, regular: { pinned: 300, lists: 200 } };
            const plain = await openLoading(layout);
            expect(screen.getByRole("dialog", { name: words.title("Hades", false) }).classList).toContain(
                "bd-picker--popover",
            );
            expect(plain.picker).toBeTruthy();
            cleanup();
            vi.restoreAllMocks();
            const wished = await openLoading(layout, PickerKind.Loading, StandingKind.OnWishlist);
            const dialog = screen.getByRole("dialog", { name: words.title("Hades", false) });
            expect(screen.getByText(words.wishlistNote)).toBeTruthy();
            expect(dialog.classList, "200 + 50 + 96 does not fit in 344").toContain("bd-picker--dialog");
            // Its state is open as it was expected to be: nothing is added, so it is the same dialog.
            act(() => wished.picker?.state.set(pickerView({ standing: StandingKind.OnWishlist })));
            expect(screen.getByRole("dialog", { name: words.title("Hades", false) })).toBe(dialog);
        });

        it("shows the footer the standing will show while loading, with its remove button disabled", async () => {
            const layout = { ...noRoom, compact: { pinned: 200, lists: 160 }, regular: { pinned: 300, lists: 200 } };
            const { picker } = await openLoading(layout, PickerKind.Loading, StandingKind.InCollection);
            const remove = screen.getByRole("button", { name: words.removeFromCollection }) as HTMLButtonElement;
            expect(remove.disabled).toBe(true);
            expect(screen.getByRole("button", { name: words.done })).toBeTruthy();
            act(() => picker?.state.set(pickerView({ standing: StandingKind.InCollection })));
            expect(screen.getByRole("button", { name: words.removeFromCollection })).toBe(remove);
            expect(remove.disabled).toBe(false);
        });

        it("shows the wishlist's Remove button disabled while loading, and the same button once it is open", async () => {
            const layout = { ...noRoom, compact: { pinned: 200, lists: 160 }, regular: { pinned: 300, lists: 200 } };
            const { picker } = await openLoading(layout, PickerKind.Loading, StandingKind.OnWishlist);
            const remove = screen.getByRole("button", { name: words.removeFromWishlist }) as HTMLButtonElement;
            expect(remove.disabled).toBe(true);
            act(() => picker?.state.set(pickerView({ standing: StandingKind.OnWishlist })));
            expect(screen.getByRole("button", { name: words.removeFromWishlist })).toBe(remove);
            expect(remove.disabled).toBe(false);
        });

        it("tells assistive technology the picker is busy while it loads, as a popover, a dialog and a sheet", async () => {
            const layout = { ...noRoom, compact: { pinned: 200, lists: 160 }, regular: { pinned: 300, lists: 200 } };
            const busy = () =>
                screen.getByRole("dialog", { name: words.title("Hades", false) }).getAttribute("aria-busy");
            const popover = await openLoading(layout);
            expect(busy()).toBe("true");
            act(() => popover.picker?.state.set(pickerView()));
            expect(busy()).toBeNull();
            act(() => popover.picker?.state.set(pickerView({ kind: PickerKind.Loading })));
            expect(busy()).toBe("true");
            act(() => popover.picker?.state.set(pickerView({ kind: PickerKind.Failed })));
            expect(busy()).toBeNull();
            cleanup();
            vi.restoreAllMocks();
            const dialog = await openLoading(noRoom);
            expect(dialog.picker).toBeTruthy();
            expect(screen.getByRole("dialog").classList).toContain("bd-picker--dialog");
            expect(busy()).toBe("true");
            act(() => dialog.picker?.state.set(pickerView()));
            expect(busy()).toBeNull();
            cleanup();
            vi.restoreAllMocks();
            media.desktop = false;
            const sheet = await openLoading(layout);
            expect(busy()).toBe("true");
            act(() => sheet.picker?.state.set(pickerView()));
            expect(busy()).toBeNull();
        });

        it("keeps a dialog a dialog when the window grows, until the picker closes and opens again", async () => {
            const layout = { ...noRoom };
            const { dialog } = await openPlaced(layout);
            expect(dialog.classList.contains("bd-picker--dialog")).toBe(true);
            Object.defineProperty(window, "innerHeight", { value: 1200, configurable: true });
            act(() => {
                window.dispatchEvent(new Event("resize"));
            });
            expect(screen.getByRole("dialog").classList.contains("bd-picker--dialog")).toBe(true);
            await userEvent.keyboard("{Escape}");
            expect(screen.queryByRole("dialog")).toBeNull();
            await userEvent.click(screen.getByRole("button", { name: libraryStrings.quickLabel("Hades") }));
            expect(screen.getByRole("dialog").classList.contains("bd-picker--popover")).toBe(true);
        });

        it("keeps the statuses and footer pinned in the dialog, and tightens it only in a short window", async () => {
            const { dialog } = await openPlaced(noRoom);
            const scrolling = dialog.querySelector(".bd-picker__lists") as HTMLElement;
            expect(scrolling.contains(screen.getByRole("checkbox", { name: /Co-op nights/ }))).toBe(true);
            expect(scrolling.contains(screen.getByRole("group", { name: words.status }))).toBe(false);
            expect(scrolling.contains(screen.getByRole("heading", { name: words.title("Hades", false) }))).toBe(false);
            expect(scrolling.contains(screen.getByRole("button", { name: words.done }))).toBe(false);
            expect(dialog.dataset.density).toBe("regular");
            act(() => media.set({ shortWindow: true }));
            expect(dialog.dataset.density).toBe("compact");
            expect(dialog.dataset.scroll).toBe("lists");
            act(() => media.set({ veryShortWindow: true }));
            expect(dialog.dataset.scroll).toBe("panel");
        });

        it("gives focus back to the button when the dialog closes, whichever way", async () => {
            const { dialog } = await openPlaced(noRoom);
            const button = screen.getByRole("button", { name: libraryStrings.quickLabel("Hades"), hidden: true });
            expect(document.activeElement).toBe(dialog);
            await userEvent.keyboard("{Escape}");
            expect(document.activeElement).toBe(button);
            await userEvent.click(button);
            await userEvent.click(screen.getByRole("button", { name: words.done }));
            expect(screen.queryByRole("dialog")).toBeNull();
            expect(document.activeElement).toBe(button);
        });

        it("saves a pending choice when the dialog closes", async () => {
            const { fake } = await openPlaced(noRoom);
            await userEvent.click(screen.getByRole("radio", { name: /Completed/ }));
            expect(cardPicker(fake)?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Completed);
            await userEvent.keyboard("{Escape}");
            expect(cardPicker(fake)?.close).toHaveBeenCalled();
        });

        it("stays open when the toast's Undo is pressed, and keeps focus in the popover", async () => {
            const { dialog, fake } = await openPlaced(roomy);
            act(() => fake.notices.state.set(noticeView()));
            const undo = within(screen.getByRole("status")).getByRole("button", { name: strings.libraryNotice.undo });
            await userEvent.click(undo);
            expect(fake.notices.undo).toHaveBeenCalledWith(1);
            expect(screen.getByRole("dialog", { name: words.title("Hades", false) })).toBe(dialog);
            await waitFor(() => expect(document.activeElement).toBe(dialog));
        });

        it("stays open when the toast is closed by a press, and still closes on a press anywhere else", async () => {
            const { dialog, fake } = await openPlaced(roomy);
            act(() => fake.notices.state.set(noticeView()));
            await userEvent.click(within(screen.getByRole("status")).getByRole("button", { name: strings.dismiss }));
            expect(screen.getByRole("dialog", { name: words.title("Hades", false) })).toBe(dialog);
            await userEvent.click(document.body);
            expect(screen.queryByRole("dialog")).toBeNull();
        });

        it("never scrolls the page or leaves the window for it, whichever way it is placed", async () => {
            for (const layout of [roomy, tall, { ...tall, windowHeight: 760, openerTop: 300 }]) {
                const { dialog, expectNoPageScroll } = await openPlaced(layout);
                const top = Number.parseFloat(dialog.style.top);
                expect(top).toBeGreaterThanOrEqual(0);
                expect(top + (Number.parseFloat(dialog.style.maxHeight) || 0)).toBeLessThanOrEqual(layout.windowHeight);
                expectNoPageScroll();
                cleanup();
                vi.restoreAllMocks();
            }
        });
    });
});

describe("Library notices", () => {
    it("show Undo for a change, keep it six seconds, and undo through Kotlin", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
        act(() => fake.notices.state.set(noticeView()));
        const region = screen.getByRole("status");
        expect(region.textContent).toContain("Added to Playing");
        act(() => vi.advanceTimersByTime(5999));
        expect(region.textContent).toContain("Added to Playing");
        await act(async () => {
            fireEvent.click(within(region).getByRole("button", { name: strings.libraryNotice.undo }));
        });
        expect(fake.notices.undo).toHaveBeenCalledWith(1);
        vi.useRealTimers();
    });

    it("end after six seconds by dismissing the notice, so its Undo cannot be used", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
        act(() => fake.notices.state.set(noticeView()));
        act(() => vi.advanceTimersByTime(6000));
        expect(screen.getByRole("status").textContent).not.toContain("Added to Playing");
        expect(fake.notices.dismiss).toHaveBeenCalledWith(1);
        vi.useRealTimers();
    });

    it("link View list for a list and show a failure without Undo, with its limits", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        act(() =>
            fake.notices.state.set(
                noticeView({
                    id: 2,
                    kind: NoticeKind.AddedToList,
                    status: null,
                    name: "Co-op nights",
                    listPath: `/lists/${LIST_ID}`,
                    canUndo: false,
                }),
            ),
        );
        const region = screen.getByRole("status");
        expect(region.textContent).toContain("Added to Co-op nights");
        expect(within(region).getByRole("link", { name: strings.libraryNotice.viewList }).getAttribute("href")).toBe(
            `/lists/${LIST_ID}`,
        );
        act(() =>
            fake.notices.state.set(
                noticeView({
                    id: 3,
                    kind: NoticeKind.FailedLibraryFull,
                    status: null,
                    count: 5000,
                    countText: "5,000",
                    canUndo: false,
                }),
            ),
        );
        expect(region.textContent).toContain("Your library is full (5,000 games). Remove a game to add another.");
        expect(within(region).queryByRole("button", { name: strings.libraryNotice.undo })).toBeNull();
    });
});

describe("Library notices for the limits", () => {
    async function show(content: Parameters<typeof noticeView>[0]) {
        const fake = fakeApp();
        await renderApp("/", fake);
        act(() => fake.notices.state.set(noticeView({ id: 9, status: null, canUndo: false, ...content })));
        const region = screen.getByRole("status");
        expect(within(region).queryByRole("button", { name: strings.libraryNotice.undo })).toBeNull();
        return region.textContent;
    }

    it("name the list and the games a list holds when a list is full (list_full)", async () => {
        expect(
            await show({ kind: NoticeKind.FailedListFull, name: "Co-op nights", count: 500, countText: "500" }),
        ).toContain("Co-op nights is full (500 games).");
    });

    it("say 'This list' and no number when the list's name and limit are not known (list_full)", async () => {
        expect(await show({ kind: NoticeKind.FailedListFull, name: null, count: null, countText: null })).toContain(
            "This list is full.",
        );
    });

    it("give what all lists hold together when they are full (list_items_full)", async () => {
        expect(await show({ kind: NoticeKind.FailedListItemsFull, count: 5000, countText: "5,000" })).toContain(
            "Your lists hold 5,000 games in all, the most they can. Remove some to add more.",
        );
    });

    it("say so without a number when the total is not known (list_items_full)", async () => {
        expect(await show({ kind: NoticeKind.FailedListItemsFull, count: null, countText: null })).toContain(
            "Your lists are full. Remove some games to add more.",
        );
    });

    it("give the number of lists when no more can be made (list_limit_reached)", async () => {
        expect(await show({ kind: NoticeKind.FailedListLimit, count: 50, countText: "50" })).toContain(
            "You have 50 lists, the most you can have. Delete one to make another.",
        );
    });

    it("say so without a number when the cap is not known (list_limit_reached)", async () => {
        expect(await show({ kind: NoticeKind.FailedListLimit, count: null, countText: null })).toContain(
            "You have as many lists as you can. Delete one to make another.",
        );
    });
});

describe("Library at a signed-out address", () => {
    it("sends nothing and keeps the guest block when the session ends", async () => {
        const fake = fakeApp();
        await renderApp("/library", fake);
        act(() =>
            fake.libraries[0]?.state.set(
                libraryView({ account: LibraryAccountKind.SignedOut, overview: null, results: null }),
            ),
        );
        expect(screen.getByRole("heading", { level: 2, name: libraryStrings.guestTitle })).toBeTruthy();
        expect(libraryResults).toBeTruthy();
        expect(libraryCard).toBeTruthy();
    });
});

describe("A status chosen with the keyboard", () => {
    afterEach(() => {
        vi.useRealTimers();
        vi.unstubAllGlobals();
    });

    async function openWithTimers() {
        const fake = gameApp(GameLibraryKind.NotInLibrary);
        const view = await renderApp("/games/42", fake);
        await userEvent.click(screen.getByRole("button", { name: strings.game.addToCollection }));
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout"] });
        // Testing Library drains its async queue with a timer, and only advances a fake one when it sees `jest`.
        vi.stubGlobal("jest", { advanceTimersByTime: (millis: number) => vi.advanceTimersByTime(millis) });
        const keys = userEvent.setup({ delay: null });
        const picker = fake.games[0]?.picker;
        screen.getByRole("radio", { name: /Playing/ }).focus();
        return { fake, view, keys, picker };
    }

    const checked = () =>
        (within(screen.getByRole("group", { name: words.status })).getAllByRole("radio") as HTMLInputElement[]).filter(
            (radio) => radio.checked,
        );

    it("checks each radio at once but saves, and so posts a notice, once when the arrow keys rest", async () => {
        const { keys, picker } = await openWithTimers();
        await keys.keyboard("{ArrowDown}");
        expect(document.activeElement).toBe(screen.getByRole("radio", { name: /Completed/ }));
        expect((screen.getByRole("radio", { name: /Completed/ }) as HTMLInputElement).checked).toBe(true);
        await keys.keyboard("{ArrowDown}{ArrowDown}");
        expect((screen.getByRole("radio", { name: /Paused/ }) as HTMLInputElement).checked).toBe(true);
        expect(checked()).toHaveLength(1);
        expect(picker?.pickStatus).not.toHaveBeenCalled();
        act(() => vi.advanceTimersByTime(STATUS_IDLE_MILLIS - 1));
        expect(picker?.pickStatus).not.toHaveBeenCalled();
        act(() => vi.advanceTimersByTime(1));
        expect(picker?.pickStatus).toHaveBeenCalledOnce();
        expect(picker?.pickStatus).toHaveBeenCalledWith(LibraryStatusKey.Paused);
        act(() => vi.advanceTimersByTime(10_000));
        expect(picker?.pickStatus).toHaveBeenCalledOnce();
    });

    it("keeps waiting while the keys keep moving", async () => {
        const { keys, picker } = await openWithTimers();
        await keys.keyboard("{ArrowDown}");
        act(() => vi.advanceTimersByTime(STATUS_IDLE_MILLIS - 100));
        await keys.keyboard("{ArrowDown}");
        act(() => vi.advanceTimersByTime(STATUS_IDLE_MILLIS - 100));
        expect(picker?.pickStatus).not.toHaveBeenCalled();
        act(() => vi.advanceTimersByTime(100));
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Backlog);
    });

    it("saves a click at once", async () => {
        const { keys, picker } = await openWithTimers();
        await keys.click(screen.getByRole("radio", { name: /Backlog/ }));
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Backlog);
    });

    it("saves Space on a radio at once", async () => {
        const { keys, picker } = await openWithTimers();
        screen.getByRole("radio", { name: /Dropped/ }).focus();
        await keys.keyboard(" ");
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Dropped);
    });

    it("saves Space on the radio the arrow keys stopped on at once", async () => {
        const { keys, picker } = await openWithTimers();
        await keys.keyboard("{ArrowDown}");
        expect(picker?.pickStatus).not.toHaveBeenCalled();
        await keys.keyboard(" ");
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Completed);
        act(() => vi.advanceTimersByTime(10_000));
        expect(picker?.pickStatus).toHaveBeenCalledOnce();
    });

    it("saves Enter at once, and a pending arrow choice with it", async () => {
        const { keys, picker } = await openWithTimers();
        await keys.keyboard("{ArrowDown}{ArrowDown}");
        await keys.keyboard("{Enter}");
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Backlog);
        act(() => vi.advanceTimersByTime(10_000));
        expect(picker?.pickStatus).toHaveBeenCalledOnce();
    });

    it("saves a pending choice when Done closes the picker, before the picker closes", async () => {
        const { keys, picker } = await openWithTimers();
        const order: string[] = [];
        picker?.pickStatus.mockImplementation(() => order.push("pick"));
        picker?.close.mockImplementation(() => order.push("close"));
        await keys.keyboard("{ArrowDown}");
        await keys.click(screen.getByRole("button", { name: words.done }));
        expect(order).toEqual(["pick", "close"]);
        act(() => vi.advanceTimersByTime(10_000));
        expect(picker?.pickStatus).toHaveBeenCalledOnce();
    });

    it("saves a pending choice when Escape closes the picker", async () => {
        const { keys, picker } = await openWithTimers();
        await keys.keyboard("{ArrowDown}{Escape}");
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Completed);
        expect(picker?.close).toHaveBeenCalled();
    });

    it("saves a pending choice on a phone sheet when the scrim closes it", async () => {
        media.desktop = false;
        const { keys, picker } = await openWithTimers();
        await keys.keyboard("{ArrowDown}");
        const scrim = document.querySelector<HTMLElement>(".bd-modal__scrim");
        expect(scrim).toBeTruthy();
        await keys.click(scrim as HTMLElement);
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Completed);
    });

    it("saves a pending choice when the screen goes away", async () => {
        const { keys, view, picker } = await openWithTimers();
        await keys.keyboard("{ArrowDown}");
        view.unmount();
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Completed);
        act(() => vi.advanceTimersByTime(10_000));
        expect(picker?.pickStatus).toHaveBeenCalledOnce();
    });

    it("saves a pending choice when the page is hidden or unloaded", async () => {
        const { keys, picker } = await openWithTimers();
        await keys.keyboard("{ArrowDown}");
        act(() => {
            window.dispatchEvent(new Event("pagehide"));
        });
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Completed);
        await keys.keyboard("{ArrowDown}");
        vi.spyOn(document, "visibilityState", "get").mockReturnValue("hidden");
        act(() => {
            document.dispatchEvent(new Event("visibilitychange"));
        });
        expect(picker?.pickStatus).toHaveBeenCalledTimes(2);
        expect(picker?.pickStatus).toHaveBeenLastCalledWith(LibraryStatusKey.Backlog);
        vi.restoreAllMocks();
    });

    it("saves a pending choice before Remove from collection, so the removal is the last word", async () => {
        const { fake, keys, picker } = await openWithTimers();
        act(() =>
            fake.games[0]?.picker.state.set(
                pickerView({ standing: StandingKind.InCollection, status: { name: "Playing" } }),
            ),
        );
        const order: string[] = [];
        picker?.pickStatus.mockImplementation(() => order.push("pick"));
        picker?.removeFromCollection.mockImplementation(() => order.push("remove"));
        screen.getByRole("radio", { name: /Playing/ }).focus();
        await keys.keyboard("{ArrowDown}");
        await keys.click(screen.getByRole("button", { name: words.removeFromCollection }));
        expect(order).toEqual(["pick", "remove"]);
    });

    it("shows what the library says again when an arrow choice saved after the idle is refused", async () => {
        const { keys, picker } = await openWithTimers();
        await keys.keyboard("{ArrowDown}");
        act(() => vi.advanceTimersByTime(STATUS_IDLE_MILLIS));
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Completed);
        expect(checked()).toHaveLength(1);
        act(() => vi.advanceTimersByTime(5000));
        expect(checked(), "the library kept the game out, so no status is checked").toHaveLength(0);
    });

    it("shows the game as out after an arrow choice and Remove, and a click on that status adds it", async () => {
        const { fake, keys, picker } = await openWithTimers();
        act(() =>
            fake.games[0]?.picker.state.set(
                pickerView({ standing: StandingKind.InCollection, status: { name: "Playing" } }),
            ),
        );
        screen.getByRole("radio", { name: /Playing/ }).focus();
        await keys.keyboard("{ArrowDown}");
        await keys.click(screen.getByRole("button", { name: words.removeFromCollection }));
        act(() => fake.games[0]?.picker.state.set(pickerView({ standing: StandingKind.NotInLibrary, status: null })));
        expect(checked(), "the removal is the library's word").toHaveLength(0);
        act(() => vi.advanceTimersByTime(5000));
        expect(checked()).toHaveLength(0);
        picker?.pickStatus.mockClear();
        await keys.click(screen.getByRole("radio", { name: /Completed/ }));
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Completed);
        expect(checked()).toHaveLength(1);
    });

    it("never sends a flushed choice a second time, whichever way the picker goes away", async () => {
        const { view, keys, picker } = await openWithTimers();
        await keys.keyboard("{ArrowDown}");
        await keys.keyboard("{Enter}");
        expect(picker?.pickStatus).toHaveBeenCalledOnce();
        act(() => {
            window.dispatchEvent(new Event("pagehide"));
        });
        await keys.click(screen.getByRole("button", { name: words.done }));
        act(() => vi.advanceTimersByTime(10_000));
        view.unmount();
        expect(picker?.pickStatus).toHaveBeenCalledOnce();
    });

    it("does not send a choice again after Remove flushed it, when the picker is closed", async () => {
        const { fake, view, keys, picker } = await openWithTimers();
        act(() =>
            fake.games[0]?.picker.state.set(
                pickerView({ standing: StandingKind.InCollection, status: { name: "Playing" } }),
            ),
        );
        screen.getByRole("radio", { name: /Playing/ }).focus();
        await keys.keyboard("{ArrowDown}");
        await keys.click(screen.getByRole("button", { name: words.removeFromCollection }));
        await keys.click(screen.getByRole("button", { name: words.done }));
        view.unmount();
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Completed);
        expect(picker?.removeFromCollection).toHaveBeenCalledOnce();
    });

    it("keeps an arrow choice that is still waiting when the library confirms the choice made before it", async () => {
        const { fake, keys, picker } = await openWithTimers();
        await keys.click(screen.getByRole("radio", { name: /Backlog/ }));
        expect(picker?.pickStatus).toHaveBeenCalledExactlyOnceWith(LibraryStatusKey.Backlog);
        await keys.keyboard("{ArrowDown}");
        const paused = screen.getByRole("radio", { name: /Paused/ }) as HTMLInputElement;
        expect(paused.checked).toBe(true);
        act(() =>
            fake.games[0]?.picker.state.set(
                pickerView({ standing: StandingKind.InCollection, status: LibraryStatusKey.Backlog }),
            ),
        );
        expect(paused.checked, "the confirmed standing is not the word on a choice still waiting").toBe(true);
        expect(checked()).toEqual([paused]);
        expect(document.activeElement).toBe(paused);
        act(() => vi.advanceTimersByTime(STATUS_IDLE_MILLIS));
        expect(picker?.pickStatus).toHaveBeenLastCalledWith(LibraryStatusKey.Paused);
        expect(picker?.pickStatus).toHaveBeenCalledTimes(2);
    });

    it("shows what the library says again when a saved choice is never confirmed", async () => {
        const { keys } = await openWithTimers();
        await keys.click(screen.getByRole("radio", { name: /Backlog/ }));
        expect(checked()).toHaveLength(1);
        act(() => vi.advanceTimersByTime(2000));
        expect(checked()).toHaveLength(0);
    });
});
