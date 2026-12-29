// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What the library reports about lists: one `list_create` when the server confirmed a new list and one `make_public`
 * when the server confirmed that a list that was not public became public. Nothing is reported for a press, a refusal,
 * a list that was public already, or a list turned private.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class RemoteLibraryRepositoryListAnalyticsTest : RepositoryFixture() {
    private val created = "list_create" to emptyMap<String, String>()
    private val madePublic = "make_public" to mapOf("content_type" to "list")

    private fun reported() = analytics.reported

    private fun isCreation(call: Seen) = call.method == "POST" && call.path.endsWith("/lists")

    private fun listHeader(
        id: String,
        isPublic: Boolean,
    ) = ListHeader(id, "Co-op", null, 0, isPublic)

    /** Saves as the form does, from the list as the page shows it now. */
    private fun save(
        id: String,
        draft: ListDraft,
    ) {
        val list =
            checkNotNull(
                repository.memory.value.summary
                    ?.lists
                    ?.firstOrNull { it.id == id },
            )
        repository.saveList(id, ListHeader(id, list.name, list.description, list.gameCount, list.isPublic), draft) {}
    }

    private fun patches() = backend.seen.filter { it.method == "PATCH" }.map { it.body.toString() }

    @Test
    fun aConfirmedNewListIsReportedOnceAndNotBeforeTheAnswer() =
        test {
            repository.refreshSummary()
            val gate = CompletableDeferred<Unit>()
            backend.gates["POST"] = gate

            repository.createList("Co-op", null)
            runCurrent()
            assertEquals(emptyList(), reported(), "the press is not the confirmation")

            backend.gates.clear()
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(created), reported())
        }

    @Test
    fun eachNewListIsReportedOnceEvenWithoutTheOverviewRead() =
        test {
            repository.createList("Co-op", null)
            repository.createList("Backlog", null)
            advanceUntilIdle()

            assertEquals(listOf(created, created), reported())
        }

    @Test
    fun aListTheServerRefusedReportsNothing() =
        test {
            repository.refreshSummary()
            backend.intercept = { call ->
                FakeLibraryBackend.error(HttpStatusCode.UnprocessableEntity, "invalid").takeIf { isCreation(call) }
            }

            repository.createList("Co-op", null)
            advanceUntilIdle()

            assertEquals(emptyList(), reported())
        }

    @Test
    fun aListWhoseAnswerWasLostAndSentAgainIsReportedOnce() =
        test {
            repository.refreshSummary()
            var lost = false
            backend.intercept = { call ->
                if (isCreation(call) && !lost) {
                    lost = true
                    // The list reached the server, only the answer did not come back.
                    val id = checkNotNull(call.body).getValue("id").jsonPrimitive.content
                    backend.lists[id] = mutableMapOf("name" to "Co-op", "description" to null, "public" to "false")
                    throw FakeLibraryBackend.LostAnswer()
                }
                null
            }

            repository.createList("Co-op", null)
            advanceUntilIdle()

            assertEquals(2, backend.seen.count(::isCreation), "the creation was sent again")
            assertEquals(listOf(created), reported())
        }

    @Test
    fun aListWhoseAnswerCameAfterTheAccountChangedReportsNothing() =
        test {
            repository.refreshSummary()
            val gate = CompletableDeferred<Unit>()
            backend.gates["POST"] = gate
            repository.createList("Co-op", null)
            runCurrent()

            session.value = AuthState.SignedOut
            repository.sessionEnded()
            backend.gates.clear()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(emptyList(), reported())
        }

    @Test
    fun aListMadePublicTogetherWithItsCreationReportsBothEventsOnceEach() =
        test {
            repository.refreshSummary()

            val id = repository.createList("Co-op", null, isPublic = true)
            advanceUntilIdle()

            assertEquals(listOf(created, madePublic), reported())
            assertEquals(emptyList(), patches(), "the choice joined the request that made the list")
            assertEquals(
                "true",
                backend.seen
                    .first(::isCreation)
                    .body
                    ?.get("public")
                    ?.jsonPrimitive
                    ?.content,
            )
        }

    @Test
    fun aListMadePublicTogetherWithItsCreationBeforeTheOverviewWasReadIsReportedToo() =
        test {
            val id = repository.createList("Co-op", null, isPublic = true)
            advanceUntilIdle()

            assertEquals(listOf(created, madePublic), reported())
        }

    @Test
    fun aConfirmedChoiceIsReportedNotBeforeTheAnswerAndAChoiceTakenBackIsNot() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()
            analytics.clear()
            val gate = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = gate

            save(id, ListDraft(isPublic = true))
            runCurrent()
            assertEquals(emptyList(), reported(), "the press is not the confirmation")
            backend.gates.clear()
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(listOf(madePublic), reported())

            save(id, ListDraft(isPublic = false))
            advanceUntilIdle()
            assertEquals(listOf(madePublic), reported(), "turning it off is no news")
        }

    @Test
    fun onThenOffBeforeTheFirstAnswerReportsTheConfirmedOnAndNotTheOff() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()
            analytics.clear()
            val gate = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = gate

            // A form that was closed and opened again saves behind the first, which is still on its way.
            repository.saveList(id, listHeader(id, isPublic = false), ListDraft(isPublic = true)) {}
            runCurrent()
            repository.saveList(id, listHeader(id, isPublic = true), ListDraft(isPublic = false)) {}
            backend.gates.clear()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf("""{"public":true}""", """{"public":false}"""), patches())
            assertEquals(listOf(madePublic), reported())

            save(id, ListDraft(isPublic = true))
            advanceUntilIdle()
            assertEquals(listOf(madePublic, madePublic), reported(), "private again, so public is news again")
        }

    @Test
    fun aListThatWasPublicAlreadyReportsNothingWhenItIsSetPublicAgain() =
        test {
            val id = "00000000-0000-4000-8000-0000000000bb"
            backend.lists[id] = mutableMapOf("name" to "Shared", "description" to null, "public" to "true")
            repository.refreshSummary()

            save(id, ListDraft(isPublic = true))
            advanceUntilIdle()
            save(id, ListDraft(name = "Renamed"))
            advanceUntilIdle()

            assertEquals(listOf("""{"name":"Renamed"}"""), patches(), "public already: nothing to send for it")
            assertEquals(emptyList(), reported())
        }

    @Test
    fun aChoiceTheServerRefusedReportsNothing() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()
            analytics.clear()
            backend.intercept = { call ->
                FakeLibraryBackend.error(HttpStatusCode.ServiceUnavailable, "library_busy").takeIf {
                    call.method == "PATCH"
                }
            }

            save(id, ListDraft(isPublic = true))
            advanceUntilIdle()

            assertEquals(emptyList(), reported())
        }

    @Test
    fun aChoiceWhoseAnswerCameAfterTheAccountChangedReportsNothing() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()
            analytics.clear()
            val gate = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = gate
            save(id, ListDraft(isPublic = true))
            runCurrent()

            session.value = AuthState.SignedOut
            repository.sessionEnded()
            backend.gates.clear()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(emptyList(), reported())
        }

    @Test
    fun aRenameAndADeleteReportNothing() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()
            analytics.clear()

            save(id, ListDraft(name = "Renamed", description = "Notes"))
            advanceUntilIdle()
            repository.deleteList(id)
            advanceUntilIdle()

            assertEquals(emptyList(), reported())
        }
}
