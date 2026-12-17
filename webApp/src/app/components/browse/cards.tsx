// SPDX-License-Identifier: MPL-2.0

import type { EventCard, GameCard, GiveawayCard } from "braindance";
import { Fragment, type ReactNode } from "react";
import { strings } from "../../strings";
import { CardBadge, CoverCard } from "../ui/CoverCard";
import { Icon } from "../ui/Icon";

/**
 * The browser's `sizes` for each card width, phone first. Kotlin gives covers in widths from 180 to 540 px. Below 48em
 * a cover comes from its compact list, 180 and 264 px, so a phone never downloads the 540 px size.
 */
export const cardSizes = {
    shelfCover: "(width < 48em) 140px, 168px",
    shelfCoverSmall: "(width < 48em) 118px, 144px",
    gridCover: "(width < 48em) 33vw, (width < 64em) 20vw, 180px",
    art: "(width < 48em) 100vw, 320px",
} as const;

/** The line under a game's title, as Kotlin labels it: why it is popular, its release year, or its release day. */
export function gameLabel(game: GameCard): string | null {
    const kind = game.labelKind;
    if (!kind) return null;
    switch (kind.name) {
        case "NewPlatform":
            return game.labelValue ? strings.nowOnPlatform(game.labelValue) : strings.cardLabels.NewPlatform;
        case "ReleaseYear":
            return game.labelValue ?? null;
        case "ReleasesOn":
            return (game.labelValue && strings.weekdays[game.labelValue]) || null;
        default:
            return strings.cardLabels[kind.name];
    }
}

/** A game's cover card, with its place in the list when [rank] is set. */
export function GameCover({
    game,
    rank,
    sizes,
    lazy = true,
    twoLineTitle = false,
    showLabel = true,
    fullSizeOnPhones = false,
}: {
    game: GameCard;
    rank?: number;
    sizes: string;
    lazy?: boolean;
    twoLineTitle?: boolean;
    showLabel?: boolean;
    /** Keeps phones on the cover's full sizes, for a grid that draws it larger than the shelves do. */
    fullSizeOnPhones?: boolean;
}) {
    const label = showLabel ? gameLabel(game) : null;
    return (
        <CoverCard
            to={game.path}
            title={game.title}
            meta={label}
            image={game.image}
            sizes={sizes}
            lazy={lazy}
            twoLineTitle={twoLineTitle}
            fullSizeOnPhones={fullSizeOnPhones}
            badges={
                rank === undefined ? undefined : (
                    <span className="bd-card__badge bd-card__badge--rank">
                        <span className="bd-visually-hidden">{strings.rank(rank)}</span>
                        <span aria-hidden="true">{rank}</span>
                    </span>
                )
            }
        />
    );
}

/** The platforms a giveaway is for, by name, without "Other". */
function platformNames(giveaway: GiveawayCard): string[] {
    return giveaway.platforms.map((platform) => strings.platforms[platform.name]).filter((name) => name !== "");
}

/** A giveaway's art card: "Free" and its kind over the image, then its platforms, how long it runs, and its worth. */
export function GiveawayArt({ giveaway, lazy = true }: { giveaway: GiveawayCard; lazy?: boolean }) {
    const parts: MetaPart[] = platformNames(giveaway).map((name) => ({ key: name, node: name }));
    if (giveaway.endLabel) parts.push({ key: "end", node: giveaway.endLabel });
    if (giveaway.worth) {
        parts.push({
            key: "worth",
            node: (
                <s>
                    <span className="bd-visually-hidden">{strings.worth} </span>
                    {giveaway.worth}
                </s>
            ),
        });
    }
    return (
        <CoverCard
            to={giveaway.path}
            title={giveaway.title}
            meta={parts.length > 0 ? joinParts(parts) : null}
            image={giveaway.image}
            aspect="art"
            sizes={cardSizes.art}
            lazy={lazy}
            corsImage
            twoLineTitle
            className="bd-card--giveaway"
            badges={
                <>
                    <CardBadge>{strings.free}</CardBadge>
                    {giveaway.type && <CardBadge corner="end">{giveaway.type}</CardBadge>}
                </>
            }
        />
    );
}

/** What an event card says about when the event is: a date is the start day alone, as designed, without the time. */
export function eventDate(event: EventCard): string {
    switch (event.dateKind.name) {
        case "Today":
            return strings.eventToday(event.dateValue);
        case "InDays":
            return strings.eventInDays(event.daysAway ?? 0);
        default:
            return event.startDay;
    }
}

/** An event's art card: its logo, or its name over a calendar when it has none, with its status. */
export function EventArt({ event, lazy = true }: { event: EventCard; lazy?: boolean }) {
    const status = event.status.name;
    return (
        <CoverCard
            to={event.path}
            title={event.name}
            meta={eventDate(event)}
            image={event.logo}
            aspect="art"
            sizes={cardSizes.art}
            lazy={lazy}
            className="bd-card--event"
            placeholder={
                <span className="bd-card__placeholder" aria-hidden="true">
                    <Icon name="calendar" size={26} strokeWidth={1.6} />
                    <span className="bd-card__placeholder-name">{event.name}</span>
                </span>
            }
            badges={
                <CardBadge>
                    {status === "Live" && <span className="bd-live-dot" aria-hidden="true" />}
                    {strings.eventStatus[status]}
                </CardBadge>
            }
        />
    );
}

interface MetaPart {
    key: string;
    node: ReactNode;
}

/** The parts of a card's line, with a dot between them. */
function joinParts(parts: MetaPart[]): ReactNode {
    return parts.map((part, index) => (
        <Fragment key={part.key}>
            {index > 0 && " · "}
            {part.node}
        </Fragment>
    ));
}
