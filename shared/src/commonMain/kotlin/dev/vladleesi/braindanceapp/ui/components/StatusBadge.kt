// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.hotMagenta
import dev.vladleesi.braindanceapp.ui.style.pinkText

// The badge matches the landing site's "Coming soon" tag: lighter text on a faint hot magenta tint.
private const val BADGE_BACKGROUND_ALPHA = 0.14f

/**
 * A badge for a stage or a restriction, such as "In development", "Early access", or "Adult": semibold text on a faint
 * hot magenta tint, without an outline. Every status uses the same look, so they read as one family beside the plain
 * outlined [Tag]. It is information, not a control.
 */
@Composable
fun StatusBadge(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold),
        color = pinkText,
        maxLines = 1,
        modifier =
            modifier
                .background(hotMagenta.copy(alpha = BADGE_BACKGROUND_ALPHA), CornerShapes.pill)
                // The same size as the app's other tags, such as Coming soon.
                .padding(horizontal = Dimens.small, vertical = Dimens.micro),
    )
}

@Preview
@Composable
internal fun StatusBadgePreview() {
    BraindanceTheme {
        Row(modifier = Modifier.padding(Dimens.medium)) {
            StatusBadge(text = "Early access")
        }
    }
}
