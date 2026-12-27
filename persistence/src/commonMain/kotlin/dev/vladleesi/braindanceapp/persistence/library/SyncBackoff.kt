// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** How long to wait before a change or a run is tried again: 5 s, 15 s, 1 min, 5 min, then 15 min, with jitter. */
internal object SyncBackoff {
    private val steps = listOf(5.seconds, 15.seconds, 1.minutes, 5.minutes, 15.minutes)
    private const val JITTER = 0.2

    fun base(attempts: Int): Duration = steps[(attempts - 1).coerceIn(0, steps.lastIndex)]

    fun delay(
        attempts: Int,
        random: Random,
    ): Duration = base(attempts) * (1 - JITTER + 2 * JITTER * random.nextDouble())
}
