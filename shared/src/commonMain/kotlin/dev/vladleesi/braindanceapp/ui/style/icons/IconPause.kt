// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Two bars in a circle, the mark of a paused game, drawn like the web app's paused icon. */
internal val Pause: ImageVector by lazy {
    ImageVector
        .Builder(name = "Pause", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .outlinePath("M 12,3 A 9,9 0 1,1 12,21 A 9,9 0 1,1 12,3 Z M 10,9 V 15 M 14,9 V 15")
        .build()
}
