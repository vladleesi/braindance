// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** The design's arrow for a link that leaves the app: a diagonal with a corner, drawn with a 2 dp round stroke. */
val ArrowUpRight: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "ArrowUpRight",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).outlinePath("M 8,16 L 16,8 M 9,8 H 16 V 15")
        .build()
}
