// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.error_screen_error_message
import dev.vladleesi.braindanceapp.resources.error_screen_retry_button_text
import dev.vladleesi.braindanceapp.resources.error_screen_title
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import org.jetbrains.compose.resources.stringResource

private val MascotSize = 132.dp
private const val MAX_ERROR_MESSAGE_LINES = 10

@Composable
fun ErrorScreen(
    modifier: Modifier = Modifier,
    title: String = stringResource(Res.string.error_screen_title),
    errorMessage: String = stringResource(Res.string.error_screen_error_message),
    retryButtonText: String = stringResource(Res.string.error_screen_retry_button_text),
    onRetry: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .padding(Dimens.space4),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Mascot(pose = MascotPose.Error, size = MascotSize)
            Spacer(Modifier.height(Dimens.space5))
            Text(
                text = title,
                style = productType.titleMobile,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )

            Text(
                text = errorMessage,
                style = productType.body,
                color = textMuted,
                textAlign = TextAlign.Center,
                maxLines = MAX_ERROR_MESSAGE_LINES,
                modifier = Modifier.padding(horizontal = Dimens.space4, vertical = Dimens.space2),
            )

            Spacer(modifier = Modifier.height(Dimens.space4))

            PrimaryButton(text = retryButtonText, onClick = onRetry)
        }
    }
}

@Preview
@Composable
internal fun ErrorScreenPreview() {
    BraindanceTheme {
        ErrorScreen(onRetry = {})
    }
}
