// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.common

import dev.vladleesi.braindanceapp.data.games.GameItem
import dev.vladleesi.braindanceapp.data.games.TrendingGameItem
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.toCoverUrl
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

// Lazy lists need unique keys.
internal fun List<GameItem>.toGameCardModels() = mapNotNull { it.toGameCardModel() }.distinctBy { it.id }

/** Maps a game to its card with an optional [label], or null without an ID, since such a card cannot be opened. */
internal fun GameItem.toGameCardModel(label: GameCardLabel? = null): GameCardModel? {
    val id = id ?: return null
    return GameCardModel(
        id = id,
        title = name.orEmpty(),
        backgroundImageUrl = cover?.url?.toCoverUrl(CoverSize.P_720).orEmpty(),
        label = label,
    )
}

/** Maps a trending card; a reason this client does not know is omitted rather than shown generically. */
internal fun TrendingGameItem.toGameCardModel() =
    GameCardModel(
        id = id,
        title = name.orEmpty(),
        backgroundImageUrl = cover?.url?.toCoverUrl(CoverSize.P_720).orEmpty(),
        label =
            when (reason) {
                "new_release" -> GameCardLabel.NewRelease
                "full_release" -> GameCardLabel.FullRelease
                "showcased" -> GameCardLabel.Showcased
                "new_platform" -> GameCardLabel.NewPlatform(platform?.takeIf(String::isNotBlank))
                else -> null
            },
    )
