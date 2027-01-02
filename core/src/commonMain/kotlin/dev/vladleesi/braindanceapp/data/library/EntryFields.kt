// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** The entry's optional fields, kept so that removing a game from the collection can be taken back. */
internal data class EntryFields(
    val rating: String?,
    val hours: Double?,
    val platformId: Int?,
    val startedOn: String?,
    val finishedOn: String?,
    val notes: String?,
    val ownedCopy: OwnedCopy?,
    val editionId: Long?,
    val allAchievements: Boolean?,
)
