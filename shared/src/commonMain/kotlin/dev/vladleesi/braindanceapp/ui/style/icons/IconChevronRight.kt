// SPDX-License-Identifier: ISC AND MIT
// Adapted icon artwork; see THIRD_PARTY_NOTICES.md and LICENSES/.

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Lucide's right chevron, for a row that opens something. */
val ChevronRight: ImageVector by lazy {
    ImageVector
        .Builder("ChevronRight", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("m9 18 6-6-6-6")
        .build()
}
