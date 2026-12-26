// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { classes } from "./classes";
import { Skeleton } from "./Skeleton";

/**
 * The shape of a card while it loads. "cover" is a game cover with its title and label, "coverTitle" one with only a
 * title, "art" a giveaway card (GamerPower's 460:215) with two title lines and a meta line, and "event" a 16:9 event card with one title
 * line and its date. Each takes the final card's height, so nothing below moves when the cards arrive.
 */
export type CardShape = "cover" | "coverTitle" | "art" | "event";

export function CardSkeleton({ shape }: { shape: CardShape }) {
    return (
        <span
            className={classes(
                "bd-card-skeleton",
                `bd-card-skeleton--${shape}`,
                shape === "event" && "bd-card-skeleton--art",
            )}
            aria-hidden="true"
        >
            <Skeleton shape={shape === "art" ? "giveaway" : shape === "event" ? "art" : "cover"} />
            <span className="bd-card-skeleton__text">
                <Skeleton className="bd-card-skeleton__title" />
                {shape !== "coverTitle" && <Skeleton className="bd-card-skeleton__meta" />}
            </span>
        </span>
    );
}
