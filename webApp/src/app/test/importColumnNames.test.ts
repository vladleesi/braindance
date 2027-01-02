// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// What a column is taken for by its name, and which unit of a playtime the name gives. This table is the rule: a change
// to how names are read keeps every line of it.

import { describe, expect, it } from "vitest";
import { columnUse, type Unit, unitOfName } from "../importFile/knownWords";
import type { Use } from "../importFile/messages";

/** The name, what the column is taken for by itself, and the unit of a playtime the name gives. */
const NAMES: [string, Use | null, Unit | null][] = [
    ["Title", "title", null],
    ["Game Name", "title", null],
    ["IGDB ID", "gameId", null],
    ["Platform", "platform", null],
    ["Play Status", "status", null],
    ["My Score", "rating", null],
    ["Date Started", "startedOn", null],
    ["Completed On", "finishedOn", null],
    ["Review", "notes", null],
    ["Owned On", "store", null],
    ["playtime", "hours", null],
    ["Time Played", "hours", null],
    ["Hours", "hours", "hours"],
    ["Total Hours", "hours", "hours"],
    ["hoursplayed", "hours", "hours"],
    ["playtimehours", "hours", "hours"],
    ["Playtime (h)", "hours", "hours"],
    ["Time (hrs)", null, "hours"],
    ["Minutes", "hours", "minutes"],
    ["minutesplayed", "hours", "minutes"],
    ["MINUTESPLAYED", "hours", "minutes"],
    ["MinutesPlayed", "hours", "minutes"],
    ["minutes_played", "hours", "minutes"],
    ["playtimeminutes", "hours", "minutes"],
    ["Playtime (min)", "hours", "minutes"],
    ["playtime mins", "hours", "minutes"],
    ["PLAYTIME_MIN", "hours", "minutes"],
    ["playtime (m)", "hours", "minutes"],
    ["Seconds played", "hours", "seconds"],
    ["secondsplayed", "hours", "seconds"],
    ["Time played (secs)", "hours", "seconds"],
    ["Playtime [s]", "hours", "seconds"],
    // A short word alone says too little to be taken, and still gives the unit once the player picks the column.
    ["Min", null, "minutes"],
    ["Sec", null, "seconds"],
    ["Second", null, "seconds"],
    ["Second playthrough hours", null, "hours"],
    ["Hours (minimum)", null, "hours"],
    // Words for two units give none, so such a column is not taken and no unit is guessed for it.
    ["Min hours", null, null],
    ["Hours (min)", null, null],
    // A column of both is taken for the cells that say their unit.
    ["Hours:Minutes", "hours", null],
    ["Hours & minutes", "hours", null],
    ["Playtime (hours/minutes)", "hours", null],
    // "(s)" at the end of a word is its plural, not a second or a word of its own.
    ["Minute(s)", "hours", "minutes"],
    ["Max players", null, null],
    ["Admin", null, null],
    ["Section", null, null],
    ["Playtime m", null, null],
    ["Achievements", null, null],
    // Spanish.
    ["Título", "title", null],
    ["Nombre", "title", null],
    ["Juego", "title", null],
    ["Plataforma", "platform", null],
    ["Estado", "status", null],
    ["Puntuación", "rating", null],
    ["Notas", "notes", null],
    ["Tienda", "store", null],
    ["Horas", "hours", "hours"],
    ["Horas jugadas", "hours", "hours"],
    ["Horas de juego", "hours", "hours"],
    ["Minutos", "hours", "minutes"],
    ["Minutos jugados", "hours", "minutes"],
    ["minutosjugados", "hours", "minutes"],
    ["Tiempo jugado (min)", "hours", "minutes"],
    ["Tiempo (min)", null, "minutes"],
    ["Hour(s)", "hours", "hours"],
    ["Platform(s)", "platform", null],
    ["Segundos jugados", "hours", "seconds"],
];

describe("column names", () => {
    it.each(NAMES)("%s", (name, use, unit) => {
        expect([columnUse(name), unitOfName(name)]).toEqual([use, unit]);
    });
});
