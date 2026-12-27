// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A list's visibility on the public profile: private until chosen, shown at once, saved alone, and taken back. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ListVisibilityTest : RepositoryFixture() {
    private fun isPublic(id: String) =
        repository.memory.value.summary
            ?.lists
            ?.firstOrNull { it.id == id }
            ?.isPublic

    private fun patches() = backend.seen.filter { it.method == "PATCH" }.map { it.body.toString() }

    @Test
    fun aNewListIsPrivateAndTheRequestDoesNotSayOtherwise() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()

            assertEquals(false, isPublic(id))
            val created = backend.seen.first { it.method == "POST" && it.path.endsWith("/lists") }
            assertNull(created.body?.get("public"), "a list made without a choice sends none")
        }

    @Test
    fun theChoiceShowsAtOnceAndGoesOutAsThatFieldAlone() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()
            val gate = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = gate

            repository.setListPublic(id, true)
            runCurrent()
            assertEquals(true, isPublic(id), "on before the backend answers")

            backend.gates.clear()
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf("""{"public":true}"""), patches())
            assertEquals(true, isPublic(id))
        }

    @Test
    fun aRenameDoesNotSendTheVisibilityAndTheVisibilityDoesNotSendTheName() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()

            repository.editList(id, "Renamed", null)
            advanceUntilIdle()
            repository.setListPublic(id, true)
            advanceUntilIdle()

            assertEquals(listOf("""{"name":"Renamed","description":null}""", """{"public":true}"""), patches())
        }

    @Test
    fun aRenameAndAVisibilityChosenTogetherAreOneRequestWithBoth() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()
            val gate = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = gate
            repository.editList(id, "First", null)
            runCurrent()

            // These two arrive while the first request is held, so they merge into the next one.
            repository.editList(id, "Second", "Notes")
            repository.setListPublic(id, true)
            backend.gates.clear()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(
                listOf(
                    """{"name":"First","description":null}""",
                    """{"name":"Second","description":"Notes","public":true}""",
                ),
                patches(),
            )
            assertEquals(true, isPublic(id))
        }

    @Test
    fun theLastChoiceWinsWhenTheSwitchIsTappedWhileSaving() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()
            val gate = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = gate

            repository.setListPublic(id, true)
            runCurrent()
            repository.setListPublic(id, false)
            repository.setListPublic(id, true)
            repository.setListPublic(id, false)
            assertEquals(false, isPublic(id))
            backend.gates.clear()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf("""{"public":true}""", """{"public":false}"""), patches())
            assertEquals(false, isPublic(id))
        }

    @Test
    fun aRefusedChoiceIsTakenBackWithAFailedNotice() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()
            backend.intercept = { call ->
                FakeLibraryBackend.error(HttpStatusCode.ServiceUnavailable, "library_busy").takeIf {
                    call.method ==
                        "PATCH"
                }
            }

            repository.setListPublic(id, true)
            advanceUntilIdle()

            assertEquals(false, isPublic(id))
            assertEquals(LibraryNoticeContent.Failed(LibraryFailure.Unavailable), noticeContent())
        }

    @Test
    fun aListThatIsNotThereIsNotChanged() =
        test {
            repository.refreshSummary()
            repository.setListPublic("00000000-0000-4000-8000-0000000000aa", true)
            advanceUntilIdle()

            assertEquals(emptyList(), patches())
        }

    @Test
    fun theOverviewReadsWhatTheServerHolds() =
        test {
            backend.lists["00000000-0000-4000-8000-0000000000bb"] =
                mutableMapOf("name" to "Shared", "description" to null, "public" to "true")
            backend.lists["00000000-0000-4000-8000-0000000000cc"] =
                mutableMapOf("name" to "Mine", "description" to null, "public" to "false")
            repository.refreshSummary()

            assertEquals(true, isPublic("00000000-0000-4000-8000-0000000000bb"))
            assertEquals(false, isPublic("00000000-0000-4000-8000-0000000000cc"))
        }
}
