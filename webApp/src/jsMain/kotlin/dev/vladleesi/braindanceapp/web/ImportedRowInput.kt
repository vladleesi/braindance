// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import dev.vladleesi.braindanceapp.ui.library.ImportedRow
import kotlin.js.JsExport

/**
 * A row as the page's reader gives it: the reader's own plain object, taken as it is. See [ImportedRow] for what each
 * value holds.
 */
@JsExport
external interface ImportedRowInput :
    ImportedPlayInput,
    ImportedCopyInput {
    val row: Int
    val title: String?
    val gameId: Int?
    val status: String
    val statusFromFile: Boolean
}

/** How the game of a row was played. */
@JsExport
external interface ImportedPlayInput {
    val rating: String?
    val hours: Double?
    val platformId: Int?
    val startedOn: String?
    val finishedOn: String?
    val allAchievements: Boolean
}

/** The notes of a row, and the copy the player has. */
@JsExport
external interface ImportedCopyInput {
    val notes: String?
    val noteShortened: Boolean
    val ownedKind: String?
    val ownedPlaces: Array<String>
}

/** The row as the shared code takes it, or null for a status it does not know and places without a kind. */
internal fun ImportedRowInput.toRow(): ImportedRow? {
    val known = LibraryStatus.fromApiName(status)
    if (known == null || (ownedKind == null && ownedPlaces.isNotEmpty())) return null
    return ImportedRow(
        row = row,
        title = title,
        gameId = gameId,
        status = known,
        statusFromFile = statusFromFile,
        verdict = rating,
        hours = hours,
        platformId = platformId,
        startedOn = startedOn,
        finishedOn = finishedOn,
        notes = notes,
        noteShortened = noteShortened,
        ownedCopy = ownedKind?.let { OwnedCopy(it, ownedPlaces.toList()) },
        allAchievements = allAchievements,
    )
}
