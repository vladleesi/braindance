// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.ui.graphics.vector.ImageVector

/** One thing a choice field of the log editor offers. */
internal data class GameLogOption(
    val label: String,
    val isSelected: Boolean,
    val onChoose: () -> Unit,
    val icon: ImageVector? = null,
)
