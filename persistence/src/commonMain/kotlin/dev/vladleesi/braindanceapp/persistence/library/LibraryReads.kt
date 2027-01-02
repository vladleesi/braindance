// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.useReaderConnection
import androidx.sqlite.SQLiteStatement
import dev.vladleesi.braindanceapp.data.library.GameLog
import dev.vladleesi.braindanceapp.data.library.GameRecord
import dev.vladleesi.braindanceapp.data.library.GameStanding
import dev.vladleesi.braindanceapp.data.library.LibraryCaps
import dev.vladleesi.braindanceapp.data.library.LibraryGameFacts
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.library.LibrarySummary
import dev.vladleesi.braindanceapp.data.library.ListEntry
import dev.vladleesi.braindanceapp.data.library.ListHeader
import dev.vladleesi.braindanceapp.data.library.ListRequest
import dev.vladleesi.braindanceapp.data.library.ListSummary
import dev.vladleesi.braindanceapp.data.library.ReleaseDate
import dev.vladleesi.braindanceapp.data.library.ReleasePrecision
import dev.vladleesi.braindanceapp.data.library.ShelfEntry
import dev.vladleesi.braindanceapp.data.library.ShelfRequest
import dev.vladleesi.braindanceapp.persistence.BraindanceDatabase
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.toCoverUrl
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/** The library's reads. Queries run on the database's query context and never on the main thread. */
@Suppress("TooManyFunctions")
internal class LibraryReads(
    private val database: BraindanceDatabase,
) {
    private val entries = database.entries()
    private val itemCounts = database.listItemCounts()
    private val lists = database.lists()
    private val pending = database.pending()
    private val syncState = database.syncState()

    suspend fun record(gameId: Long): GameRecord {
        val row = entries.get(gameId)
        return GameRecord(
            standing = standingOf(row?.shelf, row?.status),
            listIds = itemCounts.listIdsOf(gameId).toSet(),
            log = row?.takeIf { it.shelf == SHELF_COLLECTION }?.let { logSummaryOf(it.fields) },
        )
    }

    /** The log of a game in the collection, or null for any other game. */
    suspend fun log(gameId: Long): GameLog? {
        val row = entries.get(gameId)?.takeIf { it.shelf == SHELF_COLLECTION } ?: return null
        return row.withServerValues(pending.get(KIND_ENTRY, gameId.toString())).toGameLog()
    }

    suspend fun listHeader(listId: String): ListHeader? {
        val row = lists.get(listId)?.takeIf { it.present } ?: return null
        val name = row.name ?: return null
        return ListHeader(listId, name, row.description, itemCounts.countInList(listId), row.isPublic)
    }

    /** One page of a shelf, its rows stamped with [readSequence], the repository's count of changes at the read. */
    suspend fun shelfPage(
        request: ShelfRequest,
        pageSize: Int,
        readSequence: Long,
    ): RowsPage<ShelfEntry> {
        val page = pageOf(SqlBuilder.shelf(request, pageSize), SqlBuilder.shelfCount(request), request.sort)
        return RowsPage(
            page.items.map { ShelfEntry(it.gameId, it.standing, it.facts, it.addedAt, readSequence) },
            page.total,
            page.nextCursor,
        )
    }

    suspend fun listPage(
        request: ListRequest,
        pageSize: Int,
        readSequence: Long,
    ): RowsPage<ListEntry> {
        val page = pageOf(SqlBuilder.list(request, pageSize), SqlBuilder.listCount(request), request.sort)
        return RowsPage(
            page.items.map { ListEntry(it.gameId, it.standing, it.facts, it.addedAt, readSequence) },
            page.total,
            page.nextCursor,
        )
    }

    private class Row(
        val gameId: Long,
        val standing: GameStanding,
        val facts: LibraryGameFacts?,
        /** `entries.added_at` on a shelf and `list_items.added_at` on a list: the query selects the one that fits. */
        val addedAt: Instant,
        val sort: SortPosition,
    )

    /** Where a row stands in the page's order, which the cursor of the next page continues from. */
    private class SortPosition(
        val num: Long,
        val text: String?,
    )

    private suspend fun pageOf(
        page: SqlQuery,
        count: SqlQuery,
        sort: LibrarySort,
    ): RowsPage<Row> =
        database.useReaderConnection { connection ->
            val rows =
                connection.usePrepared(page.sql) { statement ->
                    page.bindTo(statement)
                    buildList { while (statement.step()) add(readRow(statement)) }
                }
            val total =
                connection.usePrepared(count.sql) { statement ->
                    count.bindTo(statement)
                    if (statement.step()) statement.getLong(0).toInt() else 0
                }
            // The query asks for one row more than the page to know whether another page follows.
            val shown = rows.take(SqlBuilder.pageSizeOf(page))
            val next =
                if (rows.size > shown.size) {
                    shown.lastOrNull()?.let { PageCursor.encode(sort, it.sort.num, it.sort.text, it.gameId) }
                } else {
                    null
                }
            RowsPage(shown, total, next)
        }

    private fun readRow(statement: SQLiteStatement): Row {
        val hasGame = statement.getLong(HAS_GAME) != 0L
        val facts =
            if (hasGame) {
                LibraryGameFacts(
                    name = statement.getText(NAME),
                    coverUrl =
                        if (statement.isNull(COVER)) {
                            null
                        } else {
                            statement.getText(COVER).toCoverUrl(CoverSize.P_720)
                        },
                    release = releaseOf(statement),
                    adult = statement.getLong(ADULT) != 0L,
                )
            } else {
                null
            }
        return Row(
            gameId = statement.getLong(GAME_ID),
            standing =
                standingOf(
                    if (statement.isNull(SHELF)) null else statement.getLong(SHELF).toInt(),
                    if (statement.isNull(STATUS)) null else statement.getText(STATUS),
                ),
            facts = facts,
            addedAt = Instant.fromEpochMilliseconds(statement.getLong(ADDED_AT)),
            sort =
                SortPosition(
                    num = statement.getLong(SORT_NUM),
                    text = if (statement.isNull(SORT_TEXT)) null else statement.getText(SORT_TEXT),
                ),
        )
    }

    private fun releaseOf(statement: SQLiteStatement): ReleaseDate? {
        if (statement.isNull(RELEASE_DATE) || statement.isNull(RELEASE_PRECISION)) return null
        val precision =
            when (statement.getText(RELEASE_PRECISION)) {
                "day" -> ReleasePrecision.Day
                "month" -> ReleasePrecision.Month
                "quarter" -> ReleasePrecision.Quarter
                "year" -> ReleasePrecision.Year
                else -> return null
            }
        val date = runCatching { LocalDate.parse(statement.getText(RELEASE_DATE)) }.getOrNull() ?: return null
        return ReleaseDate(date, precision)
    }

    /** The counts and lists of the whole library, or null until the account's limits are known. */
    suspend fun summary(): LibrarySummary? {
        val sync = syncState.get() ?: return null
        val caps =
            LibraryCaps(
                games = sync.capsGames ?: return null,
                lists = sync.capsLists ?: return null,
                gamesPerList = sync.capsGamesPerList ?: return null,
                listGamesTotal = sync.capsListGamesTotal ?: return null,
            )
        val byStatus = entries.collectionCounts().filter { it.status != null }.associate { it.status to it.count }
        val counts = LibraryStatus.collection.associateWith { byStatus[it.apiName] ?: 0 }
        return LibrarySummary(
            counts = counts,
            collectionTotal = entries.collectionCounts().sumOf { it.count },
            wishlistCount = entries.wishlistCount(),
            lists = readLists(),
            caps = caps,
        )
    }

    private suspend fun readLists(): List<ListSummary> =
        database.useReaderConnection { connection ->
            val covers = HashMap<String, MutableList<String>>()
            connection.usePrepared(COVERS_SQL) { statement ->
                while (statement.step()) {
                    covers.getOrPut(statement.getText(0)) { ArrayList() } +=
                        statement.getText(1).toCoverUrl(CoverSize.P_720)
                }
            }
            connection.usePrepared(LISTS_SQL) { statement ->
                buildList {
                    while (statement.step()) {
                        val id = statement.getText(0)
                        add(
                            ListSummary(
                                id = id,
                                name = statement.getText(1),
                                description = if (statement.isNull(2)) null else statement.getText(2),
                                gameCount = statement.getLong(LIST_GAME_COUNT).toInt(),
                                coverUrls = covers[id].orEmpty(),
                                isPublic = statement.getLong(LIST_IS_PUBLIC) != 0L,
                            ),
                        )
                    }
                }
            }
        }

    /** The plan SQLite chooses for [query], one line per step, for tests. */
    suspend fun explain(query: SqlQuery): List<String> =
        database.useReaderConnection { connection ->
            connection.usePrepared("EXPLAIN QUERY PLAN ${query.sql}") { statement ->
                query.bindTo(statement)
                buildList { while (statement.step()) add(statement.getText(PLAN_DETAIL)) }
            }
        }

    /** The plan of the query behind a game's standing and lists, for tests. */
    suspend fun explainRecord(): List<String> =
        database.useReaderConnection { connection ->
            buildList {
                listOf(
                    "SELECT * FROM entries WHERE game_id = 1",
                    "SELECT li.list_id FROM list_items li JOIN lists l ON l.id = li.list_id " +
                        "WHERE li.game_id = 1 AND li.present = 1 AND l.present = 1",
                ).forEach { sql ->
                    connection.usePrepared("EXPLAIN QUERY PLAN $sql") { statement ->
                        while (statement.step()) add(statement.getText(PLAN_DETAIL))
                    }
                }
            }
        }

    companion object {
        private const val GAME_ID = 0
        private const val SHELF = 1
        private const val STATUS = 2
        private const val ADDED_AT = 3
        private const val NAME = 4
        private const val COVER = 5
        private const val RELEASE_DATE = 6
        private const val RELEASE_PRECISION = 7
        private const val ADULT = 8
        private const val HAS_GAME = 9
        private const val SORT_NUM = 10
        private const val SORT_TEXT = 11
        private const val PLAN_DETAIL = 3
        private const val LIST_GAME_COUNT = 3
        private const val LIST_IS_PUBLIC = 4

        fun standingOf(
            shelf: Int?,
            status: String?,
        ): GameStanding =
            when (shelf) {
                SHELF_COLLECTION -> GameStanding.ofApiName(status ?: "unknown")
                SHELF_WISHLIST -> GameStanding.OnWishlist
                else -> GameStanding.NotInLibrary
            }

        private const val LISTS_SQL =
            "SELECT l.id, l.name, l.description, " +
                "(SELECT COUNT(*) FROM list_items li WHERE li.list_id = l.id AND li.present = 1), l.is_public " +
                "FROM lists l WHERE l.present = 1 AND l.name IS NOT NULL ORDER BY l.created_at ASC, l.id ASC"

        // Up to four covers per list, in the order games were added, among games that have a cover (the server's rule).
        private const val COVERS_SQL =
            "SELECT list_id, cover_url FROM (" +
                "SELECT li.list_id AS list_id, g.cover_url AS cover_url, " +
                "ROW_NUMBER() OVER (PARTITION BY li.list_id ORDER BY li.added_at ASC, li.game_id ASC) AS position " +
                "FROM list_items li JOIN lists l ON l.id = li.list_id JOIN games g ON g.game_id = li.game_id " +
                "WHERE li.present = 1 AND l.present = 1 AND g.cover_url IS NOT NULL) " +
                "WHERE position <= 4 ORDER BY list_id, position"
    }
}
