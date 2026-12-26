// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { ImageSize } from "braindance";
// The sample images of a build with API fixtures. They were Kotlin's, ported with the same cases.
import { afterEach, describe, expect, it, vi } from "vitest";
import { imageSrc, imageSrcSet, imageUrl } from "../components/ui/images";
import { FIXTURES_ORIGIN, sampleImageOrNull } from "../fixtures/fixtureImages";
import { sampleImageOrNull as noSample } from "../fixtures/noFixtureImages";
import { image } from "../testing/fakes";

const SAMPLE = `${FIXTURES_ORIGIN}/igdb/image/upload/t_720p/cover-102.webp`;
const drawn = (color: string) =>
    "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 3 4' " +
    `preserveAspectRatio='none'%3E%3Crect width='3' height='4' fill='%23${color}'/%3E%3C/svg%3E`;

afterEach(() => vi.unstubAllEnvs());

describe("the fixtures' sample images", () => {
    it("is replaced, in a build without fixtures, by a module that draws nothing", () => {
        vi.stubEnv("VITE_API_BASE_URL", FIXTURES_ORIGIN);
        expect(sampleImageOrNull(SAMPLE)).toBe(drawn("3b4a6b"));
        expect(noSample(SAMPLE)).toBeNull();
    });

    it("draws a solid color for a fixtures address, chosen by the number its name ends with", () => {
        vi.stubEnv("VITE_API_BASE_URL", FIXTURES_ORIGIN);
        // 102 % 6 = 0, 103 % 6 = 1, and an address without a number takes the first color.
        expect(sampleImageOrNull(SAMPLE)).toBe(drawn("3b4a6b"));
        expect(sampleImageOrNull(`${FIXTURES_ORIGIN}/igdb/image/upload/t_720p/cover-103.jpg`)).toBe(drawn("6b3b5a"));
        expect(sampleImageOrNull(`${FIXTURES_ORIGIN}/igdb/image/upload/t_720p/cover.png`)).toBe(drawn("3b4a6b"));
    });

    it("draws a video still by the last two digits of the made-up video ID", () => {
        vi.stubEnv("VITE_API_BASE_URL", FIXTURES_ORIGIN);
        const still = (id: string, file: string) => `https://i.ytimg.com/vi/${id}/${file}`;
        // fx000042v01 ends in 01, so color 1. An ID without digits takes the first color.
        expect(sampleImageOrNull(still("fx000042v01", "mqdefault.jpg"))).toBe(drawn("6b3b5a"));
        expect(sampleImageOrNull(still("fx000042v01", "maxresdefault.jpg"))).toBe(drawn("6b3b5a"));
        expect(sampleImageOrNull(still("abcdefghijk", "hqdefault.jpg"))).toBe(drawn("3b4a6b"));
    });

    it("draws nothing for any other address", () => {
        vi.stubEnv("VITE_API_BASE_URL", FIXTURES_ORIGIN);
        expect(sampleImageOrNull("https://images.igdb.com/igdb/image/upload/t_720p/cover-102.webp")).toBeNull();
        expect(sampleImageOrNull("https://fixtures.invalid.example.com/cover-102.webp")).toBeNull();
        expect(sampleImageOrNull("https://evil.example/https://fixtures.invalid/cover-1.webp")).toBeNull();
        expect(sampleImageOrNull("https://i.ytimg.com.example/vi/fx000042v01/mqdefault.jpg")).toBeNull();
        expect(sampleImageOrNull("https://i.ytimg.com/vi/short/mqdefault.jpg")).toBeNull();
    });

    it("draws every game image of a fixtures build, with no size list, and leaves any other build's alone", () => {
        const video = "https://i.ytimg.com/vi/fx000042v01";
        const addresses = [
            `${FIXTURES_ORIGIN}/igdb/image/upload/t_screenshot_big/screenshot-3.webp`,
            `${FIXTURES_ORIGIN}/igdb/image/upload/t_720p/cover-7.webp`,
            `${FIXTURES_ORIGIN}/igdb/image/upload/t_screenshot_med/shot-1.webp`,
            `${FIXTURES_ORIGIN}/igdb/image/upload/t_720p/shot-1.webp`,
            `${FIXTURES_ORIGIN}/igdb/image/upload/t_original/shot-1.webp`,
            `${video}/mqdefault.jpg`,
            `${video}/hqdefault.jpg`,
            `${video}/maxresdefault.jpg`,
        ];
        const sized = image(addresses[0] ?? "", [
            [ImageSize.ScreenshotBig, addresses[0] ?? ""],
            [ImageSize.ScreenshotP720, addresses[3] ?? ""],
        ]);

        expect(addresses.map(imageUrl)).toEqual(addresses);
        expect(imageSrcSet(sized)).toBe(`${addresses[0]} 889w, ${addresses[3]} 1280w`);

        vi.stubEnv("VITE_API_BASE_URL", FIXTURES_ORIGIN);
        expect(addresses.map(imageUrl).every((url) => url.startsWith("data:image/svg+xml,"))).toBe(true);
        expect(imageSrc(sized).startsWith("data:image/svg+xml,")).toBe(true);
        expect(imageSrcSet(sized)).toBeUndefined();
        // Only a fixtures address is drawn, in a fixtures build too.
        expect(imageUrl("https://images.igdb.com/igdb/image/upload/t_720p/cover-102.webp")).toBe(
            "https://images.igdb.com/igdb/image/upload/t_720p/cover-102.webp",
        );
    });

    it("draws nothing in a build whose API is not the fixtures', and in one with no API", () => {
        for (const api of [
            "",
            "https://api.example.com",
            "https://fixtures.invalid.example.com",
            `${FIXTURES_ORIGIN}/`,
        ]) {
            vi.stubEnv("VITE_API_BASE_URL", api);
            expect(imageUrl(SAMPLE), api).toBe(SAMPLE);
        }
    });
});
