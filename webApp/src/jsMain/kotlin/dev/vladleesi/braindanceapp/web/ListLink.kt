// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.ListSummary
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlin.js.JsExport

/** A list as a link to its page, with up to four covers of its first games. */
@JsExport
class ListLink internal constructor(
    list: ListSummary,
) {
    val id: String = list.id
    val name: String = list.name
    val path: String = AppPage.LibraryList(list.id).toWebPath()
    val count: Int = list.gameCount
    val countText: String = list.gameCount.withThousandsSeparators()

    /** Whether the list shows on the player's public profile. */
    val isPublic: Boolean = list.isPublic
    val covers: Array<ImageSources> =
        list.coverUrls
            .mapNotNull(::coverSources)
            .take(MAX_COVERS)
            .toTypedArray()
}
