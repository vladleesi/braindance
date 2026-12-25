// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

private const val EYE_OUTLINE = "M2 12C5 6.5 8.5 5 12 5C15.5 5 19 6.5 22 12C19 17.5 15.5 19 12 19C8.5 19 5 17.5 2 12Z"
private const val EYE_PUPIL = "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0 -6Z"

/** An open eye: the password is showing. Own artwork in the style of the other 24-unit icons. */
val Eye: ImageVector by lazy {
    ImageVector
        .Builder("Eye", 24.dp, 24.dp, 24f, 24f)
        .outlinePath(EYE_OUTLINE)
        .outlinePath(EYE_PUPIL)
        .build()
}

/** A struck-through eye: the password is hidden. */
val EyeOff: ImageVector by lazy {
    ImageVector
        .Builder("EyeOff", 24.dp, 24.dp, 24f, 24f)
        .outlinePath(EYE_OUTLINE)
        .outlinePath(EYE_PUPIL)
        .outlinePath("M4 4L20 20")
        .build()
}

/** A circle with an exclamation mark, beside an error. */
val AlertCircle: ImageVector by lazy {
    ImageVector
        .Builder("AlertCircle", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0 -18Z")
        .outlinePath("M12 7.5V12.5")
        .outlinePath("M12 16H12.01")
        .build()
}

/** A check mark for a met requirement. */
val Tick: ImageVector by lazy {
    ImageVector
        .Builder("Tick", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("M5 12.5L9.5 17L19 7.5")
        .build()
}
