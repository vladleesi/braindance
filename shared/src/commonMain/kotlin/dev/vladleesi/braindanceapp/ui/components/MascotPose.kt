// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.bd_error
import dev.vladleesi.braindanceapp.resources.bd_still
import org.jetbrains.compose.resources.DrawableResource

/** The poses BD has in the apps: standing still, and the error pose. */
internal enum class MascotPose(
    val picture: DrawableResource,
) {
    Still(Res.drawable.bd_still),
    Error(Res.drawable.bd_error),
}
