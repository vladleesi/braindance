// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_date_cancel
import dev.vladleesi.braindanceapp.resources.game_log_done
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

/** The system's calendar in a sheet of its own, over everything the app draws. */
@Composable
internal actual fun DayPicker(
    request: DayRequest,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val host = LocalUIViewController.current
    val cancel = stringResource(Res.string.game_log_date_cancel)
    val done = stringResource(Res.string.game_log_done)
    val picked by rememberUpdatedState(onPick)
    val dismissed by rememberUpdatedState(onDismiss)
    DisposableEffect(host) {
        val sheet =
            DaySheet(
                words = DaySheetWords(cancel, done),
                request = request,
                onPick = { picked(it) },
                onDismiss = { dismissed() },
            )
        host.presentViewController(sheet.controller, animated = true, completion = null)
        onDispose { sheet.close() }
    }
}
