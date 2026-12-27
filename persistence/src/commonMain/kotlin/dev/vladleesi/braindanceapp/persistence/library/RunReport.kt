// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure

/** What a run did, for the repository to show and for the next run to be scheduled. */
@Suppress("LongParameterList")
internal class RunReport(
    /** The account's generation the run started under. A report from an older one is for nobody now. */
    val epoch: Int,
    val outcome: RunOutcome,
    /** The notice of the last change the server rejected, if any. */
    val rejection: LibraryFailure?,
    val serverChanged: Boolean,
    val touchedGames: Set<Long>,
    val listGone: Boolean,
    /** Whether work remains that the run's bounds left for a follow-up. */
    val moreWork: Boolean,
    /** When the earliest change that waits for its own backoff becomes due, in epoch milliseconds, or null. */
    val nextAttemptAt: Long?,
    val requests: Int,
    /** How many answers said too little about a change: no result, no state where one is due, or an unknown outcome. */
    val unmatched: Int = 0,
    /** The date keys whose shown date the run's steps changed, for the repository to stamp. */
    val changedDates: ChangedDates = ChangedDates.None,
) {
    /** Whether changes remain that wait for their own backoff. */
    val deferredLeft: Boolean get() = nextAttemptAt != null
}
