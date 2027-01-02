// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { EventCard } from "braindance";
import {
    DetailPhase,
    ErrorKind,
    EventDateKind,
    EventPhase,
    EventStatusKey,
    GameKindKey,
    GiveawayEndingKind,
    ImageSize,
    LoadStatus,
} from "braindance";
import { afterEach, beforeAll, describe, expect, it, vi } from "vitest";
import { App } from "../App";
import { cardSizes, eventDate } from "../components/browse/cards";
import { shareStrings } from "../components/browse/share";
import {
    detailStrings,
    eventStrings,
    gameStrings,
    giveawayStrings,
    mediaStrings,
} from "../components/detail/detailStrings";
import { libraryStrings } from "../components/library/libraryStrings";
import { Router } from "../router/router";
import { strings } from "../strings";
import {
    eventCard,
    eventView,
    type FakeApp,
    type FakeEvent,
    type FakeGame,
    type FakeGiveaway,
    fakeApp,
    game,
    gamePage,
    gameView,
    giveawayPage,
    giveawayView,
    igdbCover,
    image,
    shelf,
    versionChips,
} from "../testing/fakes";
import { media } from "../testing/media";
import { expectCompactPicture, expectPlainImage } from "../testing/pictures";
import { findPage, nextPopState, renderApp } from "../testing/render";

type Opener = "openGame" | "openGiveaway" | "openEvent";

/** Makes the next holder that [opener] opens start in [view], as one Kotlin had already loaded would. */
function startWith(fake: FakeApp, opener: Opener, view: unknown) {
    const app = fake.app as unknown as Record<Opener, (id: number) => { state: { set(value: unknown): void } }>;
    const original = app[opener];
    app[opener] = vi.fn((id: number) => {
        const holder = original(id);
        holder.state.set(view);
        return holder;
    });
}

function last<T>(items: T[]): T {
    const item = items[items.length - 1];
    if (!item) throw new Error("no holder was opened");
    return item;
}

/** Renders the app at [path] without waiting for an h1, for a page that has none while it loads. */
async function renderLoading(path: string, fake: FakeApp) {
    window.history.replaceState(null, "", path);
    const router = new Router(fake.app.routes, window, "/", null);
    render(<App app={fake.app} router={router} />);
    await screen.findByText(detailStrings.loading);
    return router;
}

describe("Game page", () => {
    it("opens the game from the address and shows its loading hero without a heading", async () => {
        const fake = fakeApp();
        await renderLoading("/games/42", fake);
        expect(fake.app.openGame).toHaveBeenCalledWith(42);
        expect(screen.queryByRole("heading", { level: 1 })).toBeNull();
        expect(document.querySelector(".bd-game-hero--skeleton")).toBeTruthy();
    });

    it("shows the loaded game with links from Kotlin and names the tab", async () => {
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage()));
        await renderApp("/games/42", fake);
        expect(screen.getByRole("heading", { level: 1, name: "Phantom Blade Zero" })).toBeTruthy();
        await waitFor(() => expect(document.title).toBe("Phantom Blade Zero | Braindance"));
        expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);
        const steam = screen.getByRole("link", { name: /Steam/ });
        expect(steam.getAttribute("href")).toBe("https://store.example/game");
        expect(steam.getAttribute("rel")).toBe("noopener noreferrer");
        expect(steam.getAttribute("target")).toBe("_blank");
        expect(screen.getByRole("link", { name: /Official site/ }).getAttribute("href")).toBe("https://game.example");
        expect(
            within(document.querySelector("main") as HTMLElement)
                .getByRole("link", { name: /Discord/ })
                .getAttribute("rel"),
        ).toBe("noopener noreferrer");
        expect(screen.getByText("83")).toBeTruthy();
        expect(screen.getByText(gameStrings.criticScore)).toBeTruthy();
        expect(screen.getByText("~18 h")).toBeTruthy();
        expect(screen.getByText("Based on 2 players")).toBeTruthy();
    });

    it("shares the page's link from a menu where the browser has no share sheet", async () => {
        const writeText = vi.fn(() => Promise.resolve());
        vi.stubEnv("VITE_WEB_ORIGIN", "https://app.test");
        vi.stubGlobal("navigator", { ...navigator, share: undefined, clipboard: { writeText } });
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage()));
        await renderApp("/games/42", fake);
        const share = screen.getByRole("button", { name: "Share Phantom Blade Zero" });
        await userEvent.click(share);
        expect(share.getAttribute("aria-expanded")).toBe("true");
        const menu = document.getElementById(share.getAttribute("aria-controls") ?? "") as HTMLElement;
        const message = encodeURIComponent(shareStrings.message("Phantom Blade Zero")).replaceAll("'", "%27");
        expect(within(menu).getByRole("link", { name: /Email/ }).getAttribute("href")).toBe(
            `mailto:?subject=${message}&body=https%3A%2F%2Fapp.test%2Fgames%2F42`,
        );
        expect(within(menu).getByRole("link", { name: /^X/ }).getAttribute("rel")).toBe("noopener noreferrer");
        await userEvent.keyboard("{Escape}");
        expect(share.getAttribute("aria-expanded")).toBe("false");
        expect(document.activeElement).toBe(share);

        await userEvent.click(share);
        await userEvent.click(screen.getByRole("button", { name: shareStrings.copyLink }));
        expect(writeText).toHaveBeenCalledWith("https://app.test/games/42");
        expect(share.getAttribute("aria-expanded")).toBe("false");
        vi.unstubAllEnvs();
    });

    it("opens the system's share sheet on a large screen where the browser has one", async () => {
        const sheet = vi.fn(() => Promise.resolve());
        vi.stubEnv("VITE_WEB_ORIGIN", "https://app.test");
        vi.stubGlobal("navigator", { ...navigator, share: sheet });
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage()));
        await renderApp("/games/42", fake);
        const share = screen.getByRole("button", { name: "Share Phantom Blade Zero" });
        await userEvent.click(share);
        expect(sheet).toHaveBeenCalledWith({
            title: shareStrings.message("Phantom Blade Zero"),
            url: "https://app.test/games/42",
        });
        expect(share.getAttribute("aria-expanded")).toBe("false");
        expect(screen.queryByRole("link", { name: /Email/ })).toBeNull();
        vi.unstubAllEnvs();
    });

    it("stays quiet when the share sheet is closed without sharing", async () => {
        const writeText = vi.fn(() => Promise.resolve());
        const sheet = vi.fn(() => Promise.reject(new DOMException("closed", "AbortError")));
        vi.stubEnv("VITE_WEB_ORIGIN", "https://app.test");
        vi.stubGlobal("navigator", { ...navigator, share: sheet, clipboard: { writeText } });
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage()));
        await renderApp("/games/42", fake);
        const share = screen.getByRole("button", { name: "Share Phantom Blade Zero" });
        await userEvent.click(share);
        expect(sheet).toHaveBeenCalled();
        expect(share.getAttribute("aria-expanded")).toBe("false");
        expect(writeText).not.toHaveBeenCalled();
        expect(screen.queryByRole("status", { name: shareStrings.linkCopied })).toBeNull();
        vi.unstubAllEnvs();
    });

    it("says what failed and retries through Kotlin, with the offline message for no connection", async () => {
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Failed, null, { error: ErrorKind.Server }));
        await renderApp("/games/42", fake);
        expect(screen.getByRole("heading", { level: 1, name: strings.status.somethingWentWrong })).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: strings.tryAgain }));
        expect(last(fake.games).retry).toHaveBeenCalledTimes(1);

        act(() => last(fake.games).state.set(gameView(DetailPhase.Failed, null, { error: ErrorKind.Network })));
        expect(screen.getByRole("heading", { level: 1, name: strings.status.cantReachServer })).toBeTruthy();
    });

    it("shows the not-found page for a game the API does not have", async () => {
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.NotFound));
        await renderApp("/games/42", fake);
        expect(screen.getByRole("heading", { level: 1, name: strings.status.notFoundTitle })).toBeTruthy();
    });

    it("keeps the page when its first load completes after loading", async () => {
        const fake = fakeApp();
        await renderLoading("/games/42", fake);
        act(() => last(fake.games).state.set(gameView(DetailPhase.Ready, gamePage())));
        expect(await findPage("Phantom Blade Zero")).toBeTruthy();
        expect(fake.app.openGame).toHaveBeenCalledTimes(1);
    });

    it("switches the version in place: Kotlin loads it and the address is replaced, never pushed", async () => {
        const fake = fakeApp();
        startWith(
            fake,
            "openGame",
            gameView(DetailPhase.Ready, gamePage("Phantom Blade Zero", { versions: versionChips() })),
        );
        const { router } = await renderApp("/games/42", fake);
        const length = window.history.length;
        const group = screen.getByRole("radiogroup", { name: gameStrings.versions });
        expect(within(group).getByRole("radio", { name: gameStrings.baseGame })).toHaveProperty("checked", true);
        await userEvent.click(within(group).getByRole("radio", { name: "Deluxe Edition" }));
        expect(last(fake.games).showVersion).toHaveBeenCalledWith(43);
        expect(window.location.pathname).toBe("/games/43");
        expect(window.history.length).toBe(length);
        expect(router.getLocation().cause).toBe("address");
        expect(fake.app.openGame).toHaveBeenCalledTimes(1);
    });

    describe("folds a long row of editions as the apps do", () => {
        /** Kotlin's foldedChoices for editions: [shown] in order, the chosen one in the last place when beyond them. */
        function folded<T>(chips: T[], shown: number, selected: number): T[] {
            if (chips.length <= shown + 1) return chips;
            const first = chips.slice(0, shown);
            return selected < shown ? first : [...first.slice(0, shown - 1), chips[selected] as T];
        }

        /** Eight versions, the one at [selected] chosen, folded as Kotlin folds them for each layout. */
        function eightVersions(selected = 0) {
            const chips = [42, 43, 44, 45, 46, 47, 48, 49].map((id, index) => ({
                id,
                label: id === 42 ? null : `Edition ${id}`,
                kind: id === 42 ? GameKindKey.GAME : id === 47 ? GameKindKey.UPDATE : GameKindKey.EDITION,
                selected: index === selected,
                path: `/games/${id}`,
            }));
            return {
                versions: chips,
                foldedVersions: (phone: boolean) => folded(chips, phone ? 2 : 4, selected),
            };
        }

        async function openGame(selected = 0) {
            const fake = fakeApp();
            startWith(
                fake,
                "openGame",
                gameView(DetailPhase.Ready, gamePage("Phantom Blade Zero", eightVersions(selected))),
            );
            await renderApp("/games/42", fake);
            return screen.getByRole("radiogroup", { name: gameStrings.versions });
        }

        it("shows a phone two and +6 more, which opens the rest in place and folds them again", async () => {
            media.desktop = false;
            const group = await openGame();
            expect(within(group).getAllByRole("radio")).toHaveLength(2);
            expect(within(group).getByRole("radio", { name: gameStrings.baseGame })).toHaveProperty("checked", true);
            const more = within(group).getByRole("button", { name: libraryStrings.hero.moreEditions(6) });
            expect(more.textContent).toBe(libraryStrings.hero.more(6));
            expect(more.getAttribute("aria-expanded")).toBe("false");
            await userEvent.click(more);
            expect(within(group).getAllByRole("radio")).toHaveLength(8);
            const revealed = [...group.querySelectorAll(".bd-game-option")].map((pill) =>
                pill.classList.contains("bd-game-option--revealed"),
            );
            expect(revealed, "only the pills +6 more opened fade in").toEqual([false, false, ...Array(6).fill(true)]);
            const less = within(group).getByRole("button", { name: libraryStrings.hero.less });
            expect(less.getAttribute("aria-expanded")).toBe("true");
            expect(document.activeElement).toBe(less);
            expect(group.lastElementChild, "Show less is the last pill").toBe(less);
            await userEvent.click(less);
            expect(within(group).getAllByRole("radio")).toHaveLength(2);
        });

        it("shows a computer four and +4 more", async () => {
            const group = await openGame();
            expect(within(group).getAllByRole("radio")).toHaveLength(4);
            expect(within(group).getByRole("button", { name: libraryStrings.hero.moreEditions(4) })).toBeTruthy();
        });

        it("keeps the edition in view among the pills, in the last place, when it is beyond the fold", async () => {
            const group = await openGame(6);
            const names = within(group)
                .getAllByRole("radio")
                .map((radio) => radio.closest("label")?.textContent);
            expect(names).toEqual([gameStrings.baseGame, "Edition 43", "Edition 44", "Edition 48"]);
            expect(within(group).getByRole("radio", { name: "Edition 48" })).toHaveProperty("checked", true);
        });

        it("says Update after an update's name, and nothing after a plain edition", async () => {
            const group = await openGame();
            await userEvent.click(within(group).getByRole("button", { name: libraryStrings.hero.moreEditions(4) }));
            const labels = within(group)
                .getAllByRole("radio")
                .map((radio) => radio.closest("label")?.textContent);
            expect(labels).toContain(`Edition 47${gameStrings.kinds.UPDATE}`);
            expect(labels).toContain("Edition 46");
            expect(
                within(group)
                    .getByRole("radio", { name: /Edition 47/ })
                    .closest("label")?.title,
            ).toBe(`Edition 47, ${gameStrings.kinds.UPDATE}`);
        });

        it("shows the year after two editions of one name, and after no other", async () => {
            const fake = fakeApp();
            const chips = [
                { id: 42, label: null, kind: GameKindKey.GAME, year: null, selected: true, path: "/games/42" },
                {
                    id: 43,
                    label: "Deluxe Edition",
                    kind: GameKindKey.EDITION,
                    year: 2023,
                    selected: false,
                    path: "/g/43",
                },
                {
                    id: 44,
                    label: "Deluxe Edition",
                    kind: GameKindKey.EDITION,
                    year: 2024,
                    selected: false,
                    path: "/g/44",
                },
                { id: 45, label: "Final Draft", kind: GameKindKey.UPDATE, year: null, selected: false, path: "/g/45" },
            ];
            startWith(
                fake,
                "openGame",
                gameView(DetailPhase.Ready, gamePage("Phantom Blade Zero", { versions: chips })),
            );
            await renderApp("/games/42", fake);
            const group = screen.getByRole("radiogroup", { name: gameStrings.versions });
            const labels = within(group)
                .getAllByRole("radio")
                .map((radio) => radio.closest("label")?.textContent);
            expect(labels).toEqual([
                gameStrings.baseGame,
                "Deluxe Edition2023",
                "Deluxe Edition2024",
                `Final Draft${gameStrings.kinds.UPDATE}`,
            ]);
        });

        it("keeps the row open through an edition switch", async () => {
            const fake = fakeApp();
            startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage("Phantom Blade Zero", eightVersions())));
            await renderApp("/games/42", fake);
            const group = screen.getByRole("radiogroup", { name: gameStrings.versions });
            await userEvent.click(within(group).getByRole("button", { name: libraryStrings.hero.moreEditions(4) }));
            await userEvent.click(within(group).getByRole("radio", { name: "Edition 44" }));
            act(() =>
                last(fake.games).state.set(
                    gameView(DetailPhase.Ready, gamePage("Phantom Blade Zero", eightVersions(2))),
                ),
            );
            expect(
                within(screen.getByRole("radiogroup", { name: gameStrings.versions })).getAllByRole("radio"),
            ).toHaveLength(8);
        });

        it("has no button when nothing is folded", async () => {
            const fake = fakeApp();
            startWith(
                fake,
                "openGame",
                gameView(DetailPhase.Ready, gamePage("Phantom Blade Zero", { versions: versionChips() })),
            );
            await renderApp("/games/42", fake);
            const group = screen.getByRole("radiogroup", { name: gameStrings.versions });
            expect(within(group).getAllByRole("radio")).toHaveLength(2);
            expect(within(group).queryByRole("button")).toBeNull();
        });
    });

    it("marks the page busy once a version takes a moment to load in place", async () => {
        const fake = fakeApp();
        const page = (selected: number) => gamePage("Phantom Blade Zero", { versions: versionChips(selected) });
        startWith(fake, "openGame", gameView(DetailPhase.Ready, page(42)));
        await renderApp("/games/42", fake);
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout", "Date"] });
        const busy = () => document.querySelector('.bd-detail-body[aria-busy="true"]');
        const shimmer = () => document.querySelector(".bd-detail-page--switching");
        act(() => last(fake.games).state.set(gameView(DetailPhase.Ready, page(43), { switching: true })));
        expect(busy()).toBeFalsy();
        expect(shimmer()).toBeFalsy();
        act(() => vi.advanceTimersByTime(150));
        expect(busy()).toBeTruthy();
        expect(screen.getByText(detailStrings.updating)).toBeTruthy();
        expect(shimmer()).toBeTruthy();

        // Once it shows, the shimmer stays long enough to be seen, even if the version arrives right after.
        act(() => last(fake.games).state.set(gameView(DetailPhase.Ready, page(43))));
        expect(busy()).toBeFalsy();
        expect(shimmer()).toBeTruthy();
        act(() => vi.advanceTimersByTime(600));
        expect(shimmer()).toBeFalsy();
        vi.useRealTimers();
    });

    it("shows no busy state for a version that loads quickly", async () => {
        const fake = fakeApp();
        const page = (selected: number) => gamePage("Phantom Blade Zero", { versions: versionChips(selected) });
        startWith(fake, "openGame", gameView(DetailPhase.Ready, page(42)));
        await renderApp("/games/42", fake);
        vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout", "Date"] });
        act(() => last(fake.games).state.set(gameView(DetailPhase.Ready, page(43), { switching: true })));
        act(() => vi.advanceTimersByTime(100));
        act(() => last(fake.games).state.set(gameView(DetailPhase.Ready, page(43))));
        act(() => vi.advanceTimersByTime(1000));
        expect(document.querySelector('.bd-detail-body[aria-busy="true"]')).toBeFalsy();
        expect(document.querySelector(".bd-detail-page--switching")).toBeFalsy();
        expect(screen.queryByText(detailStrings.updating)).toBeNull();
        vi.useRealTimers();
    });

    describe("a version the page has loaded", () => {
        const page = (selected: number) =>
            gamePage(selected === 43 ? "Phantom Blade Zero Deluxe" : "Phantom Blade Zero", {
                releaseId: selected,
                versions: versionChips(selected),
            });

        /** A page whose Kotlin shows the version at once, as it does for one it has loaded, and a browser [transition]. */
        async function renderLoadedVersions(transition: ((update: () => Promise<void>) => unknown) | undefined) {
            // jsdom has no view transitions, so the test gives the document its own.
            Object.assign(document, { startViewTransition: transition });
            const fake = fakeApp();
            startWith(fake, "openGame", gameView(DetailPhase.Ready, page(42)));
            await renderApp("/games/42", fake);
            const game = last(fake.games);
            game.isVersionLoaded.mockReturnValue(true);
            game.showVersion.mockImplementation((id: number) => game.state.set(gameView(DetailPhase.Ready, page(id))));
            return game;
        }

        afterEach(() => {
            delete (document as { startViewTransition?: unknown }).startViewTransition;
        });

        it("cross-fades in, and the transition ends once the version has rendered", async () => {
            let updated: Promise<void> | undefined;
            const transition = vi.fn((update: () => Promise<void>) => {
                updated = update();
                return {};
            });
            const game = await renderLoadedVersions(transition);
            await userEvent.click(screen.getByRole("radio", { name: "Deluxe Edition" }));
            expect(transition).toHaveBeenCalledTimes(1);
            expect(game.isVersionLoaded).toHaveBeenCalledWith(43);
            expect(game.showVersion).toHaveBeenCalledWith(43);
            // The browser holds the old page until this settles: it does once the version renders, well before the
            // fallback timeout.
            let settled = false;
            void updated?.then(() => {
                settled = true;
            });
            await Promise.resolve();
            expect(settled).toBe(true);
            expect(screen.getByRole("heading", { level: 1, name: "Phantom Blade Zero Deluxe" })).toBeTruthy();
            expect(window.location.pathname).toBe("/games/43");
            expect(document.querySelector(".bd-detail-page--switching")).toBeFalsy();
        });

        it("swaps at once without a transition when the user asks for less motion", async () => {
            media.set({ reducedMotion: true });
            const transition = vi.fn();
            const game = await renderLoadedVersions(transition);
            await userEvent.click(screen.getByRole("radio", { name: "Deluxe Edition" }));
            expect(transition).not.toHaveBeenCalled();
            expect(game.showVersion).toHaveBeenCalledWith(43);
            expect(screen.getByRole("heading", { level: 1, name: "Phantom Blade Zero Deluxe" })).toBeTruthy();
        });

        it("swaps at once in a browser without view transitions", async () => {
            const game = await renderLoadedVersions(undefined);
            await userEvent.click(screen.getByRole("radio", { name: "Deluxe Edition" }));
            expect(game.showVersion).toHaveBeenCalledWith(43);
            expect(screen.getByRole("heading", { level: 1, name: "Phantom Blade Zero Deluxe" })).toBeTruthy();
        });

        it("does not cross-fade a version that still has to load", async () => {
            const transition = vi.fn();
            const game = await renderLoadedVersions(transition);
            game.isVersionLoaded.mockReturnValue(false);
            await userEvent.click(screen.getByRole("radio", { name: "Deluxe Edition" }));
            expect(transition).not.toHaveBeenCalled();
            expect(game.showVersion).toHaveBeenCalledWith(43);
        });
    });

    it("replaces a legacy /game/ address with /games/ without a new entry", async () => {
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage()));
        const length = window.history.length;
        await renderApp("/game/42", fake);
        expect(window.location.pathname).toBe("/games/42");
        expect(window.history.length).toBe(length);
    });

    it("names the list the game was opened from in the trail", async () => {
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage()));
        const { router } = await renderApp("/games/42", fake);
        expect(
            within(screen.getByRole("navigation", { name: strings.breadcrumb })).queryByText(strings.popularRightNow),
        ).toBeNull();
        act(() => router.navigate("/popular"));
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage()));
        act(() => router.navigate("/games/42"));
        const trail = await screen.findByRole("navigation", { name: strings.breadcrumb });
        expect(within(trail).getByRole("link", { name: strings.popularRightNow }).getAttribute("href")).toBe(
            "/popular",
        );
    });

    it("names Popular of all time in the trail when the game was opened from it", async () => {
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage()));
        const { router } = await renderApp("/all-time", fake);
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage()));
        act(() => router.navigate("/games/42"));
        const trail = await screen.findByRole("navigation", { name: strings.breadcrumb });
        expect(within(trail).getByRole("link", { name: strings.popularAllTime }).getAttribute("href")).toBe(
            "/all-time",
        );
        // Popular of all time is reached from Discover, so the trail starts there.
        expect(within(trail).getByRole("link", { name: strings.navigation.discover }).getAttribute("href")).toBe(
            "/discover",
        );
        expect(within(trail).queryByRole("link", { name: strings.navigation.home })).toBeNull();
    });

    it("shows related releases a category at a time, four at first", async () => {
        const rows = Array.from({ length: 6 }, (_, index) => ({
            id: 100 + index,
            title: `Extra ${index}`,
            kind: { name: "DLC" },
            year: 2015,
            cover: null,
            path: `/games/${100 + index}`,
        }));
        const related = [
            { category: { name: "Extras" }, games: rows },
            { category: { name: "IncludedIn" }, games: rows.slice(0, 1) },
        ];
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage("Witcher", { related })));
        await renderApp("/games/42", fake);
        const panel = screen.getByRole("tabpanel");
        expect(within(panel).getAllByRole("link")).toHaveLength(4);
        expect(within(panel).getAllByRole("link")[0]?.getAttribute("href")).toBe("/games/100");
        expect(within(panel).getAllByText("DLC · 2015").length).toBe(4);
        await userEvent.click(screen.getByRole("button", { name: gameStrings.showAll(6) }));
        expect(within(screen.getByRole("tabpanel")).getAllByRole("link")).toHaveLength(6);
        const tabs = screen.getAllByRole("tab");
        tabs[0]?.focus();
        await userEvent.keyboard("{ArrowRight}");
        const bundles = screen.getByRole("tab", { name: "Bundles 1" });
        expect(bundles.getAttribute("aria-selected")).toBe("true");
        expect(within(screen.getByRole("tabpanel")).getAllByRole("link")).toHaveLength(1);
        // The kinds are the hero's option pills: the chosen one is a ring, with no check.
        expect(bundles.className).toBe("bd-game-option is-selected");
        expect(tabs[0]?.className).toBe("bd-game-option");
        expect(bundles.querySelector("svg")).toBeNull();
        expect(bundles.querySelector(".bd-numeral")?.textContent).toBe("1");
        await userEvent.click(tabs[0] as HTMLElement);
        expect(within(screen.getByRole("tabpanel")).getAllByRole("link"), "another kind starts closed").toHaveLength(4);
    });

    it("draws no pills for a game with one kind of related release", async () => {
        const row = { id: 100, title: "Hearts of Stone", kind: { name: "Expansion" }, year: 2015, cover: null };
        const related = [{ category: { name: "Extras" }, games: [{ ...row, path: "/games/100" }] }];
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage("Witcher", { related })));
        await renderApp("/games/42", fake);
        const section = screen.getByRole("region", { name: gameStrings.related });
        expect(
            within(section)
                .getByRole("link", { name: /Hearts of Stone/ })
                .getAttribute("href"),
        ).toBe("/games/100");
        expect(within(section).queryByRole("tablist")).toBeNull();
        expect(within(section).queryByRole("tabpanel")).toBeNull();
        expect(within(section).queryByRole("button")).toBeNull();
    });

    it("shows similar games as a shelf at the end of the main column, and hides it when Kotlin has none", async () => {
        const fake = fakeApp();
        startWith(
            fake,
            "openGame",
            gameView(DetailPhase.Ready, gamePage(), { similar: shelf(LoadStatus.Ready, [game(7, "Time Soul")]) }),
        );
        await renderApp("/games/42", fake);
        expect(screen.getByRole("link", { name: /Time Soul/ }).getAttribute("href")).toBe("/games/7");
        const similar = screen.getByRole("region", { name: gameStrings.similar });
        // The shelf is in the main column, beside the rail, since Q7: no longer across the page after it.
        expect(similar.closest(".bd-detail-main")).toBeTruthy();
        expect(similar.querySelector(".bd-shelf__row--coverSmall")).toBeTruthy();
        act(() =>
            last(fake.games).state.set(gameView(DetailPhase.Ready, gamePage(), { similar: shelf(LoadStatus.Failed) })),
        );
        expect(screen.queryByRole("heading", { name: gameStrings.similar })).toBeNull();
    });

    it("gives Similar games Previous and Next once it is wider than its space, and the media strip none", async () => {
        const fake = fakeApp();
        startWith(
            fake,
            "openGame",
            gameView(DetailPhase.Ready, gamePage(), { similar: shelf(LoadStatus.Ready, [game(7, "Time Soul")]) }),
        );
        await renderApp("/games/42", fake);
        /** Gives [row] the overflowing layout jsdom lacks, and returns what scrolling it is asked to do. */
        const overflow = (row: HTMLElement) => {
            const scrollBy = vi.fn();
            Object.defineProperties(row, {
                clientWidth: { configurable: true, value: 300 },
                scrollWidth: { configurable: true, value: 900 },
                scrollBy: { configurable: true, value: scrollBy },
            });
            act(() => {
                row.dispatchEvent(new Event("scroll"));
            });
            return scrollBy;
        };
        const section = (title: string) =>
            screen.getByRole("heading", { name: title }).closest("section") as HTMLElement;

        const similar = section(gameStrings.similar);
        expect(within(similar).queryByRole("button", { name: strings.scrollRow.next })).toBeNull();
        const scrollBy = overflow(similar.querySelector(".bd-shelf__row") as HTMLElement);
        await userEvent.click(within(similar).getByRole("button", { name: strings.scrollRow.next }));
        expect(scrollBy).toHaveBeenCalledWith({ left: 240, behavior: "smooth" });

        // The media strip shows its own scrollbar instead, across or down, however far it runs.
        const media = section(gameStrings.media);
        overflow(media.querySelector(".bd-media-thumbs__list") as HTMLElement);
        expect(within(media).queryByRole("button", { name: strings.scrollRow.next })).toBeNull();
    });

    it("gives the hero's cover and the similar games the compact list for phones, and the backdrop none", async () => {
        const fake = fakeApp();
        const cover = igdbCover("hero");
        const similarCover = igdbCover("c7");
        startWith(
            fake,
            "openGame",
            gameView(DetailPhase.Ready, gamePage("Phantom Blade Zero", { cover }), {
                similar: shelf(LoadStatus.Ready, [game(7, "Time Soul", null, null, similarCover)]),
            }),
        );
        await renderApp("/games/42", fake);

        expectCompactPicture(
            screen.getByRole("img", { name: "Phantom Blade Zero cover" }),
            cover,
            "(width < 22.5em) 96px, (width < 37.5em) 112px, (width < 56.25em) 150px, (width < 80em) 180px, 204px",
        );
        expect(screen.getByRole("img", { name: "Phantom Blade Zero cover" }).getAttribute("class")).toBe(
            "bd-game-cover",
        );
        expectCompactPicture(
            screen.getByRole("link", { name: /Time Soul/ }).querySelector("img"),
            similarCover,
            cardSizes.shelfCoverSmall,
        );
        expect(document.querySelectorAll(".bd-picture")).toHaveLength(2);
    });

    it("closes the hero up without key art, and the cover stays the cover alone", async () => {
        const fake = fakeApp();
        const cover = igdbCover("hero");
        startWith(
            fake,
            "openGame",
            gameView(DetailPhase.Ready, gamePage("Phantom Blade Zero", { cover, backdrop: null })),
        );
        await renderApp("/games/42", fake);

        // The cover no longer stands in as the picture (LIB-058): the hero has no picture and no fade.
        expect(document.querySelector(".bd-game-hero__art")).toBeNull();
        expect(document.querySelector(".bd-game-page--picture")).toBeNull();
        expect(document.querySelectorAll(".bd-picture")).toHaveLength(1);
        expect(screen.getByRole("img", { name: "Phantom Blade Zero cover" })).toBeTruthy();
    });

    it("draws the key art behind the title, and closes up once it cannot load after one more try", async () => {
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage()));
        await renderApp("/games/42", fake);
        const art = () => document.querySelector(".bd-game-hero__art") as HTMLImageElement | null;
        expect(art()?.getAttribute("src")).toBe("https://images.test/backdrop.jpg");
        expect(document.querySelector(".bd-game-page--picture")).toBeTruthy();
        fireEvent.error(art() as HTMLImageElement);
        expect(art(), "asked for once more").toBeTruthy();
        fireEvent.error(art() as HTMLImageElement);
        expect(art()).toBeNull();
        expect(document.querySelector(".bd-game-page--picture")).toBeNull();
        expect(screen.getByRole("heading", { level: 1, name: "Phantom Blade Zero" })).toBeTruthy();
    });

    it("on phones draws Back and Share over the hero, with the bottom bar and no tab marked", async () => {
        media.desktop = false;
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Ready, gamePage()));
        await renderApp("/games/42", fake);
        expect(screen.getByRole("link", { name: strings.back })).toBeTruthy();
        const bar = screen.getByRole("navigation", { name: strings.mainNavigation });
        expect(bar.querySelector("[aria-current]")).toBeNull();
        // A guest's library buttons lead to sign-in.
        expect(screen.getByRole("link", { name: gameStrings.wishlist }).getAttribute("href")).toBe("/sign-in");
    });
});

describe("Media viewer", () => {
    // The page loads the viewer on first use, which can take longer than a test waits for the dialog.
    beforeAll(() => import("../components/media/MediaViewer"));

    async function openGame(page = gamePage()) {
        const fake = fakeApp();
        startWith(fake, "openGame", gameView(DetailPhase.Ready, page));
        const view = await renderApp("/games/42", fake);
        return { ...view, holder: last(fake.games) as FakeGame };
    }

    // Phase 1 review: the viewer kept a bare span for this label after the page's own copy became an Ink tag, so its
    // background, size and padding were gone. Every place that carries the class must be the Ink tag.
    it("marks a video with the same Ink YouTube tag as the page, and every user of the class is that tag", async () => {
        await openGame();
        await userEvent.click(screen.getByRole("button", { name: gameStrings.openFullScreen }));
        const dialog = await screen.findByRole("dialog", { name: mediaStrings.dialog("Phantom Blade Zero") });
        const label = dialog.querySelector(".bd-media-source") as HTMLElement | null;
        expect(label?.className).toContain("bd-tag--ink");
        expect(label?.textContent).toBe(mediaStrings.youTube);
        expect(label?.getAttribute("aria-hidden")).toBe("true");
        for (const user of document.querySelectorAll(".bd-media-source")) {
            expect(user.className, "a bare span would have no look").toContain("bd-tag");
        }
        await userEvent.click(within(dialog).getByRole("button", { name: mediaStrings.screenshot(2, 2) }));
        expect(dialog.querySelector(".bd-media-source")).toBeNull();
    });

    it("loads nothing from YouTube until play is pressed, then the Kotlin embed address", async () => {
        await openGame();
        const length = window.history.length;
        const opener = screen.getByRole("button", { name: gameStrings.openFullScreen });
        await userEvent.click(opener);
        const dialog = await screen.findByRole("dialog", { name: mediaStrings.dialog("Phantom Blade Zero") });
        expect(dialog.getAttribute("aria-modal")).toBe("true");
        expect(window.history.length).toBe(length + 1);
        expect(document.querySelector("iframe")).toBeNull();
        expect(within(dialog).getByText(`${mediaStrings.video(1, 1)} · 1 / 3`)).toBeTruthy();
        await userEvent.click(within(dialog).getByRole("button", { name: mediaStrings.play(1, 1) }));
        const frame = document.querySelector("iframe");
        expect(frame?.getAttribute("src")).toBe("https://www.youtube-nocookie.com/embed/vid1?autoplay=1");
        expect(frame?.getAttribute("sandbox")).toBe("allow-scripts allow-same-origin allow-presentation allow-popups");
        expect(frame?.getAttribute("referrerpolicy")).toBe("strict-origin-when-cross-origin");
        expect(frame?.getAttribute("title")).toBe(mediaStrings.videoOf("Phantom Blade Zero", 1, 1));
        expect(
            within(dialog)
                .getByRole("link", { name: /Watch on YouTube/ })
                .getAttribute("href"),
        ).toBe("https://www.youtube.com/watch?v=vid1");
        // Focus stays in the page, not in YouTube's frame, so Escape still closes the viewer.
        expect(document.activeElement).toBe(dialog);
        const popped = nextPopState();
        await userEvent.keyboard("{Escape}");
        await popped;
        await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
        expect(document.activeElement).toBe(opener);
    });

    it("pressing play on the page opens the viewer on that video and plays it", async () => {
        await openGame();
        await userEvent.click(screen.getByRole("button", { name: mediaStrings.play(1, 1) }));
        await screen.findByRole("dialog");
        expect(document.querySelector("iframe")?.getAttribute("src")).toBe(
            "https://www.youtube-nocookie.com/embed/vid1?autoplay=1",
        );
    });

    it("opens on the clicked item, moves with the arrow keys, and closes with Escape, returning focus", async () => {
        await openGame();
        await userEvent.click(screen.getByRole("button", { name: mediaStrings.screenshot(2, 2) }));
        expect(screen.getByText(gameStrings.mediaPosition(3, 3))).toBeTruthy();
        const opener = screen.getByRole("button", {
            name: `${gameStrings.openFullScreen}, ${mediaStrings.screenshot(2, 2)}`,
        });
        await userEvent.click(opener);
        const dialog = await screen.findByRole("dialog");
        expect(within(dialog).getByText(`${mediaStrings.screenshot(2, 2)} · 3 / 3`)).toBeTruthy();
        expect(
            within(dialog).getByRole("img", { name: mediaStrings.screenshotOf("Phantom Blade Zero", 2, 2) }),
        ).toBeTruthy();
        expect(document.activeElement).toBe(within(dialog).getByRole("button", { name: mediaStrings.close }));
        await userEvent.keyboard("{ArrowLeft}");
        expect(within(dialog).getByText(`${mediaStrings.screenshot(1, 2)} · 2 / 3`)).toBeTruthy();
        await userEvent.keyboard("{ArrowLeft}{ArrowLeft}{ArrowLeft}");
        expect(within(dialog).getByText(`${mediaStrings.video(1, 1)} · 1 / 3`)).toBeTruthy();
        const popped = nextPopState();
        await userEvent.keyboard("{Escape}");
        await popped;
        await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
        expect(document.activeElement).toBe(opener);
    });

    /** Opens the last screenshot, in a 400 by 800 frame with a 1280 by 720 file. */
    async function openScreenshot() {
        const media = [...gamePage().media].map((item) => {
            const { src } = item.preview;
            return { ...item, preview: image(src, [[ImageSize.ScreenshotBig, src]]) };
        });
        await openGame(gamePage(undefined, { media }));
        await userEvent.click(screen.getByRole("button", { name: mediaStrings.screenshot(2, 2) }));
        await userEvent.click(
            screen.getByRole("button", { name: `${gameStrings.openFullScreen}, ${mediaStrings.screenshot(2, 2)}` }),
        );
        const dialog = await screen.findByRole("dialog");
        const frame = dialog.querySelector(".bd-viewer__media") as HTMLElement;
        const picture = dialog.querySelector(".bd-viewer__picture") as HTMLElement;
        const size = (element: Element, sizes: Record<string, number>) => {
            for (const [name, value] of Object.entries(sizes)) {
                Object.defineProperty(element, name, { configurable: true, value });
            }
        };
        size(frame, { clientWidth: 400, clientHeight: 800 });
        frame.getBoundingClientRect = () => ({ left: 0, top: 0, width: 400, height: 800 }) as DOMRect;
        size(picture.querySelector("img") as Element, { naturalWidth: 1280, naturalHeight: 720 });
        // A browser accepts a finger that is down. jsdom knows only its own mouse, and refuses every other pointer.
        const capture = vi.fn<(pointerId: number) => void>();
        frame.setPointerCapture = capture;
        /** A finger's event at a time in milliseconds. jsdom's own pointer events carry neither place nor time. */
        const finger = (type: string, id: number, x: number, y: number, at: number) => {
            const event = new MouseEvent(type, { bubbles: true, cancelable: true, clientX: x, clientY: y });
            Object.defineProperties(event, { pointerId: { value: id }, timeStamp: { value: at } });
            act(() => void frame.dispatchEvent(event));
        };
        const tap = (x: number, y: number, at: number) => {
            finger("pointerdown", 1, x, y, at);
            finger("pointerup", 1, x, y, at + 60);
        };
        return { dialog, frame, picture, finger, tap, capture };
    }

    it("has no Fit and Fill, and its Zoom button enlarges the picture and then shows all of it", async () => {
        const { dialog, frame, picture } = await openScreenshot();
        expect(within(dialog).queryAllByRole("radio")).toEqual([]);
        await userEvent.click(within(dialog).getByRole("button", { name: mediaStrings.zoomIn }));
        expect(picture.style.transform).toBe("translate(0px) scale(2.5)");
        expect(frame.classList.contains("is-enlarged")).toBe(true);
        expect(picture.querySelector("img")?.getAttribute("sizes"), "the larger file").toBe("250vw");
        await userEvent.click(within(dialog).getByRole("button", { name: mediaStrings.zoomOut }));
        expect(picture.style.transform).toBe("");
        expect(within(dialog).getByRole("button", { name: mediaStrings.zoomIn })).toBeTruthy();
    });

    it("follows two fingers that spread, and one finger once it is enlarged, up to the picture's edge", async () => {
        const { picture, finger, capture } = await openScreenshot();
        finger("pointerdown", 1, 200, 400, 0);
        finger("pointermove", 1, 260, 400, 10);
        expect(picture.style.transform, "one finger leaves the whole picture alone").toBe("");
        finger("pointermove", 1, 150, 400, 20);
        finger("pointerdown", 2, 250, 400, 30);
        finger("pointermove", 2, 350, 400, 40);
        // The fingers are twice as far apart, and the middle between them moved 50 to the right.
        expect(picture.style.transform).toBe("translate(50px) scale(2)");
        expect(capture.mock.calls, "the frame keeps hearing both fingers").toEqual([[1], [2]]);
        finger("pointerup", 2, 350, 400, 50);
        finger("pointermove", 1, 900, 400, 60);
        expect(picture.style.transform).toBe("translate(200px) scale(2)");
        finger("pointerup", 1, 900, 400, 70);
        finger("pointermove", 1, 100, 400, 80);
        expect(picture.style.transform, "a lifted finger moves nothing").toBe("translate(200px) scale(2)");
        const image = picture.querySelector("img") as Element;
        expect(fireEvent.dragStart(image), "a mouse drags the picture, not a copy of the image").toBe(false);
    });

    it("zooms at a double tap, and not at two slow, distant or dragged ones", async () => {
        const { picture, finger, tap } = await openScreenshot();
        tap(100, 400, 0);
        tap(100, 400, 500);
        expect(picture.style.transform, "slow").toBe("");
        tap(300, 400, 700);
        expect(picture.style.transform, "distant").toBe("");
        finger("pointerdown", 1, 300, 400, 900);
        finger("pointermove", 1, 330, 400, 910);
        finger("pointerup", 1, 300, 400, 920);
        expect(picture.style.transform, "dragged").toBe("");
        tap(100, 400, 2000);
        tap(105, 402, 2150);
        // What was 95 left of the centre stays there.
        expect(picture.style.transform).toBe("translate(142.5px) scale(2.5)");
        tap(300, 400, 2300);
        expect(picture.style.transform, "a third tap starts anew").toBe("translate(142.5px) scale(2.5)");
        tap(300, 400, 2450);
        expect(picture.style.transform).toBe("");
    });

    it("starts over after a touch the browser took away", async () => {
        const { picture, finger } = await openScreenshot();
        finger("pointerdown", 1, 150, 400, 0);
        finger("pointercancel", 1, 150, 400, 10);
        finger("pointerdown", 2, 250, 400, 20);
        finger("pointermove", 2, 350, 400, 30);
        expect(picture.style.transform).toBe("");
    });

    it("zooms with + − and 0, moves an enlarged picture with the arrows, and shows the next one whole", async () => {
        const { dialog, picture } = await openScreenshot();
        await userEvent.keyboard("+");
        expect(picture.style.transform).toBe("translate(0px) scale(1.25)");
        await userEvent.keyboard("{ArrowRight}");
        expect(picture.style.transform).toBe("translate(-50px) scale(1.25)");
        expect(within(dialog).getByText(`${mediaStrings.screenshot(2, 2)} · 3 / 3`)).toBeTruthy();
        await userEvent.keyboard("-");
        expect(picture.style.transform).toBe("");
        await userEvent.keyboard("==");
        expect(picture.style.transform).not.toBe("");
        await userEvent.keyboard("0");
        expect(picture.style.transform).toBe("");
        await userEvent.keyboard("+");
        await userEvent.click(within(dialog).getByRole("button", { name: mediaStrings.screenshot(1, 2) }));
        expect(within(dialog).getByText(`${mediaStrings.screenshot(1, 2)} · 2 / 3`)).toBeTruthy();
        expect((dialog.querySelector(".bd-viewer__picture") as HTMLElement).style.transform).toBe("");
        await userEvent.keyboard("{ArrowLeft}");
        expect(within(dialog).getByText(`${mediaStrings.video(1, 1)} · 1 / 3`)).toBeTruthy();
        expect(within(dialog).queryByRole("button", { name: mediaStrings.zoomIn }), "a video has no zoom").toBeNull();
    });

    it("keeps Tab inside the dialog", async () => {
        await openGame();
        await userEvent.click(screen.getByRole("button", { name: gameStrings.openFullScreen }));
        const dialog = await screen.findByRole("dialog");
        const close = within(dialog).getByRole("button", { name: mediaStrings.close });
        const thumbs = within(dialog).getAllByRole("button", { name: /of/ });
        const lastThumb = thumbs[thumbs.length - 1];
        lastThumb?.focus();
        await userEvent.tab();
        expect(dialog.contains(document.activeElement)).toBe(true);
        expect(document.activeElement).not.toBe(document.body);
        close.focus();
        await userEvent.tab({ shift: true });
        expect(dialog.contains(document.activeElement)).toBe(true);
    });

    it("closes with the browser's Back and opens again with Forward, without starting a video", async () => {
        const { router } = await openGame();
        await userEvent.click(screen.getByRole("button", { name: mediaStrings.play(1, 1) }));
        await screen.findByRole("dialog");
        expect(router.getLocation().overlay).toBe("media");
        let popped = nextPopState();
        act(() => window.history.back());
        await popped;
        await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
        expect(window.location.pathname).toBe("/games/42");
        popped = nextPopState();
        act(() => window.history.forward());
        await popped;
        expect(await screen.findByRole("dialog")).toBeTruthy();
        expect(document.querySelector("iframe")).toBeNull();
    });
});

describe("Giveaway page", () => {
    it("shows a running giveaway with Kotlin's links and dates", async () => {
        const fake = fakeApp();
        startWith(fake, "openGiveaway", giveawayView(DetailPhase.Ready, giveawayPage()));
        await renderApp("/giveaway/7", fake);
        expect(fake.app.openGiveaway).toHaveBeenCalledWith(7);
        const title = "Untitled Goose Game (Epic Games) Giveaway";
        expect(screen.getByRole("heading", { level: 1, name: title })).toBeTruthy();
        await waitFor(() => expect(document.title).toBe(`${title} | Braindance`));
        const get = screen.getByRole("link", { name: /Get giveaway/ });
        expect(get.getAttribute("href")).toBe("https://store.example/claim");
        expect(get.getAttribute("rel")).toBe("noopener noreferrer");
        expect(screen.getByRole("link", { name: /View on GamerPower/ }).getAttribute("href")).toBe(
            "https://gamerpower.example/giveaway",
        );
        expect(screen.getAllByText(giveawayStrings.tomorrow).length).toBeGreaterThan(0);
        expect(screen.getByText("Dec 9, 2026")).toBeTruthy();
        expect(screen.getByText("12,480+ players")).toBeTruthy();
        const trail = screen.getByRole("navigation", { name: strings.breadcrumb });
        expect(within(trail).getByRole("link", { name: giveawayStrings.latestGiveaways }).getAttribute("href")).toBe(
            "/giveaways",
        );
        const claim = screen.getByRole("heading", { level: 2, name: giveawayStrings.howToClaim }).closest("section");
        expect(within(claim as HTMLElement).getAllByRole("listitem")).toHaveLength(3);
    });

    it("says an ended giveaway ended and points to the current ones", async () => {
        const fake = fakeApp();
        startWith(
            fake,
            "openGiveaway",
            giveawayView(
                DetailPhase.Ready,
                giveawayPage({ ending: GiveawayEndingKind.Ended, endDate: "Dec 7, 2026", daysLeft: null }),
            ),
        );
        await renderApp("/giveaway/7", fake);
        expect(screen.getByText(giveawayStrings.giveawayEnded)).toBeTruthy();
        // It is a real button that cannot be pressed, and not text that only looks like one.
        expect(
            (screen.getByRole("button", { name: giveawayStrings.giveawayEnded }) as HTMLButtonElement).disabled,
        ).toBe(true);
        expect(screen.queryByRole("link", { name: /Get giveaway/ })).toBeNull();
        expect(screen.getByRole("link", { name: giveawayStrings.seeCurrent }).getAttribute("href")).toBe("/giveaways");
        expect(screen.getAllByText("Dec 7, 2026").length).toBeGreaterThan(0);
    });

    it("shows a giveaway the source no longer has as gone", async () => {
        const fake = fakeApp();
        startWith(fake, "openGiveaway", giveawayView(DetailPhase.NotFound));
        await renderApp("/giveaway/7", fake);
        expect(screen.getByRole("heading", { level: 1, name: giveawayStrings.goneTitle })).toBeTruthy();
        expect(screen.getByRole("link", { name: giveawayStrings.seeCurrent }).getAttribute("href")).toBe("/giveaways");
    });

    it("retries a failed load through Kotlin", async () => {
        const fake = fakeApp();
        startWith(fake, "openGiveaway", giveawayView(DetailPhase.Failed, null, ErrorKind.Network));
        await renderApp("/giveaway/7", fake);
        expect(screen.getByRole("heading", { level: 1, name: strings.status.cantReachServer })).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: strings.tryAgain }));
        expect((last(fake.giveawayPages) as FakeGiveaway).retry).toHaveBeenCalledTimes(1);
    });

    it("shares the Kotlin link", async () => {
        const writeText = vi.fn(() => Promise.resolve());
        vi.stubGlobal("navigator", { ...navigator, share: undefined, clipboard: { writeText } });
        const fake = fakeApp();
        startWith(fake, "openGiveaway", giveawayView(DetailPhase.Ready, giveawayPage()));
        await renderApp("/giveaway/7", fake);
        await userEvent.click(screen.getByRole("button", { name: "Share this giveaway" }));
        await userEvent.click(screen.getByRole("button", { name: shareStrings.copyLink }));
        expect(writeText).toHaveBeenCalledWith("https://app.test/giveaway/7");
    });

    it("shows its loading hero first", async () => {
        const fake = fakeApp();
        await renderLoading("/giveaway/7", fake);
        expect(document.querySelector(".bd-detail-hero--skeleton")).toBeTruthy();
    });
});

describe("Event page", () => {
    const ended = {
        ...eventCard(1, EventStatusKey.Ended, "INDIE Live Expo"),
        dateKind: EventDateKind.Absolute,
        dateValue: "Dec 1, 2026, 4:00 AM",
        startDay: "Dec 1, 2026",
    } as unknown as EventCard;

    it("shows an ended event with its day, time, stream, and featured games", async () => {
        const fake = fakeApp();
        startWith(fake, "openEvent", eventView(EventPhase.Ready, ended, [game(7, "Replaced"), game(8)]));
        await renderApp("/events/1", fake);
        expect(fake.app.openEvent).toHaveBeenCalledWith(1);
        expect(screen.getByRole("heading", { level: 1, name: "INDIE Live Expo" })).toBeTruthy();
        expect(screen.getByText(eventStrings.status.Ended)).toBeTruthy();
        expect(screen.getByText("Dec 1, 2026")).toBeTruthy();
        expect(screen.getByText("4:00 – 8:00 AM, your time")).toBeTruthy();
        expect(screen.getByRole("link", { name: /Watch/ }).getAttribute("href")).toBe("https://stream.example/watch");
        expect(screen.getByRole("link", { name: /Replaced/ }).getAttribute("href")).toBe("/games/7");
        expect(screen.getByText("2")).toBeTruthy();
        // The count is a numeral whose word only screen readers get.
        expect(document.querySelector(".bd-count-header__count")?.textContent).toBe("2 games");
        const trail = screen.getByRole("navigation", { name: strings.breadcrumb });
        expect(within(trail).getByRole("link", { name: strings.gamingEvents }).getAttribute("href")).toBe("/events");
    });

    // Owner 2026-12-21: event art keeps the board's fixed 16:9 frame, and a square logo shows whole inside it.
    it("keeps its 16:9 art when a square logo loads, the logo whole inside it", async () => {
        const fake = fakeApp();
        const small = "https://images.igdb.com/igdb/image/upload/t_cover_big_2x/el1.webp";
        const large = "https://images.igdb.com/igdb/image/upload/t_720p/el1.webp";
        const logo = image(large, [
            [ImageSize.EventLogoBig2x, small],
            [ImageSize.EventLogoP720, large],
        ]);
        startWith(fake, "openEvent", eventView(EventPhase.Ready, { ...ended, logo } as EventCard));
        await renderApp("/events/1", fake);
        const art = document.querySelector(".bd-detail-art") as HTMLElement;
        const img = art.querySelector("img") as HTMLImageElement;
        Object.defineProperty(img, "naturalWidth", { value: 554, configurable: true });
        Object.defineProperty(img, "naturalHeight", { value: 554, configurable: true });
        fireEvent.load(img);

        expect(art.classList.contains("bd-detail-art--logo")).toBe(true);
        expect(art.getAttribute("style")).toBeNull();
        expect(img.getAttribute("srcset")).toBe(`${small} 528w, ${large} 1280w`);
        expect(img.getAttribute("sizes")).toBe("(width < 37.5em) 100vw, 448px");
    });

    it("keeps its games' covers at full size on phones, since two fill the screen", async () => {
        const fake = fakeApp();
        const cover = igdbCover("c7");
        startWith(fake, "openEvent", eventView(EventPhase.Ready, ended, [game(7, "Replaced", null, null, cover)]));
        await renderApp("/events/1", fake);

        expect(document.querySelectorAll(".bd-picture, .bd-event-games source")).toHaveLength(0);
        expectPlainImage(
            screen.getByRole("link", { name: /Replaced/ }).querySelector("img"),
            cover,
            "(width < 37.5em) 50vw, 180px",
        );
    });

    it("says games come after the show for an upcoming event, and that a live one is live", async () => {
        const fake = fakeApp();
        startWith(fake, "openEvent", eventView(EventPhase.Ready, eventCard(2, EventStatusKey.Upcoming, "Next show")));
        await renderApp("/events/2", fake);
        expect(screen.getByRole("heading", { level: 3, name: eventStrings.afterTheShow })).toBeTruthy();
        expect(screen.getByRole("link", { name: /Open stream/ })).toBeTruthy();
        act(() =>
            last(fake.eventPages).state.set(
                eventView(EventPhase.Ready, eventCard(2, EventStatusKey.Live, "Next show")),
            ),
        );
        expect(screen.getByText(eventStrings.status.Live)).toBeTruthy();
    });

    it("keeps a known event when its games fail, with Try again", async () => {
        const fake = fakeApp();
        startWith(fake, "openEvent", eventView(EventPhase.Failed, ended, [], ErrorKind.Server));
        await renderApp("/events/1", fake);
        expect(screen.getByRole("heading", { level: 1, name: "INDIE Live Expo" })).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: strings.tryAgain }));
        expect((last(fake.eventPages) as FakeEvent).retry).toHaveBeenCalledTimes(1);
    });

    it("takes the page for a failure without the event, and says an unknown event is unavailable", async () => {
        const fake = fakeApp();
        startWith(fake, "openEvent", eventView(EventPhase.Failed, null, [], ErrorKind.Network));
        await renderApp("/events/1", fake);
        expect(screen.getByRole("heading", { level: 1, name: strings.status.cantReachServer })).toBeTruthy();
        act(() => last(fake.eventPages).state.set(eventView(EventPhase.Unavailable)));
        expect(screen.getByRole("heading", { level: 1, name: eventStrings.unavailable })).toBeTruthy();
    });

    it("keeps the bottom bar on phones, with Home current", async () => {
        media.desktop = false;
        const fake = fakeApp();
        startWith(fake, "openEvent", eventView(EventPhase.Ready, ended));
        await renderApp("/events/1", fake);
        expect(screen.getByRole("navigation", { name: strings.mainNavigation })).toBeTruthy();
        expect(screen.getByRole("link", { name: strings.back })).toBeTruthy();
    });

    it("shows its loading hero first", async () => {
        const fake = fakeApp();
        await renderLoading("/events/1", fake);
        expect(document.querySelector(".bd-detail-hero--skeleton")).toBeTruthy();
    });
});

describe("Event dates on cards", () => {
    it("write a date as the day alone, as Kotlin gives it for the web", () => {
        expect(eventDate(ended())).toBe("Dec 1, 2026");
    });

    function ended() {
        return {
            ...eventCard(1, EventStatusKey.Ended),
            dateKind: EventDateKind.Absolute,
            dateValue: "Dec 1, 2026, 12:54 PM",
            startDay: "Dec 1, 2026",
        } as unknown as Parameters<typeof eventDate>[0];
    }
});
