// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted

private val MascotSize = 72.dp
private val PanelMinHeight = 120.dp

/** The outline where a planned page's content will be: BD beside one [title] and one line of [description]. */
@Composable
internal fun PlannedPanel(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = PanelMinHeight)
                .border(Dimens.one, line, CornerShapes.large)
                .padding(horizontal = Dimens.space6, vertical = Dimens.space5),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mascot(pose = MascotPose.Still, size = MascotSize)
        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = productType.h3Mobile, modifier = Modifier.semantics { heading() })
            Text(description, style = productType.meta.copy(fontWeight = FontWeight.Normal), color = textMuted)
        }
    }
}

@Preview(widthDp = 358)
@Composable
internal fun PlannedPanelPreview() {
    BraindanceTheme {
        PlannedPanel(title = "Upcoming releases", description = "Upcoming games and events will appear here by date.")
    }
}
