// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** The result of a read. */
sealed interface LibraryRead<out T> {
    data class Value<T>(
        val value: T,
    ) : LibraryRead<T>

    data class Failed(
        val failure: LibraryReadFailure,
    ) : LibraryRead<Nothing>

    /**
     * The answer was thrown away, so show nothing for it: the signed-in account changed while the read ran, or, for the
     * overview, something newer overtook the read.
     */
    data object Dropped : LibraryRead<Nothing>
}
