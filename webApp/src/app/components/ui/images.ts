// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImageSize, ImageSources } from "braindance";
import { sampleImageOrNull } from "../../fixtures/fixtureImages";

/**
 * How Kotlin's image addresses reach the page. Kotlin checks every address (HTTPS without credentials, or the
 * configured API) and derives each size's address. This file only formats what Kotlin hands over: it lists the
 * addresses as `srcset` width descriptors and never builds, changes, or accepts an address of its own. Pass it only
 * values from Kotlin's `ImageSources` and the strings beside them, such as `MediaItem.thumb`.
 */

/** The pixel width of each IGDB size, which a `srcset` names. */
const IMAGE_WIDTH: Record<ImageSize["name"], number> = {
    CoverSmall2x: 180,
    CoverBig: 264,
    CoverP720: 540,
    // A 16:9 logo's widths. A squarer one is narrower at the same height, and shows whole in the same 16:9 box.
    EventLogoBig2x: 528,
    EventLogoP720: 1280,
    ScreenshotMed: 569,
    ScreenshotBig: 889,
    ScreenshotP720: 1280,
    ScreenshotP1080: 1920,
    ScreenshotP1080Double: 3840,
};

/** The sizes a compact phone layout may pick from: a cover's density can fall to about 2x, never to the 540 px size. */
const COMPACT_SIZES: ReadonlySet<ImageSize["name"]> = new Set(["CoverSmall2x", "CoverBig"]);

/**
 * [url] as the page loads it. A fixtures build draws a sample for the fixtures' own addresses, and no other build
 * changes anything: it bundles a stand-in that draws none.
 */
export function imageUrl(url: string): string {
    return sampleImageOrNull(url) ?? url;
}

/** The `src` of [image]. */
export function imageSrc(image: ImageSources): string {
    return imageUrl(image.src);
}

/** The `srcset` of every size Kotlin gave for [image], or undefined for a single image and for a drawn sample. */
export function imageSrcSet(image: ImageSources): string | undefined {
    return listSizes(image, () => true);
}

/** The `srcset` of the sizes a compact layout may use, or undefined when [image] has none. */
export function compactImageSrcSet(image: ImageSources): string | undefined {
    return listSizes(image, (size) => COMPACT_SIZES.has(size));
}

function listSizes(image: ImageSources, wanted: (size: ImageSize["name"]) => boolean): string | undefined {
    // A sample is drawn at any size, so it has nothing to choose between.
    if (imageSrc(image) !== image.src) return undefined;
    const entries = [...image.variants].filter((variant) => wanted(variant.size.name));
    if (entries.length === 0) return undefined;
    return entries.map((variant) => `${variant.url} ${IMAGE_WIDTH[variant.size.name]}w`).join(", ");
}
