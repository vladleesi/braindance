// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.LibraryCaps
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibrarySummary
import dev.vladleesi.braindanceapp.data.library.ListSummary
import dev.vladleesi.braindanceapp.navigation.shareUrl
import dev.vladleesi.braindanceapp.ui.common.PagerMore
import dev.vladleesi.braindanceapp.ui.common.PagerPhase
import dev.vladleesi.braindanceapp.ui.common.PagerState
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the owner's Share button links to on a list's page, which is the same on Android and iOS. */
class LibraryListShareTargetTest {
    private fun list(
        id: String,
        isPublic: Boolean,
    ) = ListSummary(id, "List", null, 0, emptyList(), isPublic)

    private fun state(
        publicHandle: String?,
        summary: LibrarySummary?,
    ) = LibraryListState(
        account = LibraryAccount.SignedIn,
        listId = LIST_ID,
        header = null,
        summary = summary,
        notFound = false,
        pager =
            PagerState(
                LibrarySort.Added,
                "",
                null,
                PagerPhase.Ready,
                emptyList(),
                0,
                PagerMore.None,
                reloading = false,
                reloadFailed = false,
            ),
        publicHandle = publicHandle,
    )

    private fun summaryOf(vararg lists: ListSummary) =
        LibrarySummary(
            emptyMap(),
            0,
            0,
            lists.toList(),
            LibraryCaps(games = 5000, lists = 50, gamesPerList = 500, listGamesTotal = 5000),
        )

    private fun link(state: LibraryListState) = state.shareTarget("List").shareUrl(ORIGIN)

    @Test
    fun aPublicListOnAPublicProfileIsSharedByItsFirstEightCharactersWhenItIsAloneInThem() {
        val alone = summaryOf(list(LIST_ID, true), list(OTHER_ID, false))
        assertEquals("$ORIGIN/u/ann_plays/lists/${LIST_ID.take(8)}", link(state("ann_plays", alone)))
    }

    @Test
    fun aListSharingItsStartWithAPublicOrPrivateListIsSharedByItsWholeId() {
        for (isPublic in listOf(true, false)) {
            val shared = summaryOf(list(LIST_ID, true), list(SAME_START_ID, isPublic))
            assertEquals("$ORIGIN/u/ann_plays/lists/$LIST_ID", link(state("ann_plays", shared)), "public: $isPublic")
        }
    }

    @Test
    fun anOverviewThatIsNotKnownYetSharesTheWholeId() {
        assertEquals("$ORIGIN/u/ann_plays/lists/$LIST_ID", link(state("ann_plays", null)))
    }

    @Test
    fun aPrivateListOrAProfileThatIsOffOrHiddenIsSharedByTheOwnersWholeAddress() {
        val alone = summaryOf(list(LIST_ID, false))
        assertEquals("$ORIGIN/lists/$LIST_ID", link(state(null, alone)))
        assertEquals("$ORIGIN/lists/$LIST_ID", link(state(null, null)))
    }
}

private const val ORIGIN = "https://app.example.com"
private const val LIST_ID = "333b5d9e-3314-4bf8-a301-a97167b94107"
private const val OTHER_ID = "aa11bb22-3314-4bf8-a301-a97167b94107"
private const val SAME_START_ID = "333b5d9e-0000-4bf8-a301-a97167b94107"
