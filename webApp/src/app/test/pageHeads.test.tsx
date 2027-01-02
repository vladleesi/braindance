// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, cleanup, render, screen, waitFor, within } from "@testing-library/react";
import { ErrorKind, EventStatusKey, ListKind, LoadStatus, MoreKind, SearchPhase, UserListPhase } from "braindance";
import { describe, expect, it } from "vitest";
import { eventsStrings } from "../components/browse/groupEvents";
import { Count } from "../components/ui/Count";
import { strings } from "../strings";
import { getCount } from "../testing/counts";
import { eventCard, eventsView, fakeApp, game, giveaway, listView, searchView, sessionView } from "../testing/fakes";
import { media } from "../testing/media";
import { USER_LIST_ID, userListCard, userListResults, userView } from "../testing/profileFakes";
import { renderApp } from "../testing/render";

const main = () => within(screen.getByRole("main"));

describe("Count", () => {
    it("reads as one phrase of plain inline text, whatever the number", () => {
        for (const [number, word, phrase] of [
            ["1", "game", "1 game"],
            ["2", "games", "2 games"],
            ["12,480", "games", "12,480 games"],
            ["100+", "games", "100+ games"],
            ["46", "free right now", "46 free right now"],
        ] as const) {
            const { container } = render(<Count number={number} word={word} />);
            const count = container.querySelector(".bd-count") as HTMLElement;
            // The real space is in the text, and nothing is hidden or named a second time.
            expect(count.textContent).toBe(phrase);
            expect(count.querySelector(".bd-numeral")?.textContent).toBe(number);
            expect(count.querySelector("[aria-label], [aria-hidden], .bd-visually-hidden")).toBeNull();
            expect(count.hasAttribute("aria-label")).toBe(false);
            expect(count.children).toHaveLength(1);
            cleanup();
        }
    });

    it("has the singular word only for one", () => {
        expect(strings.gamesUnit(1)).toBe("game");
        expect(strings.gamesUnit(0)).toBe("games");
        expect(strings.gamesUnit(2)).toBe("games");
    });
});

describe("The search results' count line", () => {
    it("says the count, 100+ while more are to load, and stays one status element through every phase", async () => {
        const fake = fakeApp();
        await renderApp("/discover", fake);
        act(() => fake.search.set(searchView("zel", SearchPhase.Loading)));
        const status = main().getByRole("status");
        expect(status.textContent).toBe(strings.discover.searching);

        act(() =>
            fake.search.set({
                ...searchView("zel", SearchPhase.Results, [game(1)], { more: MoreKind.Available }),
                loadedCountText: "100",
            } as never),
        );
        expect(main().getByRole("status")).toBe(status);
        expect(status.textContent).toBe("100+ games");
        expect(getCount("100+ games").querySelector(".bd-numeral")?.textContent).toBe("100+");

        act(() => fake.search.set(searchView("zel", SearchPhase.Results, [game(1)], { complete: true })));
        expect(status.textContent).toBe("1 game");
        act(() => fake.search.set(searchView("zel", SearchPhase.Empty)));
        expect(main().getByRole("status")).toBe(status);
        expect(status.textContent).toBe(strings.discover.noGames);
        act(() => fake.search.set(searchView("zel", SearchPhase.Failed, [], { error: ErrorKind.Server })));
        expect(main().getByRole("status")).toBe(status);
        expect(status.textContent).toBe("");
    });

    it("keeps the same status element on a phone too", async () => {
        media.desktop = false;
        const fake = fakeApp();
        await renderApp("/discover", fake);
        act(() => fake.search.set(searchView("zel", SearchPhase.Loading)));
        const status = main().getByRole("status");
        act(() => fake.search.set(searchView("zel", SearchPhase.Results, [game(1), game(2)], { complete: true })));
        expect(main().getByRole("status")).toBe(status);
        expect(status.textContent).toBe("2 games");
    });

    it("wraps a long query in the heading and keeps the whole query in it", async () => {
        const query = "a".repeat(64);
        const fake = fakeApp();
        await renderApp("/discover", fake);
        act(() => fake.search.set(searchView(query, SearchPhase.Loading)));
        const heading = screen.getByRole("heading", { level: 1 });
        expect(heading.textContent).toBe(strings.discover.resultsFor(query));
        expect(heading.className).toContain("bd-page-heading");
    });
});

describe("Discover's head", () => {
    it("is a kicker, the title and the three filters with their tag, which describes each filter", async () => {
        await renderApp("/discover");
        const head = document.querySelector("main .bd-running-head") as HTMLElement;
        expect(head.querySelector(".bd-running-head__strap")?.textContent).toBe(strings.discover.kicker);
        expect(head.querySelector("nav")).toBeNull();
        const tag = main().getByText(strings.discover.filtersTag).closest(".bd-tag") as HTMLElement;
        expect(tag.classList.contains("bd-tag--outline")).toBe(true);
        expect(tag.id).not.toBe("");
        for (const label of Object.values(strings.discover.filters)) {
            expect(main().getByRole("button", { name: label }).getAttribute("aria-describedby")).toBe(tag.id);
        }
        // Row order: the title, the filters, then the tag, in one row.
        const row = document.querySelector("main .bd-title-row") as HTMLElement;
        expect(row.querySelector("h1")?.textContent).toBe(strings.pages.Discover);
        expect(row.querySelectorAll("button")).toHaveLength(3);
        expect(row.querySelector(".bd-tag")).toBe(tag);
    });

    it("puts the kicker above the phone's bar, and the filters and their tag under the field", async () => {
        media.desktop = false;
        await renderApp("/discover");
        const top = document.querySelector("main .bd-discover__top > .bd-tab-head") as HTMLElement;
        expect(top.children[0]?.classList.contains("bd-running-head")).toBe(true);
        expect(top.children[1]?.classList.contains("bd-page-bar")).toBe(true);
        expect(main().getByText(strings.discover.filtersTag)).toBeTruthy();
        expect(
            main().getByRole("button", { name: strings.discover.filters.genre }).getAttribute("aria-describedby"),
        ).toBe(main().getByText(strings.discover.filtersTag).closest(".bd-tag")?.id);
    });

    it("draws the way back under the phone's search field once it searches, and the kicker is gone", async () => {
        media.desktop = false;
        const fake = fakeApp();
        await renderApp("/discover", fake);
        act(() => fake.search.set(searchView("zel", SearchPhase.Loading)));
        const top = document.querySelector("main .bd-discover__top") as HTMLElement;
        expect(top.querySelector(".bd-running-head")).toBeNull();
        const head = document.querySelector("main .bd-results-head > .bd-running-head") as HTMLElement;
        expect(top.compareDocumentPosition(head) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        expect(within(head).getByRole("link", { name: strings.navigation.discover }).getAttribute("href")).toBe(
            "/discover",
        );
    });

    it("draws the empty search's panel with the results' words and the suggestion under it", async () => {
        const fake = fakeApp();
        await renderApp("/discover", fake);
        act(() => fake.search.set(searchView("zzzq", SearchPhase.Empty)));
        const panel = document.querySelector(".bd-panel") as HTMLElement;
        expect(within(panel).getByRole("heading", { level: 2, name: strings.discover.noGamesFound })).toBeTruthy();
        expect(within(panel).getByRole("button", { name: strings.discover.clearSearch })).toBeTruthy();
    });
});

describe("A full list's head", () => {
    it("shows its count after the title once every game is loaded, and none before", async () => {
        const fake = fakeApp();
        await renderApp("/popular", fake);
        const list = fake.lists[fake.lists.length - 1];
        act(() =>
            list?.state.set(
                listView(ListKind.Popular, LoadStatus.Ready, { games: [game(1)] }, { more: MoreKind.Available }),
            ),
        );
        expect(document.querySelector("main .bd-count")).toBeNull();
        expect(document.querySelector("main .bd-title-row__note")).toBeNull();
        act(() =>
            list?.state.set(listView(ListKind.Popular, LoadStatus.Ready, { games: [game(1)] }, { complete: true })),
        );
        expect(getCount("1 game")).toBeTruthy();
        expect(document.querySelector("main h1 + .bd-title-row__note")?.contains(getCount("1 game"))).toBe(true);
    });

    it("reads the giveaways' count as a numeral and the words free right now", async () => {
        const fake = fakeApp();
        await renderApp("/giveaways", fake);
        act(() =>
            fake.lists[fake.lists.length - 1]?.state.set(
                listView(
                    ListKind.Giveaways,
                    LoadStatus.Ready,
                    { giveaways: [giveaway(1), giveaway(2)] },
                    { complete: true },
                ),
            ),
        );
        expect(getCount("2 free right now").querySelector(".bd-numeral")?.textContent).toBe("2");
    });

    it("gives a phone the way back under the Back bar and the count under it, only when complete", async () => {
        media.desktop = false;
        const fake = fakeApp();
        await renderApp("/anticipated", fake);
        const list = fake.lists[fake.lists.length - 1];
        const phoneHead = () => document.querySelector("main .bd-phone-head") as HTMLElement;
        act(() =>
            list?.state.set(
                listView(ListKind.Anticipated, LoadStatus.Ready, { games: [game(1)] }, { more: MoreKind.Available }),
            ),
        );
        expect(phoneHead().querySelector(".bd-count")).toBeNull();
        expect(phoneHead().children).toHaveLength(1);
        act(() =>
            list?.state.set(
                listView(ListKind.Anticipated, LoadStatus.Ready, { games: [game(1), game(2)] }, { complete: true }),
            ),
        );
        expect(phoneHead().children).toHaveLength(2);
        expect(getCount("2 games").parentElement).toBe(phoneHead());
        expect(phoneHead().previousElementSibling?.classList.contains("bd-page-bar")).toBe(true);
    });

    it("holds a giveaway list's count row on a phone while it loads, so the games do not move", async () => {
        media.desktop = false;
        const fake = fakeApp();
        await renderApp("/giveaways", fake);
        const list = fake.lists[fake.lists.length - 1];
        const phoneHead = () => document.querySelector("main .bd-phone-head") as HTMLElement;
        const place = () => phoneHead().querySelector(".bd-count--place");
        // The first read: a row as tall as a count, with nothing in it for a screen reader or the eye.
        expect(place()).toBeTruthy();
        expect(phoneHead().children).toHaveLength(2);
        act(() =>
            list?.state.set(
                listView(ListKind.Giveaways, LoadStatus.Ready, { giveaways: [giveaway(1)] }, { complete: true }),
            ),
        );
        expect(place()).toBeNull();
        expect(phoneHead().children).toHaveLength(2);
        expect(getCount("1 free right now").parentElement).toBe(phoneHead());
        // A list that ends without a count gives its row up with that state, not before.
        act(() =>
            list?.state.set(
                listView(
                    ListKind.Giveaways,
                    LoadStatus.Ready,
                    { giveaways: [giveaway(1)] },
                    { more: MoreKind.Available },
                ),
            ),
        );
        expect(phoneHead().children).toHaveLength(1);
    });

    it("shows no count row for a game list while it loads, since it may end without a count", async () => {
        media.desktop = false;
        const fake = fakeApp();
        await renderApp("/anticipated", fake);
        const phoneHead = document.querySelector("main .bd-phone-head") as HTMLElement;
        expect(phoneHead.querySelector(".bd-count--place")).toBeNull();
        expect(phoneHead.children).toHaveLength(1);
    });

    it("shows a fixed title whole on a phone, with no two-line limit, which only a written name has", async () => {
        media.desktop = false;
        await renderApp("/popular");
        const title = screen.getByRole("heading", { level: 1, name: strings.lists.Popular });
        expect(title.className).toContain("bd-page-bar__title");
        expect(title.className).not.toContain("bd-page-bar__title--name");
    });

    it("leads from Popular of all time back to Discover on a phone too", async () => {
        media.desktop = false;
        await renderApp("/all-time");
        expect(
            within(document.querySelector("main .bd-phone-head") as HTMLElement)
                .getByRole("link")
                .getAttribute("href"),
        ).toBe("/discover");
    });
});

describe("The events' section counts", () => {
    const sectionCount = (title: string) =>
        screen.getByRole("heading", { level: 2, name: title }).parentElement?.querySelector(".bd-count-header__count");

    it("is a numeral outside the heading, with its word hidden, in the singular for one", async () => {
        const fake = fakeApp();
        await renderApp("/events", fake);
        act(() =>
            fake.eventLists[0]?.state.set(
                eventsView(LoadStatus.Ready, [
                    eventCard(1, EventStatusKey.Live),
                    eventCard(2),
                    eventCard(3, EventStatusKey.Ended),
                ]),
            ),
        );
        // The heading's name is its words alone.
        expect(screen.getByRole("heading", { level: 2, name: eventsStrings.liveAndUpcoming })).toBeTruthy();
        const current = sectionCount(eventsStrings.liveAndUpcoming) as HTMLElement;
        expect(current.querySelector(".bd-numeral")?.textContent).toBe("2");
        expect(current.textContent).toBe("2 events");
        expect(current.querySelector(".bd-visually-hidden")?.textContent).toBe(" events");
        expect(sectionCount(eventsStrings.past)?.textContent).toBe("1 event");
    });

    it("shows no number for a section with no events, only today's sentence", async () => {
        const fake = fakeApp();
        await renderApp("/events", fake);
        act(() => fake.eventLists[0]?.state.set(eventsView(LoadStatus.Ready, [eventCard(3, EventStatusKey.Ended)])));
        expect(sectionCount(eventsStrings.liveAndUpcoming)).toBeNull();
        expect(main().getByText(eventsStrings.noLiveOrUpcoming)).toBeTruthy();
        expect(sectionCount(eventsStrings.past)?.textContent).toBe("1 event");
    });

    it("gives a phone the way back under the Back bar", async () => {
        media.desktop = false;
        await renderApp("/events");
        const phoneHead = document.querySelector("main .bd-phone-head") as HTMLElement;
        expect(phoneHead.previousElementSibling?.classList.contains("bd-page-bar")).toBe(true);
        expect(within(phoneHead).getByRole("link", { name: strings.navigation.home }).getAttribute("href")).toBe("/");
        expect(phoneHead.children).toHaveLength(1);
    });
});

describe("The Share button of a title row", () => {
    /** The class that makes it the 40 px button of the boards, which one rule in shareButton.css draws. */
    const shareClass = () => screen.getByRole("button", { name: /^Share/ }).closest(".bd-share")?.className;

    it("is the one title-row button on a full list, on the events and on someone's list, from 600 px", async () => {
        media.desktop = true;
        const popular = await renderApp("/popular");
        expect(shareClass()).toContain("bd-share--title");
        popular.unmount();
        const fake = fakeApp();
        await renderApp("/events", fake);
        act(() => fake.eventLists[0]?.state.set(eventsView(LoadStatus.Ready, [eventCard(1)])));
        expect(shareClass()).toContain("bd-share--title");
    });
});

describe("Someone else's list", () => {
    const shown = userView({
        listPhase: UserListPhase.Shown,
        listName: "Detective stories",
        listDescription: "Slow burns and sharp writing.",
        listCount: 1,
        listCountText: "1",
        listUpdatedText: "Dec 12, 2026",
        listResults: userListResults([userListCard(USER_LIST_ID, "Detective stories")]),
    });

    async function open(view = shown) {
        const fake = fakeApp();
        fake.session.set(sessionView({ signedIn: false }));
        fake.profileSeed.user = view;
        await renderApp(`/u/pixel_moth/lists/${USER_LIST_ID}`, fake);
        return fake;
    }

    it("has the title row's Share button, 40 px high", async () => {
        await open();
        const share = screen.getByRole("button", { name: /^Share/ });
        expect(share.closest(".bd-share")?.className).toContain("bd-share--title");
    });

    it("reads the count in the singular, in the title row on a computer", async () => {
        await open();
        expect(getCount("1 game").closest(".bd-title-row")).not.toBeNull();
    });

    it("leads from the running head to the owner on a phone, with the count only in the owner row", async () => {
        media.desktop = false;
        await open();
        const phoneHead = document.querySelector("main .bd-phone-head") as HTMLElement;
        expect(phoneHead.previousElementSibling?.classList.contains("bd-page-bar")).toBe(true);
        expect(within(phoneHead).getByRole("link", { name: "Pixel Moth" }).getAttribute("href")).toBe("/u/pixel_moth");
        expect(document.querySelector("main .bd-count")).toBeNull();
        expect(document.querySelector(".bd-ulp__by")?.textContent).toContain("1 game");
    });

    it("keeps its note and its closing line, and the games' own grid", async () => {
        await open();
        expect(main().getByText("Slow burns and sharp writing.")).toBeTruthy();
        await waitFor(() => expect(document.querySelector(".bd-ulp__read-only")).not.toBeNull());
        expect(document.querySelector(".bd-ulp > .bd-ulp__read-only")).not.toBeNull();
    });

    it("holds the running head's place while it loads, in both layouts", async () => {
        for (const desktop of [true, false]) {
            media.desktop = desktop;
            await open(userView({ listPhase: UserListPhase.Loading }));
            const place = document.querySelector("main .bd-ulp .bd-running-head") as HTMLElement;
            expect(place.getAttribute("aria-hidden")).toBe("true");
            expect(place.querySelector(".bd-skeleton")).not.toBeNull();
            expect(place.querySelector(".bd-running-head__rule")).not.toBeNull();
            cleanup();
        }
    });

    it("says the same thing and leads back the same way, whatever the reason it is not available", async () => {
        await open(userView({ listPhase: UserListPhase.NotAvailable }));
        expect(main().getByText("This list is not available.")).toBeTruthy();
        expect(main().getAllByRole("link", { name: "Pixel Moth" })[0]?.getAttribute("href")).toBe("/u/pixel_moth");
    });
});
