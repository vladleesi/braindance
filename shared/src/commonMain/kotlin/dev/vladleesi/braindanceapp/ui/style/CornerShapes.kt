// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.style

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable

/** Product corners from the design system. */
object CornerShapes {
    val thumbnail = RoundedCornerShape(Dimens.radiusSm)
    val small = RoundedCornerShape(Dimens.radiusMd)
    val row = RoundedCornerShape(Dimens.radiusLg)
    val large = RoundedCornerShape(Dimens.radiusXl)
    val pill = RoundedCornerShape(percent = 50)

    /** A sheet that rises from the bottom edge: round at the top only. */
    val sheetTop = RoundedCornerShape(topStart = Dimens.radiusXl, topEnd = Dimens.radiusXl)
}

/** The outline of tags and outlined controls. Cards and panels are filled, not outlined. */
val HairlineBorder: BorderStroke
    @Composable @ReadOnlyComposable
    get() = BorderStroke(Dimens.one, line)
