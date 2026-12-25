// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.label
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.ui.library.LibraryItem
import dev.vladleesi.braindanceapp.utils.formatDateOmittingThisYear
import dev.vladleesi.braindanceapp.utils.formatShortDate
import kotlinx.datetime.LocalDate
import kotlin.js.JsExport

/**
 * A game on a library page, as a card that opens its page at [path]. A game IGDB no longer knows has no path. [today]
 * is the day it is in the device's zone, which decides whether the short date shows its year.
 */
@JsExport
class LibraryCard internal constructor(
    item: LibraryItem,
    today: LocalDate,
) {
    val id: Int? = item.gameId.toIntOrNullId()

    /** Null for a game IGDB no longer knows: its card says it is unavailable and offers to remove it. */
    val title: String? = item.facts?.name
    val path: String? = id?.takeIf { item.facts != null }?.let { AppPage.Game(it).toWebPath() }
    val image: ImageSources? = item.facts?.let { facts -> facts.coverUrl?.takeIf { !facts.adult } }?.let(::coverSources)
    val adult: Boolean = item.facts?.adult == true
    val standing: StandingKind = item.standing.toKind()
    val status: LibraryStatusKey? = (item.standing as? GameStanding.InCollection)?.status?.toKey()
    val releaseKind: ReleaseKind =
        item.facts
            ?.release
            ?.precision
            .toKind()
    val releaseText: String? = item.facts?.release?.label()

    /** The year of the release date, or null for a game with none, such as one to be announced. */
    val releaseYear: Int? =
        item.facts
            ?.release
            ?.date
            ?.year

    /** The day the game was added as "Dec 14, 2026", or null when a move or a removal has outdated it. */
    val addedText: String? = item.addedOn?.formatShortDate()

    /** The same day as "Dec 14", with the year only when it is not [today]'s. */
    val addedShortText: String? = item.addedOn?.formatDateOmittingThisYear(today)
}
