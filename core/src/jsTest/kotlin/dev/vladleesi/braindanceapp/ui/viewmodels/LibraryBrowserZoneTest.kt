// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.viewmodels

import dev.vladleesi.braindanceapp.data.repository.FakeLibraryRepository
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryPage
import dev.vladleesi.braindanceapp.data.repository.LibraryRead
import dev.vladleesi.braindanceapp.data.repository.ListEntry
import dev.vladleesi.braindanceapp.data.repository.ListGamesResult
import dev.vladleesi.braindanceapp.data.repository.ListHeader
import dev.vladleesi.braindanceapp.data.repository.ShelfEntry
import dev.vladleesi.braindanceapp.navigation.routes.LibrarySection
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.utils.currentLocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.js.Date
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant

private const val LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"

/**
 * The zone the library view models use when nothing injects one, against the browser's own clock. Every other test
 * injects a zone, so only these see the production default. They are sharp in any zone but UTC: the two instants are
 * on different days in UTC and in a zone west of it, or in one three or more hours east of it. The build pins the
 * browser to Kolkata, so they are sharp on every machine ([theBuildPinsTheBrowserToKolkata]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryBrowserZoneTest : ViewModelTest() {
    private val instants =
        listOf(
            Instant.parse("2026-12-15T03:00:00.123456Z"),
            Instant.parse("2026-12-14T21:00:00.123456Z"),
        )

    /** The day the browser itself says [moment] is, in its own zone. */
    private fun browserDay(moment: Instant): LocalDate {
        val date = Date(moment.toEpochMilliseconds().toDouble())
        return LocalDate(date.getFullYear(), date.getMonth() + 1, date.getDate())
    }

    @Test
    fun theShelfsDefaultZoneIsTheBrowsersZone() =
        runTest(dispatcher) {
            val repository = FakeLibraryRepository()
            repository.shelfPage = {
                val entries =
                    instants.mapIndexed { index, moment ->
                        ShelfEntry(index + 1L, GameStanding.OnWishlist, null, moment, readSequence = 0)
                    }
                LibraryRead.Value(LibraryPage(entries, entries.size, null))
            }
            val library = LibraryViewModel(LibrarySection.Wishlist, repository)
            library.load()
            advanceUntilIdle()
            val shown =
                library.state.value.pager
                    ?.items
                    .orEmpty()
                    .map { it.addedOn }
            assertEquals(instants.map(::browserDay), shown)
        }

    @Test
    fun aListsDefaultZoneIsTheBrowsersZone() =
        runTest(dispatcher) {
            val repository = FakeLibraryRepository()
            repository.listPage = {
                val entries =
                    instants.mapIndexed { index, moment ->
                        ListEntry(index + 1L, GameStanding.NotInLibrary, null, moment, readSequence = 0)
                    }
                LibraryRead.Value(
                    ListGamesResult(
                        ListHeader(LIST, "Co-op", null, entries.size),
                        LibraryPage(entries, entries.size, null),
                    ),
                )
            }
            val list = LibraryListViewModel(LIST, repository)
            list.load()
            advanceUntilIdle()
            val shown =
                list.state.value.pager.items
                    .map { it.addedOn }
            assertEquals(instants.map(::browserDay), shown)
        }

    @Test
    fun theBuildPinsTheBrowserToKolkata() {
        // core/build.gradle.kts sets TZ=Asia/Kolkata for the Karma run. Without it this is the machine's zone, which is
        // UTC on a CI runner, and the tests above could not tell the default zone from UTC there.
        assertEquals(-(5 * 60 + 30), Date().getTimezoneOffset().toInt())
    }

    @Test
    fun todayIsTheBrowsersDayAtAnyMoment() {
        for (moment in instants) {
            val clock =
                object : Clock {
                    override fun now(): Instant = moment
                }
            assertEquals(browserDay(moment), currentLocalDate(clock), "at $moment")
        }
    }
}
