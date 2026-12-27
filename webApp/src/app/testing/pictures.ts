// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImageSources } from "braindance";
import { expect } from "vitest";

/** The media query that sends narrow layouts to a cover's compact list, as CoverPicture writes it. */
export const COMPACT_MEDIA = "(width < 37.5em)";

/** The widths a `srcset` names for each size, written out here so a change to the page's table fails a test. */
const WIDTHS: Record<string, number> = {
    CoverSmall2x: 180,
    CoverBig: 264,
    CoverP720: 540,
    ScreenshotMed: 569,
    ScreenshotBig: 889,
    ScreenshotP720: 1280,
    ScreenshotP1080: 1920,
    ScreenshotP1080Double: 3840,
};

/** The `srcset` of [cover]'s addresses at [sizes], or null when it has none of them. */
export function expectedSrcSet(cover: ImageSources, sizes?: string[]): string | null {
    const listed = [...cover.variants].filter((variant) => !sizes || sizes.includes(variant.size.name));
    if (listed.length === 0) return null;
    return listed.map((variant) => `${variant.url} ${WIDTHS[variant.size.name]}w`).join(", ");
}

/**
 * Expects the cover [image] to be drawn as a compact picture: a source for narrow layouts that carries the compact list
 * with the image's `sizes`, followed by an image that keeps the full list and every other attribute it had without one.
 */
export function expectCompactPicture(image: Element | null, cover: ImageSources, sizes: string) {
    const picture = image?.parentElement;
    expect(picture?.tagName).toBe("PICTURE");
    expect(picture?.className).toBe("bd-picture");
    expect(picture?.children).toHaveLength(2);
    const source = picture?.firstElementChild;
    expect(source?.tagName).toBe("SOURCE");
    expect(source?.getAttribute("media")).toBe(COMPACT_MEDIA);
    expect(source?.getAttribute("srcset")).toBe(expectedSrcSet(cover, ["CoverSmall2x", "CoverBig"]));
    expect(source?.getAttribute("sizes")).toBe(sizes);
    expect(source?.nextElementSibling).toBe(image);
    expect(image?.getAttribute("src")).toBe(cover.src);
    expect(image?.getAttribute("srcset")).toBe(expectedSrcSet(cover));
    expect(image?.getAttribute("sizes")).toBe(sizes);
    expect(image?.getAttribute("decoding")).toBe("async");
}

/** Expects the image [image] to stand on its own, with the full list and no source for narrow layouts. */
export function expectPlainImage(image: Element | null, cover: ImageSources, sizes: string | null) {
    expect(image?.parentElement?.tagName).not.toBe("PICTURE");
    expect(image?.getAttribute("src")).toBe(cover.src);
    expect(image?.getAttribute("srcset")).toBe(expectedSrcSet(cover));
    expect(image?.getAttribute("sizes")).toBe(sizes);
}
