// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import dev.vladleesi.braindanceapp.data.games.GameItem
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.common.toGameCardModel
import dev.vladleesi.braindanceapp.utils.utcDateOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** How many games a day of Releasing this week shows before one tile counts the rest. */
const val GAMES_SHOWN_PER_DAY = 4

/** The days from today the week covers, besides today. */
internal const val WEEK_LAST_DAY_OFFSET = 6

/**
 * One day of Releasing this week. [daysFromToday] is 0 for the device's date and at most six. [games] are the day's
 * first [GAMES_SHOWN_PER_DAY] games in the order the API ranks them, most followed first, and [more] counts the rest.
 */
data class ReleaseDay(
    val date: LocalDate,
    val daysFromToday: Int,
    val games: List<GameCardModel>,
    val more: Int,
) {
    /** Every game out on this day, the ones shown and the rest. */
    val gameCount: Int get() = games.size + more

    /** The first day of the week this day belongs to: the device's date. */
    val weekStart: LocalDate get() = date.minus(daysFromToday, DateTimeUnit.DAY)

    /** The last day of the week this day belongs to: six days after the device's date. */
    val weekEnd: LocalDate get() = weekStart.plus(WEEK_LAST_DAY_OFFSET, DateTimeUnit.DAY)
}

/** The days of [feed] with games, again whenever the device's date in [dates] changes. */
internal fun releaseDays(
    feed: Flow<SectionState<GameItem>>,
    dates: Flow<LocalDate>,
): Flow<SectionState<ReleaseDay>> =
    combine(feed, dates) { state, today ->
        when (state) {
            is SectionState.Success -> SectionState.Success(releaseDaysOf(state.items, today))
            is SectionState.Error -> state
            SectionState.Loading -> SectionState.Loading
        }
    }

/**
 * The days from [today] through the next six on which a game of [games] first releases, today first and days without
 * games left out. Each day keeps its games in the order the API ranks them and shows the first [GAMES_SHOWN_PER_DAY].
 */
internal fun releaseDaysOf(
    games: List<GameItem>,
    today: LocalDate,
): List<ReleaseDay> =
    releasesInWeek(games, today)
        .groupBy(keySelector = { (releaseDay, _) -> releaseDay }, valueTransform = { (_, card) -> card })
        .entries
        .sortedBy { (releaseDay, _) -> releaseDay }
        .map { (releaseDay, cards) ->
            ReleaseDay(
                date = releaseDay,
                daysFromToday = today.daysUntil(releaseDay),
                games = cards.take(GAMES_SHOWN_PER_DAY),
                more = (cards.size - GAMES_SHOWN_PER_DAY).coerceAtLeast(0),
            )
        }

/**
 * Every game of [games] whose first release is [today] or one of the six days after it, once each, with its release
 * day, in the order the API ranks them. A release day is the UTC date of the game's timestamp, because the API stores
 * a day as midnight UTC. [today] is the device's date, so a game is never counted a day early or late for it. The day
 * a game sits under says when it comes out, so its card carries no label of its own.
 */
internal fun releasesInWeek(
    games: List<GameItem>,
    today: LocalDate,
): List<Pair<LocalDate, GameCardModel>> {
    val lastDay = today.plus(WEEK_LAST_DAY_OFFSET, DateTimeUnit.DAY)
    return games
        .mapNotNull { game ->
            val releaseDay =
                game.firstReleaseDate?.utcDateOrNull()?.takeIf { it in today..lastDay } ?: return@mapNotNull null
            game.toGameCardModel()?.let { card -> releaseDay to card }
        }.distinctBy { (_, card) -> card.id }
}
