// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

// The four faces of a log's verdict, the same drawings as the web app's.

private const val FACE = "M12 2.5a9.5 9.5 0 1 0 0 19a9.5 9.5 0 1 0 0-19"

val FaceNotForMe: ImageVector by lazy {
    face("FaceNotForMe", "M9 9.2v1.6M15 9.2v1.6M8.2 16.4c1-1.4 2.3-2.1 3.8-2.1s2.8.7 3.8 2.1")
}

val FaceMixed: ImageVector by lazy { face("FaceMixed", "M9 9.2v1.6M15 9.2v1.6M8.5 15.3h7") }

val FaceLiked: ImageVector by lazy {
    face("FaceLiked", "M9 9.2v1.6M15 9.2v1.6M8.2 14.2c1 1.4 2.3 2.1 3.8 2.1s2.8-.7 3.8-2.1")
}

val FaceLoved: ImageVector by lazy {
    face("FaceLoved", "M7.9 10.4c.5-1 1.8-1 2.3 0M13.8 10.4c.5-1 1.8-1 2.3 0M7.8 13.6h8.4a4.2 4.2 0 0 1-8.4 0z")
}

private fun face(
    name: String,
    expression: String,
): ImageVector =
    ImageVector
        .Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            outlinePath(FACE)
            outlinePath(expression)
        }.build()
