// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val BYTES_PER_KIBIBYTE = 1024

// Below the contract's 256 KiB request limit.
private const val MAX_BODY_KIBIBYTES = 240

/** The bounds of one run. Tests lower them to reach a bound with little data. */
internal data class RunLimits(
    val maxPushes: Int = 4,
    val maxChanges: Int = 100,
    val maxBodyBytes: Int = MAX_BODY_KIBIBYTES * BYTES_PER_KIBIBYTE,
    val maxPages: Int = 40,
    val pageSize: Int = 500,
    val wallTime: Duration = 60.seconds,
)
