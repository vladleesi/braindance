// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GiveawayDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserSection

/**
 * Content people can share. Each one links to its screen in the Web app, whose address the Android app also opens as
 * an App Link; [name] is how the share message refers to it.
 */
sealed interface ShareTarget {
    val name: String

    /** The screen the link opens. */
    val route: NavKey

    data class Game(
        val id: Int,
        override val name: String,
    ) : ShareTarget {
        override val route: NavKey get() = GameDetailsRoute(id)
    }

    /**
     * A giveaway links to its Braindance page rather than to the store: the page opens in the apps, shows the
     * platforms, instructions, and end date, and offers the claim link, so the shared address never depends on a third
     * party's tracking or redirect URL.
     */
    data class Giveaway(
        val id: Int,
        override val name: String,
    ) : ShareTarget {
        override val route: NavKey get() = GiveawayDetailsRoute(id)
    }

    data class Event(
        val id: Int,
        override val name: String,
    ) : ShareTarget {
        override val route: NavKey get() = EventsRoute(id)
    }

    /** A Home section's full list, such as Popular Right Now. */
    data class CompilationList(
        val compilation: Compilation,
        override val name: String,
    ) : ShareTarget {
        override val route: NavKey get() = CompilationRoute(compilation)
    }

    /**
     * One of the player's lists. A private list's link opens the list only for its owner, as on the web. A public list
     * on a public profile has the address anyone can open, which needs the player's [publicHandle] and holds
     * [publicListId], the first 8 characters of [listId] when no other list starts with them
     * ([dev.vladleesi.braindanceapp.data.library.LibrarySummary.linkId]).
     */
    data class LibraryList(
        val listId: String,
        override val name: String,
        val publicHandle: String? = null,
        val publicListId: String = listId,
    ) : ShareTarget {
        override val route: NavKey
            get() =
                publicHandle?.let { UserRoute(it, UserSection.Lists, publicListId) } ?: LibraryListRoute(listId)
    }

    /** Someone's public profile, one of its parts, or one of its lists. [name] is the profile's or the list's. */
    data class UserProfile(
        val handle: String,
        val section: UserSection,
        val listId: String?,
        override val name: String,
    ) : ShareTarget {
        override val route: NavKey get() = UserRoute(handle, section, listId)
    }
}

/**
 * The canonical link to [this] content: the Web app's `https` origin and the route's address, never an API endpoint or
 * a third-party URL. Null when the link would not open the same content again, such as for an ID no screen accepts, so
 * a broken link is never shared.
 */
fun ShareTarget.shareUrl(webOrigin: String): String? = route.toAppPage()?.shareUrl(webOrigin)
