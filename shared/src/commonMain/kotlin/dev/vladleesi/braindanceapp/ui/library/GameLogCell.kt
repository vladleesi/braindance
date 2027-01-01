// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** One field of the editor's two columns, with the name its state is kept under. */
internal class GameLogCell(
    val id: String,
    val content: @Composable (Modifier) -> Unit,
)
