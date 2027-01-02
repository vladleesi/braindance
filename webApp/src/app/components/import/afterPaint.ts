// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * Resolves once the browser has drawn what changed: two frames on, as a first one is only on its way to the screen. A press that starts long work, such as putting 5,000 rows together,
 * shows first that it was taken.
 */
export const afterPaint = () =>
    new Promise<void>((done) => requestAnimationFrame(() => requestAnimationFrame(() => setTimeout(done))));
