// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Owner 2026-12-21 ("redesing main banner on home, follow my design!"): Home's banner as the WebHome and WebMHome
// boards draw it.
import { act, screen, within } from "@testing-library/react";
import { EventStatusKey, LoadStatus } from "braindance";
import { describe, expect, it } from "vitest";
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

async function showHero({ outThisWeek = null, freeGiveaways = null, liveEvents = 0 }: Counts, desktop = true) {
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
            popular: shelf(LoadStatus.Ready, popular),
            anticipated: shelf(LoadStatus.Ready, anticipated),
            events,
            outThisWeek,
            freeGiveaways,
        } as never),
    );
    return screen.getByRole("region", { name: strings.home.heroLabel });
}

describe("Home hero", () => {
    it("says what Braindance is for and offers the board's three ways in", async () => {
        const hero = await showHero({});
        expect(within(hero).getByRole("heading", { level: 1, name: strings.home.title })).toBeTruthy();
        expect(within(hero).getByText(strings.home.eyebrow)).toBeTruthy();
        expect(within(hero).getByRole("link", { name: strings.home.exploreGames }).getAttribute("href")).toBe(
            "/discover",
        );
        expect(within(hero).getByRole("link", { name: strings.home.seeGiveaways }).getAttribute("href")).toBe(
            "/giveaways",
        );
        const about = within(hero).getByRole("link", { name: new RegExp(`^${strings.home.whatIsBraindance}`) });
        expect(about.getAttribute("href")).toBe("/about");
        expect(about.getAttribute("target")).toBeNull();
    });

    it("counts what is on Braindance today in two digits, each opening its page, and only live events", async () => {
        const hero = await showHero({ outThisWeek: 10, freeGiveaways: 6, liveEvents: 1 });
        expect(within(hero).getByText(strings.home.today)).toBeTruthy();
        const week = within(hero).getByRole("link", { name: `10 ${strings.home.outThisWeek}` });
        expect(week.getAttribute("href")).toBe("/releases");
        expect(week.textContent).toContain("10");
        const giveaways = within(hero).getByRole("link", { name: `6 ${strings.home.freeGiveaways(6)}` });
        expect(giveaways.textContent).toContain("06");
        expect(giveaways.getAttribute("href")).toBe("/giveaways");
        const events = within(hero).getByRole("link", { name: `1 ${strings.home.liveEvents(1)}` });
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
        expect(within(hero).getByRole("link", { name: `4 ${strings.home.outThisWeek}` })).toBeTruthy();
        expect(within(hero).queryByText("00")).toBeNull();
    });

    it("leaves out each count of zero, whichever it is", async () => {
        const hero = await showHero({ outThisWeek: 0, freeGiveaways: 0, liveEvents: 2 });
        expect(within(hero).queryByRole("link", { name: new RegExp(strings.home.outThisWeek) })).toBeNull();
        expect(within(hero).queryByRole("link", { name: new RegExp(strings.home.freeGiveaways(0)) })).toBeNull();
        expect(within(hero).getByRole("link", { name: `2 ${strings.home.liveEvents(2)}` })).toBeTruthy();
    });

    it("leaves out the today row when no count is known", async () => {
        const hero = await showHero({ liveEvents: null });
        expect(within(hero).queryByText(strings.home.today)).toBeNull();
    });

    it("leaves out the today row when every count is zero", async () => {
        const hero = await showHero({ outThisWeek: 0, freeGiveaways: 0, liveEvents: 0 });
        expect(within(hero).queryByText(strings.home.today)).toBeNull();
    });

    it("opens each cover's game, named with its shelf, and numbers them 01 to 03", async () => {
        const hero = await showHero({});
        const first = within(hero).getByRole("link", { name: `Grand Theft Auto VI, ${strings.popularRightNow}` });
        expect(first.getAttribute("href")).toBe("/games/1");
        const third = within(hero).getByRole("link", { name: `The Witcher IV, ${strings.mostAnticipated}` });
        expect(third.getAttribute("href")).toBe("/games/3");
        const places = [...hero.querySelectorAll(".bd-hero__place")].map((place) => place.textContent);
        expect(places).toEqual(["01", "02", "03"]);
        expect(hero.querySelectorAll(".bd-hero__cover-title")).toHaveLength(3);
    });

    it("on a phone, keeps the covers without their titles and still offers What is Braindance?", async () => {
        const hero = await showHero({ outThisWeek: 3 }, false);
        expect(hero.querySelectorAll(".bd-hero__cover")).toHaveLength(3);
        expect(hero.querySelectorAll(".bd-hero__cover-title")).toHaveLength(0);
        expect(within(hero).getByRole("link", { name: new RegExp(`^${strings.home.whatIsBraindance}`) })).toBeTruthy();
    });
});
