// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

/** The entry's optional fields, kept so that removing a game from the collection can be taken back. */
internal data class EntryFields(
    val rating: String?,
    val hours: Double?,
    val platformId: Int?,
    val startedOn: String?,
    val finishedOn: String?,
    val notes: String?,
)
