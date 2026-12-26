// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence

import kotlin.time.Instant

/** The time of a server timestamp such as `2026-12-13T09:17:06.123456Z`, in epoch milliseconds. */
internal fun parseServerTime(text: String): Long = Instant.parse(text).toEpochMilliseconds()

/** The server's timestamp text for a time in epoch milliseconds, the inverse of [parseServerTime]. */
internal fun formatTime(epochMillis: Long): String = Instant.fromEpochMilliseconds(epochMillis).toString()
