// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { EventCard, GameCard, HomeView } from "braindance";
import {
    desktopHeroAction,
    desktopHeroDescription,
    desktopHeroTitle,
    homeHeroEyebrow,
    homeScreenPopularLatestGiveaways,
} from "../../generated/resourceStrings";

/** The words of Home's banner and page. */
export const homeStrings = {
    heroLabel: "Welcome",
    eyebrow: homeHeroEyebrow,
    title: desktopHeroTitle,
    // The headline as the poster breaks it by hand. A test keeps the lines equal to the title the apps share.
    titleLines: ["Discover", "your next", "obsession."],
    lead: desktopHeroDescription,
    exploreGames: desktopHeroAction,
    seeGiveaways: "See giveaways",
    whatIsBraindance: "What is Braindance?",
    today: "On Braindance today",
    outThisWeek: "out this week",
    freeGiveaways: (count: number) => (count === 1 ? "free giveaway" : "free giveaways"),
    liveEvents: (count: number) => (count === 1 ? "event live now" : "events live now"),
    latestGiveaways: homeScreenPopularLatestGiveaways,
    onTheWay: "On the way",
    loading: "Loading Home",
};

const HERO_COVERS = 3;
const POPULAR_COVERS = 2;

/** A game of Popular or Most anticipated, with the cover it would show. */
export interface CoverGame {
    readonly id: number;
    readonly image?: unknown;
}

/**
 * One of the hero's covers, whether it comes from Most anticipated rather than Popular, and its 1-based place in that
 * whole list, counted before games without a cover were left out.
 */
export interface HeroCover<G extends CoverGame = GameCard> {
    readonly game: G;
    readonly anticipated: boolean;
    readonly rank: number;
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

/** A game with its 1-based place in the list it was read from. */
interface Ranked<G> {
    readonly game: G;
    readonly rank: number;
}

/**
 * The places of a list's games, counted over the whole list so a game without a cover still takes its number. A game
 * a list repeats keeps the place of its first appearance.
 */
function ranked<G extends CoverGame>(games: ReadonlyArray<G>): Ranked<G>[] {
    const seen = new Set<number>();
    return games.flatMap((game, index) => {
        if (seen.has(game.id)) return [];
        seen.add(game.id);
        return [{ game, rank: index + 1 }];
    });
}

/**
 * The hero's covers as the WebHome board has them: two from Popular, then one from Most anticipated, each game once
 * and only games with a cover. [seed] shuffles each row before it picks, so the covers hold still while the page lives
 * and another visit shows others. A row too short for its share leaves the rest to the other one. The picks then show
 * Popular first and each list in rank order, and each carries its real place in its list.
 */
export function heroCoverPicks<G extends CoverGame>(
    popular: ReadonlyArray<G>,
    anticipated: ReadonlyArray<G>,
    seed: number,
): HeroCover<G>[] {
    const next = sequence(seed);
    const withCover = (games: Ranked<G>[]) =>
        games.filter(({ game }) => game.image !== null && game.image !== undefined);
    const popularOrder = shuffled(withCover(ranked(popular)), next);
    const anticipatedOrder = shuffled(withCover(ranked(anticipated)), next);
    const picked: HeroCover<G>[] = [];
    const take = (games: Ranked<G>[], fromAnticipated: boolean, count: number) => {
        for (const { game, rank } of games) {
            if (picked.length >= count) return;
            if (!picked.some((cover) => cover.game.id === game.id)) {
                picked.push({ game, anticipated: fromAnticipated, rank });
            }
        }
    };
    take(popularOrder, false, POPULAR_COVERS);
    take(anticipatedOrder, true, HERO_COVERS);
    take(popularOrder, false, HERO_COVERS);
    return picked.sort((a, b) => Number(a.anticipated) - Number(b.anticipated) || a.rank - b.rank);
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
