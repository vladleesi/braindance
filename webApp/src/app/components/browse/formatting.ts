// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** A number as two digits, "01" to "99", and a longer one as it is, as ranks and dates are set. */
export function twoDigits(count: number): string {
    return String(count).padStart(2, "0");
}

/**
 * A Kotlin ISO date such as 2026-12-11 as that day's midnight in the device's zone, which Kotlin read it in. Reading it
 * with `new Date("2026-12-11")` would be UTC midnight, which is the evening before west of Greenwich.
 */
export function localDate(iso: string): Date {
    const [year = 0, month = 1, day = 1] = iso.split("-").map(Number);
    return new Date(year, month - 1, day);
}
