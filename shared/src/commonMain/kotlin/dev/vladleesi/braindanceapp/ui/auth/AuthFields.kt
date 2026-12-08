// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.vladleesi.braindanceapp.data.auth.MAX_EMAIL_LENGTH
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.auth_code
import dev.vladleesi.braindanceapp.resources.auth_hide_password
import dev.vladleesi.braindanceapp.resources.auth_optional
import dev.vladleesi.braindanceapp.resources.auth_show_password
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.accent
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.icons.Eye
import dev.vladleesi.braindanceapp.ui.style.icons.EyeOff
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import org.jetbrains.compose.resources.stringResource
import dev.vladleesi.braindanceapp.ui.style.text as textColor

private val FieldHeight = 52.dp
private val FieldOutline = 2.dp
private val RevealIconSize = 20.dp
private const val CODE_LETTER_SPACING = 0.4f

/** What a field holds, which sets its keyboard, autofill hint, length limit, and whether it hides its text. */
enum class AuthField(
    /** The most characters the field takes, so a huge paste cannot freeze the page. */
    internal val maxLength: Int,
) {
    Email(MAX_EMAIL_LENGTH),
    Password(MAX_SECRET_LENGTH),
    NewPassword(MAX_SECRET_LENGTH),
    Code(CODE_LENGTH),
    RecoveryCode(MAX_RECOVERY_CODE_LENGTH),
    Name(MAX_NAME_LENGTH),
}

/** Digits in an email or authenticator code. */
internal const val CODE_LENGTH = 6

/** The backend accepts 128; the field allows more so its own "too long" answer can explain, not silent truncation. */
private const val MAX_SECRET_LENGTH = 256
private const val MAX_RECOVERY_CODE_LENGTH = 64
private const val MAX_NAME_LENGTH = 100

/**
 * A labelled single-line field in the Echo style: a filled, rounded box that gets a 2 dp outline in the text color
 * while focused and in the danger color while [invalid]. Passwords hide their text behind an eye button, codes are set
 * large and spaced, and every kind tells the platform's autofill and password managers what it holds.
 *
 * [state] holds the text, limited to the kind's length, and codes keep only their digits. [labelAction] sits at the end
 * of the label row, such as "Forgot password?". [hint] is a quiet note under the field.
 */
@Suppress("LongParameterList")
@Composable
internal fun AuthTextField(
    state: TextFieldState,
    label: String,
    kind: AuthField,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Next,
    onDone: () -> Unit = {},
    enabled: Boolean = true,
    invalid: Boolean = false,
    optional: Boolean = false,
    placeholder: String? = null,
    hint: String? = null,
    autofocus: Boolean = false,
    labelAction: (@Composable () -> Unit)? = null,
) {
    val secret = kind == AuthField.Password || kind == AuthField.NewPassword
    var revealed by rememberSaveable { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val focusRequester = remember { FocusRequester() }
    // Later steps of a flow start in their field; the first step does not, so a phone's keyboard stays down.
    if (autofocus) LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val outline =
        when {
            invalid -> danger
            focused -> textColor
            else -> null
        }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(text = label, style = productType.label, color = textMuted)
            if (optional) {
                Text(
                    text = " ${stringResource(Res.string.auth_optional)}",
                    style = productType.label,
                    color = textMuted,
                )
            }
            Box(Modifier.weight(1f))
            labelAction?.invoke()
        }
        val fieldModifier =
            Modifier.fillMaxWidth().focusRequester(focusRequester).semantics {
                contentType = kind.contentType()
            }
        val inputTransformation = remember(kind) { AuthInput(kind) }
        val textStyle = kind.textStyle().copy(color = textColor)
        val cursorBrush = SolidColor(accent)
        val keyboardOptions = kind.keyboardOptions(imeAction)
        // Done and Go finish the step; any other action, such as Next, keeps its default.
        val onKeyboardAction =
            KeyboardActionHandler { performDefaultAction ->
                if (imeAction == ImeAction.Done || imeAction == ImeAction.Go) onDone() else performDefaultAction()
            }
        val decorator =
            TextFieldDecorator { inner ->
                FieldBox(
                    outline = outline,
                    placeholder = placeholder?.takeIf { state.text.isEmpty() },
                    placeholderStyle = kind.textStyle(),
                    trailing = if (secret) ({ RevealButton(revealed) { revealed = !revealed } }) else null,
                    inner = inner,
                )
            }
        if (secret) {
            BasicSecureTextField(
                state = state,
                enabled = enabled,
                inputTransformation = inputTransformation,
                interactionSource = interactionSource,
                textStyle = textStyle,
                cursorBrush = cursorBrush,
                textObfuscationMode = if (revealed) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
                keyboardOptions = keyboardOptions,
                onKeyboardAction = onKeyboardAction,
                modifier = fieldModifier,
                decorator = decorator,
            )
        } else {
            BasicTextField(
                state = state,
                enabled = enabled,
                inputTransformation = inputTransformation,
                lineLimits = TextFieldLineLimits.SingleLine,
                interactionSource = interactionSource,
                textStyle = textStyle,
                cursorBrush = cursorBrush,
                keyboardOptions = keyboardOptions,
                onKeyboardAction = onKeyboardAction,
                modifier = fieldModifier,
                decorator = decorator,
            )
        }
        if (hint != null) Text(text = hint, style = productType.meta, color = textMuted)
    }
}

/** The field's filled box: [outline] around it, [placeholder] while it is empty, and an optional [trailing] button. */
@Composable
private fun FieldBox(
    outline: Color?,
    placeholder: String?,
    placeholderStyle: TextStyle,
    trailing: (@Composable () -> Unit)?,
    inner: @Composable () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = FieldHeight)
                .background(control, CornerShapes.row)
                .then(if (outline != null) Modifier.border(FieldOutline, outline, CornerShapes.row) else Modifier)
                .padding(start = Dimens.space4, end = if (trailing != null) Dimens.space1 else Dimens.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (placeholder != null) Text(text = placeholder, style = placeholderStyle, color = textMuted)
            inner()
        }
        trailing?.invoke()
    }
}

@Composable
private fun RevealButton(
    revealed: Boolean,
    onToggle: () -> Unit,
) {
    val description = stringResource(if (revealed) Res.string.auth_hide_password else Res.string.auth_show_password)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(Dimens.touchMin)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics { contentDescription = description },
    ) {
        Icon(
            imageVector = if (revealed) EyeOff else Eye,
            contentDescription = null,
            tint = textMuted,
            modifier = Modifier.size(RevealIconSize),
        )
    }
}

/** Codes read as spaced digits, like the guide's `0 3 7 8 2 2`; everything else is body text. */
@Composable
private fun AuthField.textStyle(): TextStyle =
    if (this == AuthField.Code) {
        productType.h2.copy(letterSpacing = CODE_LETTER_SPACING.em)
    } else {
        productType.body
    }

private fun AuthField.keyboardOptions(imeAction: ImeAction): KeyboardOptions =
    when (this) {
        AuthField.Email ->
            KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false, imeAction = imeAction)
        AuthField.Password, AuthField.NewPassword ->
            KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = imeAction)
        AuthField.Code -> KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = imeAction)
        AuthField.RecoveryCode ->
            KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = imeAction,
            )
        AuthField.Name -> KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = imeAction)
    }

private fun AuthField.contentType(): ContentType =
    when (this) {
        AuthField.Email -> ContentType.EmailAddress + ContentType.Username
        AuthField.Password -> ContentType.Password
        AuthField.NewPassword -> ContentType.NewPassword
        AuthField.Code -> ContentType.SmsOtpCode
        AuthField.RecoveryCode -> ContentType.SmsOtpCode
        AuthField.Name -> ContentType.PersonFullName
    }

/**
 * Cuts what is typed or pasted to the kind's [AuthField.maxLength]. Codes keep only their digits, so pasted codes with
 * spaces or dashes still work.
 */
private class AuthInput(
    private val kind: AuthField,
) : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val text = asCharSequence()
        val digits = if (kind == AuthField.Code) text.filter(Char::isDigit) else text
        val kept = digits.take(kind.maxLength)
        if (kept.length != length) replace(0, length, kept)
    }
}

/**
 * A field's [state] for text that a ViewModel keeps a copy of, which it starts from. Edits reach the ViewModel through
 * [onEdit] a moment after they are made, so an action that reads the ViewModel's copy calls [report] first. Each text
 * is reported once, so a late report cannot undo what that action did. The ViewModel must not change the text while
 * the field shows it.
 */
@Stable
internal class ReportedTextFieldState(
    initial: String,
    private val onEdit: (String) -> Unit,
) {
    val state = TextFieldState(initial)
    private var reported = initial

    /** Reports the current text now, unless it was already reported. */
    fun report() {
        val text = state.text.toString()
        if (text != reported) {
            reported = text
            onEdit(text)
        }
    }
}

/** A [ReportedTextFieldState] that reports each edit to [onEdit]. */
@Composable
internal fun rememberReportedTextFieldState(
    initial: String,
    onEdit: (String) -> Unit,
): ReportedTextFieldState {
    val latestOnEdit by rememberUpdatedState(onEdit)
    val field = remember { ReportedTextFieldState(initial) { text -> latestOnEdit(text) } }
    LaunchedEffect(field) {
        snapshotFlow { field.state.text.toString() }.collect { field.report() }
    }
    return field
}

/** A one-time code field: digits only, at most [CODE_LENGTH]. */
@Composable
internal fun CodeField(
    code: TextFieldState,
    busy: Boolean,
    invalid: Boolean,
    onDone: () -> Unit,
) {
    // A code field only ever appears after the person asked for a code, so it starts focused.
    AuthTextField(
        autofocus = true,
        state = code,
        label = stringResource(Res.string.auth_code),
        kind = AuthField.Code,
        imeAction = ImeAction.Done,
        onDone = onDone,
        enabled = !busy,
        invalid = invalid,
    )
}

@Preview
@Composable
internal fun AuthTextFieldPreview() {
    BraindanceTheme {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            AuthTextField(
                state = TextFieldState(),
                label = "Email",
                kind = AuthField.Email,
                placeholder = "you@example.com",
            )
            AuthTextField(
                state = TextFieldState("correct horse battery"),
                label = "Password",
                kind = AuthField.Password,
                invalid = true,
            )
            AuthTextField(
                state = TextFieldState(),
                label = "Name",
                kind = AuthField.Name,
                optional = true,
                hint = "Shown next to your ratings and reviews.",
            )
            AuthTextField(state = TextFieldState("037822"), label = "Code", kind = AuthField.Code)
        }
    }
}
