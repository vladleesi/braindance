// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey

@Entity(tableName = "games")
internal data class GameRow(
    @PrimaryKey @ColumnInfo(name = "game_id") val gameId: Long,
    val name: String,
    /** The name in lower case, for sorting and searching. */
    @ColumnInfo(name = "name_key") val nameKey: String,
    /** The cover address as the server sent it, or null for an adult game. */
    @ColumnInfo(name = "cover_url") val coverUrl: String?,
    /** The start of the release period as `YYYY-MM-DD`. */
    @ColumnInfo(name = "release_date") val releaseDate: String?,
    @ColumnInfo(name = "release_precision") val releasePrecision: String?,
    /** The last day of the release period as `YYYY-MM-DD`: the key the server sorts by. */
    @ColumnInfo(name = "release_end") val releaseEnd: String?,
    val adult: Boolean,
    /** False for a game this device only heard about from a game page, until the feed delivers its facts. */
    @ColumnInfo(name = "from_server") val fromServer: Boolean,
    @ColumnInfo(name = "seen_generation") val seenGeneration: Long,
)
