// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import dev.vladleesi.braindanceapp.navigation.AppPage

/** What kind of page a link that was shared leads to, as the `content_type` parameter of `share` spells it. */
enum class ShareContent(
    val value: String,
) {
    Game("game"),
    Giveaway("giveaway"),
    Event("event"),

    /** A full list of games, such as Popular. */
    Games("games"),
    Events("events"),
    List("list"),
    Profile("profile"),
    ;

    companion object {
        /** The kind [page] is, or null for a page that nobody shares, so that nothing is reported for it. */
        fun forPage(page: AppPage): ShareContent? =
            when (page) {
                is AppPage.Game -> Game
                is AppPage.Giveaway -> Giveaway
                is AppPage.Events -> if (page.id == null) Events else Event
                is AppPage.List -> Games
                is AppPage.LibraryList -> List
                is AppPage.User -> if (page.listId == null) Profile else List
                else -> null
            }
    }
}
