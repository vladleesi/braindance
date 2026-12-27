// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** A failed library request. */
class LibraryException(
    val problem: LibraryProblem,
    cause: Throwable? = null,
) : Exception("Library request failed: $problem", cause)
