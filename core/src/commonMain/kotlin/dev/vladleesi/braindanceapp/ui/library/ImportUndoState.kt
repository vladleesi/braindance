// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.ImportUndo
import kotlin.time.Instant

/**
 * How the undo of one import is going. [progress] counts over all requests, and is null before the first answer. It is
 * not a data class: nothing compares or prints it, and every web visitor would download the code that does.
 */
class ImportUndoState(
    val importId: String,
    val progress: ImportUndo? = null,
    /** A run goes on. Without one, and with games left, it stopped and can go on. */
    val running: Boolean = true,
    val stop: ImportStopReason? = null,
    /** When the server takes the next request. */
    val retryAt: Instant? = null,
    /** The server has nothing left to undo under this id, so no request can help. */
    val unavailable: Boolean = false,
    /** A request may have taken games back that [progress] does not count. */
    val unsure: Boolean = false,
) {
    internal fun copy(
        progress: ImportUndo? = this.progress,
        running: Boolean = this.running,
        stop: ImportStopReason? = this.stop,
        retryAt: Instant? = this.retryAt,
        unavailable: Boolean = this.unavailable,
        unsure: Boolean = this.unsure,
    ) = ImportUndoState(importId, progress, running, stop, retryAt, unavailable, unsure)
}
