// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.library

import dev.vladleesi.braindanceapp.data.games.GameItem
import kotlinx.serialization.Serializable

/**
 * What the server found for one row. [result] is `matched` for the only game that fits, `choose` for up to five the
 * player picks from, `not_found`, or `unavailable` when it has to be asked again.
 */
@Serializable
class ImportMatch(
    val result: String,
    val games: List<GameItem>,
) {
    companion object {
        const val MATCHED = "matched"
        const val CHOOSE = "choose"
        const val NOT_FOUND = "not_found"
        const val UNAVAILABLE = "unavailable"
    }
}
