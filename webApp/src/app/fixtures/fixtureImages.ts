// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * Sample images of a build with API fixtures. The fixtures name their images on `fixtures.invalid`, which never
 * resolves, and their videos by made-up YouTube IDs, whose stills YouTube does not have. The browser loads images
 * itself rather than through the fixture engine. So a fixtures build shows each as a solid color drawn in a `data:`
 * URL, which only a fixtures build's content security policy allows, and asks no other host for any of them.
 *
 * Only `images.ts` imports this file. A build without fixtures (every production build) swaps it for
 * `noFixtureImages.ts` (see `fixtureImagesOnlyInFixtureBuilds` in `vite.config.ts`), so none of this reaches it, and
 * `webDistribution` checks that no fixtures address is left in the output. The check below keeps the development
 * server and the tests, which use this file, from drawing samples for a real API.
 */

/** Must match `webFixturesBaseUrl` in `build.gradle.kts` and API_FIXTURES_BASE_URL in `core/src/apiFixtures`. */
export const FIXTURES_ORIGIN = "https://fixtures.invalid";

const SAMPLE_NUMBER = /-(\d+)\.(?:jpg|png|webp)$/;
const YOUTUBE_STILL = /^https:\/\/i\.ytimg\.com\/vi\/([A-Za-z0-9_-]{11})\//;
const VIDEO_NUMBER_DIGITS = 2;
const COLORS = ["3b4a6b", "6b3b5a", "3b6b5e", "6b5a3b", "4a3b6b", "5e6b3b"];

/**
 * A solid image for the fixtures' sample image or video still at [url], or null for any other address, and for every
 * address in a build whose API is not the fixtures'.
 */
export function sampleImageOrNull(url: string): string | null {
    if (import.meta.env.VITE_API_BASE_URL !== FIXTURES_ORIGIN) return null;
    if (url.startsWith(`${FIXTURES_ORIGIN}/`)) return solid(Number(SAMPLE_NUMBER.exec(url)?.[1] ?? 0));
    const youTubeId = YOUTUBE_STILL.exec(url)?.[1];
    if (youTubeId === undefined) return null;
    const digits = youTubeId.replace(/\D/g, "").slice(-VIDEO_NUMBER_DIGITS);
    return solid(digits === "" ? 0 : Number(digits));
}

function solid(number: number): string {
    const color = COLORS[number % COLORS.length];
    return (
        "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 3 4' " +
        `preserveAspectRatio='none'%3E%3Crect width='3' height='4' fill='%23${color}'/%3E%3C/svg%3E`
    );
}
