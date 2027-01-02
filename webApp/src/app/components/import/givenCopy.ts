// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The platform and store a player may give all picked games, or all titles of a list, at once: what the page offers,
// how it says what was given, and what the rows that are sent take.

import { kindOf } from "../../importFile/copyKind";
import type { ImportedRow, StoreChoice } from "../../importFile/messages";
import { platformIds } from "../../importFile/platforms";
import { fileStrings } from "./fileStrings";

/** What the player gave, with null for each of the two that was not. */
export interface GivenCopy {
    platformId: number | null;
    store: Exclude<StoreChoice, "none"> | null;
}

export const nothingGiven: GivenCopy = { platformId: null, store: null };

/** Each platform the reader knows once, by the name of it to show. */
const SHOWN = [
    "PC (Microsoft Windows)",
    "Mac",
    "Linux",
    "DOS",
    "Web browser",
    "iOS",
    "Android",
    "Arcade",
    "PlayStation 1",
    "PlayStation 2",
    "PlayStation 3",
    "PlayStation 4",
    "PlayStation 5",
    "PlayStation Portable",
    "PlayStation Vita",
    "Xbox (original)",
    "Xbox 360",
    "Xbox One",
    "Xbox Series X|S",
    "Nintendo Entertainment System",
    "Family Computer",
    "Super Nintendo Entertainment System",
    "Super Famicom",
    "Nintendo 64",
    "Nintendo GameCube",
    "Wii",
    "Wii U",
    "Nintendo Switch",
    "Nintendo Switch 2",
    "Game Boy",
    "Game Boy Color",
    "Game Boy Advance",
    "Virtual Boy",
    "Nintendo DS",
    "Nintendo DSi",
    "Nintendo 3DS",
    "New Nintendo 3DS",
    "SG-1000",
    "Sega Master System",
    "Sega Mega Drive/Genesis",
    "Sega CD",
    "Sega 32X",
    "Sega Saturn",
    "Dreamcast",
    "Sega Game Gear",
    "PlayStation VR",
    "PlayStation VR2",
    "SteamVR",
    "Windows Mixed Reality",
    "Oculus Rift",
    "Oculus Go",
    "Gear VR",
    "Oculus Quest",
    "Oculus Quest 2",
    "Meta Quest 3",
] as const;

// A maker in front of a console's name needs no entry of its own in the table, so the ID is asked for as a file's is.
export const platformChoices = SHOWN.map((name) => ({ id: platformIds([name])[0] as number, name }));

/** Every store a copy can be from, in the order of the list. */
export const storeChoices = Object.entries(fileStrings.stores).filter(([store]) => store !== "none") as [
    NonNullable<GivenCopy["store"]>,
    string,
][];

/** The kind of copy and the places that a store stands for. */
export function ownedCopyOf(store: GivenCopy["store"]): Pick<ImportedRow, "ownedKind" | "ownedPlaces"> {
    if (store === null) return { ownedKind: null, ownedPlaces: [] };
    const places = store === "physical" || store === "borrowed" ? [] : [store];
    return { ownedKind: kindOf(store), ownedPlaces: places };
}

/** What was given in a few words, such as "PlayStation 5, PS Store", or nothing. */
export function copyWords({ platformId, store }: GivenCopy): string {
    const platform = platformChoices.find((choice) => choice.id === platformId)?.name;
    return [platform, store && fileStrings.stores[store]].filter(Boolean).join(", ");
}

/** The rows of a list, which say nothing of a platform or a copy themselves, with what the player gave all of them. */
export function withCopy(rows: ImportedRow[], copy: GivenCopy): ImportedRow[] {
    return rows.map((row) => ({ ...row, platformId: copy.platformId, ...ownedCopyOf(copy.store) }));
}
