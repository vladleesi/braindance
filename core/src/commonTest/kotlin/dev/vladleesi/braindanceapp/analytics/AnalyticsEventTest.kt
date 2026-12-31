// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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
    fun anImportSaysWhereItCameFromAndOnlyRoughlyHowManyGamesItHad() {
        val ranges =
            mapOf(1 to "1-9", 9 to "1-9", 10 to "10-99", 99 to "10-99", 100 to "100-999", 999 to "100-999")
        for ((games, spelling) in ranges + (1_000 to "1000+")) {
            assertEquals(
                "library_import" to mapOf("import_source" to "picks", "games" to spelling),
                AnalyticsEvent.LibraryImport("picks", games).pair(),
                "$games games",
            )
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
    fun aShareNamesTheKindOfPageAndHowItWasShared() {
        val kinds =
            mapOf(
                ShareContent.Game to "game",
                ShareContent.Giveaway to "giveaway",
                ShareContent.Event to "event",
                ShareContent.Games to "games",
                ShareContent.Events to "events",
                ShareContent.List to "list",
                ShareContent.Profile to "profile",
            )
        val methods =
            mapOf(
                ShareMethod.Sheet to "sheet",
                ShareMethod.Copy to "copy",
                ShareMethod.Email to "email",
                ShareMethod.X to "x",
                ShareMethod.Bluesky to "bluesky",
                ShareMethod.Reddit to "reddit",
            )
        assertEquals(ShareContent.entries.toSet(), kinds.keys, "a new kind needs its row here")
        assertEquals(ShareMethod.entries.toSet(), methods.keys, "a new method needs its row here")
        for ((content, kind) in kinds) {
            for ((method, way) in methods) {
                assertEquals(
                    "share" to mapOf("content_type" to kind, "method" to way),
                    AnalyticsEvent.Share(content, method).pair(),
                )
            }
        }
    }

    @Test
    fun anOpenedLinkNamesWhereItWent() {
        val destinations =
            mapOf(
                LinkDestination.Giveaway to "giveaway",
                LinkDestination.Store to "store",
                LinkDestination.GameSite to "game_site",
                LinkDestination.Event to "event",
                LinkDestination.Youtube to "youtube",
                LinkDestination.Discord to "discord",
                LinkDestination.Reddit to "reddit",
                LinkDestination.X to "x",
                LinkDestination.Bluesky to "bluesky",
                LinkDestination.Threads to "threads",
                LinkDestination.Github to "github",
                LinkDestination.Email to "email",
            )
        assertEquals(LinkDestination.entries.toSet(), destinations.keys, "a new destination needs its row here")
        for ((destination, spelling) in destinations) {
            assertEquals("open_link" to mapOf("destination" to spelling), AnalyticsEvent.OpenLink(destination).pair())
        }
    }

    @Test
    fun aNewListHasNoParameterAndWhatBecamePublicNamesItsKind() {
        assertEquals("list_create" to emptyMap(), AnalyticsEvent.ListCreate().pair())
        val contents = mapOf(PublicContent.Profile to "profile", PublicContent.List to "list")
        assertEquals(PublicContent.entries.toSet(), contents.keys, "a new kind needs its row here")
        for ((content, spelling) in contents) {
            assertEquals("make_public" to mapOf("content_type" to spelling), AnalyticsEvent.MakePublic(content).pair())
        }
    }

    @Test
    fun everyEventNameIsShortAndMadeOfLowercaseLettersAndUnderscores() {
        val events =
            listOf(
                AnalyticsEvent.SignUp(LoginMethod.Email),
                AnalyticsEvent.Login(LoginMethod.Email),
                AnalyticsEvent.LibraryAdd(LibraryStatus.Backlog),
                AnalyticsEvent.Search(ResultRange.None),
                AnalyticsEvent.Share(ShareContent.Game, ShareMethod.Copy),
                AnalyticsEvent.OpenLink(LinkDestination.Discord),
                AnalyticsEvent.ListCreate(),
                AnalyticsEvent.MakePublic(PublicContent.List),
                AnalyticsEvent.LibraryImport("picks", 1),
            )
        assertEquals(
            listOf(
                "sign_up",
                "login",
                "library_add",
                "search",
                "share",
                "open_link",
                "list_create",
                "make_public",
                "library_import",
            ),
            events.map { it.name },
        )
        val shape = Regex("[a-z_]{1,40}")
        for (event in events) {
            assertTrue(shape.matches(event.name), event.name)
            for ((name, value) in event.parameters) {
                assertTrue(shape.matches(name) && value.length <= 40, "$name=$value")
            }
        }
    }
}
