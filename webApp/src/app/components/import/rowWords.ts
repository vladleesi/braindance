// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// What a row of a file says about a game, in a few words, to tell it apart and to say what comes along with it.

import type { ImportedGameView, ImportRowView } from "braindance";
import type { ImportedRow } from "../../importFile/messages";
import table from "../../importFile/platforms.json";
import { dayName } from "./askedOf";
import { fileStrings as words } from "./fileStrings";
import { importStatuses } from "./importStrings";

const platforms = new Map<number, string>();
// The first name of a number is the one to show.
for (const [name, id] of Object.entries(table.names)) if (!platforms.has(id)) platforms.set(id, name);

/** A store of a copy, or the kind of copy when no store says more. */
function copyNames(kind: string, places: string[]): string[] {
    const held = places.length > 0 ? places : [kind];
    return held.flatMap((place) => words.stores[place as keyof typeof words.stores] ?? []);
}

/** The platform, status and hours of a row, for a title that has to be told apart. */
export function rowFacts(row: ImportedRow): string[] {
    const status = row.statusFromFile ? importStatuses.find((option) => option.value === row.status)?.name : "";
    return [
        row.platformId === null ? "" : (platforms.get(row.platformId) ?? ""),
        status ?? "",
        row.hours === null ? "" : words.hoursShort(row.hours),
    ].filter(Boolean);
}

/** Whether a game in the library takes something of its rows when the player has it written over, as Kotlin sends it. */
export const canBeWrittenOver = (row: ImportRowView) => row.kind === "Owned" && row.imported?.bringsSomething === true;

/** What is saved with a game besides its status, or nothing. */
export function comesAlong(game: ImportedGameView): string {
    const parts = [
        game.rating ? words.verdictNames[game.rating as keyof typeof words.verdictNames] : "",
        game.hours == null ? "" : words.hoursShort(game.hours),
        game.platformId == null ? "" : (platforms.get(game.platformId) ?? ""),
        game.startedOn ? words.started(dayName(game.startedOn)) : "",
        game.finishedOn ? words.finished(dayName(game.finishedOn)) : "",
        game.hasNotes ? words.note : "",
        ...(game.ownedKind ? copyNames(game.ownedKind, game.ownedPlaces) : []),
        game.allAchievements ? words.allAchievements : "",
    ].filter(Boolean);
    return parts.length > 0 ? words.comesAlong(parts) : "";
}
