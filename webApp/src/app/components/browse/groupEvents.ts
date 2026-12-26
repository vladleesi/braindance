// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { EventCard } from "braindance";

/**
 * Splits the events, in the API's order, into those live or still to come and those that ended. Only the web page lists
 * them in two groups, so the grouping is here and Kotlin gives each event's status, which follows the clock.
 */
export function groupEvents(events: readonly EventCard[]): { current: EventCard[]; past: EventCard[] } {
    const current: EventCard[] = [];
    const past: EventCard[] = [];
    for (const event of events) (event.status.name === "Ended" ? past : current).push(event);
    return { current, past };
}
