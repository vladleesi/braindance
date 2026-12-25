// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

@file:Suppress("MatchingDeclarationName")

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.library.label
import dev.vladleesi.braindanceapp.data.profile.ProfileGame
import dev.vladleesi.braindanceapp.data.profile.ProfileList
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import dev.vladleesi.braindanceapp.navigation.toWebPath
import dev.vladleesi.braindanceapp.utils.withThousandsSeparators
import kotlin.js.JsExport

/** A game on someone's public profile, as a card that opens its page at [path]. [status] is set on the Games tab. */
@JsExport
class UserCard internal constructor(
    game: ProfileGame,
) {
    val id: Int? = game.gameId.toIntOrNullId()
    val title: String = game.name
    val path: String? = id?.let { AppPage.Game(it).toWebPath() }
    val image: ImageSources? = coverSources(game.coverUrl)
    val status: LibraryStatusKey? = game.status?.toKey()
    val releaseKind: ReleaseKind = game.release?.precision.toKind()
    val releaseText: String? = game.release?.label()
}

/** A public list as a link to its page inside the profile, with up to four covers of its first games. */
@JsExport
class UserListCard internal constructor(
    handle: String,
    list: ProfileList,
) {
    val id: String = list.id
    val name: String = list.name
    val description: String? = list.description
    val path: String = AppPage.User(handle, UserSection.Lists, list.id).toWebPath()
    val count: Int = list.gameCount
    val countText: String = list.gameCount.withThousandsSeparators()

    val covers: Array<ImageSources> =
        list.coverUrls
            .mapNotNull(::coverSources)
            .take(MAX_COVERS)
            .toTypedArray()
}
