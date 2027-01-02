// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { DetailPhase, ErrorKind, GameLibraryKind } from "braindance";
import { describe, expect, it } from "vitest";
import { detailStrings } from "../components/detail/detailStrings";
import { gameLogStrings } from "../components/library/gameLogStrings";
import { strings } from "../strings";
import { type FakeGame, fakeApp, gamePage, gameView } from "../testing/fakes";
import { gameLibraryView } from "../testing/libraryFakes";
import { renderApp } from "../testing/render";

const NAME = "Phantom Blade Zero";

/** What Kotlin gives before the details: the name and cover, and whether a picture is likely to come. */
const preview = (expectsBackdrop = true) =>
    gamePage(NAME, {
        summary: null,
        storyline: null,
        backdrop: null,
        expectsBackdrop,
        releaseDate: null,
        developer: null,
        platforms: [],
        platformNames: [],
        genres: [],
        stores: [],
        versions: [],
        related: [],
        media: [],
        facts: [],
        playTimes: [],
        badges: [],
        websites: [],
        socials: [],
    });

/** Opens game 42 while its details are on their way, with its name and cover known already. */
async function openLoading(): Promise<FakeGame> {
    const fake = fakeApp();
    const open = fake.app.openGame;
    let game: FakeGame | undefined;
    fake.app.openGame = ((id: number) => {
        const holder = open(id);
        game = holder as unknown as FakeGame;
        game.state.set(gameView(DetailPhase.Loading, preview()));
        return holder;
    }) as typeof open;
    await renderApp("/games/42", fake);
    if (!game) throw new Error("The game page did not open");
    return game;
}

const skeletons = (within: string) => document.querySelectorAll(`${within} .bd-skeleton`).length;

describe("A game's page while its details load", () => {
    it("shows the name and cover at once, with a placeholder for everything else", async () => {
        await openLoading();
        expect(screen.getByRole("heading", { level: 1, name: NAME })).toBeTruthy();
        expect(document.querySelector("img.bd-game-cover")).toBeTruthy();
        expect(skeletons(".bd-game-hero__info")).toBeGreaterThanOrEqual(2);
        expect(skeletons(".bd-detail-main")).toBeGreaterThanOrEqual(2);
        expect(skeletons(".bd-detail-aside")).toBe(1);
        expect(document.querySelector(".bd-detail-body")?.getAttribute("aria-busy")).toBe("true");
        expect(screen.getByText(detailStrings.loading).getAttribute("role")).toBe("status");
    });

    it("keeps the same cover and title when the details arrive, and takes every placeholder away", async () => {
        const game = await openLoading();
        const title = screen.getByRole("heading", { level: 1 });
        const cover = document.querySelector("img.bd-game-cover");
        act(() => game.state.set(gameView(DetailPhase.Ready, gamePage(NAME))));
        expect(screen.getByRole("heading", { level: 1 })).toBe(title);
        expect(document.querySelector("img.bd-game-cover")).toBe(cover);
        expect(document.querySelector(".bd-game-page--waiting")).toBeNull();
        expect(skeletons(".bd-detail-main")).toBe(0);
        expect(skeletons(".bd-game-facts")).toBe(0);
        expect(screen.queryByText(detailStrings.loading)).toBeNull();
    });

    it("keeps the log line's place for a game in the collection, until its line can show", async () => {
        const game = await openLoading();
        const places = () => document.querySelectorAll(".bd-game-row .bd-log-line--place").length;
        expect(places(), "a game not in the collection has no line").toBe(0);
        act(() => game.library.set(gameLibraryView(GameLibraryKind.InCollection, "Playing")));
        expect(places()).toBe(1);
        act(() => {
            game.state.set(gameView(DetailPhase.Ready, gamePage(NAME)));
            game.log.line.set({ verdict: null, hours: null, platform: null });
        });
        expect(places()).toBe(0);
        expect(screen.getByRole("button", { name: gameLogStrings.add })).toBeTruthy();
    });

    it("keeps the picture's place, so the cover does not move when a picture arrives", async () => {
        await openLoading();
        expect(document.querySelector(".bd-game-page--picture")).toBeTruthy();
    });

    it("keeps no place for a picture the game is known not to have", async () => {
        const game = await openLoading();
        act(() => game.state.set(gameView(DetailPhase.Loading, preview(false))));
        expect(document.querySelector(".bd-game-page--picture")).toBeNull();
    });

    it("keeps the hero after a failure and tries again under it", async () => {
        const game = await openLoading();
        const title = screen.getByRole("heading", { level: 1 });
        act(() => game.state.set(gameView(DetailPhase.Failed, preview(), { error: ErrorKind.Server })));
        expect(screen.getByRole("heading", { level: 1 })).toBe(title);
        expect(screen.getByRole("alert").textContent).toContain(strings.errors.Server);
        expect(skeletons(".bd-detail-main")).toBe(0);
        await userEvent.click(screen.getByRole("button", { name: strings.tryAgain }));
        expect(game.retry).toHaveBeenCalledTimes(1);
    });

    it("shows the whole placeholder page for a game nothing is known of, and the whole failure after it", async () => {
        // Opened with a name first, because the page's heading is what the test waits for.
        const game = await openLoading();
        act(() => game.state.set(gameView(DetailPhase.Loading)));
        expect(document.querySelector(".bd-game-hero--skeleton")).toBeTruthy();
        expect(screen.queryByRole("heading", { level: 1 })).toBeNull();
        act(() => game.state.set(gameView(DetailPhase.Failed, null, { error: ErrorKind.Server })));
        expect(screen.getByRole("heading", { level: 1, name: strings.status.somethingWentWrong })).toBeTruthy();
    });

    it("says a game is gone, whatever a list showed of it", async () => {
        const game = await openLoading();
        act(() => game.state.set(gameView(DetailPhase.NotFound)));
        expect(screen.getByRole("heading", { level: 1, name: strings.status.notFoundTitle })).toBeTruthy();
    });
});
