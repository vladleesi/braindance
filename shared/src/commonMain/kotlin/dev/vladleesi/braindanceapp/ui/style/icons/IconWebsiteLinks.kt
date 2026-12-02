// SPDX-License-Identifier: ISC AND MIT
// Adapted icon artwork; see THIRD_PARTY_NOTICES.md and LICENSES/.

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

internal val Globe: ImageVector by lazy {
    ImageVector
        .Builder("Globe", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0")
        .outlinePath("M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20")
        .outlinePath("M2 12h20")
        .build()
}
