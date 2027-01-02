// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Duration

/**
 * The player's library as screens use it. Reads give pages and facts. Changes return at once: they show in [memory]
 * and post a [notice] immediately, and are sent in the background, newest intent per item winning. A change that fails
 * is taken back and says why in a [LibraryNoticeContent.Failed] notice. Changes finish even when the screen that made
 * them is gone.
 *
 * The types beside it are domain types: the wire models of the backend's library routes (`data/library`) are mapped to
 * them in the repository and never reach a view model.
 *
 * Only what the web and the apps both do is here. Editing a list is not, since the apps save it on the device
 * ([OfflineLibrary]) and the web waits for the server ([RemoteLibraryRepository.saveList]).
 */
@Suppress("TooManyFunctions", "ComplexInterface")
interface LibraryRepository {
    /** Whether anyone is signed in. Everything below needs a signed-in account. */
    val account: StateFlow<AuthState>

    /**
     * Whether the stored session could not be read, such as with a locked Keychain. [account] then stays unknown, so a
     * screen that waits for it would wait for ever: it says so instead and offers [retryAccount].
     */
    val accountUnreadable: StateFlow<Boolean>
    val memory: StateFlow<LibraryMemory>

    /**
     * Whether pages learn from [refreshSummary] that they are behind, as on the web, where only the overview says so.
     * Phones learn it from their store as it syncs, and their pages keep their place.
     */
    val summaryTellsOfChanges: Boolean
    val notice: StateFlow<LibraryNotice?>

    /** Reads the stored session again after it could not be read. */
    fun retryAccount()

    /** Reads the counts and lists again, asking the backend whether they changed. Pass [maxAge] to skip it. */
    suspend fun refreshSummary(maxAge: Duration? = null): LibraryRead<Unit>

    /** Where one game stands and which lists hold it, reused for a minute. */
    suspend fun readGame(gameId: Long): LibraryRead<GameRecord>

    suspend fun shelf(request: ShelfRequest): LibraryRead<LibraryPage<ShelfEntry>>

    suspend fun listGames(request: ListRequest): LibraryRead<ListGamesResult>

    /** Puts the game in the collection with [status], or on the wishlist with [LibraryStatus.Wishlist]. */
    fun setStatus(
        gameId: Long,
        status: LibraryStatus,
    )

    fun removeFromCollection(gameId: Long)

    fun removeFromWishlist(gameId: Long)

    fun setOnList(
        listId: String,
        gameId: Long,
        onList: Boolean,
    )

    /**
     * Makes a list and returns its ID at once. The caller has cleaned [name] and [description] with the rules.
     * [isPublic] shows it on the player's public profile from the start.
     */
    fun createList(
        name: String,
        description: String?,
        isPublic: Boolean = false,
    ): String

    /** Deletes the list for good, so ask first. */
    fun deleteList(listId: String)

    /** Takes back the change that [noticeId] announced, if it is still the latest notice and can be undone. */
    fun undo(noticeId: Int)

    fun dismiss(noticeId: Int)
}
