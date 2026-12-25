// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.library

/** A failed library request. */
class LibraryException(
    val problem: LibraryProblem,
    cause: Throwable? = null,
) : Exception("Library request failed: $problem", cause)
