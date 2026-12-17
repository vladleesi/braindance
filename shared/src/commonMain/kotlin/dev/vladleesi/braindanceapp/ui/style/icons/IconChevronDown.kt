// SPDX-License-Identifier: ISC AND MIT
// Adapted icon artwork; see THIRD_PARTY_NOTICES.md and LICENSES/.

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Lucide's down chevron, for a control that opens a menu below it. */
val ChevronDown: ImageVector by lazy {
    ImageVector
        .Builder("ChevronDown", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("m6 9 6 6 6-6")
        .build()
}
