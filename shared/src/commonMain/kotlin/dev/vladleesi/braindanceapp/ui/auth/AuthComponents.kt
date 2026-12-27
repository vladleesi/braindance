// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.MIN_PASSWORD_LENGTH
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.account_passkeys_unsupported
import dev.vladleesi.braindanceapp.resources.auth_change
import dev.vladleesi.braindanceapp.resources.auth_change_email_description
import dev.vladleesi.braindanceapp.resources.auth_error_account_exists
import dev.vladleesi.braindanceapp.resources.auth_error_client_check
import dev.vladleesi.braindanceapp.resources.auth_error_code
import dev.vladleesi.braindanceapp.resources.auth_error_email_in_use
import dev.vladleesi.braindanceapp.resources.auth_error_email_required
import dev.vladleesi.braindanceapp.resources.auth_error_expired
import dev.vladleesi.braindanceapp.resources.auth_error_google_closed
import dev.vladleesi.braindanceapp.resources.auth_error_google_failed
import dev.vladleesi.braindanceapp.resources.auth_error_identity_in_use
import dev.vladleesi.braindanceapp.resources.auth_error_invalid_code
import dev.vladleesi.braindanceapp.resources.auth_error_invalid_credentials
import dev.vladleesi.braindanceapp.resources.auth_error_invalid_email
import dev.vladleesi.braindanceapp.resources.auth_error_last_method
import dev.vladleesi.braindanceapp.resources.auth_error_locked
import dev.vladleesi.braindanceapp.resources.auth_error_network
import dev.vladleesi.braindanceapp.resources.auth_error_not_found
import dev.vladleesi.braindanceapp.resources.auth_error_passkey
import dev.vladleesi.braindanceapp.resources.auth_error_passkey_exists
import dev.vladleesi.braindanceapp.resources.auth_error_passkey_interrupted
import dev.vladleesi.braindanceapp.resources.auth_error_passkey_not_set_up
import dev.vladleesi.braindanceapp.resources.auth_error_passkey_screen_lock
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
import dev.vladleesi.braindanceapp.resources.auth_or
import dev.vladleesi.braindanceapp.resources.auth_password_rule_met
import dev.vladleesi.braindanceapp.resources.auth_password_rule_unmet
import dev.vladleesi.braindanceapp.resources.auth_support_lost
import dev.vladleesi.braindanceapp.resources.profile_privacy_policy
import dev.vladleesi.braindanceapp.resources.terms_of_use
import dev.vladleesi.braindanceapp.ui.components.InlineAction
import dev.vladleesi.braindanceapp.ui.components.SUPPORT_EMAIL
import dev.vladleesi.braindanceapp.ui.components.SpacerStatusBarInsets
import dev.vladleesi.braindanceapp.ui.components.TopAppBar
import dev.vladleesi.braindanceapp.ui.components.pageColumn
import dev.vladleesi.braindanceapp.ui.components.pageGutter
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.divider
import dev.vladleesi.braindanceapp.ui.style.icons.AlertCircle
import dev.vladleesi.braindanceapp.ui.style.icons.Tick
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.secondaryText
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.textMuted
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import dev.vladleesi.braindanceapp.ui.style.danger as dangerColor
import dev.vladleesi.braindanceapp.ui.style.text as textColor

private val NoticeIconSize = 16.dp

/**
 * A settings-style page in the reading column, like Profile: the back bar titled [title], then [content] at most the
 * readable width, scrolling as one column.
 */
@Composable
internal fun AuthPage(
    title: String,
    onBackButtonPressed: () -> Unit,
    modifier: Modifier = Modifier,
    contentWidth: Dp = Dimens.readableTextWidth,
    spacing: Dp = Dimens.space5,
    actions: (@Composable RowScope.() -> Unit)? = null,
    compactTop: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SpacerStatusBarInsets()
            TopAppBar(
                title = title,
                titleStyle = productType.pageTitleMobile,
                tabBarColor = Color.Transparent,
                showBackButton = true,
                backButtonBackgroundColor = control,
                onBackButtonPressed = onBackButtonPressed,
                actions = actions,
                // The Settings boards: a 64 dp bar with round buttons of 44 dp in 48 dp targets, and 8 dp below it.
                barHeight = if (compactTop) Dimens.mobileAppBarHeight else Dimens.backTopBarHeight,
                circleButtons = compactTop,
            )
            Column(
                modifier =
                    Modifier
                        .pageColumn(pageGutter())
                        .widthIn(max = contentWidth)
                        .padding(top = if (compactTop) Dimens.space2 else Dimens.space6, bottom = Dimens.space18),
                verticalArrangement = Arrangement.spacedBy(spacing),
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

/** Body text with [emphasis] set in the text color and bold, such as the address a code went to. */
@Composable
internal fun AuthBody(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
) {
    Text(text = text, style = productType.body, color = textMuted, modifier = modifier)
}

/** [template] with its `%1$s` replaced by [emphasis] in bold, in the text color. */
@Composable
internal fun withEmphasis(
    template: StringResource,
    emphasis: String,
): AnnotatedString {
    val marker = "\u0000"
    val text = stringResource(template, marker)
    val at = text.indexOf(marker)
    return buildAnnotatedString {
        append(text.substring(0, at))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = textColor)) { append(emphasis) }
        append(text.substring(at + marker.length))
    }
}

/** A secondary action written as bold text that underlines on hover and press, like See all. */
@Composable
internal fun AuthLink(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    muted: Boolean = false,
    danger: Boolean = false,
) {
    InlineAction(
        label = AnnotatedString(text),
        onClick = onClick,
        modifier = modifier,
        color =
            when {
                !enabled || muted -> textMuted
                danger -> dangerColor
                else -> textColor
            },
        enabled = enabled,
    )
}

/**
 * The links that end a step, side by side where they fit and wrapping when they do not (a narrow window, large text).
 * Each keeps its own 44 dp target, focus ring, and underline. The group is shifted left by the links' side padding
 * (`Dimens.space2`), so the first label lines up with the body text above it, as the disclosure buttons do.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AuthLinkGroup(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        modifier = modifier.fillMaxWidth().offset(x = -Dimens.space2),
    ) {
        content()
    }
}

/**
 * "Lost access to all of these? Email support@braindancegg.com" for someone who cannot pass the second step. The
 * address is an underlined [InlineAction] that opens the mail app through [openSupport], so it has a focus ring and a
 * 44 dp target like the other links. It follows the sentence, or starts the next line when it does not fit. The page
 * promises nothing about what support does.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SupportNote(
    openSupport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        // The address's own padding is shifted away below, so this gap keeps its target clear of the sentence.
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(text = stringResource(Res.string.auth_support_lost), style = productType.label, color = textMuted)
        InlineAction(
            label = AnnotatedString(SUPPORT_EMAIL, SpanStyle(textDecoration = TextDecoration.Underline)),
            onClick = openSupport,
            color = textColor,
            // Without this a wrapped address would be indented by the link's padding.
            modifier = Modifier.offset(x = -Dimens.space2),
        )
    }
}

/**
 * The chosen address with a way to change it, shown above the later steps. [onChange] returns to the step that asks for
 * it.
 */
@Composable
internal fun EmailChip(
    email: String,
    onChange: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val changeDescription = stringResource(Res.string.auth_change_email_description)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .background(surface, CornerShapes.row)
                .padding(start = Dimens.space4, end = Dimens.space2, top = Dimens.space1, bottom = Dimens.space1),
    ) {
        Text(
            text = email,
            style = productType.label.copy(fontWeight = FontWeight.SemiBold),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        InlineAction(
            label = AnnotatedString(stringResource(Res.string.auth_change)),
            onClick = onChange,
            color = textMuted,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = changeDescription },
        )
    }
}

/** A hairline with a word in the middle, such as "or". */
@Composable
internal fun OrDivider(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space3),
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(Modifier.weight(1f).height(Dimens.one).background(divider))
        Text(text = stringResource(Res.string.auth_or), style = productType.meta, color = textMuted)
        Box(Modifier.weight(1f).height(Dimens.one).background(divider))
    }
}

/**
 * "By continuing, you agree to the Terms of use and Privacy policy." with both names as links. [template] holds two
 * `%s` slots, in that order.
 */
@Composable
internal fun LegalNote(
    template: StringResource,
    openTerms: () -> Unit,
    openPrivacy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val terms = stringResource(Res.string.terms_of_use)
    val privacy = stringResource(Res.string.profile_privacy_policy)
    val linkStyle = TextLinkStyles(SpanStyle(color = textColor, textDecoration = TextDecoration.Underline))
    val sentence = stringResource(template, TERMS_SLOT, PRIVACY_SLOT)
    val text =
        buildAnnotatedString {
            var rest = sentence
            while (rest.isNotEmpty()) {
                val terms0 = rest.indexOf(TERMS_SLOT)
                val privacy0 = rest.indexOf(PRIVACY_SLOT)
                val next = listOf(terms0, privacy0).filter { it >= 0 }.minOrNull() ?: break
                append(rest.substring(0, next))
                if (next == terms0) {
                    withLink(LinkAnnotation.Clickable("terms", linkStyle) { openTerms() }) { append(terms) }
                    rest = rest.substring(next + TERMS_SLOT.length)
                } else {
                    withLink(LinkAnnotation.Clickable("privacy", linkStyle) { openPrivacy() }) { append(privacy) }
                    rest = rest.substring(next + PRIVACY_SLOT.length)
                }
            }
            append(rest)
        }
    Text(text = text, style = productType.meta, color = textMuted, modifier = modifier)
}

private const val TERMS_SLOT = "\u0001"
private const val PRIVACY_SLOT = "\u0002"

/** One password requirement with a check once it holds. Never color alone: the check and the description say so. */
@Composable
internal fun PasswordRequirement(
    text: String,
    met: Boolean,
    modifier: Modifier = Modifier,
) {
    val state = stringResource(if (met) Res.string.auth_password_rule_met else Res.string.auth_password_rule_unmet)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = "$text. $state" },
    ) {
        Box(Modifier.size(NoticeIconSize), contentAlignment = Alignment.Center) {
            if (met) {
                Icon(Tick, contentDescription = null, tint = textColor, modifier = Modifier.size(NoticeIconSize))
            }
        }
        Text(text = text, style = productType.label, color = if (met) textColor else textMuted)
    }
}

/** The problem in words with an alert icon, announced by screen readers when it appears. */
@Composable
internal fun ProblemText(
    problem: AuthProblem?,
    modifier: Modifier = Modifier,
) {
    if (problem == null) return
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(
            imageVector = AlertCircle,
            contentDescription = null,
            tint = danger,
            modifier = Modifier.padding(top = Dimens.micro).size(NoticeIconSize),
        )
        Column {
            Text(text = stringResource(problem.message()), style = productType.label, color = danger)
            // The fixed code of a device failure, for the player to quote to support. It is part of the live region.
            (problem as? AuthProblem.OnDevice)?.detail?.let { detail ->
                Text(
                    text = stringResource(Res.string.auth_error_code, detail),
                    style = productType.label,
                    color = secondaryText,
                )
            }
        }
    }
}

/** A refusal of one field in words, with the alert icon, under the field and announced when it appears. */
@Composable
internal fun FieldProblemText(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(
            imageVector = AlertCircle,
            contentDescription = null,
            tint = danger,
            modifier = Modifier.padding(top = Dimens.micro).size(NoticeIconSize),
        )
        Text(text = text, style = productType.label, color = danger)
    }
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
        AuthProblem.AccountExists -> Res.string.auth_error_account_exists
        AuthProblem.LastSignInMethod -> Res.string.auth_error_last_method
        AuthProblem.EmailRequired -> Res.string.auth_error_email_required
        is AuthProblem.StepUpRequired -> Res.string.auth_error_step_up
        is AuthProblem.TooManyAttempts -> if (locked) Res.string.auth_error_locked else Res.string.auth_error_too_many
        AuthProblem.ClientCheckFailed -> Res.string.auth_error_client_check
        AuthProblem.Unsupported -> Res.string.auth_error_unsupported
        AuthProblem.PasskeyRejected -> Res.string.auth_error_passkey
        AuthProblem.PasskeyExists -> Res.string.auth_error_passkey_exists
        AuthProblem.Network -> Res.string.auth_error_network
        AuthProblem.Unavailable -> Res.string.auth_error_unavailable
        AuthProblem.NotFound -> Res.string.auth_error_not_found
        AuthProblem.SessionEnded -> Res.string.auth_error_session_ended
        AuthProblem.Cancelled, AuthProblem.AccountChanged, AuthProblem.Unexpected -> Res.string.auth_error_unexpected
        is AuthProblem.GoogleFailed -> Res.string.auth_error_google_failed
        AuthProblem.GoogleClosed -> Res.string.auth_error_google_closed
        is AuthProblem.PasskeyNotSaved ->
            when (reason) {
                AuthProblem.PasskeyNotSaved.Reason.ScreenLock -> Res.string.auth_error_passkey_screen_lock
                AuthProblem.PasskeyNotSaved.Reason.DeviceNotSetUp -> Res.string.auth_error_passkey_not_set_up
                AuthProblem.PasskeyNotSaved.Reason.NotSupportedHere -> Res.string.account_passkeys_unsupported
                AuthProblem.PasskeyNotSaved.Reason.Interrupted -> Res.string.auth_error_passkey_interrupted
                AuthProblem.PasskeyNotSaved.Reason.Other -> Res.string.auth_error_passkey
            }
    }

@Preview
@Composable
internal fun AuthPartsPreview() {
    BraindanceTheme {
        Column(Modifier.padding(Dimens.space4), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            EmailChip(email = "you@example.com", onChange = {})
            OrDivider()
            PasswordRequirement(text = "At least $MIN_PASSWORD_LENGTH characters", met = true)
            PasswordRequirement(text = "At least $MIN_PASSWORD_LENGTH characters", met = false)
            ProblemText(AuthProblem.InvalidCredentials)
            AuthLinkGroup {
                AuthLink(text = "Send a new code", onClick = {})
                AuthLink(text = "Use a different email", onClick = {})
            }
            SupportNote(openSupport = {})
        }
    }
}
