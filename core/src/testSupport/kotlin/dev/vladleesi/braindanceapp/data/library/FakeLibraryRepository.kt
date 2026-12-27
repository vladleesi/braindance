// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.auth.SessionEndListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Duration

/**
 * An in-memory library for screen tests that need no backend: what the screens read is what a test sets, every call is
 * recorded in [calls], and changes show in [memory] and post a notice at once, as [RemoteLibraryRepository] does. The
 * four behaviours screens lean on are pinned against the real repository by `FakeLibraryRepositoryConformanceTest`:
 * a list made while signed in is in the overview synchronously, a change to a list that is not there posts nothing,
 * deleting a list posts its name with no undo, and only the newest notice can be undone or dismissed.
 *
 * Tests call [endSession] to end a session: it wipes the memory first, as the session manager does, and then
 * publishes the next state.
 */
@Suppress("TooManyFunctions")
class FakeLibraryRepository(
    initialAccount: AuthState = AuthState.SignedIn("ann"),
    initialSummary: LibrarySummary? = emptySummary(),
) : LibraryRepository,
    SessionEndListener {
    private val mutableAccount = MutableStateFlow(initialAccount)
    override val account: StateFlow<AuthState> = mutableAccount.asStateFlow()
    private val mutableUnreadable = MutableStateFlow(false)
    override val accountUnreadable: StateFlow<Boolean> = mutableUnreadable.asStateFlow()

    /** Makes the stored session unreadable, as a locked Keychain does. [retryAccount] is recorded in [calls]. */
    fun setUnreadable(unreadable: Boolean) {
        mutableUnreadable.value = unreadable
    }

    override fun retryAccount() {
        calls += "retryAccount"
    }

    private val mutableMemory =
        MutableStateFlow(
            LibraryMemory(
                userId = (initialAccount as? AuthState.SignedIn)?.userId,
                summary = initialSummary.takeIf { initialAccount is AuthState.SignedIn },
                games = emptyMap(),
                revision = 0,
                datesCurrentFrom = DatesCurrentFrom.Empty,
            ),
        )
    override val memory: StateFlow<LibraryMemory> = mutableMemory.asStateFlow()
    private val mutableNotice = MutableStateFlow<LibraryNotice?>(null)
    override val notice: StateFlow<LibraryNotice?> = mutableNotice.asStateFlow()
    private var lastNoticeId = 0
    private var undoPlan: (() -> Unit)? = null
    private var lastListNumber = 0

    /** What the reads answer. Change them to script a failure or a page. */
    var summaryRead: LibraryRead<Unit> = LibraryRead.Value(Unit)
    var gameRead: (Long) -> LibraryRead<GameRecord>? = { null }
    var shelfPage: (ShelfRequest) -> LibraryRead<LibraryPage<ShelfEntry>> = { emptyPage() }
    var listPage: (ListRequest) -> LibraryRead<ListGamesResult>? = { null }

    /** Every call, such as `setStatus 7 Playing`, in order. Reads that carry a request are in their own lists too. */
    val calls = mutableListOf<String>()
    val shelfRequests = mutableListOf<ShelfRequest>()
    val listRequests = mutableListOf<ListRequest>()

    /** Ends the session as the session manager does: the memory goes first, then the next state is published. */
    fun endSession(next: AuthState = AuthState.SignedOut) {
        sessionEnded()
        mutableAccount.value = next
        if (next is AuthState.SignedIn) mutableMemory.update { it.copy(userId = next.userId) }
    }

    /** Signs in [userId] with [summary] as its overview, as a read of it would give. */
    fun signIn(
        userId: String,
        summary: LibrarySummary? = emptySummary(),
    ) {
        mutableAccount.value = AuthState.SignedIn(userId)
        mutableMemory.update { LibraryMemory(userId, summary, emptyMap(), it.revision, DatesCurrentFrom.Empty) }
    }

    /** Replaces the overview, as a read that found something new would. */
    fun setSummary(summary: LibrarySummary?) {
        mutableMemory.update { it.copy(summary = summary, revision = it.revision + 1) }
    }

    /** Where games stand and which lists hold them, as a read of each would have left them. */
    fun setGames(games: Map<Long, GameRecord>) {
        mutableMemory.update { it.copy(games = games, revision = it.revision + 1) }
    }

    /** Posts a notice as a change would, with an undo that does [undo] when it is given. */
    fun postNotice(
        content: LibraryNoticeContent,
        undo: (() -> Unit)? = null,
    ) = post(content, undo)

    /** Makes the current notice one that can no longer be taken back, as a later change does to the one before. */
    fun forgetUndo() {
        undoPlan = null
        mutableNotice.update { it?.copy(canUndo = false) }
    }

    /** Takes the notice away without a call, as the end of a session does. */
    fun clearNotice() {
        undoPlan = null
        mutableNotice.value = null
    }

    override fun sessionEnded() {
        undoPlan = null
        mutableNotice.value = null
        mutableMemory.value = LibraryMemory.Empty.copy(revision = mutableMemory.value.revision + 1)
    }

    override suspend fun refreshSummary(maxAge: Duration?): LibraryRead<Unit> {
        calls += "refreshSummary"
        return summaryRead
    }

    override suspend fun readGame(gameId: Long): LibraryRead<GameRecord> {
        calls += "readGame $gameId"
        gameRead(gameId)?.let { return it }
        val record = mutableMemory.value.games[gameId] ?: GameRecord(GameStanding.NotInLibrary, emptySet())
        mutableMemory.update { it.copy(games = it.games + (gameId to record)) }
        return LibraryRead.Value(record)
    }

    override suspend fun shelf(request: ShelfRequest): LibraryRead<LibraryPage<ShelfEntry>> {
        calls += "shelf"
        shelfRequests += request
        return shelfPage(request)
    }

    override suspend fun listGames(request: ListRequest): LibraryRead<ListGamesResult> {
        calls += "listGames"
        listRequests += request
        listPage(request)?.let { return it }
        val list =
            mutableMemory.value.summary
                ?.lists
                ?.firstOrNull { it.id == request.listId }
                ?: return LibraryRead.Failed(LibraryReadFailure.NotFound)
        val header = ListHeader(list.id, list.name, list.description, list.gameCount, list.isPublic)
        return LibraryRead.Value(ListGamesResult(header, LibraryPage(emptyList(), 0, null)))
    }

    private fun signedIn(): Boolean = mutableAccount.value is AuthState.SignedIn

    private fun recordOf(gameId: Long): GameRecord =
        mutableMemory.value.games[gameId] ?: GameRecord(GameStanding.NotInLibrary, emptySet())

    private fun putRecord(
        gameId: Long,
        record: GameRecord,
    ) {
        mutableMemory.update { it.copy(games = it.games + (gameId to record), revision = it.revision + 1) }
    }

    override fun setStatus(
        gameId: Long,
        status: LibraryStatus,
    ) {
        calls += "setStatus $gameId $status"
        if (!signedIn()) return
        val record = recordOf(gameId)
        val prior = record.standing
        val target =
            if (status ==
                LibraryStatus.Wishlist
            ) {
                GameStanding.OnWishlist
            } else {
                GameStanding.InCollection(status)
            }
        if (prior == target) return
        val content =
            when {
                status == LibraryStatus.Wishlist -> LibraryNoticeContent.AddedToWishlist
                prior == GameStanding.NotInLibrary -> LibraryNoticeContent.AddedToStatus(status)
                prior == GameStanding.OnWishlist -> LibraryNoticeContent.MovedFromWishlist(status)
                else -> LibraryNoticeContent.MovedToStatus(status)
            }
        move(gameId, record, target)
        post(content, undo = { move(gameId, recordOf(gameId), prior) })
    }

    override fun removeFromCollection(gameId: Long) {
        calls += "removeFromCollection $gameId"
        if (!signedIn()) return
        val record = recordOf(gameId)
        val prior = record.standing as? GameStanding.InCollection ?: return
        move(gameId, record, GameStanding.NotInLibrary)
        post(LibraryNoticeContent.RemovedFromCollection, undo = { move(gameId, recordOf(gameId), prior) })
    }

    override fun removeFromWishlist(gameId: Long) {
        calls += "removeFromWishlist $gameId"
        if (!signedIn()) return
        val record = recordOf(gameId)
        if (record.standing != GameStanding.OnWishlist) return
        move(gameId, record, GameStanding.NotInLibrary)
        post(
            LibraryNoticeContent.RemovedFromWishlist,
            undo = { move(gameId, recordOf(gameId), GameStanding.OnWishlist) },
        )
    }

    /** Puts the game at [target] and keeps the overview's counts in step. */
    private fun move(
        gameId: Long,
        record: GameRecord,
        target: GameStanding,
    ) {
        putRecord(gameId, record.copy(standing = target))
        mutableMemory.update { memory ->
            val summary = memory.summary ?: return@update memory
            memory.copy(summary = summary.counting(record.standing, -1).counting(target, +1))
        }
    }

    override fun setOnList(
        listId: String,
        gameId: Long,
        onList: Boolean,
    ) {
        calls += "setOnList $listId $gameId $onList"
        if (!signedIn()) return
        val record = recordOf(gameId)
        if ((listId in record.listIds) == onList) return
        val name = listNamed(listId) ?: return
        putMember(listId, gameId, onList)
        if (onList) {
            post(LibraryNoticeContent.AddedToList(listId, name), undo = null)
        } else {
            post(LibraryNoticeContent.RemovedFromList(name), undo = { putMember(listId, gameId, true) })
        }
    }

    private fun putMember(
        listId: String,
        gameId: Long,
        onList: Boolean,
    ) {
        val record = recordOf(gameId)
        putRecord(gameId, record.copy(listIds = if (onList) record.listIds + listId else record.listIds - listId))
        mutableMemory.update { memory ->
            val summary = memory.summary ?: return@update memory
            val lists =
                summary.lists.map {
                    if (it.id ==
                        listId
                    ) {
                        it.copy(gameCount = it.gameCount + if (onList) 1 else -1)
                    } else {
                        it
                    }
                }
            memory.copy(summary = summary.copy(lists = lists))
        }
    }

    private fun listNamed(listId: String): String? =
        mutableMemory.value.summary
            ?.lists
            ?.firstOrNull { it.id == listId }
            ?.name

    override fun createList(
        name: String,
        description: String?,
    ): String {
        lastListNumber += 1
        val id = "4b1f3a2e-0c5d-4e6f-8a7b-" + lastListNumber.toString().padStart(LIST_NUMBER_DIGITS, '0')
        calls += "createList $name"
        if (!signedIn()) return id
        mutableMemory.update { memory ->
            val summary = memory.summary ?: return@update memory
            memory.copy(
                summary =
                    summary.copy(
                        lists =
                            summary.lists + ListSummary(id, name, description, 0, emptyList()),
                    ),
            )
        }
        return id
    }

    override fun editList(
        listId: String,
        name: String,
        description: String?,
    ) {
        calls += "editList $listId"
        if (!signedIn() || listNamed(listId) == null) return
        mutableMemory.update { memory ->
            val summary = memory.summary ?: return@update memory
            val lists =
                summary.lists.map {
                    if (it.id ==
                        listId
                    ) {
                        it.copy(name = name, description = description)
                    } else {
                        it
                    }
                }
            memory.copy(summary = summary.copy(lists = lists))
        }
    }

    override fun setListPublic(
        listId: String,
        isPublic: Boolean,
    ) {
        calls += "setListPublic $listId $isPublic"
        if (!signedIn() || listNamed(listId) == null) return
        mutableMemory.update { memory ->
            val summary = memory.summary ?: return@update memory
            val lists = summary.lists.map { if (it.id == listId) it.copy(isPublic = isPublic) else it }
            memory.copy(summary = summary.copy(lists = lists))
        }
    }

    override fun deleteList(listId: String) {
        calls += "deleteList $listId"
        if (!signedIn()) return
        val name = listNamed(listId) ?: return
        mutableMemory.update { memory ->
            val summary = memory.summary ?: return@update memory
            memory.copy(
                summary = summary.copy(lists = summary.lists.filterNot { it.id == listId }),
                games = memory.games.mapValues { (_, record) -> record.copy(listIds = record.listIds - listId) },
            )
        }
        post(LibraryNoticeContent.ListDeleted(name), undo = null)
    }

    override fun undo(noticeId: Int) {
        calls += "undo $noticeId"
        if (!signedIn()) return
        val plan = undoPlan
        if (mutableNotice.value?.id != noticeId || plan == null) return
        undoPlan = null
        mutableNotice.value = null
        plan()
    }

    override fun dismiss(noticeId: Int) {
        calls += "dismiss $noticeId"
        if (mutableNotice.value?.id != noticeId) return
        undoPlan = null
        mutableNotice.value = null
    }

    private fun post(
        content: LibraryNoticeContent,
        undo: (() -> Unit)?,
    ) {
        lastNoticeId += 1
        undoPlan = undo
        mutableNotice.value = LibraryNotice(lastNoticeId, content, canUndo = undo != null)
    }

    companion object {
        private const val LIST_NUMBER_DIGITS = 12

        fun emptySummary(): LibrarySummary =
            LibrarySummary(
                counts = LibraryStatus.entries.filterNot { it == LibraryStatus.Wishlist }.associateWith { 0 },
                collectionTotal = 0,
                wishlistCount = 0,
                lists = emptyList(),
                caps = LibraryCaps(games = 5000, lists = 50, gamesPerList = 500, listGamesTotal = 5000),
            )

        fun emptyPage(): LibraryRead<LibraryPage<ShelfEntry>> = LibraryRead.Value(LibraryPage(emptyList(), 0, null))

        private fun LibrarySummary.counting(
            standing: GameStanding,
            delta: Int,
        ): LibrarySummary =
            when (standing) {
                GameStanding.NotInLibrary -> this
                GameStanding.OnWishlist -> copy(wishlistCount = wishlistCount + delta)
                is GameStanding.InCollection ->
                    copy(
                        collectionTotal = collectionTotal + delta,
                        counts =
                            standing.status?.let { status -> counts + (status to (counts[status] ?: 0) + delta) }
                                ?: counts,
                    )
            }
    }
}
