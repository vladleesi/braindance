// SPDX-License-Identifier: MPL-2.0

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.label
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.ui.viewmodels.LibraryItem
import kotlin.js.JsExport

/** A game on a library page, as a card that opens its page at [path]. A game IGDB no longer knows has no path. */
@JsExport
class LibraryCard internal constructor(
    item: LibraryItem,
    context: ViewContext,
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
}
