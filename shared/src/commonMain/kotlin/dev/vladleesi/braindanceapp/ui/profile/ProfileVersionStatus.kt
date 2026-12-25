// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import dev.vladleesi.braindanceapp.ui.components.StatusBadge
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted

/**
 * The app version and a neutral outlined badge for the development stage ([statusLabel]) after it. The badge wraps to
 * its own line when the text is enlarged or translated at length.
 */
@Composable
fun ProfileVersionStatus(
    versionLabel: String,
    statusLabel: String,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3 - Dimens.micro),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = versionLabel,
            style = productType.meta.copy(fontWeight = FontWeight.Normal),
            color = textMuted,
        )
        StatusBadge(text = statusLabel)
    }
}

@Preview
@Composable
internal fun ProfileVersionStatusPreview() {
    BraindanceTheme {
        ProfileVersionStatus(
            versionLabel = "Version 1.0.0",
            statusLabel = "In development",
            modifier = Modifier.padding(Dimens.space4),
        )
    }
}
