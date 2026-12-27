// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.user

import dev.vladleesi.braindanceapp.data.profile.ProfileList
import dev.vladleesi.braindanceapp.navigation.ShareTarget
import dev.vladleesi.braindanceapp.navigation.routes.UserRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
import dev.vladleesi.braindanceapp.navigation.shareUrl
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the visitor's Share button links to on a profile page, which is the same on Android and iOS. */
class UserShareTargetTest {
    private fun list(shortId: String?) =
        ProfileList(LIST_ID, "Co-op", null, 2, LocalDate(2026, 12, 2), emptyList(), shortId)

    private fun link(
        route: UserRoute,
        shownList: ProfileList?,
    ) = userShareTarget(route, "ann_plays", shownList, "Ann")?.shareUrl(ORIGIN)

    @Test
    fun aListIsSharedByTheShortIdItsFirstPageNamedWhateverTheOpenedAddressWas() {
        val short = LIST_ID.take(8)
        // Opened by the whole ID or by 8 characters, the link holds what the page named.
        for (typed in listOf(LIST_ID, short)) {
            assertEquals(
                "$ORIGIN/u/ann_plays/lists/$short",
                link(UserRoute("ann_plays", UserSection.Lists, typed), list(short)),
                typed,
            )
        }
    }

    @Test
    fun aListWithNoShortIdIsSharedByItsWholeIdEvenWhenOpenedByEightCharacters() {
        assertEquals(
            "$ORIGIN/u/ann_plays/lists/$LIST_ID",
            link(UserRoute("ann_plays", UserSection.Lists, LIST_ID.take(8)), list(null)),
        )
    }

    @Test
    fun aListThatHasNotAnsweredHasNoLinkAndNeverOneBuiltFromWhatWasTyped() {
        assertNull(
            userShareTarget(UserRoute("ann_plays", UserSection.Lists, LIST_ID.take(8)), "ann_plays", null, "Ann"),
        )
        assertNull(userShareTarget(UserRoute("ann_plays", UserSection.Lists, LIST_ID), "ann_plays", null, "Ann"))
    }

    @Test
    fun aProfileAndItsPartsKeepTheirOwnLinks() {
        assertEquals("$ORIGIN/u/ann_plays", link(UserRoute("ann_plays"), null))
        assertEquals(
            "$ORIGIN/u/ann_plays/lists",
            link(UserRoute("ann_plays", UserSection.Lists), null),
        )
        assertEquals(
            ShareTarget.UserProfile("ann_plays", UserSection.Games, null, "Ann"),
            userShareTarget(UserRoute("ann_plays", UserSection.Games), "ann_plays", null, "Ann"),
        )
    }
}

private const val ORIGIN = "https://app.example.com"
private const val LIST_ID = "333b5d9e-3314-4bf8-a301-a97167b94107"
