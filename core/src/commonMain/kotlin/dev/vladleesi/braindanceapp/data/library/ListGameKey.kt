// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** One game on one list: the key of the date a list row shows. */
data class ListGameKey(
    val listId: String,
    val gameId: Long,
)
