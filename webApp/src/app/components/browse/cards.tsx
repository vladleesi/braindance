// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { EventCard, GameCard, GiveawayCard } from "braindance";
import { Fragment, type ReactNode } from "react";
import { CoverCard } from "../ui/CoverCard";
import { classes } from "../ui/classes";
import { Tag } from "../ui/Tag";
import { DatePlate } from "./DatePlate";
import { cardStrings, twoDigits } from "./formatting";

/**
 * The browser's `sizes` for each card width, phone first. Kotlin gives covers in widths from 180 to 540 px. Below 37.5em
 * a cover comes from its compact list, 180 and 264 px, so a phone never downloads the 540 px size.
 */
export const cardSizes = {
    shelfCover: "(width < 37.5em) 140px, 168px",
    shelfCoverSmall: "(width < 37.5em) 118px, 144px",
    weekCover: "(width < 37.5em) 132px, 160px",
    gridCover: "(width < 37.5em) 33vw, (width < 64em) 20vw, 180px",
    art: "(width < 37.5em) 100vw, 320px",
    eventShelf: "(width < 37.5em) 260px, 306px",
    eventGrid: "(width < 38em) 100vw, 400px",
} as const;

/** The line under a game's title, as Kotlin labels it: why it is popular, or its release year. */
export function gameLabel(game: GameCard): string | null {
    const kind = game.labelKind;
    if (!kind) return null;
    switch (kind.name) {
        case "NewPlatform":
            return game.labelValue ? cardStrings.nowOnPlatform(game.labelValue) : cardStrings.labels.NewPlatform;
        case "ReleaseYear":
            return game.labelValue ?? null;
        default:
            return cardStrings.labels[kind.name];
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
            tags={
                rank === undefined ? undefined : (
                    <Tag tone="yellow" rank className="bd-card__tag">
                        <span className="bd-visually-hidden">{cardStrings.rank(rank)}</span>
                        <span aria-hidden="true">{twoDigits(rank)}</span>
                    </Tag>
                )
            }
        />
    );
}

/** The platforms a giveaway is for, by name, without "Other". */
function platformNames(giveaway: GiveawayCard): string[] {
    return giveaway.platforms.map((platform) => cardStrings.platforms[platform.name]).filter((name) => name !== "");
}

/**
 * A giveaway's art card: "Ends tomorrow" in yellow when it does, and its kind as an ink tag over the image, then its
 * platforms, how long it runs, and its worth. The kind takes the left edge when it is the only tag.
 */
export function GiveawayArt({ giveaway, lazy = true }: { giveaway: GiveawayCard; lazy?: boolean }) {
    const parts: MetaPart[] = platformNames(giveaway).map((name) => ({ key: name, node: name }));
    if (giveaway.endLabel) parts.push({ key: "end", node: giveaway.endLabel });
    if (giveaway.worth) {
        parts.push({
            key: "worth",
            node: (
                <s>
                    <span className="bd-visually-hidden">{cardStrings.worth} </span>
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
            tags={
                <>
                    {giveaway.endsTomorrow && (
                        <Tag tone="yellow" className="bd-card__tag">
                            {cardStrings.endsTomorrow}
                        </Tag>
                    )}
                    {giveaway.type && (
                        <Tag
                            tone="ink"
                            className={classes("bd-card__tag", giveaway.endsTomorrow && "bd-card__tag--end")}
                        >
                            {giveaway.type}
                        </Tag>
                    )}
                </>
            }
        />
    );
}

/** What an event card says about when the event is: a date is the start day alone, as designed, without the time. */
export function eventDate(event: EventCard): string {
    switch (event.dateKind.name) {
        case "Today":
            return cardStrings.eventToday(event.dateValue);
        case "InDays":
            return cardStrings.eventInDays(event.daysAway ?? 0);
        default:
            return event.startDay;
    }
}

/**
 * An event's art card: its logo, or the date plate when it has none, with its status as a tag. "Live now" is yellow and
 * "Ended" is ink. An event still to come has no tag, since its line under the title says when.
 */
export function EventArt({
    event,
    sizes = cardSizes.eventShelf,
    lazy = true,
}: {
    event: EventCard;
    sizes?: string;
    lazy?: boolean;
}) {
    const status = event.status.name;
    return (
        <CoverCard
            to={event.path}
            title={event.name}
            meta={eventDate(event)}
            image={event.logo}
            empty={event.startDateIso ? <DatePlate iso={event.startDateIso} /> : undefined}
            aspect="art"
            sizes={sizes}
            lazy={lazy}
            className="bd-card--event"
            tags={
                status === "Upcoming" ? undefined : (
                    <Tag tone={status === "Live" ? "yellow" : "ink"} className="bd-card__tag">
                        {cardStrings.eventStatus[status]}
                    </Tag>
                )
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
