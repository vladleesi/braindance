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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
 * [labelAction] sits at the end of the label row, such as "Forgot password?". [hint] is a quiet note under the field.
 */
@Suppress("LongParameterList")
@Composable
internal fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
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
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(it.take(kind.maxLength)) },
            enabled = enabled,
            singleLine = true,
            interactionSource = interactionSource,
            textStyle = kind.textStyle().copy(color = textColor),
            cursorBrush = SolidColor(accent),
            visualTransformation =
                if (secret && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = kind.keyboardOptions(imeAction),
            keyboardActions = KeyboardActions(onDone = { onDone() }, onGo = { onDone() }),
            modifier =
                Modifier.fillMaxWidth().focusRequester(focusRequester).semantics {
                    contentType =
                        kind.contentType()
                },
            decorationBox = { inner ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = FieldHeight)
                            .background(control, CornerShapes.row)
                            .then(
                                if (outline !=
                                    null
                                ) {
                                    Modifier.border(FieldOutline, outline, CornerShapes.row)
                                } else {
                                    Modifier
                                },
                            ).padding(start = Dimens.space4, end = if (secret) Dimens.space1 else Dimens.space4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(text = placeholder, style = kind.textStyle(), color = textMuted)
                        }
                        inner()
                    }
                    if (secret) RevealButton(revealed) { revealed = !revealed }
                }
            },
        )
        if (hint != null) Text(text = hint, style = productType.meta, color = textMuted)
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

/** A one-time code field: digits only, at most [CODE_LENGTH], so pasted codes with spaces or dashes still work. */
@Composable
internal fun CodeField(
    code: String,
    onCodeChange: (String) -> Unit,
    busy: Boolean,
    invalid: Boolean,
    onDone: () -> Unit,
) {
    // A code field only ever appears after the person asked for a code, so it starts focused.
    AuthTextField(
        autofocus = true,
        value = code,
        onValueChange = { onCodeChange(it.filter(Char::isDigit).take(CODE_LENGTH)) },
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
                value = "",
                onValueChange = {},
                label = "Email",
                kind = AuthField.Email,
                placeholder = "you@example.com",
            )
            AuthTextField(
                value = "correct horse battery",
                onValueChange = {},
                label = "Password",
                kind = AuthField.Password,
                invalid = true,
            )
            AuthTextField(
                value = "",
                onValueChange = {},
                label = "Name",
                kind = AuthField.Name,
                optional = true,
                hint = "Shown next to your ratings and reviews.",
            )
            AuthTextField(value = "037822", onValueChange = {}, label = "Code", kind = AuthField.Code)
        }
    }
}
