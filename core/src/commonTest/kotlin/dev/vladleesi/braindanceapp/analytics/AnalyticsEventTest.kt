// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class AnalyticsEventTest {
    private fun AnalyticsEvent.pair() = name to parameters

    @Test
    fun signUpAndLoginNameTheirMethodWithTheFourSpellings() {
        val methods =
            mapOf(
                "google" to LoginMethod.Google,
                "apple" to LoginMethod.Apple,
                "email" to LoginMethod.Email,
                "passkey" to LoginMethod.Passkey,
            )
        for ((spelling, method) in methods) {
            assertEquals("sign_up" to mapOf("method" to spelling), AnalyticsEvent.SignUp(method).pair())
            assertEquals("login" to mapOf("method" to spelling), AnalyticsEvent.Login(method).pair())
        }
        assertEquals(LoginMethod.entries.toSet(), methods.values.toSet(), "a new method needs its row here")
    }

    @Test
    fun aLibraryAddNamesTheStatusTheLibraryUses() {
        val expected =
            mapOf(
                LibraryStatus.Playing to "playing",
                LibraryStatus.Completed to "completed",
                LibraryStatus.Backlog to "backlog",
                LibraryStatus.Paused to "paused",
                LibraryStatus.Dropped to "dropped",
                LibraryStatus.Wishlist to "wishlist",
            )
        assertEquals(LibraryStatus.entries.toSet(), expected.keys, "a new status needs its row here")
        for ((status, spelling) in expected) {
            assertEquals("library_add" to mapOf("status" to spelling), AnalyticsEvent.LibraryAdd(status).pair())
        }
    }

    @Test
    fun aSearchReportsOnlyHowManyResultsInThreeRanges() {
        val ranges = mapOf(-1 to "0", 0 to "0", 1 to "1-9", 9 to "1-9", 10 to "10+", 20 to "10+", 1_000 to "10+")
        for ((count, spelling) in ranges) {
            assertEquals(
                "search" to mapOf("results" to spelling),
                AnalyticsEvent.Search(ResultRange.forCount(count)).pair(),
                "$count results",
            )
        }
    }

    @Test
    fun theEventNamesAreTheFourTheCampaignAsksFor() {
        val names =
            listOf(
                AnalyticsEvent.SignUp(LoginMethod.Email),
                AnalyticsEvent.Login(LoginMethod.Email),
                AnalyticsEvent.LibraryAdd(LibraryStatus.Backlog),
                AnalyticsEvent.Search(ResultRange.None),
            ).map { it.name }
        assertEquals(listOf("sign_up", "login", "library_add", "search"), names)
    }
}
