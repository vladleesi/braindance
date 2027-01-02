// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * How large a [Tag] is. [sidePadding] is the design's padding plus half the lean, since the shape is drawn inside the
 * tag's box and the design leans it past its box.
 */
internal enum class TagSize(
    val height: Dp,
    val sidePadding: Dp,
    val textSize: TextUnit,
) {
    Small(height = 20.dp, sidePadding = 10.dp, textSize = 10.sp),
    Regular(height = 22.dp, sidePadding = 11.5.dp, textSize = 11.sp),

    /** A place in a list on its cover. */
    Rank(height = 22.dp, sidePadding = 11.5.dp, textSize = 12.sp),
}
