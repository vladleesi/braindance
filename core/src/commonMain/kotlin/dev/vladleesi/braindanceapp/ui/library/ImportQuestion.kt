// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.ui.common.GameCardModel

/**
 * A title the server could not tell the game of, asked of the player. [row] names it, [result] is what the server said
 * and [games] what it offered. [choice] is the player's game, and [leftOut] that the player wants none.
 */
data class ImportQuestion(
    val row: Int,
    val title: String?,
    val rows: Int,
    val hours: Double,
    val result: String,
    val games: List<GameCardModel>,
    val choice: GameCardModel?,
    val leftOut: Boolean,
) {
    val isOpen: Boolean get() = choice == null && !leftOut
}
