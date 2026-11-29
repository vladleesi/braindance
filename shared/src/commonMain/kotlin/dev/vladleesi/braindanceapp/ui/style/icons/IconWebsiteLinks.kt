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

internal val BookOpen: ImageVector by lazy {
    ImageVector
        .Builder("BookOpen", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("M12 7v14")
        .outlinePath(
            "M3 18a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h5a4 4 0 0 1 4 4 4 4 0 0 1 4-4h5a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1" +
                "h-6a3 3 0 0 0-3 3 3 3 0 0 0-3-3z",
        ).build()
}
