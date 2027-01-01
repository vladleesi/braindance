// SPDX-License-Identifier: ISC AND MIT
// Adapted icon artwork; see THIRD_PARTY_NOTICES.md and LICENSES/.

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

val Trophy: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "Trophy",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            outlinePath("M6 9H4.5a2.5 2.5 0 0 1 0-5H6")
            outlinePath("M18 9h1.5a2.5 2.5 0 0 0 0-5H18")
            outlinePath("M4 22h16")
            outlinePath("M10 14.66V17c0 .55-.47.98-.97 1.21C7.85 18.75 7 20.24 7 22")
            outlinePath("M14 14.66V17c0 .55.47.98.97 1.21C16.15 18.75 17 20.24 17 22")
            outlinePath("M18 2H6v7a6 6 0 0 0 12 0V2Z")
        }.build()
}
