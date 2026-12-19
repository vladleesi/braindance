// SPDX-License-Identifier: ISC AND MIT
// Adapted icon artwork; see THIRD_PARTY_NOTICES.md and LICENSES/.

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Lucide's pencil, for editing. */
val Pencil: ImageVector by lazy {
    ImageVector
        .Builder("Pencil", 24.dp, 24.dp, 24f, 24f)
        .outlinePath(
            "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622" +
                "l4.353-1.32a2 2 0 0 0 .83-.497z",
        ).outlinePath("m15 5 4 4")
        .build()
}
