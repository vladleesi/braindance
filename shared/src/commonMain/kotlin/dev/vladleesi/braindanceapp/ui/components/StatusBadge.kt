// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType

/** A neutral outlined status, such as a "Coming soon" label or the app's version status. */
@Composable
fun StatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    small: Boolean = false,
) {
    Text(
        text = text,
        style = productType.caption.copy(fontWeight = FontWeight.Medium, fontSize = if (small) 11.sp else 12.sp),
        color = foreground,
        maxLines = 1,
        modifier =
            modifier
                .border(Dimens.one, line, CornerShapes.pill)
                .padding(
                    horizontal = if (small) Dimens.space2 + Dimens.micro / 2 else Dimens.space3 - Dimens.micro,
                    vertical = if (small) Dimens.micro else Dimens.space1 - Dimens.micro / 2,
                ),
    )
}

@Preview
@Composable
internal fun StatusBadgePreview() {
    BraindanceTheme {
        Row(modifier = Modifier.padding(Dimens.space4)) {
            StatusBadge(text = "Early access")
        }
    }
}
