// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import dev.vladleesi.braindanceapp.navigation.routes.Compilation
import dev.vladleesi.braindanceapp.navigation.routes.CompilationRoute
import dev.vladleesi.braindanceapp.navigation.routes.EventsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.GiveawayDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShareTargetTest {
    @Test
    fun sharedContentLinksToItsCanonicalWebAppAddress() {
        assertEquals("https://app.example.com/games/42", ShareTarget.Game(42, "Game").shareUrl(ORIGIN))
        assertEquals("https://app.example.com/giveaway/7", ShareTarget.Giveaway(7, "Giveaway").shareUrl(ORIGIN))
        assertEquals("https://app.example.com/events/19", ShareTarget.Event(19, "Showcase").shareUrl(ORIGIN))
        assertEquals(
            listOf(
                "https://app.example.com/popular",
                "https://app.example.com/anticipated",
                "https://app.example.com/giveaways",
                "https://app.example.com/all-time",
            ),
            Compilation.entries.map { ShareTarget.CompilationList(it, "List").shareUrl(ORIGIN) },
        )
        assertEquals(
            "https://app.example.com/lists/$LIST_ID",
            ShareTarget.LibraryList(LIST_ID, "Co-op").shareUrl(ORIGIN),
        )
    }

    @Test
    fun aPublicListIsSharedByItsPublicAddressAndAPrivateOneByItsOwnersAddress() {
        assertEquals(
            "https://app.example.com/u/Ann_Plays/lists/$LIST_ID",
            ShareTarget.LibraryList(LIST_ID, "Co-op", publicHandle = "Ann_Plays").shareUrl(ORIGIN),
        )
        assertEquals(
            UserRoute("Ann_Plays", UserSection.Lists, LIST_ID),
            appLinkRoute("https://app.example.com/u/Ann_Plays/lists/$LIST_ID", ORIGIN),
        )
        assertEquals(
            "https://app.example.com/lists/$LIST_ID",
            ShareTarget.LibraryList(LIST_ID, "Co-op", publicHandle = null).shareUrl(ORIGIN),
        )
    }

    @Test
    fun aPublicListIsSharedByItsFirstEightCharactersOrByItsWholeIdWhenAnotherListStartsTheSame() {
        assertEquals(
            "https://app.example.com/u/Ann_Plays/lists/${LIST_ID.take(8)}",
            ShareTarget
                .LibraryList(LIST_ID, "Co-op", publicHandle = "Ann_Plays", publicListId = LIST_ID.take(8))
                .shareUrl(ORIGIN),
        )
        assertEquals(
            UserRoute("Ann_Plays", UserSection.Lists, LIST_ID.take(8)),
            appLinkRoute("https://app.example.com/u/Ann_Plays/lists/${LIST_ID.take(8)}", ORIGIN),
        )
        // With no other id given the whole ID stays, as for every list that is not known to be alone in its start.
        assertEquals(
            "https://app.example.com/u/Ann_Plays/lists/$LIST_ID",
            ShareTarget.LibraryList(LIST_ID, "Co-op", publicHandle = "Ann_Plays").shareUrl(ORIGIN),
        )
    }

    @Test
    fun aPrivateListOrAListOnAProfileThatIsOffIsSharedByItsWholeOwnerAddressWhateverItsShortId() {
        assertEquals(
            "https://app.example.com/lists/$LIST_ID",
            ShareTarget
                .LibraryList(LIST_ID, "Co-op", publicHandle = null, publicListId = LIST_ID.take(8))
                .shareUrl(ORIGIN),
        )
        assertNull(ShareTarget.LibraryList(LIST_ID.take(8), "Co-op").shareUrl(ORIGIN), "no owner address of 8")
    }

    @Test
    fun aVisitorSharesTheShortIdOrWholeIdTheListsPageNamedAndNothingElse() {
        assertEquals(
            "https://app.example.com/u/ann_plays/lists/${LIST_ID.take(8)}",
            ShareTarget.UserProfile("ann_plays", UserSection.Lists, LIST_ID.take(8), "Co-op").shareUrl(ORIGIN),
        )
        assertEquals(
            "https://app.example.com/u/ann_plays/lists/$LIST_ID",
            ShareTarget.UserProfile("ann_plays", UserSection.Lists, LIST_ID, "Co-op").shareUrl(ORIGIN),
        )
        assertEquals(
            "https://app.example.com/u/ann_plays/lists",
            ShareTarget.UserProfile("ann_plays", UserSection.Lists, null, "Ann").shareUrl(ORIGIN),
        )
        assertNull(ShareTarget.UserProfile("ann_plays", UserSection.Lists, "4B1F3A2E", "Co-op").shareUrl(ORIGIN))
        assertNull(ShareTarget.UserProfile("ann_plays", UserSection.Games, LIST_ID.take(8), "Co-op").shareUrl(ORIGIN))
    }

    @Test
    fun everySharedLinkOpensTheSharedScreenInTheApps() {
        val targets =
            listOf(
                ShareTarget.Game(42, "Game"),
                ShareTarget.Giveaway(7, "Giveaway"),
                ShareTarget.Event(19, "Showcase"),
                ShareTarget.LibraryList(LIST_ID, "Co-op"),
            ) +
                Compilation.entries.map { ShareTarget.CompilationList(it, "List") }
        val expected =
            listOf(GameDetailsRoute(42), GiveawayDetailsRoute(7), EventsRoute(19), LibraryListRoute(LIST_ID)) +
                Compilation.entries.map(::CompilationRoute)
        assertEquals(expected, targets.map { appLinkRoute(it.shareUrl(ORIGIN), ORIGIN) })
    }

    @Test
    fun contentWithoutAValidAddressHasNoLink() {
        // The apps reject these IDs, so the link would open nothing; no share button is offered for them.
        assertNull(ShareTarget.Game(0, "Game").shareUrl(ORIGIN))
        assertNull(ShareTarget.Game(-1, "Game").shareUrl(ORIGIN))
        assertNull(ShareTarget.Giveaway(0, "Giveaway").shareUrl(ORIGIN))
        assertNull(ShareTarget.Event(-1, "Showcase").shareUrl(ORIGIN))
        assertNull(ShareTarget.LibraryList("not-a-list", "Co-op").shareUrl(ORIGIN))
    }

    @Test
    fun theNameNeverChangesTheLink() {
        // Names come from the API and go only into the message text, never into the address.
        val name = "Name/../../evil?x=1#y"
        assertEquals("https://app.example.com/games/42", ShareTarget.Game(42, name).shareUrl(ORIGIN))
    }
}

private const val ORIGIN = "https://app.example.com"
private const val LIST_ID = "333b5d9e-3314-4bf8-a301-a97167b94107"
