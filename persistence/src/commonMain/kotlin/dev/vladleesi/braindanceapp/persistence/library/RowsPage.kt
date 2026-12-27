// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

/** A page read from the database: its rows, every match, and where the next page starts. */
internal class RowsPage<T>(
    val items: List<T>,
    val total: Int,
    val nextCursor: String?,
)
