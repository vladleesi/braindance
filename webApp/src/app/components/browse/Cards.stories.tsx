// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { EventCard, GameCard, GiveawayCard } from "braindance";
import { EventDateKind, EventStatusKey, PlatformKey } from "braindance";
import preview from "#storybook/preview";
import { EventArt, GameCover, GiveawayArt } from "./cards";

const game = { id: 1, title: "Hades II", path: "/games/1", image: null, labelKind: null } as unknown as GameCard;

const giveaway = (fields: Partial<Record<keyof GiveawayCard, unknown>>) =>
    ({
        id: 1,
        title: "Dead Island 2",
        path: "/giveaway/1",
        image: null,
        worth: "$9.99",
        endLabel: "1 day",
        endsTomorrow: false,
        platforms: [PlatformKey.PC],
        type: "Game",
        ...fields,
    }) as unknown as GiveawayCard;

const event = (fields: Partial<Record<keyof EventCard, unknown>>) =>
    ({
        id: 1,
        name: "Winter Showcase",
        path: "/events/1",
        logo: null,
        status: EventStatusKey.Upcoming,
        dateKind: EventDateKind.InDays,
        dateValue: "",
        daysAway: 2,
        startDay: "Dec 13, 2026",
        startDateIso: "2026-12-13",
        ...fields,
    }) as unknown as EventCard;

const meta = preview.meta({
    title: "Home/Card tags",
});

/** A place in a list is a yellow tag with two digits, hanging over the cover's left edge. */
export const Rank = meta.story({
    render: () => (
        <div className="sb-cards">
            <GameCover game={game} rank={1} sizes="168px" />
        </div>
    ),
});

/** A giveaway ending tomorrow is yellow at the left, and its kind is an ink tag at the right. */
export const GiveawayEndsTomorrow = meta.story({
    render: () => (
        <div className="sb-cards sb-cards--art">
            <GiveawayArt giveaway={giveaway({ endsTomorrow: true })} />
        </div>
    ),
});

/** Otherwise the kind is alone, at the left. There is no "Free" tag: the price line says it. */
export const GiveawayKindOnly = meta.story({
    render: () => (
        <div className="sb-cards sb-cards--art">
            <GiveawayArt giveaway={giveaway({ endLabel: "5 days" })} />
        </div>
    ),
});

/** An event with no art shows its day on the date plate. Live is yellow, Ended is ink, and one to come has no tag. */
export const EventDatePlates = meta.story({
    render: () => (
        <div className="sb-cards sb-cards--art">
            <EventArt event={event({ status: EventStatusKey.Live })} />
            <EventArt event={event({})} />
            <EventArt event={event({ status: EventStatusKey.Ended, startDateIso: "2027-01-04" })} />
        </div>
    ),
});
