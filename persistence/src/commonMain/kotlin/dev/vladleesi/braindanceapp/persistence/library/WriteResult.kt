// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.repository.LibraryFailure

/** The answer to a local change: stored, or refused before anything was queued. */
internal sealed interface WriteResult {
    data object Done : WriteResult

    data class Refused(
        val failure: LibraryFailure,
    ) : WriteResult
}
