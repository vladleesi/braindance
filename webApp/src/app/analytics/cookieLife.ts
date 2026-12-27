// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * How long Google Analytics keeps its two cookies, in months, as the box and the privacy policy say it. A test holds
 * the words of both to this number, and the seconds below to the months.
 */
export const COOKIE_LIFE_MONTHS = 13;

/**
 * The same life in seconds, for Google's `cookie_expires`: 395 days. Google renews both cookies on each visit (checked
 * with its script), so the life counts from the last visit. Google's own default is two years.
 */
export const COOKIE_LIFE_SECONDS = 34_128_000;
