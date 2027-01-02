// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The platform names a tracker writes, as IGDB's IDs. The names are in platforms.json by ID, so one more needs no code.
// The IDs are from IGDB's own platform list, read on 2026-12-30. Never add one from memory.

import table from "./platforms.json";

/** A name without case, spaces, `_`, `-`, or trade mark signs. */
export const platformKey = (name: string) => name.toLowerCase().replace(/[\s_\-\u2122\u00ae]/g, "");

const NAMES = new Map(
    Object.entries(table.names).flatMap(([id, names]) => names.map((name) => [platformKey(name), Number(id)] as const)),
);
/** A word that is both a brand and the name of its first console: that console's ID, then those of the later ones. */
const BRANDS = new Map(Object.entries(table.brands).map(([name, brand]) => [platformKey(name), brand]));
/** Makers that some trackers write in front of a console's name. */
const MAKER = /^(?:sony|microsoft|nintendo|sega)/;

const brandOf = (name: string) => BRANDS.get(platformKey(name).replace(MAKER, ""));

const byName = (name: string): number | null => {
    const key = platformKey(name);
    return NAMES.get(key) ?? NAMES.get(key.replace(MAKER, "")) ?? null;
};

/**
 * The IDs of [names], which are all the names of one column, in their order, or null for one that is unknown. A bare
 * brand, such as "Xbox", is its first console only when the column also names a later one, so it stays unknown in a
 * column that may mean any of them.
 */
export function platformIds(names: string[]): (number | null)[] {
    const named = new Set(names.map(byName));
    return names.map((name) => {
        const brand = brandOf(name);
        if (!brand) return byName(name);
        const [first = null, ...later] = brand;
        return later.some((id) => named.has(id)) ? first : null;
    });
}
