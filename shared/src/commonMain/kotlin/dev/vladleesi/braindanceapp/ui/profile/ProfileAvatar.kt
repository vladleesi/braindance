// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.icons.User
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.style.textMuted

private const val ICON_SHARE = 0.44f

/**
 * The account's initial on the control fill, as Settings draws the person, or the plain silhouette while there is no
 * name to take an initial from. There is no photo yet.
 */
@Composable
internal fun ProfileAvatar(
    name: String?,
    size: Dp,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val initial = name?.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
    if (initial == null) {
        // The user icon in the round, as the web draws it (InitialAvatar), not the placeholder figure.
        Box(modifier = modifier.size(size).background(control, CircleShape), contentAlignment = Alignment.Center) {
            Icon(User, contentDescription = null, tint = textMuted, modifier = Modifier.size(size * ICON_SHARE))
        }
        return
    }
    Box(modifier = modifier.size(size).background(control, CircleShape), contentAlignment = Alignment.Center) {
        Text(
            text = initial.toString(),
            style = productType.h3.copy(fontSize = fontSize, fontWeight = FontWeight.SemiBold),
            color = text,
        )
    }
}

@Preview
@Composable
internal fun ProfileAvatarPreview() {
    BraindanceTheme {
        ProfileAvatar(name = "Yellow Comet", size = 72.dp, fontSize = 28.sp, modifier = Modifier.padding(Dimens.space4))
    }
}
