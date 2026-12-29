// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A list's visibility on the public profile: private until chosen, and saved with its name in one request. */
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
    fun aRenameAndAVisibilityChosenTogetherAreOneRequestWithBothAndTheVersionRead() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()
            val header = ListHeader(id, "Co-op", null, 0, false)

            repository.saveList(id, header, ListDraft(name = "Second", description = "Notes", isPublic = true)) {}
            advanceUntilIdle()

            assertEquals(listOf("""{"name":"Second","description":"Notes","public":true}"""), patches())
            assertEquals(true, isPublic(id))
        }

    @Test
    fun aChoiceMadeWhileAnotherIsSavedWaitsForItAndTheLastOneStands() =
        test {
            repository.refreshSummary()
            val id = repository.createList("Co-op", null)
            advanceUntilIdle()
            val gate = CompletableDeferred<Unit>()
            backend.gates["PATCH"] = gate

            repository.saveList(id, ListHeader(id, "Co-op", null, 0, false), ListDraft(isPublic = true)) {}
            runCurrent()
            repository.saveList(id, ListHeader(id, "Co-op", null, 0, true), ListDraft(isPublic = false)) {}
            backend.gates.clear()
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf("""{"public":true}""", """{"public":false}"""), patches())
            assertEquals(false, isPublic(id))
        }

    @Test
    fun aListThatIsNotThereIsNotChangedAndTheFormIsToldSo() =
        test {
            repository.refreshSummary()
            var told: ListSave? = null
            val phantom = "00000000-0000-4000-8000-0000000000aa"
            repository.saveList(phantom, ListHeader(phantom, "Co-op", null, 0, false), ListDraft(isPublic = true)) {
                told = it
            }
            advanceUntilIdle()

            assertEquals(ListSave.Gone, told)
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
