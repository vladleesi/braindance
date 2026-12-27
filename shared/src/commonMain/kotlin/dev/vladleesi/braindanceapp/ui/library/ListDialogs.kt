// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.library_delete_body
import dev.vladleesi.braindanceapp.resources.library_delete_title
import dev.vladleesi.braindanceapp.resources.library_dialog_cancel
import dev.vladleesi.braindanceapp.resources.library_dialog_close
import dev.vladleesi.braindanceapp.resources.library_dialog_create
import dev.vladleesi.braindanceapp.resources.library_dialog_delete
import dev.vladleesi.braindanceapp.resources.library_dialog_edit_title
import dev.vladleesi.braindanceapp.resources.library_dialog_new_title
import dev.vladleesi.braindanceapp.resources.library_dialog_save
import dev.vladleesi.braindanceapp.resources.library_field_counter
import dev.vladleesi.braindanceapp.resources.library_field_description
import dev.vladleesi.braindanceapp.resources.library_field_description_placeholder
import dev.vladleesi.braindanceapp.resources.library_field_name
import dev.vladleesi.braindanceapp.resources.library_list_public
import dev.vladleesi.braindanceapp.resources.library_list_public_detail
import dev.vladleesi.braindanceapp.resources.library_problem_at_limit
import dev.vladleesi.braindanceapp.resources.library_problem_description
import dev.vladleesi.braindanceapp.resources.library_problem_name
import dev.vladleesi.braindanceapp.resources.library_problem_not_available
import dev.vladleesi.braindanceapp.ui.components.AppDialog
import dev.vladleesi.braindanceapp.ui.components.DangerButton
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.Switch
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.accent
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.divider
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.icons.AlertCircle
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import org.jetbrains.compose.resources.stringResource

/** Names the rule above Delete list, for the test that it is drawn. */
internal const val HAIRLINE_TAG = "list-form-hairline"
private val FieldHeight = 52.dp
private val ProblemIconSize = 18.dp

/** Why a list's name or description was not accepted, in words. */
@Composable
internal fun ListFormProblem.text(): String =
    stringResource(
        when (this) {
            ListFormProblem.Name -> Res.string.library_problem_name
            ListFormProblem.Description -> Res.string.library_problem_description
            ListFormProblem.AtLimit -> Res.string.library_problem_at_limit
            ListFormProblem.NotAvailable -> Res.string.library_problem_not_available
        },
    )

/** A problem with the alert icon in the danger colour, announced politely when it appears. */
@Composable
internal fun LibraryProblemText(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = AlertCircle,
            contentDescription = null,
            tint = danger,
            modifier = Modifier.padding(top = Dimens.micro).size(ProblemIconSize),
        )
        Text(text = text, style = productType.label, color = danger)
    }
}

/**
 * A text field in the look of the sign-in fields: the label above, a filled box that gets a 2 dp outline when focused
 * (or in the danger colour when [invalid]), and a counter of how much of [maxLength] is used. Nothing is offered to
 * autofill, and the text never goes past [maxLength].
 */
@Composable
@Suppress("LongParameterList")
internal fun LibraryTextField(
    state: TextFieldState,
    label: String,
    maxLength: Int,
    modifier: Modifier = Modifier,
    multiLine: Boolean = false,
    invalid: Boolean = false,
    imeAction: ImeAction = ImeAction.Next,
    placeholder: String? = null,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onDone: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val outline =
        when {
            invalid -> danger
            focused -> foreground
            else -> null
        }
    val counter = stringResource(Res.string.library_field_counter, state.text.length, maxLength)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, style = productType.label, color = textMuted, modifier = Modifier.weight(1f))
            Text(text = counter, style = productType.caption, color = textMuted)
        }
        BasicTextField(
            state = state,
            inputTransformation = InputTransformation.maxLengthTrim(maxLength),
            lineLimits =
                if (multiLine) {
                    TextFieldLineLimits.MultiLine(
                        minHeightInLines = 3,
                        maxHeightInLines = 6,
                    )
                } else {
                    TextFieldLineLimits.SingleLine
                },
            textStyle = productType.body.copy(color = foreground),
            cursorBrush = SolidColor(accent),
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = if (multiLine) ImeAction.Default else imeAction,
                ),
            onKeyboardAction =
                KeyboardActionHandler { performDefaultAction ->
                    if (imeAction == ImeAction.Done) onDone() else performDefaultAction()
                },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused },
            decorator = { inner ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = FieldHeight)
                            .background(control, CornerShapes.row)
                            .then(
                                if (outline !=
                                    null
                                ) {
                                    Modifier.border(Dimens.focusStroke, outline, CornerShapes.row)
                                } else {
                                    Modifier
                                },
                            ).padding(horizontal = Dimens.space4, vertical = Dimens.space3),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (placeholder != null && state.text.isEmpty()) {
                        Text(text = placeholder, style = productType.body, color = textMuted)
                    }
                    inner()
                }
            },
        )
    }
}

/**
 * The New list and Edit list dialog. [onSubmit] gets the cleaned-up input from the field texts and answers what is
 * wrong, or null when it took the values: then the screen closes the dialog. A second tap of the main button while
 * the first is still handled does nothing. A problem about the name or the limit sits under the name, one about the
 * description under it. Edit also offers [onDelete], a quiet button under a rule.
 */
@Composable
@Suppress("LongMethod")
internal fun ListFormDialog(
    mode: ListFormMode,
    initialName: String,
    initialDescription: String,
    onSubmit: (name: String, description: String, isPublic: Boolean) -> ListFormProblem?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    initialPublic: Boolean = false,
    onDelete: (() -> Unit)? = null,
) {
    val name = rememberTextFieldState(initialName)
    var isPublic by remember { mutableStateOf(initialPublic) }
    val description = rememberTextFieldState(initialDescription)
    var problem by remember { mutableStateOf<ListFormProblem?>(null) }
    var handled by remember { mutableStateOf(false) }
    val nameFocus = remember { FocusRequester() }
    // A new list starts in its name, so the keyboard is already up. An edit keeps the keyboard down.
    if (mode == ListFormMode.New) LaunchedEffect(Unit) { nameFocus.requestFocus() }
    val submit = {
        if (!handled) {
            val found = onSubmit(name.text.toString(), description.text.toString(), isPublic)
            problem = found
            handled = found == null
        }
    }
    AppDialog(
        title =
            stringResource(
                if (mode ==
                    ListFormMode.New
                ) {
                    Res.string.library_dialog_new_title
                } else {
                    Res.string.library_dialog_edit_title
                },
            ),
        onDismissRequest = onDismiss,
        modifier = modifier,
        closeDescription = stringResource(Res.string.library_dialog_close),
        actions = {
            PrimaryButton(
                text =
                    stringResource(
                        if (mode ==
                            ListFormMode.New
                        ) {
                            Res.string.library_dialog_create
                        } else {
                            Res.string.library_dialog_save
                        },
                    ),
                onClick = submit,
                modifier = Modifier.fillMaxWidth(),
            )
            TonalButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(Res.string.library_dialog_cancel), style = productType.label)
            }
            if (onDelete != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = Dimens.space2)
                        .height(Dimens.one)
                        .background(divider)
                        .testTag(HAIRLINE_TAG),
                )
                QuietDangerButton(text = stringResource(Res.string.library_dialog_delete), onClick = onDelete)
            }
        },
    ) {
        val nameProblem = problem?.takeIf { it != ListFormProblem.Description }
        LibraryTextField(
            state = name,
            label = stringResource(Res.string.library_field_name),
            maxLength = LibraryRules.MAX_NAME_LENGTH,
            invalid = nameProblem != null,
            focusRequester = nameFocus,
        )
        nameProblem?.let { LibraryProblemText(it.text()) }
        LibraryTextField(
            state = description,
            label = stringResource(Res.string.library_field_description),
            maxLength = LibraryRules.MAX_DESCRIPTION_LENGTH,
            multiLine = true,
            invalid = problem == ListFormProblem.Description,
            placeholder = stringResource(Res.string.library_field_description_placeholder),
        )
        if (problem == ListFormProblem.Description) LibraryProblemText(ListFormProblem.Description.text())
        VisibilityRow(isPublic = isPublic, onChange = { isPublic = it })
    }
}

/** The switch that shows the list on the player's public profile. It is saved with the rest of the form. */
@Composable
private fun VisibilityRow(
    isPublic: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val title = stringResource(Res.string.library_list_public)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
            Text(text = title, style = productType.label.copy(fontWeight = FontWeight.SemiBold), color = foreground)
            Text(
                text = stringResource(Res.string.library_list_public_detail),
                style = productType.caption,
                color = textMuted,
            )
        }
        Switch(
            checked = isPublic,
            onCheckedChange = onChange,
            modifier =
                Modifier.semantics {
                    contentDescription =
                        title
                },
        )
    }
}

@Composable
private fun QuietDangerButton(
    text: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.touchMin)
                .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = productType.label, color = danger)
    }
}

/**
 * The confirmation before a list is deleted: the title names the list, Cancel comes first and Delete list below it.
 * Back means Cancel, a tap outside does nothing, and no button has focus until the player moves to it.
 */
@Composable
internal fun DeleteListDialog(
    listName: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var handled by remember { mutableStateOf(false) }
    AppDialog(
        title = stringResource(Res.string.library_delete_title, listName),
        onDismissRequest = onCancel,
        modifier = modifier,
        actions = {
            TonalButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(Res.string.library_dialog_cancel), style = productType.label)
            }
            DangerButton(
                text = stringResource(Res.string.library_dialog_delete),
                onClick = {
                    if (!handled) {
                        handled = true
                        onConfirm()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        Text(text = stringResource(Res.string.library_delete_body), style = productType.body, color = foreground)
    }
}

@Preview
@Composable
internal fun ListFormDialogDarkPreview() {
    BraindanceTheme {
        ListFormDialog(
            mode = ListFormMode.Edit,
            initialName = "Co-op nights",
            initialDescription = "Games for four.",
            onSubmit = { _, _, _ -> null },
            onDismiss = {},
            onDelete = {},
        )
    }
}

@Preview
@Composable
internal fun DeleteListDialogLightPreview() {
    BraindanceTheme(darkTheme = false) {
        DeleteListDialog(listName = "Co-op nights", onConfirm = {}, onCancel = {})
    }
}

@Preview
@Composable
internal fun LibraryTextFieldLightPreview() {
    BraindanceTheme(darkTheme = false) {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
            LibraryTextField(state = TextFieldState("Roguelikes"), label = "Name", maxLength = 60)
            LibraryTextField(state = TextFieldState(""), label = "Name", maxLength = 60, invalid = true)
            LibraryProblemText(ListFormProblem.Name.text())
        }
    }
}
