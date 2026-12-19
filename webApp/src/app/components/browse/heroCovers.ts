// SPDX-License-Identifier: MPL-2.0

const HERO_COVERS = 3;

/** A game of Popular or Most anticipated, with the cover it would show. */
export interface CoverGame<I> {
    readonly id: number;
    readonly image?: I | null | undefined;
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

/**
 * Three covers from [popular] and [anticipated] together, each game once, in an order [seed] decides. The same seed
 * picks the same covers from the same games, so the collage holds still while other sections load, and a new seed on
 * the next visit picks others.
 */
export function heroCoverPicks<I>(
    popular: ReadonlyArray<CoverGame<I>>,
    anticipated: ReadonlyArray<CoverGame<I>>,
    seed: number,
): I[] {
    const seen = new Set<number>();
    const games = [...popular, ...anticipated].filter((game) => {
        if (game.image === null || game.image === undefined || seen.has(game.id)) return false;
        seen.add(game.id);
        return true;
    });
    const next = sequence(seed);
    for (let index = games.length - 1; index > 0; index -= 1) {
        const other = Math.floor(next() * (index + 1));
        [games[index], games[other]] = [games[other] as CoverGame<I>, games[index] as CoverGame<I>];
    }
    return games.slice(0, HERO_COVERS).flatMap((game) => (game.image == null ? [] : [game.image]));
}
