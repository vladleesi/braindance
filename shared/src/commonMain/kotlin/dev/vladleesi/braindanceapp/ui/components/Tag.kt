// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.textMuted

/**
 * A small label for a status or category, such as "Coming soon": an outlined pill, like the landing site's tags. It
 * is information, not a control; use a chip or a button for anything that can be pressed.
 */
@Composable
fun Tag(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = textMuted,
    borderColor: Color = line,
) {
    Text(
        text = text,
        modifier =
            modifier
                .border(Dimens.one, borderColor, CornerShapes.pill)
                .padding(horizontal = Dimens.space3, vertical = Dimens.space1),
        style = if (desktopLayout() == null) productType.caption else productType.meta,
        color = color,
    )
}

@Preview
@Composable
internal fun TagPreview() {
    BraindanceTheme {
        Box(modifier = Modifier.background(surface).padding(Dimens.medium)) {
            Tag(text = "Coming soon")
        }
    }
}
