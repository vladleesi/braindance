// SPDX-License-Identifier: MPL-2.0

/**
 * What a build without API fixtures bundles in place of `fixtureImages.ts`: no sample, for any address. The build swaps
 * the two (`fixtureImagesOnlyInFixtureBuilds` in `vite.config.ts`), so the fixtures' addresses and drawings stay out
 * of production.
 */
export function sampleImageOrNull(_url: string): null {
    return null;
}
