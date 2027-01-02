// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Which kind of copy a place of a game stands for.

import type { ImportedRow, Place } from "./messages";

export type Kind = NonNullable<ImportedRow["ownedKind"]>;

const SUBSCRIPTIONS: ReadonlySet<Place> = new Set<Place>(["ps_plus", "game_pass", "ea_play", "ubisoft_plus"]);

export const kindOf = (place: Place | "physical" | "borrowed"): Kind =>
    place === "physical" || place === "borrowed" ? place : SUBSCRIPTIONS.has(place) ? "subscription" : "digital";
