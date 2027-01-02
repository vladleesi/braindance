// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import {
    DiscoverSection,
    ErrorKind,
    EventStatusKey,
    HomeSection,
    ImageSize,
    ListKind,
    LoadStatus,
    MoreKind,
    type ReleaseDayView,
    SearchPhase,
} from "braindance";
import { afterEach, describe, expect, it, vi } from "vitest";
import { cardSizes } from "../components/browse/cards";
import { cardStrings } from "../components/browse/formatting";
import { eventsStrings } from "../components/browse/groupEvents";
import { homeStrings } from "../components/browse/heroModel";
import { weekOf } from "../components/browse/ReleasingThisWeek";
import { releasesStrings } from "../components/browse/releaseWeek";
import { weekStrings } from "../components/browse/releasingThisWeekStrings";
import { shareStrings } from "../components/browse/share";
import { libraryStrings } from "../components/library/libraryStrings";
import { strings } from "../strings";
import { getCount } from "../testing/counts";
import {
    discoverView,
    eventCard,
    eventsView,
    fakeApp,
    game,
    giveaway,
    homeView,
    igdbCover,
    image,
    listView,
    releaseDay,
    searchView,
    shelf,
} from "../testing/fakes";
import { media } from "../testing/media";
import { expectCompactPicture, expectPlainImage } from "../testing/pictures";
import { findPage, nextPopState, renderApp } from "../testing/render";

afterEach(() => {
    vi.useRealTimers();
});

function only<T>(items: T[]): T {
    const item = items[items.length - 1];
    if (!item) throw new Error("no holder was opened");
    return item;
}

function section(name: string): HTMLElement {
    const heading = screen.getByRole("heading", { level: 2, name });
    const element = heading.closest("section");
    if (!element) throw new Error(`no section for ${name}`);
    return element;
}

describe("Home", () => {
    it("shows placeholders for every shelf while it loads, and says it is loading", async () => {
        await renderApp("/");
        expect(document.querySelectorAll('[data-shelf-status="Loading"]')).toHaveLength(5);
        expect(document.querySelectorAll(".bd-card-skeleton").length).toBeGreaterThan(0);
        expect(screen.getByText(homeStrings.loading)).toBeTruthy();
        expect(screen.getByRole("heading", { level: 1, name: homeStrings.title })).toBeTruthy();
    });

    it("renders each shelf's cards as links to the Kotlin paths, ranked where the design ranks them", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        const home = only(fake.homes);
        act(() =>
            home.state.set({
                ...homeView(LoadStatus.Ready),
                popular: shelf(LoadStatus.Ready, [game(1, "Alpha"), game(2, "Beta")]),
                anticipated: shelf(LoadStatus.Ready, [game(3, "Gamma")]),
                giveaways: shelf(LoadStatus.Ready, [giveaway(4, "Free Delta")]),
                events: shelf(LoadStatus.Ready, [eventCard(5, EventStatusKey.Live, "Show Epsilon")]),
            } as never),
        );
        const popular = section(strings.popularRightNow);
        const alpha = within(popular).getByRole("link", { name: /Alpha/ });
        expect(alpha.getAttribute("href")).toBe("/games/1");
        expect(alpha.textContent).toContain(cardStrings.rank(1));
        expect(within(popular).getAllByRole("listitem")).toHaveLength(2);
        expect(within(section(strings.mostAnticipated)).getByRole("link", { name: /Gamma/ })).toBeTruthy();
        const delta = within(section(homeStrings.latestGiveaways)).getByRole("link", { name: /Free Delta/ });
        expect(delta.getAttribute("href")).toBe("/giveaway/4");
        expect(delta.textContent).toContain("PC · 3 days");
        const show = within(section(strings.gamingEvents)).getByRole("link", { name: /Show Epsilon/ });
        expect(show.getAttribute("href")).toBe("/events/5");
        expect(show.textContent).toContain(cardStrings.eventStatus.Live);
        expect(show.textContent).toContain(cardStrings.eventInDays(2));
        expect(screen.queryByText(homeStrings.loading)).toBeNull();
    });

    describe("a shelf wider than its space", () => {
        /** Home with Popular ready, its row given the layout jsdom lacks: [width] wide, showing part of [content]. */
        async function renderPopular(layout: { width: number; content: number }) {
            const fake = fakeApp();
            await renderApp("/", fake);
            act(() =>
                only(fake.homes).state.set({
                    ...homeView(LoadStatus.Ready),
                    popular: shelf(LoadStatus.Ready, [game(1, "Alpha"), game(2, "Beta")]),
                } as never),
            );
            const popular = section(strings.popularRightNow);
            const row = popular.querySelector(".bd-shelf__row") as HTMLElement;
            const scrollBy = vi.fn();
            Object.defineProperties(row, {
                clientWidth: { configurable: true, value: layout.width },
                scrollWidth: { configurable: true, value: layout.content },
                scrollLeft: { configurable: true, writable: true, value: 0 },
                scrollBy: { configurable: true, value: scrollBy },
            });
            act(() => {
                row.dispatchEvent(new Event("scroll"));
            });
            return { popular, row, scrollBy };
        }

        const button = (scope: HTMLElement, name: string) => scope.querySelector(`button[aria-label="${name}"]`);

        it("gets Previous and Next in its header with a mouse, unavailable at each end", async () => {
            const { popular, row, scrollBy } = await renderPopular({ width: 400, content: 1000 });
            const previous = within(popular).getByRole("button", { name: strings.scrollRow.previous });
            const next = within(popular).getByRole("button", { name: strings.scrollRow.next });
            expect(previous.closest(".bd-section-header")).toBeTruthy();
            // The full 44px round button, not the small variant a dialog's Close uses.
            expect(previous.className).not.toContain("bd-icon-button--sm");
            expect(next.className).not.toContain("bd-icon-button--sm");
            expect(previous.getAttribute("aria-disabled")).toBe("true");
            expect(next.getAttribute("aria-disabled")).toBeNull();

            await userEvent.click(next);
            expect(scrollBy).toHaveBeenCalledWith({ left: 320, behavior: "smooth" });
            await userEvent.click(previous);
            expect(scrollBy).toHaveBeenCalledTimes(1);

            row.scrollLeft = 600;
            act(() => {
                row.dispatchEvent(new Event("scroll"));
            });
            expect(next.getAttribute("aria-disabled")).toBe("true");
            expect(previous.getAttribute("aria-disabled")).toBeNull();
            await userEvent.click(next);
            expect(scrollBy).toHaveBeenCalledTimes(1);
            await userEvent.click(previous);
            expect(scrollBy).toHaveBeenLastCalledWith({ left: -320, behavior: "smooth" });
        });

        it("jumps instead of gliding when the user asks for less motion", async () => {
            media.set({ reducedMotion: true });
            const { popular, scrollBy } = await renderPopular({ width: 400, content: 1000 });
            await userEvent.click(within(popular).getByRole("button", { name: strings.scrollRow.next }));
            expect(scrollBy).toHaveBeenCalledWith({ left: 320, behavior: "auto" });
        });

        it("gets no buttons on a touch screen, which swipes instead", async () => {
            media.set({ precisePointer: false });
            const { popular } = await renderPopular({ width: 400, content: 1000 });
            expect(button(popular, strings.scrollRow.next)).toBeNull();
        });

        it("gets no buttons when its cards fit", async () => {
            const { popular } = await renderPopular({ width: 1000, content: 1000 });
            expect(button(popular, strings.scrollRow.previous)).toBeNull();
            expect(button(popular, strings.scrollRow.next)).toBeNull();
        });
    });

    it("links See all to each full list, and the week's See all to Releases", async () => {
        await renderApp("/");
        const seeAll = screen.getAllByRole("link", { name: /^See all/ }).map((link) => link.getAttribute("href"));
        expect(seeAll).toEqual(["/popular", "/releases", "/anticipated", "/giveaways", "/events"]);
        const week = within(section(strings.releasingThisWeek)).getByRole("link", {
            name: strings.seeAllOf(strings.releasingThisWeek),
        });
        expect(week.textContent).toContain(strings.seeAll);
    });

    it("lays the shelves out in order, and leaves Discover's evergreen shelves to Discover", async () => {
        await renderApp("/");
        const titles = [...document.querySelectorAll("main section h2")].map((heading) => heading.textContent);
        expect(titles).toEqual([
            strings.popularRightNow,
            strings.releasingThisWeek,
            strings.mostAnticipated,
            homeStrings.latestGiveaways,
            strings.gamingEvents,
            homeStrings.onTheWay,
        ]);
        expect(screen.queryByRole("heading", { level: 2, name: strings.popularAllTime })).toBeNull();
        expect(screen.queryByRole("heading", { level: 2, name: strings.topGamesOfYear(null) })).toBeNull();
    });

    it("leaves the week's shelf out only when Kotlin says to, and keeps it while failed", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        const home = only(fake.homes);
        const ready = { ...homeView(LoadStatus.Ready), showReleasingThisWeek: false } as never;
        act(() => home.state.set(ready));
        expect(screen.queryByRole("heading", { level: 2, name: strings.releasingThisWeek })).toBeNull();
        expect(section(strings.mostAnticipated).dataset.shelfStatus).toBe("Ready");

        // An empty list from React's point of view is not a reason to hide: Kotlin decides.
        act(() =>
            home.state.set({
                ...homeView(LoadStatus.Ready),
                releasingThisWeek: shelf(LoadStatus.Empty),
                showReleasingThisWeek: true,
            } as never),
        );
        expect(within(section(strings.releasingThisWeek)).getByText(strings.sectionEmpty)).toBeTruthy();

        act(() =>
            home.state.set({
                ...homeView(LoadStatus.Ready),
                releasingThisWeek: shelf(LoadStatus.Failed, [], ErrorKind.Timeout),
            } as never),
        );
        await userEvent.click(
            within(section(strings.releasingThisWeek)).getByRole("button", { name: strings.tryAgain }),
        );
        expect(home.retry).toHaveBeenCalledWith(HomeSection.ReleasingThisWeek);
    });

    describe("the week", () => {
        async function showWeek(days: ReleaseDayView[], total: number) {
            const fake = fakeApp();
            await renderApp("/", fake);
            act(() =>
                only(fake.homes).state.set({
                    ...homeView(LoadStatus.Ready),
                    releasingThisWeek: shelf(LoadStatus.Ready, days),
                    outThisWeek: total,
                } as never),
            );
            return section(strings.releasingThisWeek);
        }

        it("groups the games under their days, today first with Out today, and no label on a card", async () => {
            const week = await showWeek(
                [
                    releaseDay(0, [game(1, "Today game", null), game(2, "Second", null)]),
                    releaseDay(1, [game(3, "Next game", null)]),
                    releaseDay(3, [game(4, "Later game", null)]),
                ],
                4,
            );
            const headings = within(week).getAllByRole("heading", { level: 3 });
            expect(headings.map((heading) => heading.textContent)).toEqual([
                "Today, Friday December 11, 2 games",
                "Saturday December 12, 1 game",
                "Monday December 14, 1 game",
            ]);
            const [today, tomorrow, later] = headings.map((heading) => heading.closest("li") as HTMLElement) as [
                HTMLElement,
                HTMLElement,
                HTMLElement,
            ];
            expect(today.textContent).toContain(weekStrings.outToday);
            expect(
                within(today)
                    .getAllByRole("link")
                    .map((link) => link.getAttribute("href")),
            ).toEqual(["/games/1", "/games/2"]);
            expect(tomorrow.textContent).toContain("Saturday");
            expect(tomorrow.textContent).toContain(weekStrings.tomorrow);
            expect(later.textContent).toContain("Monday");
            expect(later.textContent).toContain("In 3 days");
            expect(week.querySelector(".bd-card__meta")).toBeNull();
            expect(week.querySelector(".bd-tag--rank")).toBeNull();
            expect(within(week).getByText("Dec 11 – 17 · 4 games")).toBeTruthy();
        });

        it("counts a day's games past its first four in a tile that opens Releases", async () => {
            const four = [1, 2, 3, 4].map((id) => game(id, `Game ${id}`, null));
            const week = await showWeek([releaseDay(0, four, 6), releaseDay(2, [game(5, "Sunday game", null)], 1)], 12);

            const today = within(week).getByRole("link", { name: "6 more games today" });
            expect(today.getAttribute("href")).toBe("/releases");
            expect(today.textContent).toBe("+6more today");
            const sunday = within(week).getByRole("link", { name: "1 more game on Sunday" });
            expect(sunday.textContent).toBe("+1more on Sunday");
        });

        it("ends with the week's total and a link to the most anticipated", async () => {
            const week = await showWeek(
                [releaseDay(0, [game(1, "Only", null)]), releaseDay(5, [game(2, "Late", null)])],
                2,
            );

            expect(within(week).getByText(weekStrings.endTitle)).toBeTruthy();
            expect(within(week).getByText("2 releases through Dec 17.")).toBeTruthy();
            const anticipated = within(week).getByRole("link", { name: /See most anticipated/ });
            expect(anticipated.getAttribute("href")).toBe("/anticipated");
        });

        it("names the week across a month and a year", () => {
            const day = { date: "2026-12-30", daysFromToday: 1 } as ReleaseDayView;
            expect(weekOf(day)).toEqual({ range: "Dec 29 – Jan 4", lastDay: "Jan 4" });
            expect(weekOf({ date: "2026-12-11", daysFromToday: 0 } as ReleaseDayView)).toEqual({
                range: "Dec 11 – 17",
                lastDay: "Dec 17",
            });
        });

        it("draws days and covers while it loads, busy and hidden from screen readers, as Home says it loads", async () => {
            await renderApp("/");
            const week = section(strings.releasingThisWeek);
            expect(week.getAttribute("aria-busy")).toBe("true");
            expect(week.querySelectorAll(".bd-this-week__day")).toHaveLength(4);
            expect(week.querySelector('.bd-this-week__row[aria-hidden="true"]')).not.toBeNull();
            expect(within(week).queryByText("Dec 11 – 17 · 4 games")).toBeNull();
            expect(screen.getByText(homeStrings.loading)).toBeTruthy();
        });
    });

    it("says it is loading until every one of the five shelves has left its first load", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        const home = only(fake.homes);
        expect(screen.getByText(homeStrings.loading)).toBeTruthy();
        act(() => home.state.set({ ...homeView(), events: shelf(LoadStatus.Ready) } as never));
        expect(screen.queryByText(homeStrings.loading)).toBeNull();
    });

    it("says an empty shelf is empty and keeps the others", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        act(() =>
            only(fake.homes).state.set({
                ...homeView(LoadStatus.Ready),
                anticipated: shelf(LoadStatus.Empty),
            } as never),
        );
        expect(within(section(strings.mostAnticipated)).getByText(strings.sectionEmpty)).toBeTruthy();
        expect(section(strings.popularRightNow).dataset.shelfStatus).toBe("Ready");
    });

    it("retries only the failed shelf through Kotlin, once per press", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        const home = only(fake.homes);
        act(() =>
            home.state.set({
                ...homeView(LoadStatus.Ready),
                giveaways: shelf(LoadStatus.Failed, [], ErrorKind.Network),
            } as never),
        );
        const failed = section(homeStrings.latestGiveaways);
        expect(within(failed).getByRole("alert").textContent).toContain(strings.errors.Network);
        await userEvent.click(within(failed).getByRole("button", { name: strings.tryAgain }));
        expect(home.retry).toHaveBeenCalledTimes(1);
        expect(home.retry).toHaveBeenCalledWith(HomeSection.Giveaways);
    });

    it("draws the phone's rows for features on the way and leaves the desktop cards out", async () => {
        media.desktop = false;
        await renderApp("/");
        expect(screen.getByText(strings.soon.recommendedShort)).toBeTruthy();
        expect(screen.queryByText(/release calendar/i)).toBeNull();
        expect(screen.queryByRole("heading", { level: 2, name: homeStrings.onTheWay })).toBeNull();
        expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);
    });

    it("does not dispose its holder when the page goes, and shows it again after Back", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        const home = only(fake.homes);
        await userEvent.click(screen.getAllByRole("link", { name: /^See all/ })[0] as HTMLElement);
        await findPage(strings.lists.Popular);
        expect(home.dispose).not.toHaveBeenCalled();
        const popped = nextPopState();
        window.history.back();
        await popped;
        await findPage(homeStrings.title);
        expect(fake.homes).toHaveLength(1);
        expect(home.dispose).not.toHaveBeenCalled();
    });
});

describe("Discover", () => {
    it("shows the year's top games ranked and Popular of all time before the features on the way", async () => {
        const fake = fakeApp();
        await renderApp("/discover", fake);
        const discover = only(fake.discovers);
        expect(screen.getByRole("heading", { level: 2, name: strings.topGamesOfYear(null) })).toBeTruthy();
        act(() =>
            discover.state.set({
                ...discoverView(LoadStatus.Ready),
                topOfYear: shelf(LoadStatus.Ready, [game(7, "Zeta", null), game(8, "Eta", null)]),
                topGamesYear: 2026,
                allTime: shelf(LoadStatus.Ready, [game(9, "Theta", null)]),
            } as never),
        );
        const top = section(strings.topGamesOfYear(2026));
        expect(within(top).getByRole("link", { name: /Eta/ }).textContent).toContain(cardStrings.rank(2));
        expect(within(top).queryByRole("link", { name: /^See all/ })).toBeNull();
        const allTime = section(strings.popularAllTime);
        expect(within(allTime).getByRole("link", { name: /Theta/ }).getAttribute("href")).toBe("/games/9");
        expect(allTime.querySelector(".bd-tag--rank")).toBeNull();
        expect(
            within(allTime)
                .getByRole("link", { name: /^See all/ })
                .getAttribute("href"),
        ).toBe("/all-time");
        const titles = [...document.querySelectorAll("main h2")].map((heading) => heading.textContent);
        expect(titles.slice(0, 2)).toEqual([strings.topGamesOfYear(2026), strings.popularAllTime]);
        expect(titles.slice(2)).toContain(strings.discover.recommendationsTitle);
        expect(screen.queryByRole("heading", { level: 2, name: strings.popularRightNow })).toBeNull();
        expect(screen.queryByRole("heading", { level: 2, name: strings.mostAnticipated })).toBeNull();
    });

    it("retries each Discover shelf through Kotlin, once per press", async () => {
        const fake = fakeApp();
        await renderApp("/discover", fake);
        const discover = only(fake.discovers);
        act(() =>
            discover.state.set({
                ...discoverView(LoadStatus.Ready),
                topOfYear: shelf(LoadStatus.Failed, [], ErrorKind.Server),
                allTime: shelf(LoadStatus.Failed, [], ErrorKind.Network),
            } as never),
        );
        await userEvent.click(
            within(section(strings.topGamesOfYear(null))).getByRole("button", { name: strings.tryAgain }),
        );
        await userEvent.click(within(section(strings.popularAllTime)).getByRole("button", { name: strings.tryAgain }));
        expect(discover.retry.mock.calls).toEqual([[DiscoverSection.TopOfYear], [DiscoverSection.AllTime]]);
    });

    it("shows the same two shelves on phones, and tells Discover when the page is hidden and shown", async () => {
        media.desktop = false;
        const fake = fakeApp();
        await renderApp("/discover", fake);
        const discover = only(fake.discovers);
        act(() =>
            discover.state.set({
                ...discoverView(LoadStatus.Ready),
                topOfYear: shelf(LoadStatus.Ready, [game(7, "Zeta", null)]),
                topGamesYear: 2026,
                allTime: shelf(LoadStatus.Ready, [game(9, "Theta", null)]),
            } as never),
        );
        expect(within(section(strings.topGamesOfYear(2026))).getByRole("link", { name: /Zeta/ })).toBeTruthy();
        expect(within(section(strings.popularAllTime)).getByRole("link", { name: /Theta/ })).toBeTruthy();
        Object.defineProperty(document, "hidden", { configurable: true, value: true });
        document.dispatchEvent(new Event("visibilitychange"));
        Object.defineProperty(document, "hidden", { configurable: true, value: false });
        document.dispatchEvent(new Event("visibilitychange"));
        expect(discover.pageHidden).toHaveBeenCalledTimes(1);
        expect(discover.pageShown).toHaveBeenCalledTimes(1);
    });

    it("says filters are coming when one is used", async () => {
        await renderApp("/discover");
        await userEvent.click(screen.getByRole("button", { name: strings.discover.filters.genre }));
        expect(document.querySelector(".bd-toast")?.textContent).toContain(strings.discover.filtersComingSoon);
    });

    it("shows the search's loading, results, and empty phases from Kotlin", async () => {
        const fake = fakeApp();
        await renderApp("/discover", fake);
        act(() => fake.search.set(searchView("zel", SearchPhase.Loading)));
        expect(screen.getByRole("heading", { level: 1, name: strings.discover.resultsFor("zel") })).toBeTruthy();
        expect(within(screen.getByRole("main")).getByRole("status").textContent).toBe(strings.discover.searching);
        expect(document.querySelectorAll(".bd-card-skeleton").length).toBeGreaterThan(0);

        act(() =>
            fake.search.set(
                searchView("zel", SearchPhase.Results, [game(11, "Zelda"), game(12, "Zelda II")], { complete: true }),
            ),
        );
        expect(within(screen.getByRole("main")).getByRole("status").textContent).toBe("2 games");
        expect(screen.getByRole("link", { name: /Zelda II/ }).getAttribute("href")).toBe("/games/12");
        expect(screen.getByText(strings.showingAll("2"))).toBeTruthy();

        act(() => fake.search.set(searchView("zzzq", SearchPhase.Empty)));
        expect(screen.getByRole("heading", { level: 2, name: strings.discover.noGamesFound })).toBeTruthy();
        // A search with no results suggests Popular of all time.
        expect(screen.getByRole("heading", { level: 2, name: strings.popularAllTime })).toBeTruthy();
        expect(screen.queryByRole("heading", { level: 2, name: strings.popularRightNow })).toBeNull();
        await userEvent.click(
            within(document.querySelector(".bd-panel") as HTMLElement).getByRole("button", {
                name: strings.discover.clearSearch,
            }),
        );
        expect(fake.searchCalls.clear).toHaveBeenCalledTimes(1);
        await findPage(strings.pages.Discover);
    });

    it("loads more results through Kotlin once per press, and retries a failed search", async () => {
        const fake = fakeApp();
        await renderApp("/discover", fake);
        act(() => fake.search.set(searchView("the", SearchPhase.Results, [game(1)], { more: MoreKind.Available })));
        await userEvent.click(screen.getByRole("button", { name: strings.loadMore }));
        expect(fake.app.search.loadMore).toHaveBeenCalledTimes(1);

        act(() => fake.search.set(searchView("the", SearchPhase.Results, [game(1)], { more: MoreKind.Loading })));
        const busy = screen.getByRole("button", { name: strings.loadingMore });
        await userEvent.click(busy);
        expect(fake.app.search.loadMore).toHaveBeenCalledTimes(1);

        act(() => fake.search.set(searchView("the", SearchPhase.Failed, [], { error: ErrorKind.Timeout })));
        expect(screen.getByRole("alert").textContent).toContain(strings.errors.Timeout);
        await userEvent.click(screen.getByRole("button", { name: strings.tryAgain }));
        expect(fake.app.search.retry).toHaveBeenCalledTimes(1);
    });

    it("searches from its own field on phones, and keeps the field while the results replace the page", async () => {
        media.desktop = false;
        const fake = fakeApp();
        await renderApp("/discover", fake);
        const field = screen.getByRole("searchbox", { name: strings.searchPlaceholder });
        await userEvent.type(field, "ha");
        expect(fake.searchCalls.setText).toHaveBeenLastCalledWith("ha");
        act(() => fake.search.set(searchView("ha", SearchPhase.Loading)));
        expect(screen.getByRole("searchbox", { name: strings.searchPlaceholder })).toBe(field);
        expect(document.activeElement).toBe(field);
        await userEvent.click(screen.getByRole("button", { name: strings.discover.closeSearch }));
        expect(fake.searchCalls.clear).toHaveBeenCalled();
    });
});

describe("Lists", () => {
    it("opens the list Kotlin names for the address, with the trail and Share", async () => {
        const fake = fakeApp();
        await renderApp("/anticipated", fake);
        const list = only(fake.lists);
        expect(list.kind).toBe(ListKind.Anticipated);
        expect(screen.getByRole("heading", { level: 1, name: strings.lists.Anticipated })).toBeTruthy();
        const trail = screen.getByRole("navigation", { name: strings.breadcrumb });
        expect(within(trail).getByRole("link", { name: strings.navigation.home }).getAttribute("href")).toBe("/");
        expect(screen.getByText(strings.loading)).toBeTruthy();
        await waitFor(() => expect(document.title).toBe(`${strings.lists.Anticipated} | Braindance`));
    });

    it("opens Popular of all time with its own title, and lists its games without places", async () => {
        const fake = fakeApp();
        await renderApp("/all-time", fake);
        const list = only(fake.lists);
        expect(list.kind).toBe(ListKind.AllTime);
        act(() =>
            list.state.set(
                listView(ListKind.AllTime, LoadStatus.Ready, { games: [game(1), game(2)] }, { complete: true }),
            ),
        );
        expect(screen.getByRole("heading", { level: 1, name: strings.lists.AllTime })).toBeTruthy();
        // It is reached from Discover, so the trail leads back there.
        const trail = screen.getByRole("navigation", { name: strings.breadcrumb });
        expect(within(trail).getByRole("link", { name: strings.navigation.discover }).getAttribute("href")).toBe(
            "/discover",
        );
        expect(within(trail).queryByRole("link", { name: strings.navigation.home })).toBeNull();
        expect(document.querySelector(".bd-tag--rank")).toBeNull();
        expect(getCount("2 games")).toBeTruthy();
        await waitFor(() => expect(document.title).toBe(`${strings.lists.AllTime} | Braindance`));
    });

    it("shows ranked games, the count, and loads more through Kotlin once per press", async () => {
        const fake = fakeApp();
        await renderApp("/popular", fake);
        const list = only(fake.lists);
        act(() =>
            list.state.set(
                listView(
                    ListKind.Popular,
                    LoadStatus.Ready,
                    { games: [game(1), game(2), game(3)] },
                    { more: MoreKind.Available },
                ),
            ),
        );
        const links = within(document.querySelector(".bd-grid") as HTMLElement).getAllByRole("link");
        expect(links.map((link) => link.getAttribute("href"))).toEqual(["/games/1", "/games/2", "/games/3"]);
        expect(screen.getByText(strings.showing("3"))).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: strings.loadMore }));
        expect(list.loadMore).toHaveBeenCalledTimes(1);
    });

    it("keeps loaded items when the next page fails, and retries it", async () => {
        const fake = fakeApp();
        await renderApp("/popular", fake);
        const list = only(fake.lists);
        act(() =>
            list.state.set({
                ...listView(ListKind.Popular, LoadStatus.Ready, { games: [game(1)] }, { more: MoreKind.Failed }),
                moreError: ErrorKind.Network,
            } as never),
        );
        expect(screen.getByRole("link", { name: /Game 1/ })).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: strings.tryAgain }));
        expect(list.retry).toHaveBeenCalledTimes(1);
    });

    it("shows every giveaway with its count once all are loaded, and no Load more", async () => {
        const fake = fakeApp();
        await renderApp("/giveaways", fake);
        act(() =>
            only(fake.lists).state.set(
                listView(
                    ListKind.Giveaways,
                    LoadStatus.Ready,
                    { giveaways: [giveaway(1), giveaway(2)] },
                    { complete: true },
                ),
            ),
        );
        expect(getCount("2 free right now")).toBeTruthy();
        expect(screen.getByRole("link", { name: /Giveaway 2/ }).getAttribute("href")).toBe("/giveaway/2");
        expect(screen.queryByRole("button", { name: strings.loadMore })).toBeNull();
    });

    it("takes the page for a failed first load: offline without a connection, and Try again calls Kotlin", async () => {
        const fake = fakeApp();
        await renderApp("/popular", fake);
        const list = only(fake.lists);
        act(() => list.state.set(listView(ListKind.Popular, LoadStatus.Failed, {}, { error: ErrorKind.Network })));
        expect(screen.getByRole("heading", { level: 1, name: strings.status.cantReachServer })).toBeTruthy();
        expect(screen.getByRole("alert").textContent).toBe(strings.status.checkConnection);
        await userEvent.click(screen.getByRole("button", { name: strings.tryAgain }));
        expect(list.retry).toHaveBeenCalledTimes(1);

        act(() => list.state.set(listView(ListKind.Popular, LoadStatus.Failed, {}, { error: ErrorKind.Server })));
        expect(screen.getByRole("heading", { level: 1, name: strings.status.somethingWentWrong })).toBeTruthy();
        expect(screen.getByText(strings.status.serverError)).toBeTruthy();
        expect(screen.getByRole("link", { name: strings.status.goHome }).getAttribute("href")).toBe("/");
    });

    it("says an empty list is empty", async () => {
        const fake = fakeApp();
        await renderApp("/popular", fake);
        act(() => only(fake.lists).state.set(listView(ListKind.Popular, LoadStatus.Empty)));
        expect(screen.getByText(strings.sectionEmpty)).toBeTruthy();
    });

    it("copies the Kotlin link from Share's menu and confirms it", async () => {
        const writeText = vi.fn(() => Promise.resolve());
        vi.stubGlobal("navigator", { ...navigator, share: undefined, clipboard: { writeText } });
        await renderApp("/popular");
        await userEvent.click(screen.getByRole("button", { name: shareStrings.shareThis(strings.lists.Popular) }));
        await userEvent.click(screen.getByRole("button", { name: shareStrings.copyLink }));
        expect(writeText).toHaveBeenCalledWith("https://app.test/popular");
        await waitFor(() =>
            expect(document.querySelector(".bd-toast")?.textContent).toContain(shareStrings.linkCopied),
        );
    });

    it("hides Share without a link", async () => {
        const fake = fakeApp();
        await renderApp("/popular", fake);
        act(() => only(fake.lists).state.set(listView(ListKind.Popular, LoadStatus.Loading, {}, { shareUrl: null })));
        expect(screen.queryByRole("button", { name: /^Share/ })).toBeNull();
    });

    it("draws Back and the title in the phone's bar, and Back returns through history", async () => {
        media.desktop = false;
        await renderApp("/");
        await userEvent.click(screen.getAllByRole("link", { name: /^See all/ })[0] as HTMLElement);
        await findPage(strings.lists.Popular);
        expect(screen.queryByRole("banner")).toBeNull();
        const popped = nextPopState();
        await userEvent.click(screen.getByRole("link", { name: strings.back }));
        await popped;
        await findPage(homeStrings.title);
        expect(window.location.pathname).toBe("/");
    });
});

describe("Events", () => {
    it("splits live and upcoming from past events, linking each to its page", async () => {
        const fake = fakeApp();
        await renderApp("/events", fake);
        const events = only(fake.eventLists);
        act(() =>
            events.state.set(
                eventsView(LoadStatus.Ready, [eventCard(1, EventStatusKey.Live), eventCard(2, EventStatusKey.Ended)]),
            ),
        );
        const current = section(eventsStrings.liveAndUpcoming);
        expect(
            within(current)
                .getByRole("link", { name: /Event 1/ })
                .getAttribute("href"),
        ).toBe("/events/1");
        expect(within(section(eventsStrings.past)).getByRole("link", { name: /Event 2/ })).toBeTruthy();
    });

    it("says when nothing is live or upcoming, and leaves Past out when nothing ended", async () => {
        const fake = fakeApp();
        await renderApp("/events", fake);
        act(() => only(fake.eventLists).state.set(eventsView(LoadStatus.Ready, [eventCard(2, EventStatusKey.Ended)])));
        expect(within(section(eventsStrings.liveAndUpcoming)).getByText(eventsStrings.noLiveOrUpcoming)).toBeTruthy();
        act(() => only(fake.eventLists).state.set(eventsView(LoadStatus.Ready, [eventCard(1)])));
        expect(screen.queryByRole("heading", { level: 2, name: eventsStrings.past })).toBeNull();
    });

    it("shows loading, empty, and failed, and retries through Kotlin", async () => {
        const fake = fakeApp();
        await renderApp("/events", fake);
        const events = only(fake.eventLists);
        expect(screen.getByText(eventsStrings.loading)).toBeTruthy();
        act(() => events.state.set(eventsView(LoadStatus.Empty)));
        expect(screen.getByText(strings.sectionEmpty)).toBeTruthy();
        act(() => events.state.set(eventsView(LoadStatus.Failed, [], ErrorKind.Unknown)));
        await userEvent.click(screen.getByRole("button", { name: strings.tryAgain }));
        expect(events.retry).toHaveBeenCalledTimes(1);
    });
});

describe("Cover pictures", () => {
    /** A game whose cover is an IGDB cover, as Kotlin gives one, with a compact list for phones. */
    const coverGame = (id: number) => game(id, `Game ${id}`, null, null, igdbCover(`c${id}`));
    const cover = (id: number) => igdbCover(`c${id}`);
    const coverOf = (container: HTMLElement, id: number) =>
        within(container)
            .getByRole("link", { name: new RegExp(`Game ${id}`) })
            .querySelector("img");

    // Owner 2026-12-25: the headline shows at once and no longer waits for the sections.
    it("shows the hero's words at once and its covers with its sections, then keeps them through a refresh", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        const covers = () => document.querySelectorAll("a.bd-hero__cover").length;
        const plates = () => document.querySelectorAll(".bd-hero__covers[aria-hidden] .bd-hero__art").length;
        const heading = screen.getByRole("heading", { level: 1, name: homeStrings.title });
        expect(heading.classList.contains("bd-poster")).toBe(true);
        const banner = screen.getByRole("region", { name: homeStrings.heroLabel });
        expect(within(banner).getByRole("link", { name: homeStrings.exploreGames })).toBeTruthy();
        const games = [coverGame(1), coverGame(2), coverGame(3)];
        const home = (popular: LoadStatus, anticipated: LoadStatus) =>
            ({
                ...homeView(LoadStatus.Ready),
                popular: shelf(popular, games),
                anticipated: shelf(anticipated, games),
                coverSeed: 9,
            }) as Record<string, unknown>;
        act(() => only(fake.homes).state.set(home(LoadStatus.Ready, LoadStatus.Loading) as never));
        expect(covers()).toBe(0);
        expect(plates()).toBe(3);
        // The counts keep their room without showing a number nobody has counted.
        expect(document.querySelector(".bd-hero__today--loading")?.getAttribute("aria-hidden")).toBe("true");
        act(() => only(fake.homes).state.set(home(LoadStatus.Ready, LoadStatus.Ready) as never));
        expect(covers()).toBe(3);
        expect(plates()).toBe(0);
        expect(document.querySelector(".bd-hero__today--loading")).toBeNull();
        expect(screen.getByRole("heading", { level: 1 }), "the same heading, not drawn again").toBe(heading);
        const first = [...document.querySelectorAll(".bd-hero__image")].map((image) => image.getAttribute("src"));
        act(() =>
            only(fake.homes).state.set({ ...home(LoadStatus.Loading, LoadStatus.Loading), refreshing: true } as never),
        );
        expect([...document.querySelectorAll(".bd-hero__image")].map((image) => image.getAttribute("src"))).toEqual(
            first,
        );
    });

    it("gives Home's three game shelves and its hero collage the compact list for phones", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        const [first, second, third] = [coverGame(1), coverGame(2), coverGame(3)];
        act(() =>
            only(fake.homes).state.set({
                ...homeView(LoadStatus.Ready),
                popular: shelf(LoadStatus.Ready, [first, second]),
                releasingThisWeek: shelf(LoadStatus.Ready, [releaseDay(0, [second])]),
                anticipated: shelf(LoadStatus.Ready, [third]),
                coverSeed: 5,
            } as never),
        );

        expectCompactPicture(coverOf(section(strings.popularRightNow), 1), cover(1), cardSizes.shelfCover);
        expectCompactPicture(coverOf(section(strings.releasingThisWeek), 2), cover(2), cardSizes.weekCover);
        expectCompactPicture(coverOf(section(strings.mostAnticipated), 3), cover(3), cardSizes.shelfCoverSmall);
        const collage = [...document.querySelectorAll(".bd-hero__image")];
        expect(collage).toHaveLength(3);
        for (const image of collage) {
            expect(image.tagName).toBe("IMG");
            expect(image.getAttribute("alt")).toBe("");
        }
        // The seed orders each row's covers, so each one is looked up by what it shows.
        const shown = (id: number) => collage.find((image) => image.getAttribute("src") === cover(id).src) ?? null;
        for (const id of [1, 2, 3])
            expectCompactPicture(
                shown(id),
                cover(id),
                "(width < 37.5em) 33vw, (width < 56.25em) 116px, (width < 80em) 140px, 176px",
            );
        // A shelf card keeps what its image had without a picture.
        const image = coverOf(section(strings.releasingThisWeek), 2);
        expect(image?.getAttribute("class")).toBe("bd-card__image");
        expect(image?.getAttribute("loading")).toBe("lazy");
        expect(image?.getAttribute("alt")).toBe("");
    });

    it("gives Discover's two shelves, its search results, and the full lists the compact list", async () => {
        const fake = fakeApp();
        await renderApp("/discover", fake);
        act(() =>
            only(fake.discovers).state.set({
                ...discoverView(LoadStatus.Ready),
                topOfYear: shelf(LoadStatus.Ready, [coverGame(1)]),
                topGamesYear: 2026,
                allTime: shelf(LoadStatus.Ready, [coverGame(2)]),
            } as never),
        );
        expectCompactPicture(coverOf(section(strings.topGamesOfYear(2026)), 1), cover(1), cardSizes.shelfCover);
        expectCompactPicture(coverOf(section(strings.popularAllTime), 2), cover(2), cardSizes.shelfCoverSmall);

        act(() => fake.search.set(searchView("zel", SearchPhase.Results, [coverGame(3)], { complete: true })));
        expectCompactPicture(coverOf(screen.getByRole("main"), 3), cover(3), cardSizes.gridCover);
    });

    it("gives a full list's grid the compact list", async () => {
        const fake = fakeApp();
        await renderApp("/popular", fake);
        act(() =>
            only(fake.lists).state.set(
                listView(ListKind.Popular, LoadStatus.Ready, { games: [coverGame(1)] }, { complete: true }),
            ),
        );
        expectCompactPicture(coverOf(screen.getByRole("main"), 1), cover(1), cardSizes.gridCover);
    });

    it("draws a plain image for a cover without a compact list", async () => {
        const fake = fakeApp();
        await renderApp("/popular", fake);
        const sampleCover = image("https://images.test/sample.webp");
        const withoutCompact = image(cover(2).src, [[ImageSize.CoverP720, cover(2).src]]);
        act(() =>
            only(fake.lists).state.set(
                listView(
                    ListKind.Popular,
                    LoadStatus.Ready,
                    {
                        games: [
                            game(1, "Game 1", null, null, sampleCover as never),
                            game(2, "Game 2", null, null, withoutCompact as never),
                        ],
                    },
                    { complete: true },
                ),
            ),
        );

        expect(document.querySelectorAll(".bd-picture, main source")).toHaveLength(0);
        expectPlainImage(coverOf(screen.getByRole("main"), 1), sampleCover as never, null);
        expectPlainImage(coverOf(screen.getByRole("main"), 2), withoutCompact as never, cardSizes.gridCover);
    });

    it("leaves a giveaway's art and an event's logo as plain images", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        const art = image("https://images.test/art.png");
        act(() =>
            only(fake.homes).state.set({
                ...homeView(LoadStatus.Ready),
                giveaways: shelf(LoadStatus.Ready, [{ ...giveaway(4, "Free Delta"), image: art } as never]),
                events: shelf(LoadStatus.Ready, [
                    { ...eventCard(5, EventStatusKey.Live, "Show Epsilon"), logo: art } as never,
                ]),
            } as never),
        );
        expect(document.querySelectorAll(".bd-card--giveaway img, .bd-card--event img")).toHaveLength(2);
        expect(document.querySelectorAll(".bd-picture")).toHaveLength(0);
    });
});

describe("An event's logo", () => {
    const LARGE = "https://images.igdb.com/igdb/image/upload/t_720p/el1.webp";
    const SMALL = "https://images.igdb.com/igdb/image/upload/t_cover_big_2x/el1.webp";
    const sized = {
        ...eventCard(5, EventStatusKey.Live, "Show Epsilon"),
        logo: image(LARGE, [
            [ImageSize.EventLogoBig2x, SMALL],
            [ImageSize.EventLogoP720, LARGE],
        ]),
    } as never;

    // Owner 2026-12-25: a card asks for a picture of its own size, on phones too, and never for the original.
    it("offers the browser both sizes for the width the card has on Home", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        act(() =>
            only(fake.homes).state.set({
                ...homeView(LoadStatus.Ready),
                events: shelf(LoadStatus.Ready, [sized]),
            } as never),
        );
        const logo = document.querySelector(".bd-card--event img") as HTMLImageElement;
        expect(logo.getAttribute("srcset")).toBe(`${SMALL} 528w, ${LARGE} 1280w`);
        expect(logo.getAttribute("sizes")).toBe(cardSizes.eventShelf);
        expect(logo.closest("picture")).toBeNull();
    });
});

describe("Planned tabs", () => {
    it("draws this week on Releases, named in the browser's language, with today marked", async () => {
        vi.useFakeTimers({ toFake: ["Date"], now: new Date(2026, 11, 8, 12) });
        try {
            await renderApp("/releases");
        } finally {
            vi.useRealTimers();
        }
        expect(screen.getByText(/December 2026/)).toBeTruthy();
        expect(document.querySelector(".bd-week__day.is-today .bd-week__date")?.textContent).toBe("8");
        expect([...document.querySelectorAll(".bd-week__date")].map((day) => day.textContent)).toEqual([
            "7",
            "8",
            "9",
            "10",
            "11",
            "12",
            "13",
        ]);
        await userEvent.click(screen.getByRole("button", { name: releasesStrings.wishlist }));
        expect(document.querySelector(".bd-toast")?.textContent).toContain(releasesStrings.filterComingSoon);
    });

    it("says News is coming, with its action enabled", async () => {
        await renderApp("/news");
        expect(screen.getByText(strings.soon.comingSoon).closest(".bd-tag--outline")).toBeTruthy();
        await userEvent.click(screen.getByRole("button", { name: strings.news.customizeSources }));
        expect(document.querySelector(".bd-toast")?.textContent).toContain(strings.news.sourcesComingSoon);
    });

    it("gives the phone's tab bar the large title, Settings, and New list", async () => {
        media.desktop = false;
        const fake = fakeApp();
        await renderApp("/library", fake);
        expect(screen.getByRole("heading", { level: 1, name: strings.pages.Library })).toBeTruthy();
        expect(screen.getByRole("link", { name: strings.settings }).getAttribute("href")).toBe("/settings");
        expect(screen.getByRole("button", { name: libraryStrings.newList })).toBeTruthy();
    });
});

describe("Not found", () => {
    it("shows the 404 page with the ways on, for an address Kotlin does not know", async () => {
        await renderApp("/nope");
        expect(screen.getByRole("heading", { level: 1, name: strings.status.notFoundTitle })).toBeTruthy();
        expect(screen.getByRole("link", { name: strings.status.goHome }).getAttribute("href")).toBe("/");
        expect(screen.getByRole("link", { name: strings.status.searchGames }).getAttribute("href")).toBe("/discover");
        await waitFor(() => expect(document.title).toBe(`${strings.pageNotFound} | Braindance`));
    });
});
