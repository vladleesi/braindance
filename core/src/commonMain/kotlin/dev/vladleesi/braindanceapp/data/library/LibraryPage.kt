// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** One page of a shelf or list. [total] counts every match, not only the loaded ones. */
data class LibraryPage<T>(
    val items: List<T>,
    val total: Int,
    val nextCursor: String?,
)
