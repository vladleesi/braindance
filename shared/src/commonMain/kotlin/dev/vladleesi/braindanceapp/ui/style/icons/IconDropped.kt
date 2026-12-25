// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** A circle with a slash through it, the mark of a dropped game, drawn like the web app's dropped icon. */
internal val Dropped: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "Dropped",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).outlinePath("M 12,3 A 9,9 0 1,1 12,21 A 9,9 0 1,1 12,3 Z M 5.6,5.6 L 18.4,18.4")
        .build()
}
