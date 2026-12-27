// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import kotlin.time.Duration

/** How a run ended. */
internal sealed interface RunOutcome {
    /** Everything the run set out to do is done, or what remains waits for a later run. */
    data object Finished : RunOutcome

    /** The run could not finish. [failure] says why for the player, [retryAfter] is what the server asked for. */
    data class Failed(
        val failure: LibraryFailure,
        val retryAfter: Duration?,
        /** The server's answer broke its contract, so reads of what it could not give are unreadable. */
        val unreadable: Boolean = false,
    ) : RunOutcome

    /** The server refused the session. */
    data object SessionEnded : RunOutcome

    /** The run was told its account is no longer the current one, or was cancelled so that another could take over. */
    data object Interrupted : RunOutcome

    /**
     * The run hit its time bound. The server is too slow or the connection is, so it counts as a failure to reach the
     * server for backoff, and not as a run that merely stopped.
     */
    data object TimedOut : RunOutcome
}
