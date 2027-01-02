// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

/** The player's log of one game, at [version] of its entry. A field that is not filled in is null, empty, or false. */
data class GameLog(
    val version: Long,
    val status: LibraryStatus? = null,
    val rating: String? = null,
    val hours: Double? = null,
    val platformId: Int? = null,
    /** The player's calendar day, such as "2026-12-30". */
    val startedOn: String? = null,
    val finishedOn: String? = null,
    val notes: String = "",
    val copy: OwnedCopy? = null,
    val editionId: Long? = null,
    val allAchievements: Boolean = false,
) {
    /** The rating as one this app knows, or null. */
    val verdict: LogVerdict? get() = LogVerdict.fromApiName(rating)

    val copyKind: CopyKind? get() = copy?.kind?.let(CopyKind::fromApiName)

    /** The places of the copy that this app knows. */
    val chosenPlaces: List<CopyPlace>
        get() = CopyPlace.entries.filter { it.kind == copyKind && it.apiName in copy?.places.orEmpty() }
}
