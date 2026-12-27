// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import dev.vladleesi.braindanceapp.ui.common.ProjectUrls

/** Where a link that leaves Braindance went, as the `destination` parameter of `open_link` spells it. */
enum class LinkDestination(
    val value: String,
) {
    /** A giveaway's claim link. */
    Giveaway("giveaway"),

    /** A store that sells a game. */
    Store("store"),

    /** A game's own website. */
    GameSite("game_site"),

    /** An event's stream. */
    Event("event"),

    /** The channel's page, and the channel's newest video on About. */
    Youtube("youtube"),
    Discord("discord"),
    Reddit("reddit"),
    X("x"),
    Bluesky("bluesky"),
    Threads("threads"),
    Github("github"),
    Email("email"),
    ;

    companion object {
        /**
         * The destination of a link that the page marked with [kind], or null for any other word. Only the five kinds
         * whose address comes from an API answer are marked, since their address is no name of ours.
         */
        fun ofMarked(kind: String?): LinkDestination? =
            when (kind) {
                Giveaway.value -> Giveaway
                Store.value -> Store
                GameSite.value -> GameSite
                Event.value -> Event
                Youtube.value -> Youtube
                else -> null
            }

        /**
         * The destination of one of the project's own addresses, which [address] must equal exactly, or null for every
         * other address, such as the legal pages, the licences and the credits of IGDB and GamerPower. Support's mail
         * may carry a subject.
         */
        fun ofProjectAddress(address: String): LinkDestination? =
            when (address) {
                ProjectUrls.YOUTUBE -> Youtube
                ProjectUrls.DISCORD -> Discord
                ProjectUrls.REDDIT -> Reddit
                ProjectUrls.X -> X
                ProjectUrls.BLUESKY -> Bluesky
                ProjectUrls.THREADS -> Threads
                ProjectUrls.DEVELOPER_GITHUB, ProjectUrls.REPOSITORY, ProjectUrls.RELEASES -> Github
                ProjectUrls.SUPPORT_MAIL -> Email
                else -> if (address.startsWith(SUPPORT_MAIL_WITH_SUBJECT)) Email else null
            }

        private const val SUPPORT_MAIL_WITH_SUBJECT = "${ProjectUrls.SUPPORT_MAIL}?subject="
    }
}
