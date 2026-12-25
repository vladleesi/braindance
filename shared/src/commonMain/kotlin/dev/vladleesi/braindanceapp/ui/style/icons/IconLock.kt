// SPDX-License-Identifier: ISC AND MIT
// Adapted icon artwork; see THIRD_PARTY_NOTICES.md and LICENSES/.

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Lucide's lock, for a page that is private or not available. */
val Lock: ImageVector by lazy {
    ImageVector
        .Builder("Lock", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2z")
        .outlinePath("M7 11V7a5 5 0 0 1 10 0v4")
        .build()
}
