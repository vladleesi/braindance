// SPDX-License-Identifier: MPL-2.0

import type { ImageSources } from "braindance";
import { type CSSProperties, type ImgHTMLAttributes, type ReactNode, type SyntheticEvent, useState } from "react";
import { Link } from "../../router/Link";
import { classes } from "./classes";
import { FallbackPlate, type PlateShape } from "./FallbackPlate";
import { compactImageSrcSet, imageSrc, imageSrcSet } from "./images";

/** Below this width the layout is the compact one, where the browser takes a cover from the compact list. */
const COMPACT_LAYOUT = "(width < 48em)";

/** The narrowest frame art takes from its image: a taller image shows whole inside a square. */
const NARROWEST_ART_RATIO = 1;

/** The image's ratio, for the stylesheet's `aspect-ratio` of art that takes it. */
const IMAGE_RATIO_PROPERTY = "--bd-image-ratio";

/** What gives a frame its image's ratio: the frame's style and the image's load handler. */
export interface ImageRatio {
    /** Sets `--bd-image-ratio` once the image loads, and nothing before, so the frame keeps its own ratio until then. */
    style: CSSProperties | undefined;
    onLoad: ((event: SyntheticEvent<HTMLImageElement>) => void) | undefined;
}

/**
 * Gives a frame its image's own ratio once the image loads, never narrower than a square, so art of another shape
 * shows whole instead of cropped. Off, it leaves the frame as it is. A new src starts from the frame's own ratio.
 */
export function useImageRatio(enabled: boolean, src: string | undefined): ImageRatio {
    const [loaded, setLoaded] = useState<{ src: string | undefined; ratio: number } | null>(null);
    if (!enabled) return { style: undefined, onLoad: undefined };
    const ratio = loaded?.src === src ? loaded?.ratio : undefined;
    return {
        style: ratio ? ({ [IMAGE_RATIO_PROPERTY]: String(ratio) } as CSSProperties) : undefined,
        onLoad: ({ currentTarget }) => {
            const { naturalWidth, naturalHeight } = currentTarget;
            if (naturalWidth > 0 && naturalHeight > 0) {
                setLoaded({ src, ratio: Math.max(naturalWidth / naturalHeight, NARROWEST_ART_RATIO) });
            }
        },
    };
}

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
    /** The shape of the plate shown when the picture cannot be loaded. */
    plate?: PlateShape;
    /** What picks the plate's version, such as the game's path. */
    plateSeed?: string;
}

/** How many times a picture that fails to load is asked for again before the plate takes its place. */
const IMAGE_RETRIES = 1;

/**
 * A cover from Kotlin's sources. On compact layouts the browser picks from the compact list, which stops at IGDB's
 * 264 px cover, so a phone never downloads the 540 px size its density would otherwise ask for. A cover without a
 * compact list is a plain image.
 *
 * A picture that fails to load is asked for once more, and after that the {@link FallbackPlate} takes its place, in its
 * box and with its text, so the browser's broken-picture icon never shows.
 */
export function CoverPicture({
    image,
    alt,
    sizes,
    fullSizeOnPhones = false,
    plate = "cover",
    plateSeed,
    onError,
    ...imageProps
}: CoverPictureProps) {
    const src = imageSrc(image);
    const [failures, setFailures] = useState({ src, count: 0 });
    // A new picture starts again with its own tries.
    const count = failures.src === src ? failures.count : 0;
    if (count > IMAGE_RETRIES) {
        return <FallbackPlate shape={plate} seed={plateSeed ?? src} label={alt} className={imageProps.className} />;
    }
    const failed = (event: SyntheticEvent<HTMLImageElement>) => {
        setFailures({ src, count: count + 1 });
        onError?.(event);
    };
    const srcSet = imageSrcSet(image);
    const compactSrcSet = compactImageSrcSet(image);
    // A new key after a failure makes a new element, which asks for the picture again.
    const coverImage = (
        <img
            key={count}
            {...imageProps}
            alt={alt}
            src={src}
            srcSet={srcSet}
            sizes={srcSet ? sizes : undefined}
            onError={failed}
        />
    );
    if (fullSizeOnPhones || !compactSrcSet) return coverImage;
    return (
        <picture key={count} className="bd-picture">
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
    /** Wraps the title onto two lines and keeps room for both, so cards in a row line up. */
    twoLineTitle?: boolean;
    /** Keeps phones on the cover's full list of sizes, as {@link CoverPicture} does. */
    fullSizeOnPhones?: boolean;
    /**
     * Gives the media its image's own ratio once the image loads, never narrower than a square, so art of another
     * shape shows whole instead of cropped. Until then the media keeps its aspect's space.
     */
    imageRatio?: boolean;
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
    twoLineTitle = false,
    fullSizeOnPhones = false,
    imageRatio = false,
    className,
}: CoverCardProps) {
    const ratio = useImageRatio(imageRatio, image ? imageSrc(image) : undefined);
    const plate = aspect === "art" ? "wide" : "cover";
    return (
        <Link
            to={to}
            className={classes(
                "bd-card",
                `bd-card--${aspect}`,
                twoLineTitle && "bd-card--two-lines",
                imageRatio && "bd-card--image-ratio",
                className,
            )}
        >
            <span className="bd-card__media" style={ratio.style}>
                {!image && <FallbackPlate shape={plate} seed={to} label={alt} className="bd-card__image" />}
                {image && (
                    <CoverPicture
                        image={image}
                        sizes={sizes}
                        plate={plate}
                        plateSeed={to}
                        fullSizeOnPhones={fullSizeOnPhones}
                        className="bd-card__image"
                        alt={alt}
                        loading={lazy ? "lazy" : "eager"}
                        decoding="async"
                        crossOrigin={corsImage ? "anonymous" : undefined}
                        onLoad={ratio.onLoad}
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
