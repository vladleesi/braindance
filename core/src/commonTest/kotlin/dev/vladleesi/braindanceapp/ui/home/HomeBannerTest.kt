// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import dev.vladleesi.braindanceapp.data.DataError
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import dev.vladleesi.braindanceapp.ui.events.EventCardModel
import dev.vladleesi.braindanceapp.ui.events.EventDateLabel
import dev.vladleesi.braindanceapp.ui.events.EventStatus
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class HomeBannerTest {
    private fun game(
        id: Int,
        cover: String = "https://img.example.test/$id.jpg",
    ) = GameCardModel(id = id, title = "Game $id", backgroundImageUrl = cover)

    private fun event(
        id: Int,
        status: EventStatus,
    ) = EventCardModel(
        id = id,
        name = "Event $id",
        logoUrl = "",
        status = status,
        cardDate = EventDateLabel.InDays(1),
        startDate = "",
    )

    private val games = SectionState.Success((1..10).map(::game))
    private val monday = LocalDate(2026, 12, 7)
    private val week =
        SectionState.Success(
            listOf(
                ReleaseDay(date = monday, daysFromToday = 0, games = listOf(game(1), game(2)), more = 5),
                ReleaseDay(
                    date = LocalDate(2026, 12, 9),
                    daysFromToday = 2,
                    games = listOf(game(3), game(4)),
                    more = 0,
                ),
            ),
        )
    private val events =
        SectionState.Success(
            listOf(event(1, EventStatus.LIVE), event(2, EventStatus.UPCOMING), event(3, EventStatus.LIVE)),
        )

    @Suppress("LongParameterList")
    private fun banner(
        popular: SectionState<GameCardModel> = games,
        anticipated: SectionState<GameCardModel> = SectionState.Success((11..20).map(::game)),
        week: SectionState<ReleaseDay> = this.week,
        giveaways: SectionState<Int> = SectionState.Success(listOf(1)),
        events: SectionState<EventCardModel> = this.events,
        giveawayTotal: Int? = 46,
    ) = HomeBanner.from(popular, anticipated, week, giveaways, events, giveawayTotal, coverSeed = 7)

    @Test
    fun waitsForEverySection() {
        assertNull(banner(popular = SectionState.Loading))
        assertNull(banner(anticipated = SectionState.Loading))
        assertNull(banner(week = SectionState.Loading))
        assertNull(banner(giveaways = SectionState.Loading))
        assertNull(banner(events = SectionState.Loading))
        assertNotNull(banner())
    }

    @Test
    fun countsEveryGameOfTheWeekEveryGiveawayAndTheLiveEvents() {
        val banner = assertNotNull(banner())

        assertEquals(9, banner.outThisWeek)
        assertEquals(46, banner.freeGiveaways)
        assertEquals(2, banner.liveEvents)
    }

    @Test
    fun aFailedSectionHasNoCountEvenWhenAnEarlierLoadHadOne() {
        val failed = SectionState.Error(DataError.Network)
        val banner = assertNotNull(banner(giveaways = failed, events = failed))

        assertNull(banner.freeGiveaways)
        assertNull(banner.liveEvents)
    }

    @Test
    fun picksTwoPopularGamesAndOneAnticipatedInRankOrder() {
        repeat(50) { seed ->
            val covers = HomeBanner.pickCovers((1..10).map(::game), (11..20).map(::game), seed)

            assertEquals(listOf(false, false, true), covers.map { it.isAnticipated })
            assertEquals(covers.take(2).sortedBy { it.rank }, covers.take(2))
            covers.forEach { cover ->
                assertEquals(cover.game.id, if (cover.isAnticipated) cover.rank + 10 else cover.rank)
            }
        }
    }

    @Test
    fun aGameWithoutACoverIsNeverPickedButKeepsItsPlace() {
        val popular = listOf(game(1, cover = ""), game(2), game(3))

        val covers = HomeBanner.pickCovers(popular, emptyList(), seed = 1)

        assertEquals(listOf(2, 3), covers.map { it.rank })
    }

    @Test
    fun aGameInBothListsShowsOnceAndAShortListLeavesItsShare() {
        val covers = HomeBanner.pickCovers(listOf(game(1)), listOf(game(1), game(2), game(3)), seed = 3)

        assertEquals(listOf(1, 2, 3), covers.map { it.game.id })
        assertEquals(listOf(false, true, true), covers.map { it.isAnticipated })
    }
}
