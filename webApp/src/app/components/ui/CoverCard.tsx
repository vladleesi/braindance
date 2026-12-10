// SPDX-License-Identifier: MPL-2.0

import type { ImageSources } from "braindance";
import type { ReactNode } from "react";
import { Link } from "../../router/Link";
import { classes } from "./classes";

export interface CoverCardProps {
    /** The app path from Kotlin, such as a GameCard's `path`. */
    to: string;
    title: string;
    /** A line under the title, such as a label or a date, already worded by Kotlin. */
    meta?: ReactNode;
    image: ImageSources | null | undefined;
    /** Text for the image; empty when the title next to it says the same. */
    alt?: string;
    /** "cover" is a 3:4 game cover; "art" is 16:9 giveaway or event art. */
    aspect?: "cover" | "art";
    /** The browser's `sizes` for the image's width descriptors. */
    sizes: string;
    /** Images below the first row wait until they are near the screen. */
    lazy?: boolean;
    /** Small labels over the image, such as a rank or "Free". */
    badges?: ReactNode;
    /** Loads the image in CORS mode, as giveaway images from the API's image proxy need. */
    corsImage?: boolean;
    /** What the media shows when there is no image, such as an event's name over its icon. */
    placeholder?: ReactNode;
    /** Wraps the title onto two lines and keeps room for both, so cards in a row line up. */
    twoLineTitle?: boolean;
    className?: string;
}

/**
 * A card whose image is the colour: on pointer devices it lifts 3 px with the trail on hover and keyboard focus,
 * settles halfway when pressed, and never wears the trail at rest or on touch. The image keeps its space before it
 * loads, so nothing shifts.
 */
export function CoverCard({
    to,
    title,
    meta,
    image,
    alt = "",
    aspect = "cover",
    sizes,
    lazy = true,
    badges,
    corsImage = false,
    placeholder,
    twoLineTitle = false,
    className,
}: CoverCardProps) {
    return (
        <Link
            to={to}
            className={classes("bd-card", `bd-card--${aspect}`, twoLineTitle && "bd-card--two-lines", className)}
        >
            <span className="bd-card__media">
                {!image && placeholder}
                {image && (
                    <img
                        className="bd-card__image"
                        src={image.src}
                        srcSet={image.srcSet ?? undefined}
                        sizes={image.srcSet ? sizes : undefined}
                        alt={alt}
                        loading={lazy ? "lazy" : "eager"}
                        decoding="async"
                        crossOrigin={corsImage ? "anonymous" : undefined}
                    />
                )}
                {badges}
            </span>
            <span className="bd-card__text">
                <span className="bd-card__title">{title}</span>
                {meta && <span className="bd-card__meta">{meta}</span>}
            </span>
        </Link>
    );
}

/** A label over a card's image, such as a rank, "Free", or a status. */
export function CardBadge({ children, corner = "start" }: { children: ReactNode; corner?: "start" | "end" }) {
    return <span className={classes("bd-card__badge", corner === "end" && "bd-card__badge--end")}>{children}</span>;
}
