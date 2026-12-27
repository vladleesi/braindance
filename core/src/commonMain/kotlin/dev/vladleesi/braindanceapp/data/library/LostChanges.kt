// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/**
 * What a session end dropped. [count] is how many changes were counted, and [uncounted] says that some could not be
 * counted at all: the device's copy could not be read or opened, so nobody knows how many were pending, or whether any
 * were. A number would then understate the loss, so the player is told without one. [unreadable] says the copy could
 * not be read while the player was still signed in, so what was pending on it was lost without a session end.
 */
data class LostChanges(
    val count: Int = 0,
    val uncounted: Boolean = false,
    val unreadable: Boolean = false,
) {
    /** Whether the player must be told. */
    val any: Boolean get() = count > 0 || uncounted || unreadable

    operator fun plus(other: LostChanges) =
        LostChanges(count + other.count, uncounted || other.uncounted, unreadable || other.unreadable)

    companion object {
        val None = LostChanges()
    }
}
