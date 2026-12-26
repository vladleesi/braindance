// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** A circle with a dash across it, the mark of taking a game off a list, drawn like the web app's minus-circle icon. */
internal val MinusCircle: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "MinusCircle",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).outlinePath("M 12,3 A 9,9 0 1,1 12,21 A 9,9 0 1,1 12,3 Z M 8,12 L 16,12")
        .build()
}
