// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { LibraryCard } from "braindance";
import { strings } from "../../strings";
import { CoverPicture } from "../ui/CoverCard";
import { FallbackPlate } from "../ui/FallbackPlate";
import { Icon, type IconName } from "../ui/Icon";
import { Tag } from "../ui/Tag";
import { libraryStrings } from "./libraryStrings";

const words = libraryStrings;

/** What a card's second line says: its status or release, or where it stands when it is on a list. */
export function cardLabel(card: LibraryCard, onList: boolean): string | null {
    if (card.standing.name === "InCollection" && card.status) return strings.libraryNotice.status[card.status.name];
    if (card.standing.name === "OnWishlist") return onList ? words.onWishlist : null;
    if (onList && card.standing.name === "NotInLibrary") return words.notInLibrary;
    return null;
}

/** When the game comes out, or that it is to be announced, as the wishlist says it. */
export function releaseLine(card: LibraryCard): string | null {
    if (card.releaseKind.name === "ToBeAnnounced") return words.toBeAnnounced;
    return card.releaseText ?? null;
}

/** Each status's icon, as the cards, the pill and the row menus draw it. */
export const statusIcons = {
    Playing: "play",
    Completed: "check",
    Backlog: "clock",
    Paused: "pause",
    Dropped: "dropped",
    Wishlist: "heart",
} as const satisfies Record<NonNullable<LibraryCard["status"]>["name"], IconName>;

/** The icon that goes with [cardLabel]: the status's own, or a heart for the wishlist. Others have none. */
export function labelIcon(card: LibraryCard, onList: boolean): IconName | null {
    if (card.standing.name === "InCollection" && card.status) return statusIcons[card.status.name];
    if (card.standing.name === "OnWishlist" && onList) return "heart";
    return null;
}

/** The small icon in front of a status, quiet next to its words, and hidden from a screen reader, which has them. */
export function LabelMark({ card, onList }: { card: LibraryCard; onList: boolean }) {
    const name = labelIcon(card, onList);
    return name ? <Icon name={name} size={14} strokeWidth={1.8} /> : null;
}

/** A game's cover in its box, with the adult tag, and the plate where there is no cover to show. */
export function CardMedia({
    card,
    title,
    sizes,
    lazy,
    className,
}: {
    card: LibraryCard;
    title: string;
    sizes: string;
    lazy: boolean;
    className?: string;
}) {
    return (
        <span className={className ? `bd-card__media ${className}` : "bd-card__media"}>
            {card.image ? (
                <CoverPicture
                    image={card.image}
                    sizes={sizes}
                    className="bd-card__image"
                    alt={words.cover(title)}
                    plateSeed={String(card.id ?? title)}
                    loading={lazy ? "lazy" : "eager"}
                    decoding="async"
                />
            ) : (
                <FallbackPlate seed={String(card.id ?? title)} label={words.cover(title)} className="bd-card__image" />
            )}
            {card.adult && (
                <Tag tone="ink" className="bd-card__tag">
                    {words.adult}
                </Tag>
            )}
        </span>
    );
}
