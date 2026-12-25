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

describe("The hero's ranks", () => {
    const seeds = Array.from({ length: 40 }, (_, seed) => seed);
    const rankOf = (covers: ReturnType<typeof heroCoverPicks>) => covers.map((cover) => cover.rank);

    // Owner 2026-12-21: "the banner numbers are each game's real place in the list named under its cover".
    it("are each game's place in the whole list it comes from, whichever games the picks skip", () => {
        const popular = games(1, 30);
        const anticipated = games(101, 130);
        for (const seed of seeds) {
            for (const cover of heroCoverPicks(popular, anticipated, seed)) {
                const list = cover.anticipated ? anticipated : popular;
                expect(cover.rank, `seed ${seed}, game ${cover.game.id}`).toBe(list.indexOf(cover.game) + 1);
            }
        }
    });

    it("count a game without a cover, so Popular's 7th game is 7 even when an earlier one has no picture", () => {
        const popular = [1, 2, 3, 4, 5, 6, 7].map((id) => game(id, id === 3 ? null : `cover-${id}`));
        const only7 = heroCoverPicks(popular.slice(6), [], 1);
        expect(rankOf(only7), "alone it would be the 1st").toEqual([1]);
        for (const seed of seeds) {
            const covers = heroCoverPicks(popular, [], seed);
            for (const cover of covers) expect(cover.rank).toBe(cover.game.id);
            expect(covers.map((cover) => cover.game.id)).not.toContain(3);
        }
        const withHole = heroCoverPicks([game(1, null), game(2, null), game(3, "c3")], [], 5);
        expect(rankOf(withHole)).toEqual([3]);
    });

    it("show Popular first and each list in rank order, whichever seed picks", () => {
        for (const seed of seeds) {
            const covers = heroCoverPicks(games(1, 40), games(101, 140), seed);
            expect(covers.map((cover) => cover.anticipated)).toEqual([false, false, true]);
            expect(covers[0]?.rank).toBeLessThan(covers[1]?.rank ?? 0);
        }
        for (const seed of seeds) {
            const covers = heroCoverPicks(games(1, 40), [], seed);
            expect(rankOf(covers), `popular alone, seed ${seed}`).toEqual([...rankOf(covers)].sort((a, b) => a - b));
            const lone = heroCoverPicks([game(1)], games(101, 140), seed);
            expect(lone.map((cover) => cover.anticipated)).toEqual([false, true, true]);
            expect(lone[1]?.rank).toBeLessThan(lone[2]?.rank ?? 0);
        }
    });

    it("show a game that sits in both lists once, with the place it has in the list its cover names", () => {
        const popular = [game(5), game(6), game(7), game(8)];
        const anticipated = [game(9), game(8), game(5), game(10)];
        const places = new Set<string>();
        for (const seed of seeds) {
            const covers = heroCoverPicks(popular, anticipated, seed);
            const ids = covers.map((cover) => cover.game.id);
            expect(new Set(ids).size, `seed ${seed}`).toBe(ids.length);
            for (const cover of covers) {
                const list = cover.anticipated ? anticipated : popular;
                expect(cover.rank, `game ${cover.game.id}, seed ${seed}`).toBe(
                    list.findIndex((item) => item.id === cover.game.id) + 1,
                );
                if (cover.game.id === 5) places.add(`${cover.anticipated}:${cover.rank}`);
            }
        }
        expect([...places].sort(), "game 5 shows under either list across seeds").toEqual(["false:1", "true:3"]);
    });

    it("give a game that a list repeats the place of its first appearance", () => {
        const repeated = [game(1, null), game(2), game(2), game(3), game(4)];
        for (const seed of seeds) {
            for (const cover of heroCoverPicks(repeated, [], seed)) {
                expect(cover.rank, `game ${cover.game.id}`).toBe(
                    repeated.findIndex((item) => item.id === cover.game.id) + 1,
                );
            }
        }
    });

    it("never repeat a rank within a list, and never hand out a place the list does not have", () => {
        const popular = games(1, 12);
        for (const seed of seeds) {
            const covers = heroCoverPicks(popular, games(101, 106), seed);
            for (const cover of covers) {
                expect(cover.rank).toBeGreaterThanOrEqual(1);
                expect(cover.rank).toBeLessThanOrEqual(cover.anticipated ? 6 : 12);
            }
            const popularRanks = covers.filter((cover) => !cover.anticipated).map((cover) => cover.rank);
            expect(new Set(popularRanks).size).toBe(popularRanks.length);
        }
    });

    it("go to a hundred and beyond as they are, in the model", () => {
        const long = games(1, 120);
        for (const seed of seeds) {
            for (const cover of heroCoverPicks(long, [], seed)) expect(cover.rank).toBe(cover.game.id);
        }
        expect(Math.max(...seeds.flatMap((seed) => rankOf(heroCoverPicks(long, [], seed))))).toBeGreaterThan(99);
    });

    it("are empty with no covers at all, whether the lists are empty or none of their games has a picture", () => {
        expect(heroCoverPicks([], [], 1)).toEqual([]);
        expect(heroCoverPicks([game(1, null), game(2, null)], [game(3, null)], 1)).toEqual([]);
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

    it("takes the ranks from the lists as they stand, a failed Popular leaving Most anticipated's places alone", () => {
        const anticipated = shelf(LoadStatus.Ready, [game(1), game(2), game(3, null), game(4)] as never);
        const hero = homeHeroOf(ready({ popular: shelf(LoadStatus.Failed), anticipated }));
        expect(hero?.covers.map((cover) => [cover.game.id, cover.rank, cover.anticipated])).toEqual([
            [1, 1, true],
            [2, 2, true],
            [4, 4, true],
        ]);
    });

    it("has no covers, and still has its counts, when both game lists failed or are empty", () => {
        const failed = homeHeroOf(ready({ popular: shelf(LoadStatus.Failed), anticipated: shelf(LoadStatus.Failed) }));
        expect(failed?.covers).toEqual([]);
        const empty = homeHeroOf(ready({ outThisWeek: 4 }));
        expect(empty?.covers).toEqual([]);
        expect(empty?.outThisWeek).toBe(4);
    });

    it("has no live count when the events failed", () => {
        expect(homeHeroOf(ready({ events: shelf(LoadStatus.Failed) }))?.liveEvents).toBeNull();
    });
});
