// SPDX-License-Identifier: MPL-2.0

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
import dev.vladleesi.braindanceapp.ui.style.heroLine
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType

/** A neutral outlined status for a game, the app, or a placeholder. */
@Composable
fun StatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    onHero: Boolean = false,
    small: Boolean = false,
) {
    Text(
        text = text,
        style = productType.caption.copy(fontWeight = FontWeight.Medium, fontSize = if (small) 11.sp else 12.sp),
        color = if (onHero) heroText else foreground,
        maxLines = 1,
        modifier =
            modifier
                .border(Dimens.one, if (onHero) heroLine else line, CornerShapes.pill)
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
