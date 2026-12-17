// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.repository

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.utils.formatShortDate
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format.MonthNames

// What screens know about the player's library. These are domain types: the wire models of the backend's library
// routes (data/library) are mapped to them in the repository and never reach a view model.

/** How exactly a release date is known. A date is the start of its period. */
enum class ReleasePrecision {
    Day,
    Month,
    Quarter,
    Year,
}

/** A release date and how exactly it is known. */
data class ReleaseDate(
    val date: LocalDate,
    val precision: ReleasePrecision,
)

private const val MONTHS_PER_QUARTER = 3

/** The date as its precision knows it: "Oct 29, 2026", "Oct 2026", "Q4 2026", or "2026". */
fun ReleaseDate.label(): String =
    when (precision) {
        ReleasePrecision.Day -> date.formatShortDate()
        ReleasePrecision.Month -> "${MonthNames.ENGLISH_ABBREVIATED.names[date.month.ordinal]} ${date.year}"
        ReleasePrecision.Quarter -> "Q${date.month.ordinal / MONTHS_PER_QUARTER + 1} ${date.year}"
        ReleasePrecision.Year -> date.year.toString()
    }

/** A game's facts as library screens show them. An adult game has no cover. */
data class LibraryGameFacts(
    val name: String,
    val coverUrl: String?,
    val release: ReleaseDate?,
    val adult: Boolean,
)

/** Where a game stands in the player's library. A game is in the collection or on the wishlist, never both. */
sealed interface GameStanding {
    data object NotInLibrary : GameStanding

    data object OnWishlist : GameStanding

    /** In the collection. [status] is null for a status this app does not know, which shows without a label. */
    data class InCollection(
        val status: LibraryStatus?,
    ) : GameStanding

    companion object {
        /** The standing for a status as the backend writes it, or [NotInLibrary] when there is none. */
        fun ofApiName(apiName: String?): GameStanding =
            when (apiName) {
                null -> NotInLibrary
                LibraryStatus.Wishlist.apiName -> OnWishlist
                else -> InCollection(LibraryStatus.fromApiName(apiName))
            }
    }
}

/** A game on a shelf. [facts] is null when IGDB no longer knows the game: it can still be removed. */
data class ShelfEntry(
    val gameId: Long,
    val standing: GameStanding,
    val facts: LibraryGameFacts?,
)

/** A game on a list, with where it stands in the library. */
data class ListEntry(
    val gameId: Long,
    val standing: GameStanding,
    val facts: LibraryGameFacts?,
)

/** One page of a shelf or list. [total] counts every match, not only the loaded ones. */
data class LibraryPage<T>(
    val items: List<T>,
    val total: Int,
    val nextCursor: String?,
)

/** A list as its page shows it. */
data class ListHeader(
    val id: String,
    val name: String,
    val description: String?,
    val gameCount: Int,
)

/** A page of a list's games, and the list itself on the first page. */
data class ListGamesResult(
    val header: ListHeader?,
    val page: LibraryPage<ListEntry>,
)

/** A list in the overview, with up to four covers of its first games. */
data class ListSummary(
    val id: String,
    val name: String,
    val description: String?,
    val gameCount: Int,
    val coverUrls: List<String>,
)

/** What one account may hold. The backend refuses what goes past these. */
data class LibraryCaps(
    val games: Int,
    val lists: Int,
    val gamesPerList: Int,
    val listGamesTotal: Int,
)

/** The counts and lists of the whole library. [counts] has an entry for each collection status. */
data class LibrarySummary(
    val counts: Map<LibraryStatus, Int>,
    val collectionTotal: Int,
    val wishlistCount: Int,
    val lists: List<ListSummary>,
    val caps: LibraryCaps,
)

/** What is known about one game: where it stands and which lists hold it. */
data class GameRecord(
    val standing: GameStanding,
    val listIds: Set<String>,
)

/**
 * Everything the repository knows, with the changes still on their way to the server already applied, so a screen shows
 * what the player did at once. [revision] grows whenever the server confirms a change.
 */
data class LibraryMemory(
    val userId: String?,
    val summary: LibrarySummary?,
    val games: Map<Long, GameRecord>,
    val revision: Long,
) {
    companion object {
        val Empty = LibraryMemory(userId = null, summary = null, games = emptyMap(), revision = 0)
    }
}

/** Why a change did not save, as the player is told. The backend's own messages are never shown. */
sealed interface LibraryFailure {
    /** The backend could not be reached, or its answer was lost and the change did not show on the server. */
    data object Network : LibraryFailure

    data object TooManyRequests : LibraryFailure

    /** The backend or IGDB could not do it now. */
    data object Unavailable : LibraryFailure

    /** IGDB does not know the game. */
    data object GameNotAddable : LibraryFailure

    /** The list is unknown, deleted, or another account's. */
    data object ListGone : LibraryFailure

    /** [games] is the account's cap, or null when it is not known. */
    data class LibraryFull(
        val games: Int?,
    ) : LibraryFailure

    data class ListFull(
        val listName: String?,
        val gamesPerList: Int?,
    ) : LibraryFailure

    data class ListItemsFull(
        val listGamesTotal: Int?,
    ) : LibraryFailure

    data class ListLimit(
        val lists: Int?,
    ) : LibraryFailure

    /** Anything else, such as an answer this app cannot read. */
    data object Other : LibraryFailure
}

/** What a notice says. Screens turn it into words. */
sealed interface LibraryNoticeContent {
    data class AddedToStatus(
        val status: LibraryStatus,
    ) : LibraryNoticeContent

    data class MovedToStatus(
        val status: LibraryStatus,
    ) : LibraryNoticeContent

    data class MovedFromWishlist(
        val status: LibraryStatus,
    ) : LibraryNoticeContent

    data object AddedToWishlist : LibraryNoticeContent

    data object RemovedFromWishlist : LibraryNoticeContent

    data object RemovedFromCollection : LibraryNoticeContent

    data class AddedToList(
        val listId: String,
        val listName: String,
    ) : LibraryNoticeContent

    data class RemovedFromList(
        val listName: String,
    ) : LibraryNoticeContent

    data class ListDeleted(
        val listName: String,
    ) : LibraryNoticeContent

    data class Failed(
        val failure: LibraryFailure,
    ) : LibraryNoticeContent
}

/** The latest thing the library did or failed to do. [canUndo] is true while it can still be taken back. */
data class LibraryNotice(
    val id: Int,
    val content: LibraryNoticeContent,
    val canUndo: Boolean,
)

/** Why a read gave no value. */
sealed interface LibraryReadFailure {
    /** Nobody is signed in, or the session is not known yet. */
    data object SignedOut : LibraryReadFailure

    data object Network : LibraryReadFailure

    /** The list or game is unknown, deleted, or another account's. */
    data object NotFound : LibraryReadFailure

    data object TooManyRequests : LibraryReadFailure

    data object Unavailable : LibraryReadFailure

    /** The answer broke the contract, such as a list without a name, or could not be read. */
    data object Unreadable : LibraryReadFailure
}

/** The result of a read. */
sealed interface LibraryRead<out T> {
    data class Value<T>(
        val value: T,
    ) : LibraryRead<T>

    data class Failed(
        val failure: LibraryReadFailure,
    ) : LibraryRead<Nothing>

    /** The signed-in account changed while the read ran, so its answer was thrown away. Show nothing for it. */
    data object Dropped : LibraryRead<Nothing>
}

/** How a shelf or a list is ordered. On a list, [Added] is the order games were put on it. */
enum class LibrarySort {
    Added,
    Name,
    Release,
}

/** One page of a shelf: the collection, narrowed to [status] when set, or the wishlist. */
data class ShelfRequest(
    val wishlist: Boolean,
    val status: LibraryStatus?,
    val sort: LibrarySort,
    val query: String?,
    val cursor: String?,
)

/** One page of a list's games. */
data class ListRequest(
    val listId: String,
    val sort: LibrarySort,
    val query: String?,
    val cursor: String?,
)

/**
 * The player's library as screens use it. Reads give pages and facts. Changes return at once: they show in [memory]
 * and post a [notice] immediately, and are sent in the background, newest intent per item winning. A change that fails
 * is taken back and says why in a [LibraryNoticeContent.Failed] notice. Changes finish even when the screen that made
 * them is gone.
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
    val notice: StateFlow<LibraryNotice?>

    /** Reads the stored session again after it could not be read. */
    fun retryAccount()

    /** Reads the counts and lists again, asking the backend whether they changed. Pass [maxAgeSeconds] to skip it. */
    suspend fun refreshSummary(maxAgeSeconds: Int? = null): LibraryRead<Unit>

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

    /** Makes a list and returns its ID at once. The caller has cleaned [name] and [description] with the rules. */
    fun createList(
        name: String,
        description: String?,
    ): String

    fun editList(
        listId: String,
        name: String,
        description: String?,
    )

    /** Deletes the list for good, so ask first. */
    fun deleteList(listId: String)

    /** Takes back the change that [noticeId] announced, if it is still the latest notice and can be undone. */
    fun undo(noticeId: Int)

    fun dismiss(noticeId: Int)
}
