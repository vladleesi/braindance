// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_date_cancel
import dev.vladleesi.braindanceapp.resources.game_log_done
import dev.vladleesi.braindanceapp.ui.style.DarkAppColors
import dev.vladleesi.braindanceapp.ui.style.LocalAppColors
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

// Where Material puts the picker's own title.
private val TitlePadding = PaddingValues(start = 24.dp, end = 12.dp, top = 16.dp)

/** Material 3's date picker, in the app's colours. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal actual fun DayPicker(
    request: DayRequest,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val (title, selected, earliest, latest) = request
    val state =
        rememberDatePickerState(
            initialSelectedDateMillis = selected?.toPickerMillis(),
            initialDisplayedMonthMillis = (selected ?: latest).toPickerMillis(),
            yearRange = earliest.year..latest.year,
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = pickerDay(utcTimeMillis) in earliest..latest

                    override fun isSelectableYear(year: Int) = year in earliest.year..latest.year
                },
        )
    MaterialTheme(colorScheme = appColorScheme()) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { onPick(pickerDay(it)) }
                        onDismiss()
                    },
                ) {
                    Text(stringResource(Res.string.game_log_done))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.game_log_date_cancel)) }
            },
        ) {
            DatePicker(
                state = state,
                title = { Text(title, modifier = Modifier.padding(TitlePadding)) },
                showModeToggle = true,
                colors = DatePickerDefaults.colors(),
            )
        }
    }
}

@Composable
private fun appColorScheme(): ColorScheme {
    val colors = LocalAppColors.current
    val base = if (colors == DarkAppColors) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = colors.inverse,
        onPrimary = colors.inverseText,
        surface = colors.surface,
        surfaceContainerHigh = colors.surface,
        onSurface = colors.text,
        onSurfaceVariant = colors.textMuted,
        secondaryContainer = colors.control,
        onSecondaryContainer = colors.text,
        outline = colors.textMuted,
        outlineVariant = colors.line,
        error = colors.danger,
    )
}
