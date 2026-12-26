// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

internal val Info: ImageVector by lazy {
    ImageVector
        .Builder(name = "Info", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .outlinePath("M 12,3 A 9,9 0 1,1 12,21 A 9,9 0 1,1 12,3 Z M 12,11 V 17 M 12,7.5 H 12.01")
        .build()
}
