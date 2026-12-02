// SPDX-License-Identifier: CC0-1.0
// Simple Icons artwork; the logos are trademarks of their owners. See THIRD_PARTY_NOTICES.md and LICENSES/.

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

private const val X_PATH =
    "M18.901 1.153h3.68l-8.04 9.19L24 22.846h-7.406l-5.8-7.584-6.638 7.584H.474l8.6-9.83L0 " +
        "1.154h7.594l5.243 6.932ZM17.61 20.644h2.039L6.486 3.24H4.298Z"

internal val XLogo: ImageVector by lazy {
    ImageVector
        .Builder("XLogo", 24.dp, 24.dp, 24f, 24f)
        .filledPath(X_PATH)
        .build()
}
