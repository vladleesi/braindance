// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { EventCard, GameCard, HomeView } from "braindance";

const HERO_COVERS = 3;
const POPULAR_COVERS = 2;

/** A game of Popular or Most anticipated, with the cover it would show. */
export interface CoverGame {
    readonly id: number;
    readonly image?: unknown;
}

/** One of the hero's covers, and whether it comes from Most anticipated rather than Popular. */
export interface HeroCover<G extends CoverGame = GameCard> {
    readonly game: G;
    readonly anticipated: boolean;
}

/** The hero once its sections have answered: three covers, and the counts of "On Braindance today", null if unknown. */
export interface HomeHeroModel {
    readonly covers: HeroCover[];
    readonly outThisWeek: number | null;
    readonly freeGiveaways: number | null;
    readonly liveEvents: number | null;
}

/** A pseudo-random sequence from [seed], the same for the same seed (mulberry32). */
function sequence(seed: number): () => number {
    let state = seed >>> 0;
    return () => {
        state = (state + 0x6d2b79f5) >>> 0;
        let mixed = state;
        mixed = Math.imul(mixed ^ (mixed >>> 15), mixed | 1);
        mixed ^= mixed + Math.imul(mixed ^ (mixed >>> 7), mixed | 61);
        return ((mixed ^ (mixed >>> 14)) >>> 0) / 4294967296;
    };
}

function shuffled<G>(games: ReadonlyArray<G>, next: () => number): G[] {
    const order = [...games];
    for (let index = order.length - 1; index > 0; index -= 1) {
        const other = Math.floor(next() * (index + 1));
        [order[index], order[other]] = [order[other] as G, order[index] as G];
    }
    return order;
}

/**
 * The hero's covers as the WebHome board has them: two from Popular, then one from Most anticipated, each game once
 * and only games with a cover. [seed] shuffles each row, so the covers hold still while the page lives and another
 * visit shows others. A row too short for its share leaves the rest to the other one.
 */
export function heroCoverPicks<G extends CoverGame>(
    popular: ReadonlyArray<G>,
    anticipated: ReadonlyArray<G>,
    seed: number,
): HeroCover<G>[] {
    const next = sequence(seed);
    const withCover = (games: ReadonlyArray<G>) =>
        games.filter((game) => game.image !== null && game.image !== undefined);
    const popularOrder = shuffled(withCover(popular), next);
    const anticipatedOrder = shuffled(withCover(anticipated), next);
    const picked: HeroCover<G>[] = [];
    const take = (games: G[], fromAnticipated: boolean, count: number) => {
        for (const game of games) {
            if (picked.length >= count) return;
            if (!picked.some((cover) => cover.game.id === game.id)) picked.push({ game, anticipated: fromAnticipated });
        }
    };
    take(popularOrder, false, POPULAR_COVERS);
    take(anticipatedOrder, true, HERO_COVERS);
    take(popularOrder, false, HERO_COVERS);
    return picked;
}

const liveCount = (events: ReadonlyArray<EventCard>) => events.filter((event) => event.status.name === "Live").length;

/**
 * The hero once Popular, Most anticipated, the week, the giveaways and the events have all answered, or null before.
 * Kotlin gives the week's and the giveaways' totals, which the shelves cap. The events shelf holds every event, so the
 * live ones are counted here. A section that failed leaves its count null.
 */
export function homeHeroOf(view: HomeView): HomeHeroModel | null {
    const sections = [view.popular, view.anticipated, view.releasingThisWeek, view.giveaways, view.events];
    if (sections.some((shelf) => shelf.status.name === "Loading")) return null;
    const answered = (status: { name: string }) => status.name !== "Failed";
    return {
        covers: heroCoverPicks(view.popular.items, view.anticipated.items, view.coverSeed),
        outThisWeek: view.outThisWeek ?? null,
        freeGiveaways: view.freeGiveaways ?? null,
        liveEvents: answered(view.events.status) ? liveCount(view.events.items) : null,
    };
}
