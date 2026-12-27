// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Grouping the events by status was Kotlin's (`EventsScreen`), ported with the same cases.
import { EventStatusKey } from "braindance";
import { describe, expect, it } from "vitest";
import { groupEvents } from "../components/browse/groupEvents";
import { eventCard } from "../testing/fakes";

const ids = (events: { id: number }[]) => events.map((event) => event.id);

describe("Grouping events", () => {
    it("puts live and upcoming events first and ended ones after, each in the API's order", () => {
        const events = [
            eventCard(1, EventStatusKey.Ended),
            eventCard(2, EventStatusKey.Upcoming),
            eventCard(3, EventStatusKey.Live),
            eventCard(4, EventStatusKey.Ended),
            eventCard(5, EventStatusKey.Upcoming),
        ];

        const { current, past } = groupEvents(events);

        expect(ids(current)).toEqual([2, 3, 5]);
        expect(ids(past)).toEqual([1, 4]);
    });

    it("leaves a group empty when nothing belongs to it, and does not change the list it is given", () => {
        const onlyEnded = [eventCard(1, EventStatusKey.Ended)];
        const copy = [...onlyEnded];

        expect(groupEvents(onlyEnded).current).toEqual([]);
        expect(ids(groupEvents([eventCard(2, EventStatusKey.Live)]).past)).toEqual([]);
        expect(groupEvents([])).toEqual({ current: [], past: [] });
        expect(onlyEnded).toEqual(copy);
    });
});
