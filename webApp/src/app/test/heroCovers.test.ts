// SPDX-License-Identifier: MPL-2.0

import { describe, expect, it } from "vitest";
import { heroCoverPicks } from "../components/browse/heroCovers";

const game = (id: number) => ({ id, image: `cover-${id}` });
const games = (...ids: number[]) => ids.map(game);

/** Home's hero covers come from both game rows at random, hold still for one visit, and wait for both rows. */
describe("The hero's covers", () => {
    it("are three distinct games from both rows", () => {
        const popular = games(1, 2, 3, 4, 5);
        const anticipated = games(6, 7, 8, 3);
        const drawn = Array.from({ length: 200 }, (_, seed) => heroCoverPicks(popular, anticipated, seed));
        for (const picks of drawn) {
            expect(picks).toHaveLength(3);
            expect(new Set(picks).size, "a game in both rows shows once").toBe(3);
        }
        const shown = new Set(drawn.flat());
        expect(shown, "every game of both rows can be picked").toEqual(
            new Set([...popular, ...anticipated].map((it) => it.image)),
        );
    });

    it("are the same for the same seed, and usually others for another", () => {
        const popular = games(1, 2, 3, 4, 5, 6, 7, 8);
        const anticipated = games(9, 10, 11, 12, 13, 14);
        expect(heroCoverPicks(popular, anticipated, 42)).toEqual(heroCoverPicks(popular, anticipated, 42));
        const seen = new Set(
            Array.from({ length: 20 }, (_, seed) => heroCoverPicks(popular, anticipated, seed).join()),
        );
        expect(seen.size, "different visits do not all show the same covers").toBeGreaterThan(1);
    });

    it("come from the other row when one failed or is empty", () => {
        expect(heroCoverPicks(games(1, 2), [], 7)).toHaveLength(2);
        expect(heroCoverPicks([], games(5, 6, 7, 8), 7)).toHaveLength(3);
        expect(heroCoverPicks([], [], 7)).toHaveLength(0);
    });

    it("leave out a game that has no cover", () => {
        const picks = heroCoverPicks([{ id: 1, image: null }, game(2)], [{ id: 3, image: null }], 1);
        expect(picks).toEqual(["cover-2"]);
    });

    it("accept any seed an integer can hold", () => {
        for (const seed of [0, -1, 2 ** 31 - 1, -(2 ** 31)]) {
            expect(heroCoverPicks(games(1, 2, 3, 4), games(5, 6), seed)).toHaveLength(3);
        }
    });
});
