// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.utils

import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em

private const val LINE_HEIGHT_CORRECTION = 0.1f

/** Converts a design line-height multiplier to Compose em using the offset measured against the design. */
internal fun designLineHeight(multiplier: Float): TextUnit = (multiplier - LINE_HEIGHT_CORRECTION).em
