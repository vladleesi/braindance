// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Owner 2026-12-21 ("redesing main banner on home, follow my design!"): the WebHome board's covers and counts.
import { EventStatusKey, type HomeView, LoadStatus } from "braindance";
import { describe, expect, it } from "vitest";
import { heroCoverPicks, homeHeroOf } from "../components/browse/heroModel";
import { eventCard, homeView, shelf } from "../testing/fakes";

const game = (id: number, image: string | null = `cover-${id}`) => ({ id, image });
const games = (from: number, to: number) => Array.from({ length: to - from + 1 }, (_, index) => game(from + index));

describe("The hero's covers", () => {
    it("are two from Popular, then one from Most anticipated, each game once", () => {
        const covers = heroCoverPicks(games(1, 8), [game(1), game(2), game(20), game(21)], 7);
        expect(covers.map((cover) => cover.anticipated)).toEqual([false, false, true]);
        expect(new Set(covers.map((cover) => cover.game.id)).size).toBe(3);
        expect([20, 21]).toContain(covers[2]?.game.id);
    });

    it("are the same for the same seed, and usually others for another", () => {
        const popular = games(1, 20);
        const anticipated = games(30, 50);
        expect(heroCoverPicks(popular, anticipated, 3)).toEqual(heroCoverPicks(popular, anticipated, 3));
        const picks = new Set(
            Array.from({ length: 20 }, (_, seed) =>
                heroCoverPicks(popular, anticipated, seed)
                    .map((cover) => cover.game.id)
                    .join(),
            ),
        );
        expect(picks.size).toBeGreaterThan(1);
    });

    it("leave a short row's share to the other one, and skip games without a cover", () => {
        const covers = heroCoverPicks([game(1), game(2, null)], games(20, 25), 1);
        expect(covers.map((cover) => cover.anticipated)).toEqual([false, true, true]);
        expect(covers.map((cover) => cover.game.id)).not.toContain(2);
        expect(heroCoverPicks(games(1, 5), [], 1).map((cover) => cover.anticipated)).toEqual([false, false, false]);
    });

    it("accept any seed an integer can hold", () => {
        for (const seed of [0, -1, 2147483647, -2147483648]) {
            expect(heroCoverPicks(games(1, 5), games(10, 15), seed)).toHaveLength(3);
        }
    });
});

describe("The hero", () => {
    const ready = (changes: Record<string, unknown> = {}) =>
        ({ ...homeView(LoadStatus.Ready), ...changes }) as unknown as HomeView;

    it("waits until every section it draws from has answered", () => {
        for (const section of ["popular", "anticipated", "releasingThisWeek", "giveaways", "events"]) {
            expect(homeHeroOf(ready({ [section]: shelf(LoadStatus.Loading) })), section).toBeNull();
        }
        expect(homeHeroOf(ready())).not.toBeNull();
    });

    it("takes Kotlin's totals and counts only the live events", () => {
        const events = shelf(LoadStatus.Ready, [
            eventCard(1, EventStatusKey.Live),
            eventCard(2, EventStatusKey.Live),
            eventCard(3, EventStatusKey.Upcoming),
            eventCard(4, EventStatusKey.Ended),
        ]);
        const hero = homeHeroOf(ready({ events, outThisWeek: 12, freeGiveaways: 110 }));
        expect([hero?.outThisWeek, hero?.freeGiveaways, hero?.liveEvents]).toEqual([12, 110, 2]);
    });

    it("has no live count when the events failed", () => {
        expect(homeHeroOf(ready({ events: shelf(LoadStatus.Failed) }))?.liveEvents).toBeNull();
    });
});
