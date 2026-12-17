// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

/** One page of a shelf or list. [total] counts every match, not only the loaded ones. */
data class LibraryPage<T>(
    val items: List<T>,
    val total: Int,
    val nextCursor: String?,
)
