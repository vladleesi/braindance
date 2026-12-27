// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.library.LibrarySort
import dev.vladleesi.braindanceapp.data.library.ListRequest
import dev.vladleesi.braindanceapp.data.library.ShelfRequest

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
