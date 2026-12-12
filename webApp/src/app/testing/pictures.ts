// SPDX-License-Identifier: MPL-2.0

import type { ImageSources } from "braindance";
import { expect } from "vitest";

/** The media query that sends narrow layouts to a cover's compact list, as CoverPicture writes it. */
export const COMPACT_MEDIA = "(width < 48em)";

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
    expect(source?.getAttribute("srcset")).toBe(cover.compactSrcSet);
    expect(source?.getAttribute("sizes")).toBe(sizes);
    expect(source?.nextElementSibling).toBe(image);
    expect(image?.getAttribute("src")).toBe(cover.src);
    expect(image?.getAttribute("srcset")).toBe(cover.srcSet);
    expect(image?.getAttribute("sizes")).toBe(sizes);
    expect(image?.getAttribute("decoding")).toBe("async");
}

/** Expects the image [image] to stand on its own, with the full list and no source for narrow layouts. */
export function expectPlainImage(image: Element | null, cover: ImageSources, sizes: string | null) {
    expect(image?.parentElement?.tagName).not.toBe("PICTURE");
    expect(image?.getAttribute("src")).toBe(cover.src);
    expect(image?.getAttribute("srcset")).toBe(cover.srcSet);
    expect(image?.getAttribute("sizes")).toBe(sizes);
}
