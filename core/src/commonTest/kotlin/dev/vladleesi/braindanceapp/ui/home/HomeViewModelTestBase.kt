// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.home

import dev.vladleesi.braindanceapp.data.games.GamesRemote
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRemote
import dev.vladleesi.braindanceapp.data.giveaways.GamerPowerRepo
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.testing.mockBackendClient
import dev.vladleesi.braindanceapp.ui.common.GameCardModel
import dev.vladleesi.braindanceapp.ui.common.SectionState
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** What Home's view model tests share: a view model on the mock backend, and a clock that follows virtual time. */
abstract class HomeViewModelTestBase : ViewModelTest() {
    protected fun viewModel(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): HomeViewModel = rawViewModel(handler = handler)

    /** Keeps the week's cards computed, as a screen does. Its ticks never end, so tests advance time instead. */
    protected fun TestScope.watch(viewModel: HomeViewModel) {
        backgroundScope.launch { viewModel.releasingThisWeek.collect {} }
    }

    protected fun rawViewModel(
        clock: Clock = Clock.System,
        zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): HomeViewModel {
        val client = mockBackendClient(dispatcher, handler)
        return HomeViewModel(HomeRepo(GamesRemote(client)), GamerPowerRepo(GamerPowerRemote(client)), clock, zone)
    }

    protected fun SectionState<GameCardModel>.cardTitles() =
        assertIs<SectionState.Success<GameCardModel>>(this).items.map { it.title }

    protected fun midnightUtc(date: LocalDate) = date.atStartOfDayIn(TimeZone.UTC)

    protected fun weekFeedJson(vararg releases: Pair<Int, LocalDate>) =
        releases.joinToString(",", "[", "]") { (id, releaseDay) ->
            """{"id":$id,"name":"G$id","first_release_date":${midnightUtc(releaseDay).epochSeconds}}"""
        }

    /** A clock that starts at [start] and moves with the test's virtual time. */
    protected fun TestScope.clockFrom(start: Instant) =
        object : Clock {
            override fun now(): Instant = start + testScheduler.currentTime.milliseconds
        }

    protected fun TestScope.collectWeek(viewModel: HomeViewModel): List<SectionState<ReleaseDay>> {
        val seen = mutableListOf<SectionState<ReleaseDay>>()
        backgroundScope.launch { viewModel.releasingThisWeek.collect { seen += it } }
        return seen
    }

    /** Each day as how far it is from today and the IDs of the games it shows. */
    protected fun SectionState<ReleaseDay>.days() =
        assertIs<SectionState.Success<ReleaseDay>>(this).items.map { day ->
            day.daysFromToday to day.games.map { it.id }
        }
}
