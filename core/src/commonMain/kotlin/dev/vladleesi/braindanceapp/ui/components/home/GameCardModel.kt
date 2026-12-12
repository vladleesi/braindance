// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.home

import kotlinx.datetime.DayOfWeek

data class GameCardModel(
    val id: Int,
    val title: String,
    val backgroundImageUrl: String,
    val label: GameCardLabel? = null,
)

/** A short verified fact shown under a card's title, such as why a game is trending. */
sealed interface GameCardLabel {
    data object NewRelease : GameCardLabel

    data object FullRelease : GameCardLabel

    data object Showcased : GameCardLabel

    /** [platform] is a short platform name, or null when the backend did not provide one. */
    data class NewPlatform(
        val platform: String?,
    ) : GameCardLabel

    /** The year of the game's first release, which tells apart games that share a title in search results. */
    data class ReleaseYear(
        val year: Int,
    ) : GameCardLabel

    /** The game's first release is on the device's date. */
    data object ReleasesToday : GameCardLabel

    /** The game's first release is on the day after the device's date. */
    data object ReleasesTomorrow : GameCardLabel

    /** The game's first release is later this week, on [weekday]. */
    data class ReleasesOn(
        val weekday: DayOfWeek,
    ) : GameCardLabel
}
