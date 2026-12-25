// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

// The line icons of the Settings boards, drawn as the web app draws them (Icon.tsx). Own artwork in the style of the
// other 24-unit icons.

/** A person: the head and the shoulders. */
val User: ImageVector by lazy {
    ImageVector
        .Builder("User", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("M12 4a4 4 0 1 0 0 8a4 4 0 1 0 0 -8")
        .outlinePath("M5 20c1.2 -3.5 4 -5 7 -5s5.8 1.5 7 5")
        .build()
}

/** A shield, for sign-in and security. */
val Shield: ImageVector by lazy {
    ImageVector
        .Builder("Shield", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("M12 3l7 3v5c0 4.6 -3 8.2 -7 10c-4 -1.8 -7 -5.4 -7 -10V6z")
        .build()
}

/** A door with an arrow leaving it, for Sign out. */
val SignOut: ImageVector by lazy {
    ImageVector
        .Builder("SignOut", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("M10 4H5v16h5")
        .outlinePath("M15 8l4 4l-4 4")
        .outlinePath("M19 12H9")
        .build()
}

/** The sun, for the light theme. */
val Sun: ImageVector by lazy {
    ImageVector
        .Builder("Sun", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0 -8")
        .outlinePath("M12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.5 1.5M17.5 17.5L19 19M19 5l-1.5 1.5M6.5 17.5L5 19")
        .build()
}

/** A screen, for the theme that follows the device. */
val Monitor: ImageVector by lazy {
    ImageVector
        .Builder("Monitor", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("M4 5h16v11H4z")
        .outlinePath("M9 20h6M12 16v4")
        .build()
}

/** The moon, for the dark theme. */
val Moon: ImageVector by lazy {
    ImageVector
        .Builder("Moon", 24.dp, 24.dp, 24f, 24f)
        .outlinePath("M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z")
        .build()
}
