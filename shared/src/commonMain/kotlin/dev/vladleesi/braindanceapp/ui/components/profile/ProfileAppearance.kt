// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.profile_appearance
import dev.vladleesi.braindanceapp.resources.profile_appearance_description
import dev.vladleesi.braindanceapp.system.ThemeMode
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.ui.components.ThemePicker
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ProfileAppearance(
    mode: ThemeMode,
    onChooseTheme: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val desktop = desktopLayout() != null
    Column(
        modifier = modifier,
        verticalArrangement =
            Arrangement.spacedBy(
                if (desktop) {
                    Dimens.space4
                } else {
                    Dimens.space3 +
                        Dimens.micro
                },
            ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space1)) {
            Text(
                text = stringResource(Res.string.profile_appearance),
                style = if (desktop) productType.h2 else productType.h2Mobile,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(Res.string.profile_appearance_description),
                style = if (desktop) productType.label.copy(fontWeight = FontWeight.Normal) else productType.meta,
                color = textMuted,
            )
        }
        ThemePicker(selectedMode = mode, onSelect = onChooseTheme)
    }
}

@Preview
@Composable
internal fun ProfileAppearancePreview() {
    BraindanceTheme(darkTheme = false) {
        Column(Modifier.background(background).padding(Dimens.space4)) {
            ProfileAppearance(mode = ThemeMode.Light, onChooseTheme = {})
        }
    }
}
