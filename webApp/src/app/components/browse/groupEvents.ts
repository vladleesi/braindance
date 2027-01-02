// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { EventCard } from "braindance";
import {
    eventsLiveAndUpcoming,
    eventsLoading,
    eventsNoneLiveOrUpcoming,
    eventsPast,
} from "../../generated/resourceStrings";

/** The words of the Events page. */
export const eventsStrings = {
    liveAndUpcoming: eventsLiveAndUpcoming,
    past: eventsPast,
    countUnit: (count: number) => (count === 1 ? "event" : "events"),
    noLiveOrUpcoming: eventsNoneLiveOrUpcoming,
    loading: eventsLoading,
};

/**
 * Splits the events, in the API's order, into those live or still to come and those that ended, as the
 * apps' Events page does. Kotlin gives each event's status, which follows the clock.
 */
export function groupEvents(events: readonly EventCard[]): { current: EventCard[]; past: EventCard[] } {
    const current: EventCard[] = [];
    const past: EventCard[] = [];
    for (const event of events) (event.status.name === "Ended" ? past : current).push(event);
    return { current, past };
}
