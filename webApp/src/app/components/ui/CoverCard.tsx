// SPDX-License-Identifier: MPL-2.0

import type { ImageSources } from "braindance";
import type { ImgHTMLAttributes, ReactNode } from "react";
import { Link } from "../../router/Link";
import { classes } from "./classes";
import { compactImageSrcSet, imageSrc, imageSrcSet } from "./images";

/** Below this width the layout is the compact one, where the browser takes a cover from the compact list. */
const COMPACT_LAYOUT = "(width < 48em)";

export interface CoverPictureProps
    extends Omit<ImgHTMLAttributes<HTMLImageElement>, "src" | "srcSet" | "sizes" | "children" | "alt"> {
    image: ImageSources;
    /** Text for the image. Empty for a decorative one. */
    alt: string;
    /** The browser's `sizes` for the image's width descriptors. */
    sizes: string;
    /**
     * Keeps the full list on phones, for a cover drawn so large there that the smaller sizes would show as soft. The
     * rest of the app lets a phone's cover fall to about 2x density.
     */
    fullSizeOnPhones?: boolean;
}

/**
 * A cover from Kotlin's sources. On compact layouts the browser picks from the compact list, which stops at IGDB's
 * 264 px cover, so a phone never downloads the 540 px size its density would otherwise ask for. A cover without a
 * compact list is a plain image.
 */
export function CoverPicture({ image, alt, sizes, fullSizeOnPhones = false, ...imageProps }: CoverPictureProps) {
    const srcSet = imageSrcSet(image);
    const compactSrcSet = compactImageSrcSet(image);
    const coverImage = (
        <img {...imageProps} alt={alt} src={imageSrc(image)} srcSet={srcSet} sizes={srcSet ? sizes : undefined} />
    );
    if (fullSizeOnPhones || !compactSrcSet) return coverImage;
    return (
        <picture className="bd-picture">
            <source media={COMPACT_LAYOUT} srcSet={compactSrcSet} sizes={sizes} />
            {coverImage}
        </picture>
    );
}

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
    /** Keeps phones on the cover's full list of sizes, as {@link CoverPicture} does. */
    fullSizeOnPhones?: boolean;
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
    fullSizeOnPhones = false,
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
                    <CoverPicture
                        image={image}
                        sizes={sizes}
                        fullSizeOnPhones={fullSizeOnPhones}
                        className="bd-card__image"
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
