// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

/** A signed-in repository with one list on the fake server, and the form's way of saving it. */
@OptIn(ExperimentalCoroutinesApi::class)
internal abstract class ListSaveFixture : RepositoryFixture() {
    protected val listId = "00000000-0000-4000-8000-0000000000aa"

    /** What each save told the form, in order. */
    protected val outcomes = mutableListOf<ListSave>()

    /** [outcomes] as text, since an outcome has no equality: `Saved`, or `Changed Theirs/-/private`. */
    protected fun told(): List<String> = outcomes.map { it.text() }

    /** What a save that ended as changed says as text: the list now. */
    protected fun changed(
        name: String,
        description: String? = null,
        isPublic: Boolean = false,
    ) = "Changed $name/${description ?: "-"}/${if (isPublic) "public" else "private"}"

    private fun ListSave.text(): String =
        when (this) {
            ListSave.Saved -> "Saved"
            ListSave.Unknown -> "Unknown"
            ListSave.Gone -> "Gone"
            is ListSave.Rejected -> "Rejected ${if (inName) "name" else "description"}"
            is ListSave.Refused -> "Refused" + if (tooManyRequests) " too many" else ""
            is ListSave.Changed -> changed(now.name, now.description, now.isPublic)
        }

    protected fun listOnServer(
        name: String = "Co-op",
        description: String? = null,
        isPublic: Boolean = false,
        id: String = listId,
    ) {
        backend.lists[id] = mutableMapOf("name" to name, "description" to description, "public" to isPublic.toString())
    }

    /** The server's list, read into the page, with the request log emptied: what a form opens on. */
    protected suspend fun TestScope.openedList(
        name: String = "Co-op",
        description: String? = null,
        isPublic: Boolean = false,
    ) {
        listOnServer(name, description, isPublic)
        repository.refreshSummary()
        advanceUntilIdle()
        backend.seen.clear()
    }

    /** The list as the page shows it now. */
    protected fun shown(id: String = listId): ListHeader {
        val list =
            checkNotNull(
                repository.memory.value.summary
                    ?.lists
                    ?.firstOrNull { it.id == id },
            ) { "not shown" }
        return ListHeader(list.id, list.name, list.description, list.gameCount, list.isPublic)
    }

    /** Whether the fake server holds the list as public. */
    protected fun serverPublic(id: String = listId): Boolean = backend.lists.getValue(id)["public"] == "true"

    protected fun isShownPublic(id: String = listId): Boolean? =
        repository.memory.value.summary
            ?.lists
            ?.firstOrNull { it.id == id }
            ?.isPublic

    protected fun shownName(id: String = listId): String? =
        repository.memory.value.summary
            ?.lists
            ?.firstOrNull { it.id == id }
            ?.name

    /** Saves as the form does, with [saved] as what it showed when it opened, and lets everything run. */
    protected fun TestScope.save(
        draft: ListDraft,
        id: String = listId,
        saved: ListHeader = shown(id),
    ) {
        repository.saveList(id, saved, draft) { outcomes += it }
        advanceUntilIdle()
    }

    /** The requests, as lines such as `PATCH {"name":"Renamed"} if-match "1"`. */
    protected fun log(): List<String> = backend.seen.map { it.line() }

    /** An intercept that loses the answer of each request whose line is one of [calls], applying nothing. */
    protected fun losing(vararg calls: String): (Seen) -> Reply? =
        { call -> if (call.line() in calls) throw FakeLibraryBackend.LostAnswer() else null }

    protected fun Seen.line(): String =
        when {
            path == "v1/me/library/overview" -> "GET overview"
            path.endsWith("/games") && method == "GET" -> "GET list"
            method == "PATCH" -> "PATCH $body" + (ifMatch?.let { " if-match $it" } ?: "")
            else -> method
        }

    protected fun tombstone(): Reply =
        Reply(
            HttpStatusCode.OK,
            """{"list":{"id":"$listId","name":null,"description":null,"game_count":0,"deleted":true,""" +
                """"version":9,"created_at":"2026-12-01T00:00:00Z","updated_at":"2026-12-01T00:00:00Z"},""" +
                """"items":[],"total":0,"next_cursor":null}""",
        )

    protected fun isListRead(call: Seen) = call.method == "GET" && call.path.endsWith("/games")

    protected fun isListWrite(call: Seen) = call.method == "PATCH" && call.path.startsWith("v1/me/lists/")
}
