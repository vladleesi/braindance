// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.analytics.AnalyticsEvent
import dev.vladleesi.braindanceapp.data.library.LibraryFailure

/** What applying the answer to a push changed that the caller must act on. */
internal class PushEffects(
    /** The notice of the last change the server rejected, or null. Only the last one of a run is posted. */
    val failure: LibraryFailure?,
    /** A cap rejection says the caps the device knows are out of date. */
    val capsStale: Boolean,
    /** Whether the server's state was written, which makes the repository's revision grow. */
    val serverChanged: Boolean,
    /** Games whose standing may differ from what the screens hold. */
    val touchedGames: Set<Long>,
    /** Whether the answer broke the contract by leaving a change without a result. */
    val unmatched: Int,
)

/**
 * What applying the answers to a push did, and the date keys whose shown date it changed. [counted] is what the answers
 * made true for the first time, for visit counting: it is reported only once the transaction that holds them committed.
 */
internal class Pushed(
    val effects: PushEffects,
    val changedDates: ChangedDates,
    val counted: List<AnalyticsEvent> = emptyList(),
)
