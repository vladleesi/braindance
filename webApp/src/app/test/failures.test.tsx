// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { DetailPhase } from "braindance";
import { beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import { App } from "../App";
import { homeStrings } from "../components/browse/heroModel";
import { gameStrings, mediaStrings } from "../components/detail/detailStrings";
import { Router } from "../router/router";
import { strings } from "../strings";
import { type FakeApp, fakeApp, gamePage, gameView } from "../testing/fakes";
import { findPage, nextPopState, renderApp } from "../testing/render";

// How many of the next loads of each module fail, as a page's code does when the connection drops or a new version of
// the site replaced it. Vitest runs a module's factory again after it threw, as a browser fetches a failed module again.
const fail = vi.hoisted(() => ({ discover: 0, releases: 0, news: 0, viewer: 0, footerThrows: false }));

async function failing<T>(count: "discover" | "releases" | "news" | "viewer", load: () => Promise<T>): Promise<T> {
    if (fail[count] > 0) {
        fail[count] -= 1;
        throw new TypeError("Failed to fetch dynamically imported module");
    }
    return load();
}

vi.mock("../pages/DiscoverPage", (original) => failing("discover", original));
vi.mock("../pages/ReleasesPage", (original) => failing("releases", original));
vi.mock("../pages/NewsPage", (original) => failing("news", original));
vi.mock("../components/media/MediaViewer", (original) => failing("viewer", original));
vi.mock("../components/shell/Footer", async (original) => {
    const module = await original<typeof import("../components/shell/Footer")>();
    return {
        ...module,
        Footer: () => {
            if (fail.footerThrows) throw new Error("drawing failed");
            return module.Footer();
        },
    };
});

beforeEach(() => {
    // React reports each caught failure on the console; the tests check what the page shows instead.
    vi.spyOn(console, "error").mockImplementation(() => {});
});

function main(): HTMLElement {
    return screen.getByRole("main");
}

describe("A page whose code cannot load", () => {
    it("keeps the shell, says so with one announced heading, and loads the page on Try again", async () => {
        fail.discover = 1;
        await renderApp("/discover");
        expect(screen.getByRole("banner")).toBeTruthy();
        expect(screen.getByRole("navigation", { name: strings.mainNavigation })).toBeTruthy();
        expect(screen.getByRole("contentinfo")).toBeTruthy();
        expect(screen.getAllByRole("heading", { level: 1 }).map((h) => h.textContent)).toEqual([
            strings.status.somethingWentWrong,
        ]);
        expect(within(main()).getByRole("alert").textContent).toBe(strings.status.pageNotLoaded);
        expect(within(main()).getByRole("button", { name: strings.reloadPage })).toBeTruthy();

        await userEvent.click(within(main()).getByRole("button", { name: strings.tryAgain }));
        const heading = await findPage(strings.pages.Discover);
        expect(within(main()).queryByRole("alert")).toBeNull();
        // The page drawn in place takes focus, as after a navigation, rather than leaving it on the removed button.
        await waitFor(() => expect(document.activeElement).toBe(heading));
    });

    it("shows the offline message without a connection, and fails again while still offline", async () => {
        vi.spyOn(navigator, "onLine", "get").mockReturnValue(false);
        fail.releases = 2;
        await renderApp("/releases");
        expect(screen.getByRole("heading", { level: 1 }).textContent).toBe(strings.status.cantReachServer);
        expect(within(main()).getByRole("alert").textContent).toBe(strings.status.checkConnection);

        await userEvent.click(within(main()).getByRole("button", { name: strings.tryAgain }));
        await waitFor(() => expect(fail.releases).toBe(0));
        expect(await findPage(strings.status.cantReachServer)).toBeTruthy();

        await userEvent.click(within(main()).getByRole("button", { name: strings.tryAgain }));
        expect(await findPage(strings.pages.Releases)).toBeTruthy();
    });

    it("leaves the failure for another page, and Back and Forward draw each page normally", async () => {
        const { router } = await renderApp("/");
        fail.news = 1;
        const navigation = screen.getByRole("navigation", { name: strings.mainNavigation });
        await userEvent.click(within(navigation).getByRole("link", { name: strings.navigation.news }));
        expect(await findPage(strings.status.somethingWentWrong)).toBeTruthy();
        expect(window.location.pathname).toBe("/news");

        await userEvent.click(within(navigation).getByRole("link", { name: strings.navigation.home }));
        expect(await findPage(homeStrings.title)).toBeTruthy();

        let popped = nextPopState();
        act(() => window.history.back());
        await popped;
        expect(await findPage(strings.pages.News)).toBeTruthy();
        expect(router.getLocation().path).toBe("/news");

        popped = nextPopState();
        act(() => window.history.forward());
        await popped;
        expect(await findPage(homeStrings.title)).toBeTruthy();
    });
});

/** Makes the next game holder start loaded, with media, as one Kotlin had already loaded would. */
function loadedGame(fake: FakeApp) {
    const app = fake.app as unknown as { openGame: (id: number) => { state: { set(value: unknown): void } } };
    const original = app.openGame;
    app.openGame = vi.fn((id: number) => {
        const holder = original(id);
        holder.state.set(gameView(DetailPhase.Ready, gamePage()));
        return holder;
    });
}

describe("A media viewer whose code cannot load", () => {
    // Loads the real viewer ahead, because its first load can take longer than a test waits for the dialog. The page's
    // own load still goes through the mock above and fails as often as the test says.
    beforeAll(() => vi.importActual("../components/media/MediaViewer"));

    it("closes through history and says so, keeps the page, and opens on the next try", async () => {
        const fake = fakeApp();
        loadedGame(fake);
        const { router } = await renderApp("/games/42", fake);
        const length = window.history.length;
        fail.viewer = 1;

        await userEvent.click(screen.getByRole("button", { name: gameStrings.openFullScreen }));
        await waitFor(() => expect(document.querySelector(".bd-toast")?.textContent).toContain(mediaStrings.notLoaded));
        await waitFor(() => expect(router.getLocation().overlay).toBeNull());
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(screen.getByRole("heading", { level: 1, name: "Phantom Blade Zero" })).toBeTruthy();
        expect(window.location.pathname).toBe("/games/42");

        await userEvent.click(screen.getByRole("button", { name: gameStrings.openFullScreen }));
        const dialog = await screen.findByRole("dialog", { name: mediaStrings.dialog("Phantom Blade Zero") });
        await userEvent.click(within(dialog).getByRole("button", { name: mediaStrings.close }));
        await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
        expect(window.history.length).toBe(length + 1);
        expect(router.getLocation().path).toBe("/games/42");
    });
});

describe("A part of the app outside the page that fails to draw", () => {
    it("shows a plain message with a way to reload instead of an empty document", async () => {
        fail.footerThrows = true;
        try {
            const fake = fakeApp();
            window.history.replaceState(null, "", "/");
            const router = new Router(fake.app.routes, window, "/", null);
            const { container } = render(<App app={fake.app} router={router} />);
            const alert = await screen.findByRole("alert");
            expect(alert.textContent).toContain(strings.appFailed);
            expect(within(alert).getByRole("button", { name: strings.reloadPage })).toBeTruthy();
            expect(container.childElementCount).toBe(1);
        } finally {
            fail.footerThrows = false;
        }
    });
});
