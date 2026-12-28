// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, cleanup, screen, within } from "@testing-library/react";
import { EventStatusKey, LoadStatus } from "braindance";
import { describe, expect, it } from "vitest";
// Owner 2026-12-21 ("redesing main banner on home, follow my design!"): Home's banner as the WebHome and WebMHome
// boards draw it.
import { cardStrings } from "../components/browse/formatting";
import { homeStrings } from "../components/browse/heroModel";
import { strings } from "../strings";
import { eventCard, fakeApp, game, homeView, igdbCover, shelf } from "../testing/fakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const popular = [
    game(1, "Grand Theft Auto VI", null, null, igdbCover("c1")),
    game(2, "Phantom Blade Zero", null, null, igdbCover("c2")),
];
const anticipated = [game(3, "The Witcher IV", null, null, igdbCover("c3"))];

interface Counts {
    outThisWeek?: number | null;
    freeGiveaways?: number | null;
    /** How many of the events are live, or null for a failed events section. */
    liveEvents?: number | null;
}

async function showHero(
    { outThisWeek = null, freeGiveaways = null, liveEvents = 0 }: Counts,
    desktop = true,
    popularGames = popular,
    anticipatedGames = anticipated,
) {
    media.desktop = desktop;
    const fake = fakeApp();
    await renderApp("/", fake);
    const [home] = fake.homes;
    const events =
        liveEvents === null
            ? shelf(LoadStatus.Failed)
            : shelf(LoadStatus.Ready, [
                  ...Array.from({ length: liveEvents }, (_, index) => eventCard(index + 1, EventStatusKey.Live)),
                  eventCard(99, EventStatusKey.Upcoming),
              ]);
    act(() =>
        home?.state.set({
            ...homeView(LoadStatus.Ready),
            popular: shelf(LoadStatus.Ready, popularGames),
            anticipated: shelf(LoadStatus.Ready, anticipatedGames),
            events,
            outThisWeek,
            freeGiveaways,
        } as never),
    );
    return screen.getByRole("region", { name: homeStrings.heroLabel });
}

describe("Home hero", () => {
    it("says what Braindance is for and offers the board's three ways in", async () => {
        const hero = await showHero({});
        expect(within(hero).getByRole("heading", { level: 1, name: homeStrings.title })).toBeTruthy();
        expect(within(hero).getByText(homeStrings.eyebrow)).toBeTruthy();
        expect(within(hero).getByRole("link", { name: homeStrings.exploreGames }).getAttribute("href")).toBe(
            "/discover",
        );
        expect(within(hero).getByRole("link", { name: homeStrings.seeGiveaways }).getAttribute("href")).toBe(
            "/giveaways",
        );
        const about = within(hero).getByRole("link", { name: new RegExp(`^${homeStrings.whatIsBraindance}`) });
        expect(about.getAttribute("href")).toBe("/about");
        expect(about.getAttribute("target")).toBeNull();
    });

    it("counts what is on Braindance today in two digits, each opening its page, and only live events", async () => {
        const hero = await showHero({ outThisWeek: 10, freeGiveaways: 6, liveEvents: 1 });
        expect(within(hero).getByText(homeStrings.today)).toBeTruthy();
        const week = within(hero).getByRole("link", { name: `10 ${homeStrings.outThisWeek}` });
        expect(week.getAttribute("href")).toBe("/releases");
        expect(week.textContent).toContain("10");
        const giveaways = within(hero).getByRole("link", { name: `6 ${homeStrings.freeGiveaways(6)}` });
        expect(giveaways.textContent).toContain("06");
        expect(giveaways.getAttribute("href")).toBe("/giveaways");
        const events = within(hero).getByRole("link", { name: `1 ${homeStrings.liveEvents(1)}` });
        expect(events.textContent).toContain("01");
        expect(events.getAttribute("href")).toBe("/events");
    });

    // Owner 2026-12-21 ("00 events live now - just hide this section if 0, and do the same for others").
    it("leaves out a count it does not know and a count of zero", async () => {
        const hero = await showHero({ outThisWeek: 4, freeGiveaways: null, liveEvents: 0 });
        const counts = within(hero)
            .getAllByRole("listitem")
            .filter((item) => item.closest(".bd-hero__counts"));
        expect(counts).toHaveLength(1);
        expect(within(hero).getByRole("link", { name: `4 ${homeStrings.outThisWeek}` })).toBeTruthy();
        expect(within(hero).queryByText("00")).toBeNull();
    });

    it("leaves out each count of zero, whichever it is", async () => {
        const hero = await showHero({ outThisWeek: 0, freeGiveaways: 0, liveEvents: 2 });
        expect(within(hero).queryByRole("link", { name: new RegExp(homeStrings.outThisWeek) })).toBeNull();
        expect(within(hero).queryByRole("link", { name: new RegExp(homeStrings.freeGiveaways(0)) })).toBeNull();
        expect(within(hero).getByRole("link", { name: `2 ${homeStrings.liveEvents(2)}` })).toBeTruthy();
    });

    it("leaves out the today row when no count is known", async () => {
        const hero = await showHero({ liveEvents: null });
        expect(within(hero).queryByText(homeStrings.today)).toBeNull();
    });

    it("leaves out the today row when every count is zero", async () => {
        const hero = await showHero({ outThisWeek: 0, freeGiveaways: 0, liveEvents: 0 });
        expect(within(hero).queryByText(homeStrings.today)).toBeNull();
    });

    // Owner 2026-12-24 (migration guide): "the banner numbers are each game's real place in the list named under it".
    it("opens each cover's game, named with its shelf and its real place, Popular first", async () => {
        const hero = await showHero({});
        const first = within(hero).getByRole("link", {
            name: `Grand Theft Auto VI, ${strings.popularRightNow}, ${cardStrings.rank(1)}`,
        });
        expect(first.getAttribute("href")).toBe("/games/1");
        const second = within(hero).getByRole("link", {
            name: `Phantom Blade Zero, ${strings.popularRightNow}, ${cardStrings.rank(2)}`,
        });
        expect(second.getAttribute("href")).toBe("/games/2");
        const third = within(hero).getByRole("link", {
            name: `The Witcher IV, ${strings.mostAnticipated}, ${cardStrings.rank(1)}`,
        });
        expect(third.getAttribute("href")).toBe("/games/3");
        const places = [...hero.querySelectorAll(".bd-hero__place")].map((place) => place.textContent);
        expect(places, "Most anticipated has its own first place").toEqual(["01", "02", "01"]);
        expect(hero.querySelectorAll(".bd-hero__cover-title")).toHaveLength(3);
    });

    it("shows Popular's 7th game as 07 even when an earlier game has no cover", async () => {
        const hero = await showHero(
            {},
            true,
            [1, 2, 3, 4, 5, 6, 7].map((id) =>
                game(id, `Game ${id}`, null, null, id === 3 ? (null as never) : igdbCover(`c${id}`)),
            ),
            [],
        );
        const covers = [...hero.querySelectorAll(".bd-hero__cover")];
        expect(covers).toHaveLength(3);
        for (const cover of covers) {
            const id = Number(cover.getAttribute("href")?.split("/").pop());
            expect(cover.querySelector(".bd-hero__place")?.textContent, `game ${id}`).toBe(`0${id}`);
            expect(cover.getAttribute("aria-label")).toBe(
                `Game ${id}, ${strings.popularRightNow}, ${cardStrings.rank(id)}`,
            );
            expect(id).not.toBe(3);
        }
    });

    it("writes a place of 100 or more with three digits", async () => {
        const popular = Array.from({ length: 102 }, (_, index) =>
            game(index + 1, `Game ${index + 1}`, null, null, index >= 99 ? igdbCover(`c${index}`) : (null as never)),
        );
        const hero = await showHero({}, true, popular, []);
        const places = [...hero.querySelectorAll(".bd-hero__place")].map((place) => place.textContent);
        expect([...places].sort()).toEqual(["100", "101", "102"]);
        expect(within(hero).getByRole("link", { name: new RegExp(`${cardStrings.rank(100)}$`) })).toBeTruthy();
    });

    it("leaves the covers out, and the empty block they would keep, when no game has a cover", async () => {
        for (const desktop of [true, false]) {
            const hero = await showHero({ outThisWeek: 3 }, desktop, [game(1, "A", null, null, null as never)], []);
            expect(hero.querySelector(".bd-hero__covers")).toBeNull();
            expect(hero.querySelectorAll(".bd-hero__cover")).toHaveLength(0);
            expect(within(hero).getByRole("link", { name: homeStrings.exploreGames })).toBeTruthy();
            expect(within(hero).getByRole("link", { name: `3 ${homeStrings.outThisWeek}` })).toBeTruthy();
            cleanup();
        }
    });

    it("leaves the covers out when both game sections failed", async () => {
        media.desktop = true;
        const fake = fakeApp();
        await renderApp("/", fake);
        act(() =>
            fake.homes[0]?.state.set({
                ...homeView(LoadStatus.Ready),
                popular: shelf(LoadStatus.Failed),
                anticipated: shelf(LoadStatus.Failed),
            } as never),
        );
        const hero = screen.getByRole("region", { name: homeStrings.heroLabel });
        expect(hero.querySelector(".bd-hero__covers")).toBeNull();
    });

    it("on a phone, keeps the covers without their titles and still offers What is Braindance?", async () => {
        const hero = await showHero({ outThisWeek: 3 }, false);
        expect(hero.querySelectorAll(".bd-hero__cover")).toHaveLength(3);
        expect(hero.querySelectorAll(".bd-hero__cover-title")).toHaveLength(0);
        expect(within(hero).getByRole("link", { name: new RegExp(`^${homeStrings.whatIsBraindance}`) })).toBeTruthy();
    });
});
