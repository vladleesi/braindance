// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

/** Formats Unix seconds with the platform's current locale and time zone. */
internal expect fun formatEventDate(
    epochSeconds: Long,
    timeOnly: Boolean,
): String

/** Formats the day of Unix seconds, without a time, with the platform's current locale and time zone. */
internal expect fun formatEventDay(epochSeconds: Long): String

/**
 * "4:00 – 8:00 AM" from "4:00 AM" and "8:00 AM": the first time drops what it shares with the second, such as the
 * AM or PM, so the range reads once. Times that share nothing, such as "11:00 AM" and "2:00 PM", keep both, and so do
 * 24-hour times, which have nothing to share.
 */
fun eventTimeRange(
    start: String,
    end: String,
): String {
    val suffix = end.dropWhile { it.isDigit() || it == ':' }
    val shared = suffix.isNotBlank() && start.endsWith(suffix)
    return "${if (shared) start.removeSuffix(suffix) else start} – $end"
}
