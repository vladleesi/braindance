// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.useReaderConnection
import androidx.sqlite.SQLiteStatement
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.library.LibraryStatus
import dev.vladleesi.braindanceapp.data.repository.GameRecord
import dev.vladleesi.braindanceapp.data.repository.GameStanding
import dev.vladleesi.braindanceapp.data.repository.LibraryCaps
import dev.vladleesi.braindanceapp.data.repository.LibraryGameFacts
import dev.vladleesi.braindanceapp.data.repository.LibrarySort
import dev.vladleesi.braindanceapp.data.repository.LibrarySummary
import dev.vladleesi.braindanceapp.data.repository.ListEntry
import dev.vladleesi.braindanceapp.data.repository.ListHeader
import dev.vladleesi.braindanceapp.data.repository.ListRequest
import dev.vladleesi.braindanceapp.data.repository.ListSummary
import dev.vladleesi.braindanceapp.data.repository.ReleaseDate
import dev.vladleesi.braindanceapp.data.repository.ReleasePrecision
import dev.vladleesi.braindanceapp.data.repository.ShelfEntry
import dev.vladleesi.braindanceapp.data.repository.ShelfRequest
import dev.vladleesi.braindanceapp.persistence.BraindanceDatabase
import dev.vladleesi.braindanceapp.utils.CoverSize
import dev.vladleesi.braindanceapp.utils.toCoverUrl
import kotlinx.datetime.LocalDate
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** A query and the values to bind to its `?` marks, in order: each a [Long] or a [String]. */
internal class SqlQuery(
    val sql: String,
    val binds: List<Any>,
) {
    fun bindTo(statement: SQLiteStatement) {
        binds.forEachIndexed { index, value ->
            when (value) {
                is Long -> statement.bindLong(index + 1, value)
                is String -> statement.bindText(index + 1, value)
                else -> error("A query value must be a Long or a String.")
            }
        }
    }
}

/** A page read from the database: its rows, every match, and where the next page starts. */
internal class RowsPage<T>(
    val items: List<T>,
    val total: Int,
    val nextCursor: String?,
)

/** The library's reads. Queries run on the database's query context and never on the main thread. */
@Suppress("TooManyFunctions")
internal class LibraryReads(
    private val database: BraindanceDatabase,
) {
    private val entries = database.entries()
    private val itemCounts = database.listItemCounts()
    private val lists = database.lists()
    private val syncState = database.syncState()

    suspend fun record(gameId: Long): GameRecord {
        val row = entries.get(gameId)
        return GameRecord(standingOf(row?.shelf, row?.status), itemCounts.listIdsOf(gameId).toSet())
    }

    suspend fun listHeader(listId: String): ListHeader? {
        val row = lists.get(listId)?.takeIf { it.present } ?: return null
        val name = row.name ?: return null
        return ListHeader(listId, name, row.description, itemCounts.countInList(listId))
    }

    suspend fun shelfPage(
        request: ShelfRequest,
        pageSize: Int,
    ): RowsPage<ShelfEntry> {
        val page = pageOf(SqlBuilder.shelf(request, pageSize), SqlBuilder.shelfCount(request), request.sort)
        return RowsPage(page.items.map { ShelfEntry(it.gameId, it.standing, it.facts) }, page.total, page.nextCursor)
    }

    suspend fun listPage(
        request: ListRequest,
        pageSize: Int,
    ): RowsPage<ListEntry> {
        val page = pageOf(SqlBuilder.list(request, pageSize), SqlBuilder.listCount(request), request.sort)
        return RowsPage(page.items.map { ListEntry(it.gameId, it.standing, it.facts) }, page.total, page.nextCursor)
    }

    private class Row(
        val gameId: Long,
        val standing: GameStanding,
        val facts: LibraryGameFacts?,
        val sortNum: Long,
        val sortText: String?,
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
                if (rows.size >
                    shown.size
                ) {
                    shown.lastOrNull()?.let { PageCursor.encode(sort, it.sortNum, it.sortText, it.gameId) }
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
                        if (statement.isNull(
                                COVER,
                            )
                        ) {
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
            sortNum = statement.getLong(SORT_NUM),
            sortText = if (statement.isNull(SORT_TEXT)) null else statement.getText(SORT_TEXT),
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
                "(SELECT COUNT(*) FROM list_items li WHERE li.list_id = l.id AND li.present = 1) " +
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

/** An opaque position in a sorted page: the sort key of the last row and its game ID. */
@OptIn(ExperimentalEncodingApi::class)
internal object PageCursor {
    private const val CURSOR_PARTS = 4
    private const val LAST_PART = 3

    class Position(
        val sortNum: Long,
        val sortText: String?,
        val gameId: Long,
    )

    fun encode(
        sort: LibrarySort,
        sortNum: Long,
        sortText: String?,
        gameId: Long,
    ): String = Base64.UrlSafe.encode("${sort.name}|$sortNum|$gameId|${sortText.orEmpty()}".encodeToByteArray())

    /** The position, or null for a cursor that is not one of ours or belongs to another sort. */
    fun decode(
        cursor: String,
        sort: LibrarySort,
    ): Position? =
        try {
            val parts =
                Base64.UrlSafe
                    .decode(cursor)
                    .decodeToString()
                    .split('|', limit = 4)
            if (parts.size == CURSOR_PARTS && parts[0] == sort.name) {
                Position(parts[1].toLong(), parts[LAST_PART].takeIf { sort != LibrarySort.Added }, parts[2].toLong())
            } else {
                null
            }
        } catch (error: IllegalArgumentException) {
            null
        }
}

/** The SQL of shelf and list pages. Kept apart so that tests can ask SQLite for its plan. */
internal object SqlBuilder {
    private const val NAME_LAST = "char(1114111)"
    private const val RELEASE_LAST = "'9999-99-99'"

    fun pageSizeOf(page: SqlQuery): Int = (page.binds.last() as Long).toInt() - 1

    fun shelf(
        request: ShelfRequest,
        pageSize: Int,
    ): SqlQuery {
        val binds = ArrayList<Any>()
        val filter = StringBuilder(shelfFilter(request, binds))
        appendSearch(filter, request.query, binds)
        return page(
            select = "FROM entries e LEFT JOIN games g ON g.game_id = e.game_id",
            added = "e.added_at",
            id = "e.game_id",
            descending = true,
            filter = filter.toString(),
            binds = binds,
            sort = request.sort,
            cursor = request.cursor,
            pageSize = pageSize,
        )
    }

    fun shelfCount(request: ShelfRequest): SqlQuery {
        val binds = ArrayList<Any>()
        val filter = StringBuilder(shelfFilter(request, binds))
        appendSearch(filter, request.query, binds)
        return SqlQuery(
            "SELECT COUNT(*) FROM entries e LEFT JOIN games g ON g.game_id = e.game_id WHERE $filter",
            binds,
        )
    }

    private fun shelfFilter(
        request: ShelfRequest,
        binds: MutableList<Any>,
    ): String {
        val status = request.status
        return when {
            request.wishlist -> "e.shelf = 2"
            status != null -> {
                binds += status.apiName
                "e.status = ?"
            }
            else -> "e.shelf = 1"
        }
    }

    fun list(
        request: ListRequest,
        pageSize: Int,
    ): SqlQuery {
        val binds = ArrayList<Any>()
        binds += request.listId
        val filter = StringBuilder("li.list_id = ? AND li.present = 1")
        appendSearch(filter, request.query, binds)
        return page(
            select =
                "FROM list_items li LEFT JOIN games g ON g.game_id = li.game_id " +
                    "LEFT JOIN entries e ON e.game_id = li.game_id",
            added = "li.added_at",
            id = "li.game_id",
            descending = false,
            filter = filter.toString(),
            binds = binds,
            sort = request.sort,
            cursor = request.cursor,
            pageSize = pageSize,
        )
    }

    fun listCount(request: ListRequest): SqlQuery {
        val binds = ArrayList<Any>()
        binds += request.listId
        val filter = StringBuilder("li.list_id = ? AND li.present = 1")
        appendSearch(filter, request.query, binds)
        return SqlQuery(
            "SELECT COUNT(*) FROM list_items li LEFT JOIN games g ON g.game_id = li.game_id WHERE $filter",
            binds,
        )
    }

    /** A search as a pattern: what [LibraryRules.cleanSearch] accepts, lower case, with `%`, `_` and `\` escaped. */
    private fun appendSearch(
        filter: StringBuilder,
        query: String?,
        binds: MutableList<Any>,
    ) {
        val cleaned = query?.let(LibraryRules::cleanSearch) ?: return
        val escaped =
            cleaned
                .lowercase()
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
        filter.append(" AND g.name_key LIKE ? ESCAPE '\\'")
        binds += "%$escaped%"
    }

    @Suppress("LongParameterList")
    private fun page(
        select: String,
        added: String,
        id: String,
        descending: Boolean,
        filter: String,
        binds: MutableList<Any>,
        sort: LibrarySort,
        cursor: String?,
        pageSize: Int,
    ): SqlQuery {
        val direction = if (sort == LibrarySort.Added && descending) "DESC" else "ASC"
        val comparison = if (direction == "DESC") "<" else ">"
        val key =
            when (sort) {
                LibrarySort.Added -> added
                LibrarySort.Name -> "COALESCE(g.name_key, $NAME_LAST)"
                LibrarySort.Release -> "COALESCE(g.release_end, $RELEASE_LAST)"
            }
        val sortText = if (sort == LibrarySort.Added) "NULL" else key
        val position = cursor?.let { PageCursor.decode(it, sort) }
        val condition =
            if (position == null) {
                ""
            } else {
                binds += if (sort == LibrarySort.Added) position.sortNum else position.sortText.orEmpty()
                binds += position.gameId
                " AND ($key, $id) $comparison (?, ?)"
            }
        binds += (pageSize + 1).toLong()
        val sql =
            "SELECT $id, e.shelf, e.status, $added, g.name, g.cover_url, g.release_date, g.release_precision, " +
                "COALESCE(g.adult, 0), (g.game_id IS NOT NULL), $added, $sortText " +
                "$select WHERE $filter$condition ORDER BY $key $direction, $id $direction LIMIT ?"
        return SqlQuery(sql, binds)
    }
}
