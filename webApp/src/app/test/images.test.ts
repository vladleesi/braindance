// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// How Kotlin's image addresses become `src` and `srcset`. The cases were Kotlin's, ported with the same strings.
import { ImageSize } from "braindance";
import { describe, expect, it } from "vitest";
import { compactImageSrcSet, imageSrc, imageSrcSet, imageUrl } from "../components/ui/images";
import { igdbCover, image } from "../testing/fakes";

const IGDB = "https://images.igdb.com/igdb/image/upload";

describe("Image sources", () => {
    it("lists a cover's three sizes in the full list and only the two smaller ones in the compact list", () => {
        const cover = igdbCover("abc");

        expect(imageSrc(cover)).toBe(`${IGDB}/t_720p/abc.webp`);
        expect(imageSrcSet(cover)).toBe(
            `${IGDB}/t_cover_small_2x/abc.webp 180w, ${IGDB}/t_cover_big/abc.webp 264w, ${IGDB}/t_720p/abc.webp 540w`,
        );
        expect(compactImageSrcSet(cover)).toBe(
            `${IGDB}/t_cover_small_2x/abc.webp 180w, ${IGDB}/t_cover_big/abc.webp 264w`,
        );
        expect(compactImageSrcSet(cover)).not.toContain("540w");
    });

    it("lists a backdrop's five sizes, and a screenshot's two", () => {
        const sizes = ["t_screenshot_med", "t_screenshot_big", "t_720p", "t_1080p", "t_1080p_2x"];
        const [med, big, hd, fullHd, double] = sizes.map((size) => `${IGDB}/${size}/shot.webp`);
        const backdrop = image(big ?? "", [
            [ImageSize.ScreenshotMed, med ?? ""],
            [ImageSize.ScreenshotBig, big ?? ""],
            [ImageSize.ScreenshotP720, hd ?? ""],
            [ImageSize.ScreenshotP1080, fullHd ?? ""],
            [ImageSize.ScreenshotP1080Double, double ?? ""],
        ]);
        const preview = image(hd ?? "", [
            [ImageSize.ScreenshotP720, hd ?? ""],
            [ImageSize.ScreenshotP1080, fullHd ?? ""],
        ]);

        expect(imageSrcSet(backdrop)).toBe(`${med} 569w, ${big} 889w, ${hd} 1280w, ${fullHd} 1920w, ${double} 3840w`);
        expect(imageSrcSet(preview)).toBe(`${hd} 1280w, ${fullHd} 1920w`);
        expect(compactImageSrcSet(backdrop)).toBeUndefined();
    });

    it("gives a width to every size Kotlin can send", () => {
        for (const size of ImageSize.values()) {
            const list = imageSrcSet(image("https://images.test/a.webp", [[size, "https://images.test/a.webp"]]));
            expect(list, size.name).toMatch(/^https:\/\/images\.test\/a\.webp [1-9][0-9]*w$/);
        }
    });

    it("gives a single image, and one whose host has one size, no lists at all", () => {
        expect(imageSrcSet(image("https://elsewhere.example/a.webp"))).toBeUndefined();
        expect(compactImageSrcSet(image("https://elsewhere.example/a.webp"))).toBeUndefined();
    });

    it("keeps every address exactly as Kotlin gave it", () => {
        // Not even a character is changed or added, whatever the address looks like: Kotlin checked it already.
        const given = ["https://images.test/a b.webp?x=1&y=2#z", "https://api.test:8081/v1/image?u=%41"];
        const sized = image(
            given[0] ?? "",
            given.map((url) => [ImageSize.CoverBig, url] as [ImageSize, string]),
        );

        expect(imageSrc(sized)).toBe(given[0]);
        expect(imageUrl(given[1] ?? "")).toBe(given[1]);
        expect(imageSrcSet(sized)).toBe(given.map((url) => `${url} 264w`).join(", "));
    });
});
