// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.auth_error_client_check
import dev.vladleesi.braindanceapp.resources.auth_error_email_in_use
import dev.vladleesi.braindanceapp.resources.auth_error_email_required
import dev.vladleesi.braindanceapp.resources.auth_error_expired
import dev.vladleesi.braindanceapp.resources.auth_error_identity_in_use
import dev.vladleesi.braindanceapp.resources.auth_error_invalid_code
import dev.vladleesi.braindanceapp.resources.auth_error_invalid_credentials
import dev.vladleesi.braindanceapp.resources.auth_error_invalid_email
import dev.vladleesi.braindanceapp.resources.auth_error_last_method
import dev.vladleesi.braindanceapp.resources.auth_error_locked
import dev.vladleesi.braindanceapp.resources.auth_error_network
import dev.vladleesi.braindanceapp.resources.auth_error_passkey
import dev.vladleesi.braindanceapp.resources.auth_error_password_breached
import dev.vladleesi.braindanceapp.resources.auth_error_password_common
import dev.vladleesi.braindanceapp.resources.auth_error_password_long
import dev.vladleesi.braindanceapp.resources.auth_error_password_short
import dev.vladleesi.braindanceapp.resources.auth_error_session_ended
import dev.vladleesi.braindanceapp.resources.auth_error_step_up
import dev.vladleesi.braindanceapp.resources.auth_error_too_many
import dev.vladleesi.braindanceapp.resources.auth_error_unavailable
import dev.vladleesi.braindanceapp.resources.auth_error_unexpected
import dev.vladleesi.braindanceapp.resources.auth_error_unsupported
import dev.vladleesi.braindanceapp.resources.auth_hide_password
import dev.vladleesi.braindanceapp.resources.auth_show_password
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.TopAppBar
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.accent
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.error
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import dev.vladleesi.braindanceapp.ui.style.text as textColor

private val FieldHeight = 52.dp

/**
 * A settings-style page in the reading column, like Profile: the back bar, then [content] at most the readable width,
 * scrolling as one column.
 */
@Composable
internal fun AuthPage(
    title: String,
    onBackButtonPressed: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val desktop = desktopLayout() != null
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SpacerStatusBarInsets()
            TopAppBar(
                title = title,
                titleStyle = if (desktop) productType.title else productType.pageTitleMobile,
                tabBarColor = Color.Transparent,
                showBackButton = true,
                backButtonBackgroundColor = control,
                onBackButtonPressed = onBackButtonPressed,
            )
            Column(
                modifier =
                    Modifier
                        .pageColumn(pageGutter())
                        .widthIn(max = Dimens.readableTextWidth)
                        .padding(top = if (desktop) Dimens.space4 else Dimens.space6, bottom = Dimens.space18),
                verticalArrangement = Arrangement.spacedBy(Dimens.space4),
                content = content,
            )
        }
    }
}

@Composable
internal fun AuthHeading(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text = text, style = productType.h3, color = textColor, modifier = modifier.semantics { heading() })
}

@Composable
internal fun AuthBody(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text = text, style = productType.body, color = textMuted, modifier = modifier)
}

/** What a field holds, which sets its keyboard, autofill hint, and whether it hides its text. */
enum class AuthField {
    Email,
    Password,
    NewPassword,
    Code,
    RecoveryCode,
    Name,
}

/**
 * A labelled single-line field. Passwords hide their text with a show/hide toggle, and every kind tells the platform's
 * autofill and password managers what it holds.
 */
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
) {
    val secret = kind == AuthField.Password || kind == AuthField.NewPassword
    var revealed by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        Text(text = label, style = productType.label, color = textMuted)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = productType.body.copy(color = textColor),
            cursorBrush = SolidColor(accent),
            visualTransformation =
                if (secret &&
                    !revealed
                ) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
            keyboardOptions = kind.keyboardOptions(imeAction),
            keyboardActions = KeyboardActions(onDone = { onDone() }, onGo = { onDone() }),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics { contentType = kind.contentType() },
            decorationBox = { inner ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = FieldHeight)
                            .background(control, CornerShapes.small)
                            .border(Dimens.one, line, CornerShapes.small)
                            .padding(horizontal = Dimens.space4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) { inner() }
                    if (secret) {
                        Text(
                            text =
                                stringResource(
                                    if (revealed) Res.string.auth_hide_password else Res.string.auth_show_password,
                                ),
                            style = productType.meta,
                            color = accent,
                            modifier =
                                Modifier
                                    .padding(start = Dimens.space3)
                                    .authLink { revealed = !revealed },
                        )
                    }
                }
            },
        )
    }
}

private fun AuthField.keyboardOptions(imeAction: ImeAction): KeyboardOptions =
    when (this) {
        AuthField.Email ->
            KeyboardOptions(
                keyboardType = KeyboardType.Email,
                autoCorrectEnabled = false,
                imeAction = imeAction,
            )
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

/** Text that acts as a small button, such as "Forgot password?" or "Show password". */
internal fun Modifier.authLink(onClick: () -> Unit): Modifier =
    pointerHoverIcon(PointerIcon.Hand).clickable(role = Role.Button, onClick = onClick)

/** A secondary action written as an accent text link. */
@Composable
internal fun AuthLink(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Text(
        text = text,
        style = productType.label,
        color = if (enabled) accent else textMuted,
        modifier =
            modifier
                .padding(
                    vertical = Dimens.space2,
                ).then(if (enabled) Modifier.authLink(onClick) else Modifier),
    )
}

/** The problem in words, announced by screen readers when it appears. */
@Composable
internal fun ProblemText(
    problem: AuthProblem?,
    modifier: Modifier = Modifier,
) {
    if (problem == null) return
    Text(
        text = stringResource(problem.message()),
        style = productType.label,
        color = error,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
internal fun NoticeText(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = productType.label,
        color = textColor,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Suppress("CyclomaticComplexMethod")
internal fun AuthProblem.message(): StringResource =
    when (this) {
        AuthProblem.InvalidCredentials -> Res.string.auth_error_invalid_credentials
        AuthProblem.InvalidCode -> Res.string.auth_error_invalid_code
        AuthProblem.InvalidEmail -> Res.string.auth_error_invalid_email
        AuthProblem.Expired -> Res.string.auth_error_expired
        AuthProblem.PasswordTooShort -> Res.string.auth_error_password_short
        AuthProblem.PasswordTooLong -> Res.string.auth_error_password_long
        AuthProblem.PasswordTooCommon -> Res.string.auth_error_password_common
        AuthProblem.PasswordBreached -> Res.string.auth_error_password_breached
        AuthProblem.EmailInUse -> Res.string.auth_error_email_in_use
        AuthProblem.IdentityInUse -> Res.string.auth_error_identity_in_use
        AuthProblem.LastSignInMethod -> Res.string.auth_error_last_method
        AuthProblem.EmailRequired -> Res.string.auth_error_email_required
        is AuthProblem.StepUpRequired -> Res.string.auth_error_step_up
        is AuthProblem.TooManyAttempts -> if (locked) Res.string.auth_error_locked else Res.string.auth_error_too_many
        AuthProblem.ClientCheckFailed -> Res.string.auth_error_client_check
        AuthProblem.Unsupported -> Res.string.auth_error_unsupported
        AuthProblem.PasskeyRejected -> Res.string.auth_error_passkey
        AuthProblem.Network -> Res.string.auth_error_network
        AuthProblem.Unavailable -> Res.string.auth_error_unavailable
        AuthProblem.SessionEnded -> Res.string.auth_error_session_ended
        AuthProblem.Cancelled, AuthProblem.Unexpected -> Res.string.auth_error_unexpected
    }

@Preview
@Composable
internal fun AuthTextFieldPreview() {
    BraindanceTheme {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            AuthTextField(value = "player@example.com", onValueChange = {}, label = "Email", kind = AuthField.Email)
            AuthTextField(
                value = "correct horse battery",
                onValueChange = {},
                label = "Password",
                kind = AuthField.Password,
            )
            ProblemText(AuthProblem.InvalidCredentials)
        }
    }
}
