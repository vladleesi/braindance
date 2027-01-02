// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { act, cleanup, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { LibrarySection, LibrarySortKey, LoadStatus, MoreKind } from "braindance";
import { describe, expect, it, onTestFinished, vi } from "vitest";
import { App } from "../App";
import { LibraryViewKind } from "../bridge/preferences";
import { shareStrings } from "../components/browse/share";
import { libraryStrings } from "../components/library/libraryStrings";
import { preloadPage } from "../router/pages";
import { Router } from "../router/router";
import { strings } from "../strings";
import { getCount } from "../testing/counts";
import { type FakeApp, fakeApp } from "../testing/fakes";
import {
    ErrorKind,
    type FakeLibrary,
    type fakeLibrary,
    LIST_ID,
    LibraryAccountKind,
    libraryCard,
    libraryListView,
    libraryResults,
    libraryView,
    overviewView,
} from "../testing/libraryFakes";
import { media } from "../testing/media";
import { nextPopState, renderApp } from "../testing/render";

const words = libraryStrings;

/** An app whose library screen for [section] starts as [view]. */
function appWith(view: ReturnType<typeof libraryView>, _section: LibrarySection = LibrarySection.All): FakeApp {
    const fake = fakeApp();
    const open = fake.app.openLibrary;
    fake.app.openLibrary = ((requested: LibrarySection) => {
        const screen = open(requested) as unknown as ReturnType<typeof fakeLibrary>;
        screen.state.set(view);
        return screen as never;
    }) as typeof fake.app.openLibrary;
    return fake;
}

/** Whether the last thing Kotlin heard about the page is that it shows, not that it left the screen. */
function toldItIsShown(page: Pick<FakeLibrary, "revalidate" | "hide"> | undefined): boolean {
    const last = (call: FakeLibrary["hide"] | undefined) => Math.max(0, ...(call?.mock.invocationCallOrder ?? []));
    return last(page?.revalidate) > last(page?.hide);
}

/** Renders a page that shows only its name in the tab bar, as it does in a tab that was never seen. */
async function renderUnseen(path: string, fake: FakeApp) {
    window.history.replaceState(null, "", path);
    const router = new Router(fake.app.routes, window, "/", null);
    await preloadPage(router.pageAt(path));
    document.title = "";
    render(<App app={fake.app} router={router} preferences={fake.preferences} counting={null} />);
    await waitFor(() => expect(document.title).toBe(`${words.title}${strings.titleSuffix}`));
}

function setVisibility(state: DocumentVisibilityState) {
    vi.spyOn(document, "visibilityState", "get").mockReturnValue(state);
    act(() => void document.dispatchEvent(new Event("visibilitychange")));
}

/**
 * Fakes the timers and both clocks of the return check until the test ends. The faked page clock starts at 0, so it is
 * moved up to where the real one was.
 */
function fakeReturnClocks() {
    const reached = Math.ceil(performance.now());
    vi.useFakeTimers({ toFake: ["setTimeout", "clearTimeout", "Date", "performance"] });
    onTestFinished(() => void vi.useRealTimers());
    vi.advanceTimersByTime(reached);
}

/** Another tab in front of this one. A window that loses the front loses focus too. */
function leaveTheTab() {
    act(() => void window.dispatchEvent(new Event("blur")));
    setVisibility("hidden");
}

/** The return, which a browser reports twice. */
function comeBackToTheTab() {
    setVisibility("visible");
    act(() => void window.dispatchEvent(new Event("focus")));
}

describe("Library pages", () => {
    it("shows the guest block at a library address, with sign-in and Discover, and asks for nothing", async () => {
        const fake = appWith(libraryView({ account: LibraryAccountKind.SignedOut, overview: null, results: null }));
        await renderApp("/library/playing", fake);
        expect(screen.getByRole("heading", { level: 2, name: words.guestTitle })).toBeTruthy();
        expect(screen.getByText(words.guestBody)).toBeTruthy();
        expect(screen.getByRole("link", { name: words.signIn }).getAttribute("href")).toBe("/sign-in");
        expect(screen.getByRole("link", { name: words.discover }).getAttribute("href")).toBe("/discover");
        expect(screen.queryByRole("navigation", { name: words.sectionsNav })).toBeNull();
        expect(screen.queryByRole("button", { name: words.newList })).toBeNull();
    });

    it("tells Kotlin when its page leaves the screen, so that it reads again only once shown", async () => {
        const fake = appWith(libraryView());
        await renderApp("/library", fake);
        expect(toldItIsShown(fake.libraries[0])).toBe(true);
        const discover = screen.getAllByRole("link", { name: strings.navigation.discover })[0];
        await userEvent.click(discover as HTMLElement);
        await waitFor(() => expect(toldItIsShown(fake.libraries[0])).toBe(false));
    });

    it("checks an open page once when the player comes back to it, and at most once in 15 seconds", async () => {
        const fake = appWith(libraryView());
        await renderApp("/library", fake);
        fakeReturnClocks();
        // Less the checks that a cleanup took back: in development React mounts a page twice at times.
        const library = vi.mocked(fake.libraries[0] as FakeLibrary);
        const takenBack = library.hide.mock.calls.length;
        const checks = () => library.revalidate.mock.calls.length - takenBack;
        expect(checks()).toBe(1);

        // A window that regains focus, without the page ever leaving, is not a return.
        act(() => void window.dispatchEvent(new Event("focus")));
        expect(checks()).toBe(1);

        vi.advanceTimersByTime(15_000);
        leaveTheTab();
        expect(checks()).toBe(1);
        comeBackToTheTab();
        expect(checks()).toBe(2);

        // Back again sooner than 15 seconds: checked once, when that time is over.
        vi.advanceTimersByTime(4_000);
        leaveTheTab();
        comeBackToTheTab();
        leaveTheTab();
        comeBackToTheTab();
        expect(checks()).toBe(2);
        vi.advanceTimersByTime(10_999);
        expect(checks()).toBe(2);
        vi.advanceTimersByTime(1);
        expect(checks()).toBe(3);

        // Gone again before that time is over: nothing is asked for a hidden page, then or later.
        leaveTheTab();
        comeBackToTheTab();
        leaveTheTab();
        vi.advanceTimersByTime(60_000);
        expect(checks()).toBe(3);
        comeBackToTheTab();
        expect(checks()).toBe(4);

        // Another window in front, with the page still visible, and back.
        vi.advanceTimersByTime(15_000);
        act(() => void window.dispatchEvent(new Event("blur")));
        act(() => void window.dispatchEvent(new Event("focus")));
        expect(checks()).toBe(5);

        // The computer's clock is set back an hour. The 15 seconds are counted by a clock that no setting moves.
        vi.setSystemTime(Date.now() - 3_600_000);
        vi.advanceTimersByTime(15_000);
        leaveTheTab();
        comeBackToTheTab();
        expect(checks()).toBe(6);
    });

    it.each([
        ["the library", "/library"],
        ["a list", `/lists/${LIST_ID}`],
    ])("makes no screen for %s in a tab opened in the background, until it is seen", async (_, path) => {
        vi.spyOn(document, "visibilityState", "get").mockReturnValue("hidden");
        const fake = appWith(libraryView());
        const made = () => fake.libraries.length + fake.libraryLists.length;
        await renderUnseen(path, fake);
        // A screen reads as it is made.
        expect(made()).toBe(0);
        setVisibility("hidden");
        expect(made()).toBe(0);
        comeBackToTheTab();
        expect(made()).toBe(1);
    });

    it("checks nothing for a page that left the screen, not even a check that waited", async () => {
        const fake = appWith(libraryView());
        const view = await renderApp("/library", fake);
        fakeReturnClocks();
        const checks = () => vi.mocked(fake.libraries[0] as FakeLibrary).revalidate.mock.calls.length;
        const first = checks();
        vi.advanceTimersByTime(15_000);
        leaveTheTab();
        comeBackToTheTab();
        const opened = checks();
        expect(opened).toBe(first + 1);

        leaveTheTab();
        comeBackToTheTab();
        view.unmount();
        vi.advanceTimersByTime(60_000);
        leaveTheTab();
        comeBackToTheTab();
        expect(checks()).toBe(opened);
    });

    it("makes the screen of a tab that is shown again with no word of its visibility", async () => {
        vi.spyOn(document, "visibilityState", "get").mockReturnValue("hidden");
        const fake = appWith(libraryView());
        await renderUnseen("/library", fake);
        vi.spyOn(document, "visibilityState", "get").mockReturnValue("visible");
        act(() => void window.dispatchEvent(new Event("pageshow")));
        expect(fake.libraries.length).toBe(1);
    });

    it.each([
        ["while the tab was hidden", true],
        ["just after the return", false],
    ])("checks at once for counts that came %s, which came with no games", async (_, whileHidden) => {
        const fake = appWith(libraryView());
        await renderApp("/library", fake);
        fakeReturnClocks();
        const library = fake.libraries[0] as FakeLibrary;
        const checks = () => vi.mocked(library.revalidate).mock.calls.length;
        const counts = (wishlistCount: number) =>
            act(() => library.state.set(libraryView({ overview: overviewView({ wishlistCount }) })));

        // The same counts again bring nothing to read, so the return waits for its time.
        vi.advanceTimersByTime(4_000);
        leaveTheTab();
        counts(2);
        comeBackToTheTab();
        const opened = checks();
        if (whileHidden) {
            leaveTheTab();
            counts(3);
            expect(checks()).toBe(opened);
            comeBackToTheTab();
        } else {
            counts(3);
        }
        expect(checks()).toBe(opened + 1);

        // That was the check that waited, not one more.
        counts(4);
        vi.advanceTimersByTime(60_000);
        expect(checks()).toBe(opened + 1);
    });

    it("tells Kotlin when a tab with a library on it is hidden, so that its answers bring no games", async () => {
        const fake = appWith(libraryView());
        await renderApp("/library", fake);
        const library = fake.libraries[0];

        // A window behind another one is still seen.
        act(() => void window.dispatchEvent(new Event("blur")));
        expect(toldItIsShown(library)).toBe(true);
        setVisibility("hidden");
        expect(toldItIsShown(library)).toBe(false);
    });

    it("leaves the first read alone when its tab is hidden before anything came", async () => {
        const fake = appWith(libraryView({ overview: null, results: null }));
        await renderApp("/library", fake);
        leaveTheTab();
        // Told that it left, Kotlin would not start a read that still waits for the session, until the next check.
        expect(toldItIsShown(fake.libraries[0])).toBe(true);
    });

    it("marks the Library tab and the current section in the side column, with counts in the link names", async () => {
        const fake = appWith(libraryView({}, LibrarySection.Playing), LibrarySection.Playing);
        await renderApp("/library/playing", fake);
        const nav = screen.getByRole("navigation", { name: words.sectionsNav });
        const current = within(nav).getByRole("link", { current: "page" });
        expect(current.textContent).toContain("Playing");
        expect(current.getAttribute("href")).toBe("/library/playing");
        expect(within(nav).getByRole("link", { name: "Completed 2" }).getAttribute("href")).toBe("/library/completed");
        expect(
            within(nav)
                .getByRole("link", { name: /Co-op nights/ })
                .getAttribute("href"),
        ).toBe(`/lists/${LIST_ID}`);
        const tabs = screen.getAllByRole("link", { name: strings.navigation.library });
        expect(tabs.some((tab) => tab.getAttribute("aria-current") === "page")).toBe(true);
    });

    it("orders the statuses Playing, Completed, Backlog, Paused, Dropped in the side column", async () => {
        await renderApp("/library", appWith(libraryView()));
        const nav = screen.getByRole("navigation", { name: words.sectionsNav });
        const names = within(nav)
            .getAllByRole("link")
            .map((link) => link.textContent ?? "");
        const order = ["Playing", "Completed", "Backlog", "Paused", "Dropped"].map((status) =>
            names.findIndex((name) => name.startsWith(status)),
        );
        expect(order).toEqual([...order].sort((a, b) => a - b));
        expect(order.every((index) => index >= 0)).toBe(true);
    });

    it("says one thing, with one Try again, when the counts and the page both failed to load", async () => {
        const fake = appWith(
            libraryView({
                overview: null,
                overviewFailed: true,
                results: libraryResults({ phase: LoadStatus.Failed, error: ErrorKind.Network }),
            }),
        );
        await renderApp("/library", fake);
        expect(screen.getAllByRole("button", { name: strings.tryAgain })).toHaveLength(1);
        expect(screen.queryByText(words.failed)).toBeNull();
    });

    it("says so, with a Try again, when only the counts failed to load", async () => {
        const fake = appWith(libraryView({ overview: null, overviewFailed: true }));
        await renderApp("/library", fake);
        expect(screen.getByText(words.failed)).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: words.retry }));
        expect(fake.libraries[0]?.retry).toHaveBeenCalled();
    });

    it("draws each state: loading, failed, empty, no match, and the whole library empty", async () => {
        const loading = appWith(libraryView({ results: libraryResults({ phase: LoadStatus.Loading }) }));
        const view = await renderApp("/library", loading);
        expect(screen.getAllByRole("status").map((status) => status.textContent)).toContain(words.loading);
        view.unmount();

        const failed = appWith(
            libraryView({ results: libraryResults({ phase: LoadStatus.Failed, error: ErrorKind.Network }) }),
        );
        const failedView = await renderApp("/library", failed);
        await userEvent.click(screen.getByRole("button", { name: strings.tryAgain }));
        expect(failed.libraries[0]?.retry).toHaveBeenCalled();
        failedView.unmount();

        const empty = appWith(
            libraryView({ results: libraryResults({ phase: LoadStatus.Empty }) }, LibrarySection.Completed),
            LibrarySection.Completed,
        );
        const emptyView = await renderApp("/library/completed", empty);
        expect(screen.getByText(words.emptyStatus("Completed"))).toBeTruthy();
        emptyView.unmount();

        const noMatch = appWith(
            libraryView({ results: libraryResults({ phase: LoadStatus.Empty, query: "zelda", searchText: "zelda" }) }),
        );
        const noMatchView = await renderApp("/library", noMatch);
        expect(screen.getByText(words.noMatches("zelda"))).toBeTruthy();
        noMatchView.unmount();

        const nothing = appWith(
            libraryView({
                overview: overviewView({ isEmpty: true }),
                results: libraryResults({ phase: LoadStatus.Empty }),
            }),
        );
        await renderApp("/library", nothing);
        expect(screen.getByRole("heading", { level: 2, name: words.emptyTitle })).toBeTruthy();
        expect(screen.getByText(words.emptyBody)).toBeTruthy();
    });

    it("shows the games that loaded, not an empty library, when the overview is from before they came", async () => {
        const fake = appWith(
            libraryView({
                overview: overviewView({ isEmpty: true }),
                results: libraryResults({}, [libraryCard(1)]),
            }),
        );
        await renderApp("/library", fake);
        expect(screen.queryByRole("heading", { level: 2, name: words.emptyTitle })).toBeNull();
        expect(screen.getByRole("link", { name: /Game 1/ })).toBeTruthy();
    });

    it("says once, with a Try again, that the library could not be refreshed, and keeps the games", async () => {
        const stale = { overviewFailed: true, overview: overviewView({ isEmpty: true }) };
        const fake = appWith(libraryView({ ...stale, results: libraryResults({}, [libraryCard(1)]) }));
        await renderApp("/library", fake);
        expect(screen.getAllByText(words.reloadFailed)).toHaveLength(1);
        expect(screen.getByRole("link", { name: /Game 1/ })).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: strings.tryAgain }));
        expect(fake.libraries[0]?.retry).toHaveBeenCalledOnce();

        // The page failed to read as well: the outage is said by the page alone.
        act(() => {
            fake.libraries[0]?.state.set(
                libraryView({ ...stale, results: libraryResults({ reloadFailed: true }, [libraryCard(1)]) }),
            );
        });
        expect(screen.getAllByRole("button", { name: strings.tryAgain })).toHaveLength(1);
    });

    const overviews = {
        read: { overviewFailed: false, overview: overviewView() },
        failed: { overviewFailed: true, overview: null },
        "kept from before, and failed": { overviewFailed: true, overview: overviewView() },
        "of an empty library": { overviewFailed: false, overview: overviewView({ isEmpty: true }) },
    };
    const shelves = {
        ready: { results: libraryResults({}, [libraryCard(1)]), failed: false },
        empty: { results: libraryResults({ phase: LoadStatus.Empty }), failed: false },
        failed: { results: libraryResults({ phase: LoadStatus.Failed, error: ErrorKind.Network }), failed: true },
        "ready, reload failed": { results: libraryResults({ reloadFailed: true }, [libraryCard(1)]), failed: true },
        "empty, reload failed": {
            results: libraryResults({ phase: LoadStatus.Empty, reloadFailed: true }),
            failed: true,
        },
    };
    const cases = Object.entries(overviews).flatMap(([counts, overview]) =>
        Object.entries(shelves).map(([games, shelf]) => ({ counts, games, overview, shelf })),
    );

    it.each(cases)("offers one Try again when a read failed, counts $counts, games $games", async (read) => {
        const fake = appWith(libraryView({ ...read.overview, results: read.shelf.results }));
        await renderApp("/library", fake);
        const failed = read.overview.overviewFailed || read.shelf.failed;
        const retries = screen.queryAllByRole("button", { name: strings.tryAgain });
        expect(retries).toHaveLength(failed ? 1 : 0);
        if (failed) {
            await userEvent.click(retries[0] as HTMLElement);
            expect(fake.libraries[0]?.retry).toHaveBeenCalledOnce();
        }
    });

    it("says what is empty on the wishlist and on the lists overview", async () => {
        const wishlist = appWith(
            libraryView({ results: libraryResults({ phase: LoadStatus.Empty }) }, LibrarySection.Wishlist),
            LibrarySection.Wishlist,
        );
        const view = await renderApp("/library/wishlist", wishlist);
        expect(screen.getByText(words.emptyWishlist)).toBeTruthy();
        view.unmount();
        const lists = appWith(
            libraryView({ overview: overviewView({ lists: [] }) }, LibrarySection.Lists),
            LibrarySection.Lists,
        );
        await renderApp("/library/lists", lists);
        expect(screen.getByText(words.emptyLists)).toBeTruthy();
    });

    it("shows how many games load, offers Load more, and says when a page could not load", async () => {
        const cards = [libraryCard(1), libraryCard(2)];
        const fake = appWith(
            libraryView({ results: libraryResults({ total: 90, totalText: "90", more: MoreKind.Available }, cards) }),
        );
        await renderApp("/library", fake);
        expect(screen.getByText(words.showing("2", "90"))).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: words.loadMore }));
        expect(fake.libraries[0]?.loadMore).toHaveBeenCalledOnce();
        act(() =>
            fake.libraries[0]?.state.set(
                libraryView({
                    results: libraryResults({ more: MoreKind.Failed, moreError: ErrorKind.Network }, cards),
                }),
            ),
        );
        expect(screen.getByText(words.moreFailed)).toBeTruthy();
    });

    it("keeps the cards on screen while a reload runs or has failed, and says so", async () => {
        const cards = [libraryCard(1)];
        const fake = appWith(libraryView({ results: libraryResults({ reloading: true }, cards) }));
        await renderApp("/library", fake);
        expect(document.querySelector(".bd-results")?.getAttribute("aria-busy")).toBe("true");
        expect(screen.getByRole("link", { name: /Game 1/ })).toBeTruthy();
        act(() =>
            fake.libraries[0]?.state.set(libraryView({ results: libraryResults({ reloadFailed: true }, cards) })),
        );
        expect(screen.getByText(words.reloadFailed)).toBeTruthy();
        expect(screen.getByRole("link", { name: /Game 1/ })).toBeTruthy();
    });

    it("shows a new sort's reload as the page's top-edge bar, which stands over the page and moves no game", async () => {
        const cards = [libraryCard(1)];
        await renderApp("/library", appWith(libraryView({ results: libraryResults({ reloading: true }, cards) })));
        const results = document.querySelector(".bd-results") as HTMLElement;
        const bar = results.querySelector(".bd-progress") as HTMLElement;
        expect(bar, "the app's fixed bar, not a line in the flow above the games").toBeTruthy();
        expect(bar.getAttribute("aria-hidden")).toBe("true");
        expect(within(results).getByRole("progressbar", { name: words.loading })).toBeTruthy();
        // Everything else ahead of the games is hidden from sight, so the games start where they did.
        const before = [...results.children].slice(
            0,
            [...results.children].indexOf(results.querySelector("ul") as Element),
        );
        expect(before.every((child) => child.matches(".bd-progress, .bd-visually-hidden"))).toBe(true);
        const sheet = readFileSync(resolve(import.meta.dirname, "../styles/ui.css"), "utf8");
        expect(sheet).toMatch(/\.bd-progress \{\s*position: fixed;/);
    });

    /** Owner batch 2026-12-20: shimmers while the library sorts. */
    it("sweeps a shimmer over the games in place while a new sort or search loads, and not for a background reload", async () => {
        const cards = [libraryCard(1), libraryCard(2)];
        const fake = appWith(libraryView({ results: libraryResults({}, cards) }));
        await renderApp("/library", fake);
        const sweeping = () => document.querySelector(".bd-results")?.classList.contains("bd-results--resorting");
        const show = (overrides: Record<string, unknown>) =>
            act(() => fake.libraries[0]?.state.set(libraryView({ results: libraryResults(overrides, cards) })));
        show({ reloading: true });
        expect(sweeping(), "a background reload with the same sort and search").toBe(false);
        show({});
        // As Kotlin does it: the new sort first, then its read.
        show({ sort: LibrarySortKey.Name });
        show({ reloading: true, sort: LibrarySortKey.Name });
        expect(sweeping(), "a new sort").toBe(true);
        expect(screen.getByRole("link", { name: /Game 1/ }), "the games stay").toBeTruthy();
        show({ sort: LibrarySortKey.Name });
        expect(sweeping(), "the new order has arrived").toBe(false);
        show({ reloading: true, sort: LibrarySortKey.Name });
        expect(sweeping(), "a background reload after the sort").toBe(false);
        show({ sort: LibrarySortKey.Name });
        show({ sort: LibrarySortKey.Name, query: "zel" });
        show({ reloading: true, sort: LibrarySortKey.Name, query: "zel" });
        expect(sweeping(), "a new search").toBe(true);
        const sheet = readFileSync(resolve(import.meta.dirname, "../components/library/library.css"), "utf8");
        expect(sheet).toMatch(
            /\.bd-results--resorting [^{]*\.bd-lib-grid__item[^{]*::after \{[^}]*animation: bd-shimmer/,
        );
    });

    it("sends the search and the sort to Kotlin and names its controls", async () => {
        const fake = appWith(libraryView());
        await renderApp("/library", fake);
        const search = screen.getByRole("searchbox", { name: words.searchLabel });
        expect(search.getAttribute("maxlength")).toBe("100");
        await userEvent.type(search, "ab");
        expect(fake.libraries[0]?.setSearch).toHaveBeenLastCalledWith("b");
        await userEvent.click(screen.getByRole("button", { name: new RegExp(`^${words.sortLabel}`) }));
        await userEvent.click(screen.getByRole("option", { name: words.sortName }));
        expect(fake.libraries[0]?.setSort).toHaveBeenCalledOnce();
    });

    it("remembers the grid or list choice through Kotlin and shows a table for the list view", async () => {
        const fake = appWith(libraryView());
        await renderApp("/library", fake);
        const group = screen.getByRole("group", { name: words.viewLabel });
        await userEvent.click(within(group).getByRole("radio", { name: words.viewList }));
        expect(fake.libraryChoice.choose).toHaveBeenCalledWith(LibraryViewKind.List);
        // A computer's list view is a table. A phone's is rows, which libraryTable.test.tsx holds.
        expect(screen.getByRole("table", { name: words.allGames })).toBeTruthy();
        expect(document.querySelector(".bd-lib-grid")).toBeNull();
    });

    it("keeps the quick button beside the card's link, never inside it", async () => {
        await renderApp("/library", appWith(libraryView()));
        for (const quick of document.querySelectorAll(".bd-lib-card__quick")) {
            expect(quick.closest("a")).toBeNull();
            expect(quick.tagName).toBe("BUTTON");
        }
        expect(document.querySelectorAll("a button, button a")).toHaveLength(0);
    });

    it("shows an adult game with its tag and the plate for a cover, and a game IGDB dropped without a link", async () => {
        const cards = [
            libraryCard(1, { adult: true, image: null }),
            libraryCard(2, { title: null, path: null, image: null }),
        ];
        await renderApp("/library", appWith(libraryView({ results: libraryResults({}, cards) })));
        // The label is the shared ink tag, placed on the cover by the card tag's class, which the stylesheet draws.
        const adult = screen.getByText(words.adult).closest(".bd-tag") as HTMLElement;
        expect(adult.className).toContain("bd-tag--ink");
        expect(adult.className).toContain("bd-card__tag");
        expect(adult.closest(".bd-card__media")).toBeTruthy();
        expect(document.querySelectorAll("img.bd-card__image")).toHaveLength(0);
        expect(document.querySelectorAll("svg.bd-plate"), "the plate in each picture box").toHaveLength(2);
        expect(screen.getByText(words.unavailableGame)).toBeTruthy();
        expect(screen.getByRole("button", { name: words.quickLabelUnavailable })).toBeTruthy();
    });

    it("draws the lists overview as cards that link to each list", async () => {
        const fake = appWith(libraryView({}, LibrarySection.Lists), LibrarySection.Lists);
        await renderApp("/library/lists", fake);
        const cardLink = within(document.querySelector(".bd-lib-lists") as HTMLElement).getByRole("link", {
            name: /Co-op nights/,
        });
        expect(cardLink.getAttribute("href")).toBe(`/lists/${LIST_ID}`);
        expect(cardLink.textContent).toContain(words.games(2, "2"));
    });

    it("draws a list card as in the design: overlapping covers, then name and count, then an arrow", async () => {
        const list = (id: string, name: string, covers: number) => ({
            id,
            name,
            path: `/lists/${id}`,
            count: covers,
            countText: String(covers),
            covers: Array.from({ length: covers }, (_, index) => ({ src: `/cover-${id}-${index}.jpg` })),
        });
        const overview = overviewView({
            lists: [
                list(LIST_ID, "Co-op nights", 4),
                list("11111111-1111-4111-8111-111111111111", "Two", 2),
                list("22222222-2222-4222-8222-222222222222", "Empty", 0),
            ],
        });
        const fake = appWith(libraryView({ overview }, LibrarySection.Lists), LibrarySection.Lists);
        await renderApp("/library/lists", fake);
        const cards = [...document.querySelectorAll<HTMLElement>(".bd-lib-list-card")];
        expect(cards).toHaveLength(3);
        const [full, two, none] = cards as [HTMLElement, HTMLElement, HTMLElement];
        const strip = (card: HTMLElement) => card.querySelector(".bd-lib-stack") as HTMLElement;
        expect(strip(full).className).toContain("bd-lib-stack--4");
        expect([...strip(full).querySelectorAll("img")].map((img) => img.className)).toEqual([
            "bd-lib-stack__cover bd-lib-stack__cover--1",
            "bd-lib-stack__cover bd-lib-stack__cover--2",
            "bd-lib-stack__cover bd-lib-stack__cover--3",
            "bd-lib-stack__cover bd-lib-stack__cover--4",
        ]);
        expect(strip(two).className).toContain("bd-lib-stack--2");
        expect(strip(none).querySelector(".bd-lib-stack__empty")).toBeTruthy();
        expect(strip(none).querySelectorAll("img")).toHaveLength(0);
        for (const card of cards) {
            const children = [...card.children].map((child) => child.className.split(" ")[0]);
            expect(children).toEqual(["bd-lib-stack", "bd-lib-list-card__text", "bd-lib-list-card__arrow"]);
        }
        expect(full.querySelector(".bd-lib-list-card__name")?.textContent).toBe("Co-op nights");
        for (const card of cards) {
            const arrow = card.querySelector(".bd-lib-list-card__arrow") as HTMLElement;
            expect(arrow.hidden).toBe(false);
            expect(arrow.getAttribute("aria-hidden")).toBe("true");
            expect(arrow.querySelector("svg")).toBeTruthy();
        }
        // The cards' covers are placed by classes. (The side column holds the one inline offset, useStickyRail's.)
        expect(document.querySelectorAll(".bd-lib-lists [style]")).toHaveLength(0);
    });

    it("tells a player at the list cap, and disables every New list entry", async () => {
        const fake = appWith(libraryView({ overview: overviewView({ canCreateList: false, maxLists: 2 }) }));
        await renderApp("/library", fake);
        expect(screen.getByText(words.listCap("2"))).toBeTruthy();
        expect((screen.getByRole("button", { name: words.newList }) as HTMLButtonElement).disabled).toBe(true);
    });

    it("on phones links Collection, Wishlist, and Lists with their counts, and the statuses below", async () => {
        media.desktop = false;
        await renderApp(
            "/library/completed",
            appWith(libraryView({}, LibrarySection.Completed), LibrarySection.Completed),
        );
        const nav = screen.getByRole("navigation", { name: words.sectionsNav });
        expect(
            within(nav)
                .getByRole("link", { name: /Wishlist 2/ })
                .getAttribute("href"),
        ).toBe("/library/wishlist");
        expect(
            within(nav)
                .getByRole("link", { name: /Completed 2/ })
                .getAttribute("aria-current"),
        ).toBe("page");
        expect(within(nav).queryByRole("tab")).toBeNull();
    });
});

describe("The library's placeholders while it loads, so nothing moves when it arrives (owner 2026-12-20)", () => {
    const firstLoad = () => libraryView({ overview: null, results: libraryResults({ phase: LoadStatus.Loading }) });

    it("holds the count's place beside the title with a 72px placeholder, and then shows the count there", async () => {
        const fake = appWith(firstLoad());
        await renderApp("/library", fake);
        const note = document.querySelector(".bd-lib-content-title__main > span") as HTMLElement;
        const placeholder = note.querySelector(".bd-lib-count-skeleton") as HTMLElement;
        // The note has no class of its own: nothing styles it, so the box around it is a plain span.
        expect(note.hasAttribute("class")).toBe(false);
        expect(placeholder.style.width).toBe("72px");
        expect(placeholder.getAttribute("aria-hidden")).toBe("true");
        act(() => fake.libraries[0]?.state.set(libraryView()));
        expect(document.querySelector(".bd-lib-content-title__main > span")?.textContent).toBe(words.games(2, "2"));
        expect(document.querySelector(".bd-lib-count-skeleton")).toBeNull();
    });

    it("holds the count's place in a phone's toolbar", async () => {
        media.desktop = false;
        await renderApp("/library", appWith(firstLoad()));
        expect(document.querySelector(".bd-lib-toolbar__count .bd-lib-count-skeleton")).toBeTruthy();
    });

    it("keeps the five statuses in the side column with no counts, and three list placeholders under Lists", async () => {
        await renderApp("/library", appWith(firstLoad()));
        const side = document.querySelector(".bd-lib-side") as HTMLElement;
        for (const name of ["Playing", "Completed", "Backlog", "Paused", "Dropped"] as const) {
            const link = within(side).getByRole("link", { name: new RegExp(`^${strings.libraryNotice.status[name]}`) });
            expect(link.querySelector(".bd-lib-nav__count")?.textContent).toBe("");
        }
        const placeholders = side.querySelectorAll(".bd-lib-nav__placeholder");
        expect([...placeholders].map((row) => (row.lastElementChild as HTMLElement).style.width)).toEqual([
            "96px",
            "120px",
            "84px",
        ]);
        expect([...placeholders].every((row) => row.getAttribute("aria-hidden") === "true")).toBe(true);
    });

    it("draws no list placeholders once the overview could not be read", async () => {
        await renderApp("/library", appWith(libraryView({ overview: null, overviewFailed: true })));
        expect(document.querySelector(".bd-lib-nav__placeholder")).toBeNull();
    });

    it("keeps the five status chips on a phone before the counts come", async () => {
        media.desktop = false;
        await renderApp("/library", appWith(firstLoad()));
        const chips = document.querySelectorAll(".bd-lib-tabs__row--chips .bd-chip");
        expect(chips).toHaveLength(6);
    });

    it("draws three list cards' placeholders on the Lists page, not covers", async () => {
        await renderApp(
            "/library/lists",
            appWith(libraryView({ overview: null }, LibrarySection.Lists), LibrarySection.Lists),
        );
        const cards = document.querySelectorAll(".bd-lib-lists .bd-lib-list-card--placeholder");
        expect(cards).toHaveLength(3);
        expect(cards[0]?.querySelector(".bd-lib-list-card__stack-placeholder")).toBeTruthy();
        expect(document.querySelector(".bd-grid--covers, .bd-lib-skel-card")).toBeNull();
    });
});

describe("The library on a phone, as the design has it", () => {
    it("is headed Library, and puts the part's name in the tab title", async () => {
        media.desktop = false;
        await renderApp(
            "/library/wishlist",
            appWith(libraryView({}, LibrarySection.Wishlist), LibrarySection.Wishlist),
        );
        expect(screen.getByRole("heading", { level: 1 }).textContent).toBe(words.title);
        expect(document.title).toBe(`${words.sections.Wishlist}${strings.titleSuffix}`);
    });

    it("has three tabs on one track, a check on the chosen chip, and All games with its count", async () => {
        media.desktop = false;
        await renderApp("/library", appWith(libraryView()));
        const nav = screen.getByRole("navigation", { name: words.sectionsNav });
        const track = nav.querySelector(".bd-lib-tabs__track");
        expect(track?.querySelectorAll("a")).toHaveLength(3);
        const chosen = within(nav).getByRole("link", { name: `${words.allGames} 6` });
        expect(chosen.getAttribute("aria-current")).toBe("page");
        expect(chosen.querySelector("svg")).toBeTruthy();
        expect(within(nav).getByRole("link", { name: "Playing 3" }).querySelector("svg")).toBeNull();
    });

    it("scrolls a track that does not fit to the current tab, as at a large zoom", async () => {
        media.desktop = false;
        // jsdom lays nothing out: the current link is 120 wide at 300 in a track 200 wide.
        const spies = [
            vi.spyOn(HTMLElement.prototype, "offsetLeft", "get").mockReturnValue(300),
            vi.spyOn(HTMLElement.prototype, "offsetWidth", "get").mockReturnValue(120),
            vi.spyOn(HTMLElement.prototype, "clientWidth", "get").mockReturnValue(200),
        ];
        try {
            await renderApp("/library/lists", appWith(libraryView({}, LibrarySection.Lists), LibrarySection.Lists));
            const track = document.querySelector(".bd-lib-tabs__track") as HTMLElement;
            expect(track.scrollLeft).toBe(300 - (200 - 120) / 2);
        } finally {
            for (const spy of spies) spy.mockRestore();
        }
    });

    it("centres the current tab again when the labels change size after the first layout", async () => {
        media.desktop = false;
        const callbacks: Array<() => void> = [];
        const observed: Element[] = [];
        const disconnects = vi.fn();
        class Watch {
            constructor(callback: () => void) {
                callbacks.push(callback);
            }
            observe(element: Element) {
                observed.push(element);
            }
            disconnect = disconnects;
        }
        vi.stubGlobal("ResizeObserver", Watch);
        let left = 300;
        const spies = [
            vi.spyOn(HTMLElement.prototype, "offsetLeft", "get").mockImplementation(() => left),
            vi.spyOn(HTMLElement.prototype, "offsetWidth", "get").mockReturnValue(120),
            vi.spyOn(HTMLElement.prototype, "clientWidth", "get").mockReturnValue(200),
        ];
        try {
            const view = await renderApp(
                "/library/lists",
                appWith(libraryView({}, LibrarySection.Lists), LibrarySection.Lists),
            );
            const track = document.querySelector(".bd-lib-tabs__track") as HTMLElement;
            expect(track.scrollLeft).toBe(300 - (200 - 120) / 2);
            // Both the track, whose own size changes with the window, and the set of links in it, whose size changes
            // with the text and the web font, are watched.
            expect(observed.filter((element) => track.contains(element))).toEqual([track, track.firstElementChild]);
            // The web font arrives, or the text size changes: the current tab moved, and the track follows it.
            left = 420;
            for (const callback of callbacks) callback();
            expect(track.scrollLeft).toBe(420 - (200 - 120) / 2);
            view.unmount();
            expect(disconnects).toHaveBeenCalled();
        } finally {
            vi.unstubAllGlobals();
            for (const spy of spies) spy.mockRestore();
        }
    });

    it("shows no chips of zeros when the collection is empty", async () => {
        media.desktop = false;
        const empty = overviewView({ collectionCount: 0, collectionCountText: "0", isEmpty: false });
        await renderApp("/library", appWith(libraryView({ overview: empty })));
        const nav = screen.getByRole("navigation", { name: words.sectionsNav });
        expect(nav.querySelector(".bd-lib-tabs__row--chips")).toBeNull();
        expect(within(nav).getAllByRole("link")).toHaveLength(3);
    });

    it("has the count, the sort, and an icon-only view choice on one row under the search", async () => {
        media.desktop = false;
        await renderApp("/library", appWith(libraryView()));
        const toolbar = document.querySelector(".bd-lib-toolbar") as HTMLElement;
        // The count is the shared one, a numeral and its word in one phrase, in the toolbar's own cell.
        expect(getCount(words.games(2, "2"), toolbar).parentElement?.className).toContain("bd-lib-toolbar__count");
        const view = within(toolbar).getByRole("group", { name: words.viewLabel });
        // Each choice has only an icon to see, and its name for a screen reader.
        for (const name of [words.viewGrid, words.viewList]) {
            const radio = within(view).getByRole("radio", { name });
            expect(radio.closest("label")?.querySelector("svg")).toBeTruthy();
        }
        expect(within(toolbar).getByRole("button", { name: new RegExp(`^${words.sortLabel}`) })).toBeTruthy();
    });

    it("has no plus on a cover: the more button is for a mouse and a screen reader", async () => {
        await renderApp("/library", appWith(libraryView()));
        const quick = document.querySelector(".bd-lib-card__quick") as HTMLElement;
        expect(quick.getAttribute("aria-label")).toContain("Change status or lists");
        // The icon is three dots, not a cross.
        expect(quick.querySelector("path")?.getAttribute("d")).toBe("M5 12h.01M12 12h.01M19 12h.01");
    });

    it("centres the empty states with an icon tile and a button, and makes a list from the empty lists", async () => {
        media.desktop = false;
        const lists = appWith(
            libraryView({ overview: overviewView({ lists: [] }) }, LibrarySection.Lists),
            LibrarySection.Lists,
        );
        await renderApp("/library/lists", lists);
        const block = screen.getByText(words.emptyLists).closest(".bd-lib-empty") as HTMLElement;
        expect(block.querySelector(".bd-lib-empty__tile")).toBeTruthy();
        await userEvent.click(within(block).getByRole("button", { name: words.newList }));
        expect(screen.getByRole("dialog", { name: words.form.newTitle })).toBeTruthy();
    });

    it("ends the lists overview with a full-width New list and a centred caption", async () => {
        media.desktop = false;
        await renderApp("/library/lists", appWith(libraryView({}, LibrarySection.Lists), LibrarySection.Lists));
        const footer = document.querySelector(".bd-lib-lists-footer") as HTMLElement;
        expect(within(footer).getByRole("button", { name: words.newList }).className).toContain("bd-button--block");
        expect(within(footer).getByText(words.listsCaption)).toBeTruthy();
    });

    it("says its sign-in could not be read, with a Try again that asks Kotlin again", async () => {
        const fake = appWith(libraryView({ account: LibraryAccountKind.Unreadable, overview: null, results: null }));
        await renderApp("/library", fake);
        expect(screen.getByText(words.sessionUnreadable)).toBeTruthy();
        expect(document.querySelector(".bd-lib-skeleton")).toBeNull();
        await userEvent.click(screen.getByRole("button", { name: words.retry }));
        expect(fake.libraries[0]?.retry).toHaveBeenCalledOnce();
    });
});

describe("The list dialog, as the design has it", () => {
    async function openNewList() {
        await renderApp("/library/lists", appWith(libraryView({}, LibrarySection.Lists), LibrarySection.Lists));
        // The title row's button, the first of the New list buttons on a computer.
        await userEvent.click(screen.getAllByRole("button", { name: words.newList })[0] as HTMLElement);
        return screen.getByRole("dialog", { name: words.form.newTitle });
    }

    it("has a close X in the header that closes it without making a list", async () => {
        const dialog = await openNewList();
        const close = within(dialog).getByRole("button", { name: words.form.close });
        expect(close.closest(".bd-list-form__header")).toBeTruthy();
        await userEvent.click(close);
        expect(screen.queryByRole("dialog")).toBeNull();
    });

    it("asks what the list is for, and puts each counter on its label's line", async () => {
        const dialog = await openNewList();
        const description = within(dialog).getByRole("textbox", { name: /Description/ });
        expect(description.getAttribute("placeholder")).toBe(words.form.descriptionPlaceholder);
        expect(within(dialog).getByText(words.form.optional).textContent).toBe("(optional)");
        for (const row of dialog.querySelectorAll(".bd-field__label-row")) {
            expect(row.querySelector(".bd-field__counter")?.textContent).toMatch(/^0 \/ \d+$/);
        }
    });
});

describe("The library on a computer, as the design has it", () => {
    it("has Library at the top of the side column and the part's name at the top of the content", async () => {
        await renderApp(
            "/library/wishlist",
            appWith(libraryView({}, LibrarySection.Wishlist), LibrarySection.Wishlist),
        );
        const side = document.querySelector(".bd-lib-side") as HTMLElement;
        expect(side.firstElementChild?.textContent).toBe(words.title);
        expect(screen.getByRole("heading", { level: 1 }).textContent).toBe(words.title);
        const content = document.querySelector(".bd-lib-content") as HTMLElement;
        expect(content.firstElementChild?.querySelector("h2")?.textContent).toBe(words.sections.Wishlist);
        // The wishlist is a link in the column, with no heading of its own, and a list has the list icon.
        expect(within(side).queryByRole("heading", { name: words.wishlist })).toBeNull();
    });
});

describe("A list's page", () => {
    function listApp(view: ReturnType<typeof libraryListView>) {
        const fake = fakeApp();
        const open = fake.app.openLibraryList;
        fake.app.openLibraryList = ((id: string) => {
            const screen = open(id) as unknown as { state: { set: (next: unknown) => void } };
            screen.state.set(view);
            return screen as never;
        }) as typeof fake.app.openLibraryList;
        return fake;
    }

    it("tells Kotlin when it leaves the screen", async () => {
        const fake = listApp(libraryListView());
        const view = await renderApp(`/lists/${LIST_ID}`, fake);
        expect(toldItIsShown(fake.libraryLists[0])).toBe(true);
        view.unmount();
        expect(toldItIsShown(fake.libraryLists[0])).toBe(false);
    });

    it("shows the name, the count, the description with its line breaks, and Edit", async () => {
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        expect(screen.getByRole("heading", { level: 1, name: "Co-op nights" })).toBeTruthy();
        expect(screen.getByText("Games for Friday")).toBeTruthy();
        expect(screen.getByRole("button", { name: words.editList })).toBeTruthy();
        expect(document.title).toBe(`Co-op nights${strings.titleSuffix}`);
        const tabs = screen.getAllByRole("link", { name: strings.navigation.library });
        expect(tabs.some((tab) => tab.getAttribute("aria-current") === "page")).toBe(true);
    });

    it("has no way back on a computer, where the side column leads back, and one to the lists on a phone", async () => {
        media.desktop = true;
        const view = await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        expect(screen.queryByRole("navigation", { name: strings.breadcrumb })).toBeNull();
        // The running head holds the kicker, which names the page and is not a link. "Library" stays plain text.
        expect(document.querySelector(".bd-running-head__strap")?.textContent).toBe(words.kicker);
        expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);
        view.unmount();
        media.desktop = false;
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        const crumbs = screen.getByRole("navigation", { name: strings.breadcrumb });
        expect(within(crumbs).getByRole("link", { name: words.title }).getAttribute("href")).toBe("/library/lists");
        expect(crumbs.querySelector('[aria-current="page"]')?.textContent).toBe("Co-op nights");
        expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);
    });

    it("puts Share and Edit at the end of the title row, and Share offers the list's own link", async () => {
        const view = await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        const row = screen.getByRole("heading", { level: 1, name: "Co-op nights" }).closest(".bd-lib-content-title");
        if (!(row instanceof HTMLElement)) throw new Error("the title row");
        const share = within(row).getByRole("button", { name: shareStrings.shareThis("Co-op nights") });
        const edit = within(row).getByRole("button", { name: words.editList });
        expect(share.compareDocumentPosition(edit) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        // Lists are private: the page has no "Public" badge.
        expect(within(row).queryByText(/public/i)).toBeNull();
        view.unmount();
        // A phone has both in its top bar.
        media.desktop = false;
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        expect(screen.getByRole("button", { name: shareStrings.shareThis("Co-op nights") })).toBeTruthy();
        expect(screen.getByRole("button", { name: words.editList })).toBeTruthy();
    });

    it("says the list is private, by its name on a computer and under the bar on a phone, with no tabs", async () => {
        media.desktop = true;
        const view = await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        const row = screen.getByRole("heading", { level: 1, name: "Co-op nights" }).closest(".bd-lib-content-title");
        if (!(row instanceof HTMLElement)) throw new Error("the title row");
        expect(within(row).getByText(words.listPrivate)).toBeTruthy();
        view.unmount();
        // On a phone an opened list is its own screen: the library's tabs belong to the library's top level.
        media.desktop = false;
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        expect(screen.queryByRole("navigation", { name: words.sectionsNav })).toBeNull();
        const label = screen.getByText(words.listPrivate);
        const description = screen.getByText("Games for Friday");
        expect(label.compareDocumentPosition(description) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    });

    it("offers no Share for a list that is not known", async () => {
        await renderApp(
            `/lists/${LIST_ID}`,
            listApp(libraryListView({ header: null, notFound: true, shareUrl: null })),
        );
        expect(screen.queryByRole("button", { name: /share/i })).toBeNull();
    });

    it("looks the same for a list that is not found, whatever the reason", async () => {
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView({ header: null, notFound: true })));
        expect(screen.getByRole("heading", { level: 2, name: words.listNotFound })).toBeTruthy();
        expect(screen.getByRole("link", { name: words.backToLibrary }).getAttribute("href")).toBe("/library");
    });

    it("asks before deleting, focuses Cancel first, and deletes only on Delete list", async () => {
        const fake = listApp(libraryListView());
        await renderApp(`/lists/${LIST_ID}`, fake);
        await userEvent.click(screen.getByRole("button", { name: words.editList }));
        await userEvent.click(screen.getByRole("button", { name: words.form.delete }));
        const dialog = screen.getByRole("dialog", { name: words.confirmDelete.title("Co-op nights") });
        expect(within(dialog).getByText(/You can't undo this/)).toBeTruthy();
        await waitFor(() =>
            expect(document.activeElement).toBe(
                within(dialog).getByRole("button", { name: words.confirmDelete.cancel }),
            ),
        );
        expect(fake.libraryLists[0]?.delete).not.toHaveBeenCalled();

        await userEvent.click(within(dialog).getByRole("button", { name: words.confirmDelete.confirm }));
        expect(fake.libraryLists[0]?.delete).toHaveBeenCalledOnce();
        await waitFor(() => expect(window.location.pathname).toBe("/library/lists"));
    });

    it("closes each dialog with the browser's Back, and never goes back to a deleted list", async () => {
        const { router } = await renderApp("/library/lists", listApp(libraryListView()));
        act(() => router.navigate(`/lists/${LIST_ID}`));
        const back = async () => {
            const popped = nextPopState();
            act(() => window.history.back());
            await act(() => popped);
        };
        await userEvent.click(await screen.findByRole("button", { name: words.editList }));
        await userEvent.click(screen.getByRole("button", { name: words.form.delete }));
        await back();
        expect(
            screen.getByRole("dialog", { name: words.form.editTitle }),
            "Back from the question: the form",
        ).toBeTruthy();
        await back();
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(window.location.pathname, "a second Back closed the form only").toBe(`/lists/${LIST_ID}`);

        await userEvent.click(screen.getByRole("button", { name: words.editList }));
        await userEvent.click(screen.getByRole("button", { name: words.form.delete }));
        await userEvent.click(screen.getByRole("button", { name: words.confirmDelete.confirm }));
        await waitFor(() => expect(window.location.pathname).toBe("/library/lists"));
        expect(screen.queryByRole("dialog")).toBeNull();
        await back();
        expect(window.location.pathname).toBe("/library/lists");
    });

    it("Cancel and Escape on the question go back to the form and leave the list alone", async () => {
        const fake = listApp(libraryListView());
        await renderApp(`/lists/${LIST_ID}`, fake);
        await userEvent.click(screen.getByRole("button", { name: words.editList }));
        await userEvent.click(screen.getByRole("button", { name: words.form.delete }));
        await userEvent.keyboard("{Escape}");
        expect(screen.getByRole("dialog", { name: words.form.editTitle })).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: words.form.delete }));
        await userEvent.click(screen.getByRole("button", { name: words.confirmDelete.cancel }));
        expect(screen.getByRole("dialog", { name: words.form.editTitle })).toBeTruthy();
        expect(fake.libraryLists[0]?.delete).not.toHaveBeenCalled();
    });

    it("shows Private or Public on the list, and says which in the edit dialog's switch", async () => {
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView()));
        expect(screen.getByText(words.listPrivate)).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: words.editList }));
        const visibility = within(screen.getByRole("dialog")).getByRole("switch", { name: words.form.visibility });
        expect(visibility.getAttribute("aria-checked")).toBe("false");
        cleanup();

        const header = { ...libraryListView().header, isPublic: true };
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView({ header })));
        expect(screen.getByText(words.listPublic)).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: words.editList }));
        expect(
            within(screen.getByRole("dialog"))
                .getByRole("switch", { name: words.form.visibility })
                .getAttribute("aria-checked"),
        ).toBe("true");
    });
});
