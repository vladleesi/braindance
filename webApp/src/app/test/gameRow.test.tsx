// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { DetailPhase, LibraryStatusKey } from "braindance";
import { afterEach, describe, expect, it, vi } from "vitest";
import { shareStrings } from "../components/browse/share";
import { gameStrings } from "../components/detail/detailStrings";
import { libraryStrings } from "../components/library/libraryStrings";
import { strings } from "../strings";
import { type FakeApp, gamePage, gameView } from "../testing/fakes";
import { gameApp } from "../testing/gameApp";
import { GameLibraryKind, gameLibraryView, pickerView, StandingKind } from "../testing/libraryFakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const words = libraryStrings.hero;
const picker = libraryStrings.picker;

const link = (id: string, name: string) => ({ id, name, path: `/lists/${id}` });

/** The pill that opens the status part: the white button, named by what it will do. */
const white = (name: RegExp | string) => screen.getByRole("button", { name });

afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
});

describe("Your row on a game's page", () => {
    describe("for a guest", () => {
        it("leads every pill to sign-in and says so under the row, with no picker and no lists line", async () => {
            const fake = gameApp(GameLibraryKind.SignedOut);
            await renderApp("/games/42", fake);
            for (const name of [gameStrings.addToCollection, gameStrings.wishlist, words.addToList]) {
                expect(screen.getByRole("link", { name }).getAttribute("href"), name).toBe("/sign-in");
            }
            const note = screen.getByText(words.signedOut, { exact: false });
            expect(note.textContent).toBe(`${words.signedOut} ${words.signIn} ${words.signInTail}`);
            expect(within(note).getByRole("link", { name: words.signIn }).getAttribute("href")).toBe("/sign-in");
            expect(screen.queryByRole("dialog")).toBeNull();
            expect(screen.queryByText(gameStrings.onLists, { exact: false })).toBeNull();
        });
    });

    it.each([
        ["for a guest", GameLibraryKind.SignedOut, null],
        ["before a choice", GameLibraryKind.NotInLibrary, null],
        ["on the wishlist", GameLibraryKind.OnWishlist, null],
    ])(
        "slices Add to collection %s, the same button in every state until the game is in the collection",
        async (_, kind, status) => {
            await renderApp("/games/42", gameApp(kind, status));
            const pill = document.querySelector(".bd-game-pill--inverse") as HTMLElement;
            expect(pill.className).toContain("bd-game-pill--add");
            expect(pill.textContent).toBe(gameStrings.addToCollection);
            // It is the only pill of the row that carries the trail.
            expect(document.querySelectorAll(".bd-game-pill--add")).toHaveLength(1);
        },
    );

    it("draws the status of a game in the collection plain, with no trail", async () => {
        await renderApp("/games/42", gameApp(GameLibraryKind.InCollection, "Playing"));
        const pill = document.querySelector(".bd-game-pill--inverse") as HTMLElement;
        expect(pill.className).not.toContain("bd-game-pill--add");
        expect(document.querySelector(".bd-game-pill--add")).toBeNull();
    });

    describe("while the account's answer is not here", () => {
        it("keeps two placeholders in the pills' sizes, with no Share and no buttons", async () => {
            await renderApp("/games/42", gameApp(GameLibraryKind.Unknown));
            expect(document.querySelectorAll(".bd-game-row .bd-game-wait")).toHaveLength(2);
            expect(screen.queryByRole("button", { name: gameStrings.addToCollection })).toBeNull();
            expect(screen.queryByRole("button", { name: /Share/ })).toBeNull();
        });

        it("offers to try again when the standing could not be read", async () => {
            const fake = gameApp(GameLibraryKind.Failed);
            await renderApp("/games/42", fake);
            await userEvent.click(screen.getByRole("button", { name: gameStrings.libraryUnavailable }));
            expect(fake.games[0]?.retryLibrary).toHaveBeenCalledOnce();
        });
    });

    describe("before a choice", () => {
        it("shows the white Add to collection, Wishlist, Add to list, and Share, in that order", async () => {
            await renderApp("/games/42", gameApp(GameLibraryKind.NotInLibrary));
            const row = document.querySelector(".bd-game-row__pills") as HTMLElement;
            const names = [...row.querySelectorAll("button")].map((button) => button.textContent);
            expect(names).toEqual([
                gameStrings.addToCollection,
                gameStrings.wishlist,
                words.addToList,
                shareStrings.share,
            ]);
            const button = white(words.chooseStatus);
            expect(button.textContent).toBe(gameStrings.addToCollection);
            expect(button.getAttribute("aria-haspopup")).toBe("dialog");
            expect(button.getAttribute("aria-expanded")).toBe("false");
        });

        it("toggles the wishlist in place: one button keeps its node and focus, and only its state changes", async () => {
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            const pill = screen.getByRole("button", { name: gameStrings.addToWishlist });
            expect(pill.getAttribute("aria-pressed")).toBe("false");
            expect(pill.textContent).toBe(gameStrings.wishlist);
            pill.focus();
            await userEvent.click(pill);
            expect(fake.games[0]?.toggleWishlist).toHaveBeenCalledOnce();
            act(() => fake.games[0]?.library.set(gameLibraryView(GameLibraryKind.OnWishlist)));
            // The visible words are the name, so speech control can say them.
            const on = screen.getByRole("button", { name: gameStrings.onWishlist });
            expect(on, "the same element").toBe(pill);
            expect(on.getAttribute("aria-pressed")).toBe("true");
            expect(on.hasAttribute("aria-label")).toBe(false);
            expect(screen.queryByRole("button", { name: gameStrings.addToWishlist })).toBeNull();
            expect(document.activeElement, "the focus stays").toBe(pill);
            await userEvent.click(pill);
            expect(fake.games[0]?.toggleWishlist).toHaveBeenCalledTimes(2);
            act(() => fake.games[0]?.library.set(gameLibraryView(GameLibraryKind.NotInLibrary)));
            expect(screen.getByRole("button", { name: gameStrings.addToWishlist })).toBe(pill);
            expect(pill.getAttribute("aria-pressed")).toBe("false");
            expect(document.activeElement).toBe(pill);
        });

        it("keeps the sliced Add to collection through both states of the wishlist", async () => {
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            const add = white(words.chooseStatus);
            act(() => fake.games[0]?.library.set(gameLibraryView(GameLibraryKind.OnWishlist)));
            expect(white(words.chooseStatus), "not replaced by a status button").toBe(add);
            expect(add.textContent).toBe(gameStrings.addToCollection);
            expect(add.className).toContain("bd-game-pill--add");
        });
    });

    describe("on the wishlist", () => {
        it("keeps Add to collection, named by what it does and not as a wishlist state", async () => {
            await renderApp("/games/42", gameApp(GameLibraryKind.OnWishlist));
            const button = white(words.chooseStatus);
            expect(button.textContent).toBe(gameStrings.addToCollection);
            expect(button.className).toContain("bd-game-pill--add");
            expect(button.getAttribute("aria-haspopup")).toBe("dialog");
        });

        it("shows the filled heart pill after Add to collection, with the lists pill and Share after it", async () => {
            await renderApp("/games/42", gameApp(GameLibraryKind.OnWishlist));
            const row = document.querySelector(".bd-game-row__pills") as HTMLElement;
            expect([...row.querySelectorAll("button")].map((button) => button.textContent)).toEqual([
                gameStrings.addToCollection,
                gameStrings.onWishlist,
                words.addToList,
                shareStrings.share,
            ]);
        });
    });

    describe("when the wishlist pill leaves", () => {
        it("moves the focus to the white button when the game enters the collection while the pill has it", async () => {
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            screen.getByRole("button", { name: gameStrings.addToWishlist }).focus();
            act(() => fake.games[0]?.library.set(gameLibraryView(GameLibraryKind.InCollection, "Playing")));
            expect(screen.queryByRole("button", { name: gameStrings.addToWishlist })).toBeNull();
            const status = white(words.inCollection(strings.libraryNotice.status.Playing));
            await waitFor(() => expect(document.activeElement).toBe(status));
        });

        it("never takes the focus from anything else", async () => {
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            const lists = screen.getByRole("button", { name: words.addToList });
            lists.focus();
            act(() => fake.games[0]?.library.set(gameLibraryView(GameLibraryKind.InCollection, "Playing")));
            expect(document.activeElement).toBe(lists);
        });

        it("leaves the focus alone when the pill goes for another reason than the collection", async () => {
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            screen.getByRole("button", { name: gameStrings.addToWishlist }).focus();
            act(() => fake.games[0]?.library.set(gameLibraryView(GameLibraryKind.SignedOut)));
            expect(document.activeElement, "the browser's own fallback").toBe(document.body);
        });

        it("does nothing for a press that began on the pill before the game entered the collection", async () => {
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            const pill = screen.getByRole("button", { name: gameStrings.addToWishlist });
            await userEvent.pointer({ keys: "[MouseLeft>]", target: pill });
            act(() => fake.games[0]?.library.set(gameLibraryView(GameLibraryKind.InCollection, "Playing")));
            await userEvent.pointer({ keys: "[/MouseLeft]", target: pill });
            expect(fake.games[0]?.toggleWishlist).not.toHaveBeenCalled();
            expect(screen.queryByRole("dialog")).toBeNull();
        });
    });

    describe("reading the game again", () => {
        const visibility = (state: "visible" | "hidden") => {
            Object.defineProperty(document, "visibilityState", { configurable: true, get: () => state });
            document.dispatchEvent(new Event("visibilitychange"));
        };

        afterEach(() => {
            Reflect.deleteProperty(document, "visibilityState");
        });

        it("starts when the pointer or the focus shows intent on the wishlist pill, as on the other pills", async () => {
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            const prefetch = fake.games[0]?.picker.prefetch;
            prefetch?.mockClear();
            fireEvent.pointerDown(screen.getByRole("button", { name: gameStrings.addToWishlist }));
            expect(prefetch).toHaveBeenCalledWith(42);
            prefetch?.mockClear();
            screen.getByRole("button", { name: gameStrings.addToWishlist }).focus();
            expect(prefetch).toHaveBeenCalledWith(42);
        });

        it("starts when the tab becomes visible again, for the game shown, and not when it is hidden", async () => {
            const fake = gameApp(GameLibraryKind.OnWishlist);
            await renderApp("/games/42", fake);
            const prefetch = fake.games[0]?.picker.prefetch;
            prefetch?.mockClear();
            act(() => visibility("hidden"));
            expect(prefetch).not.toHaveBeenCalled();
            act(() => visibility("visible"));
            expect(prefetch).toHaveBeenCalledOnce();
            expect(prefetch).toHaveBeenCalledWith(42);
        });

        it("follows an edition switch, and stops when the page goes", async () => {
            const fake = gameApp(GameLibraryKind.OnWishlist);
            const { unmount } = await renderApp("/games/42", fake);
            const game = fake.games[0] as FakeApp["games"][number];
            const prefetch = game.picker.prefetch;
            (game as { libraryGameId: number }).libraryGameId = 43;
            act(() => game.state.set(gameView(DetailPhase.Ready, gamePage("Hades", { releaseId: 43, id: 43 }))));
            prefetch.mockClear();
            act(() => visibility("visible"));
            expect(prefetch).toHaveBeenCalledOnce();
            expect(prefetch).toHaveBeenCalledWith(43);
            unmount();
            prefetch.mockClear();
            act(() => visibility("visible"));
            expect(prefetch).not.toHaveBeenCalled();
        });
    });

    describe("in the collection", () => {
        it("names the status on the white button, with the lists line, and offers no Wishlist", async () => {
            const fake = gameApp(GameLibraryKind.InCollection, "Playing");
            await renderApp("/games/42", fake);
            const button = white(words.inCollection(strings.libraryNotice.status.Playing));
            expect(button.textContent).toBe(strings.libraryNotice.status.Playing);
            expect(button.className).toContain("bd-game-pill--inverse");
            expect(screen.queryByRole("button", { name: gameStrings.addToWishlist })).toBeNull();
            expect(screen.queryByText(gameStrings.onLists, { exact: false }), "none for a game on no list").toBeNull();
            act(() => fake.games[0]?.lists.set([link("a", "Co-op nights"), link("b", "Favorites")] as never));
            const line = screen.getByText(gameStrings.onLists, { exact: false });
            expect(line.textContent).toBe("On your lists: Co-op nights, Favorites");
            expect(within(line).getByRole("link", { name: "Co-op nights" }).getAttribute("href")).toBe("/lists/a");
        });
    });

    describe("the lists line", () => {
        const four = [link("a", "Co-op nights"), link("b", "Favorites"), link("c", "Soulslikes"), link("d", "Short")];

        it("names two lists, then +2 more, which opens the rest in place with the focus on its pill", async () => {
            const fake = gameApp(GameLibraryKind.InCollection, "Playing");
            await renderApp("/games/42", fake);
            act(() => fake.games[0]?.lists.set(four as never));
            const line = screen.getByText(gameStrings.onLists, { exact: false });
            expect(within(line).getAllByRole("link")).toHaveLength(2);
            const more = within(line).getByRole("button", { name: words.moreLists(2) });
            expect(more.textContent).toBe(words.more(2));
            expect(more.getAttribute("aria-expanded")).toBe("false");
            await userEvent.click(more);
            expect(
                within(line)
                    .getAllByRole("link")
                    .map((each) => each.textContent),
            ).toEqual(four.map((each) => each.name));
            const less = within(line).getByRole("button", { name: words.less });
            expect(less.getAttribute("aria-expanded")).toBe("true");
            expect(document.activeElement).toBe(less);
            expect(screen.queryByRole("dialog"), "it opens no picker").toBeNull();
            await userEvent.click(less);
            expect(within(line).getAllByRole("link")).toHaveLength(2);
        });

        it("names two of three lists and counts the third, and names two lists with no pill", async () => {
            const fake = gameApp(GameLibraryKind.InCollection, "Playing");
            await renderApp("/games/42", fake);
            act(() => fake.games[0]?.lists.set(four.slice(0, 3) as never));
            const line = screen.getByText(gameStrings.onLists, { exact: false });
            expect(within(line).getAllByRole("link")).toHaveLength(2);
            expect(within(line).getByRole("button", { name: words.moreLists(1) }).textContent).toBe(words.more(1));
            act(() => fake.games[0]?.lists.set(four.slice(0, 2) as never));
            expect(within(line).queryByRole("button")).toBeNull();
        });
    });

    describe("the picker's parts on a computer", () => {
        it("opens the status part from the white button, ready at once, and the same button closes it", async () => {
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            const button = white(words.chooseStatus);
            await userEvent.click(button);
            expect(fake.games[0]?.picker.open).toHaveBeenCalledWith(42, StandingKind.NotInLibrary, undefined);
            const dialog = screen.getByRole("dialog", { name: picker.status });
            expect(button.getAttribute("aria-expanded")).toBe("true");
            expect(within(dialog).getAllByRole("radio")).toHaveLength(5);
            // Five rows with no heading, no hints, and no footer.
            expect(dialog.querySelector(".bd-picker__option-hint")).toBeNull();
            expect(dialog.querySelector(".bd-picker__footer")).toBeNull();
            expect(dialog.querySelector(".bd-picker__lists")).toBeNull();
            await userEvent.click(button);
            expect(screen.queryByRole("dialog")).toBeNull();
            expect(button.getAttribute("aria-expanded")).toBe("false");
        });

        it("opens the lists part from Add to list: the lists, New list, and Done, with no statuses", async () => {
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            const button = white(libraryStrings.hero.addToList);
            await userEvent.click(button);
            const dialog = screen.getByRole("dialog");
            expect(within(dialog).queryByRole("radio")).toBeNull();
            expect(within(dialog).getByRole("checkbox", { name: /Co-op nights/ })).toBeTruthy();
            expect(within(dialog).getByRole("button", { name: picker.newList })).toBeTruthy();
            expect(within(dialog).getByRole("button", { name: picker.done })).toBeTruthy();
            await userEvent.click(button);
            expect(screen.queryByRole("dialog")).toBeNull();
        });

        it("switches from one part to the other with one press, and never shows both", async () => {
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            await userEvent.click(white(words.chooseStatus));
            expect(screen.getByRole("dialog", { name: picker.status })).toBeTruthy();
            await userEvent.click(white(words.addToList));
            expect(screen.queryByRole("dialog", { name: picker.status })).toBeNull();
            expect(screen.getAllByRole("dialog")).toHaveLength(1);
        });

        it("saves a status, closes, and a pick of the status already chosen closes with no change", async () => {
            const fake = gameApp(GameLibraryKind.InCollection, "Playing");
            await renderApp("/games/42", fake);
            const button = white(words.inCollection(strings.libraryNotice.status.Playing));
            await userEvent.click(button);
            // Opening makes Kotlin answer with the standing it read: the state the picker shows from then on.
            act(() =>
                fake.games[0]?.picker.state.set(
                    pickerView({ standing: StandingKind.InCollection, status: LibraryStatusKey.Playing }),
                ),
            );
            expect((screen.getByRole("radio", { name: /Playing/ }) as HTMLInputElement).checked).toBe(true);
            await userEvent.click(screen.getByRole("radio", { name: /Playing/ }));
            expect(screen.queryByRole("dialog")).toBeNull();
            expect(
                fake.games[0]?.picker.pickStatus,
                "nothing is sent for the status already chosen",
            ).not.toHaveBeenCalled();
            await waitFor(() => expect(document.activeElement).toBe(button));
            await userEvent.click(button);
            await userEvent.click(screen.getByRole("radio", { name: /Completed/ }));
            expect(fake.games[0]?.picker.pickStatus).toHaveBeenCalledOnce();
            expect(screen.queryByRole("dialog")).toBeNull();
        });

        it("tells a wishlisted game's status part that a pick moves it into the collection", async () => {
            const fake = gameApp(GameLibraryKind.OnWishlist);
            await renderApp("/games/42", fake);
            await userEvent.click(white(words.chooseStatus));
            act(() => fake.games[0]?.picker.state.set(pickerView({ standing: StandingKind.OnWishlist })));
            const dialog = screen.getByRole("dialog", { name: picker.status });
            expect(within(dialog).getByText(picker.wishlistNote)).toBeTruthy();
            expect(dialog.querySelector(".bd-picker__footer")).toBeNull();
        });

        it("offers Remove from wishlist in the lists part of a wishlisted game, with the note", async () => {
            const fake = gameApp(GameLibraryKind.OnWishlist);
            await renderApp("/games/42", fake);
            await userEvent.click(white(words.addToList));
            act(() => fake.games[0]?.picker.state.set(pickerView({ standing: StandingKind.OnWishlist })));
            const dialog = screen.getByRole("dialog");
            expect(within(dialog).getByText(picker.wishlistNote)).toBeTruthy();
            await userEvent.click(within(dialog).getByRole("button", { name: picker.removeFromWishlist }));
            expect(fake.games[0]?.picker.removeFromWishlist).toHaveBeenCalledOnce();
        });

        it("hangs from the left edge of its own button and stays there when the row reflows", async () => {
            // The white button turns from "Add to collection" into the narrower status when a game leaves the
            // collection, and Add to list moves with it. A popover that followed would move under the pointer.
            let buttonLeft = 324;
            // A browser tells the popover that its row changed size, which is when a placement reads the button again.
            const observers: Array<() => void> = [];
            vi.stubGlobal(
                "ResizeObserver",
                class {
                    constructor(callback: () => void) {
                        observers.push(callback);
                    }
                    observe() {}
                    unobserve() {}
                    disconnect() {}
                },
            );
            vi.spyOn(Element.prototype, "getBoundingClientRect").mockImplementation(function (this: Element) {
                const left = this.textContent === words.addToList ? buttonLeft + 200 : buttonLeft;
                const hanging = this.classList.contains("bd-picker--row");
                const rect = hanging
                    ? { left: 0, top: 0, right: 340, bottom: 400, width: 340, height: 400 }
                    : { left, top: 520, right: left + 120, bottom: 564, width: 120, height: 44 };
                return { ...rect, x: rect.left, y: rect.top, toJSON: () => ({}) } as DOMRect;
            });
            const fake = gameApp(GameLibraryKind.InCollection, "Playing");
            await renderApp("/games/42", fake);
            await userEvent.click(white(words.addToList));
            const popover = screen.getByRole("dialog");
            expect(popover.style.left).toBe("524px");
            expect(popover.style.top).toBe("572px");
            buttonLeft = 100;
            act(() => fake.games[0]?.library.set(gameLibraryView(GameLibraryKind.NotInLibrary)));
            act(() => {
                for (const notify of observers) notify();
            });
            await act(() => new Promise(requestAnimationFrame));
            expect(screen.getByRole("dialog")).toBe(popover);
            expect(popover.style.left, "the button moved, the popover did not").toBe("524px");
            expect(popover.style.top).toBe("572px");
        });
    });

    describe("in a window too short for a part", () => {
        const buttonBox = { left: 324, top: 380, right: 444, bottom: 424, width: 120, height: 44 };

        function shortWindow(height: number) {
            Object.defineProperty(window, "innerHeight", { value: height, configurable: true });
            // jsdom has no layout: the part is 520px tall, which the placement reads as the box's scroll height.
            Object.defineProperty(HTMLElement.prototype, "scrollHeight", {
                configurable: true,
                get(this: HTMLElement) {
                    return this.classList.contains("bd-picker--row") ? 520 : 0;
                },
            });
            vi.spyOn(Element.prototype, "getBoundingClientRect").mockImplementation(function (this: Element) {
                const rect = this.classList.contains("bd-picker--row")
                    ? { left: 0, top: 0, right: 340, bottom: 520, width: 340, height: 520 }
                    : buttonBox;
                return { ...rect, x: rect.left, y: rect.top, toJSON: () => ({}) } as DOMRect;
            });
        }

        afterEach(() => {
            Object.defineProperty(window, "innerHeight", { value: 768, configurable: true });
            // Removes the override, so the prototype's own getter shows again.
            Reflect.deleteProperty(HTMLElement.prototype, "scrollHeight");
        });

        it.each([
            ["lists", words.addToList],
            ["status", words.chooseStatus],
        ])("keeps the %s part under its button at full size, and the page scrolls to the rest", async (_, name) => {
            shortWindow(480);
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            await userEvent.click(white(name));
            const popover = screen.getByRole("dialog");
            // 8px under the button, though 424 + 8 + 520 is far past a 480px window and the room above would hold it.
            expect(popover.style.top).toBe("432px");
            expect(popover.style.maxHeight).toBe("");
            expect(document.querySelector(".bd-picker--dialog")).toBeNull();
        });
    });

    describe("the picker's parts on a phone", () => {
        it("opens a status-only sheet from the white button, with the game's header, and a pick closes it", async () => {
            media.desktop = false;
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            const button = white(words.chooseStatus);
            await userEvent.click(button);
            const dialog = screen.getByRole("dialog", { name: picker.title("Hades", false) });
            expect(dialog.getAttribute("aria-modal")).toBe("true");
            expect(within(dialog).getAllByRole("radio")).toHaveLength(5);
            expect(dialog.querySelector(".bd-picker__lists")).toBeNull();
            await userEvent.click(within(dialog).getByRole("radio", { name: /Backlog/ }));
            expect(fake.games[0]?.picker.pickStatus).toHaveBeenCalledOnce();
            expect(screen.queryByRole("dialog")).toBeNull();
        });

        it("opens a lists-only sheet from Add to list, with the header and Done", async () => {
            media.desktop = false;
            const fake = gameApp(GameLibraryKind.InCollection, "Playing");
            await renderApp("/games/42", fake);
            await userEvent.click(white(words.addToList));
            act(() =>
                fake.games[0]?.picker.state.set(
                    pickerView({ standing: StandingKind.InCollection, status: LibraryStatusKey.Playing }),
                ),
            );
            const dialog = screen.getByRole("dialog", { name: picker.title("Hades", true) });
            expect(within(dialog).queryByRole("radio")).toBeNull();
            expect(dialog.querySelector(".bd-picker__name")?.textContent).toBe("Hades");
            await userEvent.click(within(dialog).getByRole("button", { name: picker.done }));
            expect(screen.queryByRole("dialog")).toBeNull();
        });

        it("puts Share in the top bar beside Back, and leaves it out of the row", async () => {
            media.desktop = false;
            await renderApp("/games/42", gameApp(GameLibraryKind.NotInLibrary));
            const top = document.querySelector(".bd-game-top") as HTMLElement;
            expect(within(top).getByRole("link", { name: strings.back })).toBeTruthy();
            expect(within(top).getByRole("button", { name: shareStrings.shareThis("Hades") })).toBeTruthy();
            expect(
                within(document.querySelector(".bd-game-row") as HTMLElement).queryByRole("button", { name: /Share/ }),
            ).toBeNull();
        });
    });

    describe("when the game or the account changes under an open picker", () => {
        it("closes for an edition switch, and writes only to the edition it opened for", async () => {
            const fake = gameApp(GameLibraryKind.NotInLibrary);
            await renderApp("/games/42", fake);
            await userEvent.click(white(words.chooseStatus));
            expect(screen.getByRole("dialog")).toBeTruthy();
            const game = fake.games[0] as FakeApp["games"][number];
            (game as { libraryGameId: number }).libraryGameId = 43;
            act(() => game.state.set(gameView(DetailPhase.Ready, gamePage("Hades", { releaseId: 43, id: 43 }))));
            await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
            expect(game.picker.close).toHaveBeenCalled();
        });

        it("closes when the session ends, and the row falls back to the guest's pills", async () => {
            const fake = gameApp(GameLibraryKind.InCollection, "Playing");
            await renderApp("/games/42", fake);
            await userEvent.click(white(words.addToList));
            expect(screen.getByRole("dialog")).toBeTruthy();
            act(() => fake.games[0]?.library.set(gameLibraryView(GameLibraryKind.SignedOut)));
            expect(screen.queryByRole("dialog")).toBeNull();
            expect(screen.getByRole("link", { name: gameStrings.addToCollection }).getAttribute("href")).toBe(
                "/sign-in",
            );
        });

        it("closes while the standing is read again, and shows the placeholders", async () => {
            const fake = gameApp(GameLibraryKind.InCollection, "Playing");
            await renderApp("/games/42", fake);
            await userEvent.click(white(words.addToList));
            act(() => fake.games[0]?.library.set(gameLibraryView(GameLibraryKind.Unknown)));
            expect(screen.queryByRole("dialog")).toBeNull();
            expect(document.querySelectorAll(".bd-game-wait")).toHaveLength(2);
        });
    });

    it("starts the lists line closed again for another edition", async () => {
        const fake = gameApp(GameLibraryKind.InCollection, "Playing");
        await renderApp("/games/42", fake);
        const four = [link("a", "Co-op nights"), link("b", "Favorites"), link("c", "Soulslikes"), link("d", "Short")];
        act(() => fake.games[0]?.lists.set(four as never));
        const line = () => screen.getByText(gameStrings.onLists, { exact: false });
        await userEvent.click(within(line()).getByRole("button", { name: words.moreLists(2) }));
        expect(within(line()).getAllByRole("link")).toHaveLength(4);
        const game = fake.games[0] as FakeApp["games"][number];
        (game as { libraryGameId: number }).libraryGameId = 43;
        act(() => game.state.set(gameView(DetailPhase.Ready, gamePage("Hades", { releaseId: 43, id: 43 }))));
        expect(within(line()).getAllByRole("link")).toHaveLength(2);
        expect(within(line()).getByRole("button", { name: words.moreLists(2) })).toBeTruthy();
    });

    it("keeps every press on the same button toggling once: a rapid double press opens and closes it", async () => {
        const fake = gameApp(GameLibraryKind.NotInLibrary);
        await renderApp("/games/42", fake);
        const button = white(words.chooseStatus);
        fireEvent.click(button);
        fireEvent.click(button);
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(fake.games[0]?.picker.open).toHaveBeenCalledOnce();
    });
});
