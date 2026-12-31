// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

private const val LIST = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"
private const val OTHER = 8L
private const val OVERVIEW = "GET v1/me/library/overview"

/**
 * An overview read while a change is on its way may or may not count it. No sum moves its counts, and once the change
 * is done the overview is read again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class LibraryCountsDuringChangesTest : RepositoryFixture() {
    private fun overviewReads() = backend.requestsLike(OVERVIEW).size

    private fun summary() = checkNotNull(repository.memory.value.summary)

    private fun listCount() = summary().lists.single().gameCount

    private fun playingAndBacklog() =
        (summary().counts[LibraryStatus.Playing] ?: 0) to (summary().counts[LibraryStatus.Backlog] ?: 0)

    private suspend fun TestScope.libraryWithAList(vararg onList: Long) {
        backend.statuses[GAME] = "backlog"
        backend.statuses[OTHER] = "backlog"
        backend.lists[LIST] = mutableMapOf("name" to "Co-op", "description" to null)
        backend.members[LIST] = onList.toMutableSet()
        repository.refreshSummary()
        known()
    }

    private fun held(method: String) = CompletableDeferred<Unit>().also { backend.answerGates[method] = it }

    private fun TestScope.readOverview() {
        backgroundScope.launch { repository.refreshSummary() }
        runCurrent()
    }

    @Test
    fun aGamePutOnAListIsCountedOnce() =
        test {
            libraryWithAList()
            val answer = held("POST v1/me/lists")
            repository.setOnList(LIST, GAME, onList = true)
            runCurrent()

            readOverview()
            assertEquals(1, listCount(), "while the change is on its way")
            answer.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, listCount())
        }

    @Test
    fun aGameTakenOffAListIsCountedOnce() =
        test {
            libraryWithAList(GAME, OTHER)
            val answer = held("DELETE v1/me/lists")
            repository.setOnList(LIST, GAME, onList = false)
            runCurrent()
            readOverview()
            assertEquals(1, listCount(), "while the change is on its way")

            // The read that follows is held, so what shows now is what the confirmed change left.
            val after = held(OVERVIEW)
            answer.complete(Unit)
            runCurrent()
            assertEquals(1, listCount(), "once the change is confirmed")
            after.complete(Unit)
            advanceUntilIdle()

            assertEquals(1, listCount())
        }

    @Test
    fun aGameReadBesideSuchAnOverviewMovesNoCount() =
        test {
            libraryWithAList()
            val answer = held("PATCH")
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            readOverview()

            time += 61.seconds
            known()

            assertEquals(1 to 1, playingAndBacklog())
            answer.complete(Unit)
            advanceUntilIdle()
            assertEquals(1 to 1, playingAndBacklog())
        }

    @Test
    fun aRefusedRemovalFromAnOldPictureReadsTheCountsAndAddsNothingUp() =
        test {
            backend.statuses[GAME] = "wishlist"
            repository.refreshSummary()
            known()
            // Another tab moves the game to Backlog, and this page reads its overview again.
            backend.changedElsewhere(GAME, "backlog")
            repository.refreshSummary()
            backend.intercept = { call ->
                val current = "\"s${backend.etag}\""
                Reply(HttpStatusCode.NotModified, "", mapOf("ETag" to current))
                    .takeIf { call.ifNoneMatch == current && call.path.endsWith("overview") }
            }
            val sentBefore = backend.seen.size
            val overviewsBefore = overviewReads()

            repository.removeFromWishlist(GAME)
            advanceUntilIdle()

            assertEquals(emptyList(), backend.seen.drop(sentBefore).filter { it.method != "GET" })
            assertEquals(overviewsBefore + 1, overviewReads())
            assertEquals(0 to 1, summary().wishlistCount to summary().counts[LibraryStatus.Backlog])
            repository.refreshSummary()
            assertEquals(0 to 1, summary().wishlistCount to summary().counts[LibraryStatus.Backlog])
        }

    @Test
    fun removingAGameThatIsGoneAlreadyReadsTheCountsAndAddsNothingUp() =
        test {
            backend.statuses[GAME] = "wishlist"
            backend.statuses[OTHER] = "wishlist"
            repository.refreshSummary()
            known()
            backend.removedElsewhere(GAME)
            repository.refreshSummary()
            val sentBefore = backend.seen.size
            val overviewsBefore = overviewReads()

            repository.removeFromWishlist(GAME)
            advanceUntilIdle()

            assertEquals(emptyList(), backend.seen.drop(sentBefore).filter { it.method != "GET" })
            assertEquals(overviewsBefore + 1, overviewReads())
            assertEquals(1, summary().wishlistCount)
        }

    @Test
    fun aLostAnswerAboutAGameMovedElsewhereAddsNothingUp() =
        test {
            backend.statuses[GAME] = "wishlist"
            repository.refreshSummary()
            known()
            backend.changedElsewhere(GAME, "backlog")
            repository.refreshSummary()
            backend.intercept = { call ->
                if (call.path == "v1/me/library/$GAME") throw IOException("The answer was lost")
                null
            }
            val overviewsBefore = overviewReads()

            repository.removeFromWishlist(GAME)
            advanceUntilIdle()

            assertEquals(overviewsBefore + 1, overviewReads())
            assertEquals(0 to 1, summary().wishlistCount to summary().counts[LibraryStatus.Backlog])
        }

    @Test
    fun aLostAnswerAboutAGameTakenOffAListElsewhereAddsNothingUp() =
        test {
            libraryWithAList(GAME, OTHER)
            backend.members.getValue(LIST) -= GAME
            backend.etag += 1
            repository.refreshSummary()
            backend.intercept = { call ->
                if (call.method == "DELETE") throw IOException("The answer was lost")
                null
            }
            val overviewsBefore = overviewReads()

            repository.setOnList(LIST, GAME, onList = false)
            advanceUntilIdle()

            assertEquals(overviewsBefore + 1, overviewReads())
            assertEquals(1, listCount())
        }

    @Test
    fun aRefusedChangeIsFollowedByOneReadToo() =
        test {
            libraryWithAList()
            val sent = CompletableDeferred<Unit>().also { backend.gates["PATCH"] = it }
            backend.intercept = { call ->
                FakeLibraryBackend
                    .error(HttpStatusCode.BadRequest, "invalid_parameter")
                    .takeIf { call.method == "PATCH" }
            }
            repository.setStatus(GAME, LibraryStatus.Playing)
            runCurrent()
            backend.changedElsewhere(OTHER, "completed")
            readOverview()
            val before = overviewReads()

            sent.complete(Unit)
            advanceUntilIdle()

            assertEquals(before + 1, overviewReads())
            assertEquals(0 to 1, playingAndBacklog())
        }
}
