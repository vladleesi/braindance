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

    /** The signed-in account changed while the read ran, so its answer was thrown away. Show nothing for it. */
    data object Dropped : LibraryRead<Nothing>
}
