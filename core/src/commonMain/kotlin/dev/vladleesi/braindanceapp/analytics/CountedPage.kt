// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.toWebPath

/**
 * The name a page is counted under, the same on every platform. The names are literals and not derived from class
 * names, which a release build shortens, and they equal the web facade's `PageKind` names.
 */
val AppPage.countedName: String
    get() =
        when (this) {
            AppPage.Home -> "Home"
            AppPage.Discover -> "Discover"
            AppPage.Releases -> "Releases"
            AppPage.News -> "News"
            is AppPage.List -> countedListName()
            is AppPage.Game -> "Game"
            is AppPage.Giveaway -> "Giveaway"
            is AppPage.Events -> if (id == null) "Events" else "Event"
            is AppPage.Library -> "Library"
            is AppPage.LibraryList -> "LibraryList"
            AppPage.LibraryImport -> "LibraryImport"
            is AppPage.User -> "User"
            is AppPage.Settings -> "Settings"
            AppPage.SignIn -> "SignIn"
            AppPage.About -> "About"
            is AppPage.Changelog -> "Changelog"
            AppPage.Roadmap -> "Roadmap"
            AppPage.Links -> "Links"
        }

private fun AppPage.List.countedListName(): String =
    when (compilation) {
        Compilation.Popular -> "Popular"
        Compilation.Anticipated -> "Anticipated"
        Compilation.Giveaways -> "Giveaways"
        Compilation.AllTime -> "AllTime"
    }

/**
 * The address a page is counted under: its web path, except that nothing which names a person or a list leaves. A
 * list's ID and a profile's username become `:id` and `:handle`. It works on the typed page, so a username such as
 * `lists` cannot be mistaken for a part of the address.
 */
fun AppPage.countedPath(): String =
    when (this) {
        is AppPage.LibraryList -> AppPage.LibraryList(COUNTED_LIST_ID).toWebPath()
        is AppPage.User ->
            AppPage.User(COUNTED_HANDLE, section, listId?.let { COUNTED_LIST_ID }).toWebPath()
        else -> toWebPath()
    }

private const val COUNTED_LIST_ID = ":id"
private const val COUNTED_HANDLE = ":handle"
