// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LibrarySummary
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlin.js.JsExport

/** What the side column and the overview show: the counts of every part, and the player's lists with their limits. */
@JsExport
class OverviewView internal constructor(
    summary: LibrarySummary,
) {
    val statuses: Array<StatusCount> =
        LibraryStatus.collection
            .map { status ->
                val count = summary.counts[status] ?: 0
                StatusCount(status.toKey(), count, count.withThousandsSeparators(), sectionOf(status).path)
            }.toTypedArray()
    val collectionCount: Int = summary.collectionTotal
    val collectionCountText: String = summary.collectionTotal.withThousandsSeparators()
    val wishlistCount: Int = summary.wishlistCount
    val wishlistCountText: String = summary.wishlistCount.withThousandsSeparators()
    val lists: Array<ListLink> = summary.lists.map(::ListLink).toTypedArray()

    /** Whether the player may make another list. */
    val canCreateList: Boolean = summary.lists.size < summary.caps.lists
    val maxLists: Int = summary.caps.lists
    val maxGamesPerList: Int = summary.caps.gamesPerList
    val maxGames: Int = summary.caps.games
    val isEmpty: Boolean = summary.collectionTotal == 0 && summary.wishlistCount == 0 && summary.lists.isEmpty()
}
