// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.material.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.data.library.LibraryFailure
import dev.vladleesi.braindanceapp.data.library.LibraryNoticeContent
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import kotlin.test.Test
import kotlin.test.assertEquals

/** Every notice and every failure says what the web app's toast says, word for word (C3-12). */
@OptIn(ExperimentalTestApi::class)
class LibraryNoticeCopyTest {
    private val cases: List<Pair<LibraryNoticeContent, String>> =
        listOf(
            LibraryNoticeContent.AddedToStatus(LibraryStatus.Playing) to "Added to Playing",
            LibraryNoticeContent.AddedToStatus(LibraryStatus.Dropped) to "Added to Dropped",
            LibraryNoticeContent.MovedToStatus(LibraryStatus.Completed) to "Moved to Completed",
            LibraryNoticeContent.MovedFromWishlist(LibraryStatus.Backlog) to "Moved from wishlist to Backlog",
            LibraryNoticeContent.AddedToWishlist to "Added to your wishlist",
            LibraryNoticeContent.RemovedFromWishlist to "Removed from your wishlist",
            LibraryNoticeContent.RemovedFromCollection to "Removed from your collection",
            LibraryNoticeContent.AddedToList("id", "Co-op") to "Added to Co-op",
            LibraryNoticeContent.RemovedFromList("Co-op") to "Removed from Co-op",
            LibraryNoticeContent.ListDeleted("Co-op") to "Deleted “Co-op”",
            LibraryNoticeContent.Failed(
                LibraryFailure.Network,
            ) to "Couldn't save. Check your connection and try again.",
            LibraryNoticeContent.Failed(LibraryFailure.TooManyRequests) to
                "Too many changes at once. Try again in a moment.",
            LibraryNoticeContent.Failed(
                LibraryFailure.Unavailable,
            ) to "Couldn't save right now. Try again in a moment.",
            LibraryNoticeContent.Failed(LibraryFailure.Other) to "Couldn't save right now. Try again in a moment.",
            LibraryNoticeContent.Failed(LibraryFailure.ChangeNotSaved) to "This change couldn't be saved.",
            LibraryNoticeContent.Failed(LibraryFailure.GameNotAddable) to "This game can't be added.",
            LibraryNoticeContent.Failed(LibraryFailure.ListGone) to "This list no longer exists.",
            LibraryNoticeContent.Failed(LibraryFailure.LibraryFull(5000)) to
                "Your library is full (5,000 games). Remove a game to add another.",
            LibraryNoticeContent.Failed(LibraryFailure.LibraryFull(null)) to
                "Your library is full. Remove a game to add another.",
            LibraryNoticeContent.Failed(LibraryFailure.ListFull("Co-op", 1200)) to "Co-op is full (1,200 games).",
            LibraryNoticeContent.Failed(LibraryFailure.ListFull(null, 500)) to "This list is full (500 games).",
            LibraryNoticeContent.Failed(LibraryFailure.ListFull("Co-op", null)) to "Co-op is full.",
            LibraryNoticeContent.Failed(LibraryFailure.ListFull(null, null)) to "This list is full.",
            LibraryNoticeContent.Failed(LibraryFailure.ListItemsFull(5000)) to
                "Your lists hold 5,000 games in all, the most they can. Remove some to add more.",
            LibraryNoticeContent.Failed(LibraryFailure.ListItemsFull(null)) to
                "Your lists are full. Remove some games to add more.",
            LibraryNoticeContent.Failed(LibraryFailure.ListLimit(50)) to
                "You have 50 lists, the most you can have. Delete one to make another.",
            LibraryNoticeContent.Failed(LibraryFailure.ListLimit(null)) to
                "You have as many lists as you can. Delete one to make another.",
        )

    @Test
    fun everyNoticeAndFailureHasItsExactCopy() =
        runComposeUiTest {
            val spoken = mutableListOf<String>()
            setContent {
                for ((content, _) in cases) {
                    val words = content.text()
                    spoken += words
                    Text(words)
                }
            }
            waitForIdle()
            assertEquals(cases.map { it.second }, spoken)
        }
}
