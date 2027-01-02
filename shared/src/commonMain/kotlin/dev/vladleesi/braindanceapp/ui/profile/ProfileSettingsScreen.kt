// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vladleesi.braindanceapp.data.config.LocalAppEndpoints
import dev.vladleesi.braindanceapp.data.profile.OwnProfile
import dev.vladleesi.braindanceapp.data.profile.ProfileRules
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.settings_bio
import dev.vladleesi.braindanceapp.resources.settings_bio_invalid
import dev.vladleesi.braindanceapp.resources.settings_discard
import dev.vladleesi.braindanceapp.resources.settings_display_name
import dev.vladleesi.braindanceapp.resources.settings_display_name_invalid
import dev.vladleesi.braindanceapp.resources.settings_lists
import dev.vladleesi.braindanceapp.resources.settings_lists_detail
import dev.vladleesi.braindanceapp.resources.settings_manage_in_library
import dev.vladleesi.braindanceapp.resources.settings_photo_change
import dev.vladleesi.braindanceapp.resources.settings_photo_remove
import dev.vladleesi.braindanceapp.resources.settings_photo_soon
import dev.vladleesi.braindanceapp.resources.settings_profile_hidden
import dev.vladleesi.braindanceapp.resources.settings_profile_intro
import dev.vladleesi.braindanceapp.resources.settings_public_profile
import dev.vladleesi.braindanceapp.resources.settings_save
import dev.vladleesi.braindanceapp.resources.settings_save_failed
import dev.vladleesi.braindanceapp.resources.settings_save_failed_network
import dev.vladleesi.braindanceapp.resources.settings_saved
import dev.vladleesi.braindanceapp.resources.settings_saving
import dev.vladleesi.braindanceapp.resources.settings_show_games
import dev.vladleesi.braindanceapp.resources.settings_show_games_detail
import dev.vladleesi.braindanceapp.resources.settings_show_wishlist
import dev.vladleesi.braindanceapp.resources.settings_show_wishlist_detail
import dev.vladleesi.braindanceapp.resources.settings_switch_failed
import dev.vladleesi.braindanceapp.resources.settings_switch_profile_detail
import dev.vladleesi.braindanceapp.resources.settings_switches_note
import dev.vladleesi.braindanceapp.resources.settings_too_many_requests
import dev.vladleesi.braindanceapp.resources.settings_username
import dev.vladleesi.braindanceapp.resources.settings_username_invalid
import dev.vladleesi.braindanceapp.resources.settings_username_required
import dev.vladleesi.braindanceapp.resources.settings_username_taken
import dev.vladleesi.braindanceapp.resources.settings_view
import dev.vladleesi.braindanceapp.resources.settings_view_profile
import dev.vladleesi.braindanceapp.resources.settings_who_can_see
import dev.vladleesi.braindanceapp.resources.settings_your_link
import dev.vladleesi.braindanceapp.ui.auth.AuthField
import dev.vladleesi.braindanceapp.ui.auth.AuthPage
import dev.vladleesi.braindanceapp.ui.auth.AuthTextField
import dev.vladleesi.braindanceapp.ui.components.ButtonSize
import dev.vladleesi.braindanceapp.ui.components.PageAbove
import dev.vladleesi.braindanceapp.ui.components.PrimaryButton
import dev.vladleesi.braindanceapp.ui.components.Switch
import dev.vladleesi.braindanceapp.ui.components.TonalButton
import dev.vladleesi.braindanceapp.ui.components.rememberSettingsAbove
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.danger
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.text
import dev.vladleesi.braindanceapp.ui.style.textMuted
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Public profile (WebMSettingsProfile): the photo, the display name, the username, the bio, and who can see the
 * profile. The text saves with Save changes, only what changed, and the switches save at once. A refusal shows under
 * the field or switch it belongs to, with the text kept. Every rule and every state is the view model's.
 */
@Composable
fun ProfileSettingsScreen(
    onBackButtonPressed: () -> Unit,
    onManageLists: () -> Unit,
    onViewProfile: (handle: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = koinViewModel<ProfileSettingsViewModel>()
    LaunchedEffect(viewModel) { viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ProfileSettingsContent(
        above = rememberSettingsAbove(),
        state = state,
        host = LocalAppEndpoints.current.webOrigin.removePrefix("https://"),
        onBackButtonPressed = onBackButtonPressed,
        onManageLists = onManageLists,
        onViewProfile = onViewProfile,
        onSave = viewModel::save,
        onTyping = viewModel::clearSave,
        onSwitch = viewModel::setSwitch,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

@Suppress("LongParameterList")
@Composable
internal fun ProfileSettingsContent(
    above: PageAbove,
    state: ProfileSettingsState,
    host: String,
    onBackButtonPressed: () -> Unit,
    onManageLists: () -> Unit,
    onSave: (displayName: String, username: String, bio: String) -> Unit,
    onTyping: () -> Unit,
    onSwitch: (ProfileSwitch, Boolean) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onViewProfile: (handle: String) -> Unit = {},
) {
    // "View" opens the page others see, once there is a username to open it by (WebMSettingsProfile).
    val viewHandle = (state as? ProfileSettingsState.Ready)?.saved?.handle
    AuthPage(
        title = stringResource(Res.string.settings_public_profile),
        kicker = above.name,
        onKicker = above.open,
        onBackButtonPressed = onBackButtonPressed,
        modifier = modifier,
        actions =
            viewHandle?.let { handle ->
                {
                    val label = stringResource(Res.string.settings_view)
                    val description = stringResource(Res.string.settings_view_profile)
                    Text(
                        text = label,
                        style = productType.label.copy(fontWeight = FontWeight.SemiBold),
                        color = foreground,
                        modifier =
                            Modifier
                                .heightIn(min = Dimens.touchMin)
                                .clickable(role = Role.Button) { onViewProfile(handle) }
                                .semantics { contentDescription = description }
                                .padding(horizontal = Dimens.space2)
                                .wrapContentHeight(Alignment.CenterVertically),
                    )
                }
            },
    ) {
        Text(
            text = stringResource(Res.string.settings_profile_intro),
            style = productType.bodyMobile,
            color = textMuted,
        )
        when (state) {
            ProfileSettingsState.Idle, ProfileSettingsState.Loading ->
                Text(text = "…", style = productType.bodyMobile, color = textMuted)
            is ProfileSettingsState.Failed ->
                TonalButton(onClick = onRetry) {
                    Text(text = stringResource(Res.string.settings_save_failed), style = productType.label)
                }
            is ProfileSettingsState.Ready ->
                ProfileForm(state, host, onManageLists, onSave, onTyping, onSwitch)
        }
    }
}

@Suppress("LongParameterList")
@Composable
private fun ProfileForm(
    state: ProfileSettingsState.Ready,
    host: String,
    onManageLists: () -> Unit,
    onSave: (String, String, String) -> Unit,
    onTyping: () -> Unit,
    onSwitch: (ProfileSwitch, Boolean) -> Unit,
) {
    val saved = state.saved
    val displayName = remember(state.account, saved.handle) { TextFieldState(saved.displayName.orEmpty()) }
    val handle = remember(state.account, saved.handle) { TextFieldState(saved.handle.orEmpty()) }
    val bio = remember(state.account, saved.handle) { TextFieldState(saved.bio.orEmpty()) }
    val saving = state.form == FormSave.Saving
    val savedCount = (state.form as? FormSave.Saved)?.count ?: 0
    // A save that went through leaves the form as the server has it.
    LaunchedEffect(savedCount) {
        if (savedCount > 0) {
            displayName.setTextAndPlaceCursorAtEnd(saved.displayName.orEmpty())
            handle.setTextAndPlaceCursorAtEnd(saved.handle.orEmpty())
            bio.setTextAndPlaceCursorAtEnd(saved.bio.orEmpty())
        }
    }
    val values = Triple(displayName.text.toString(), handle.text.toString(), bio.text.toString())
    val dirty = ProfileRules.isChanged(saved, values.first, values.second, values.third)
    val problem = (state.form as? FormSave.Failed)?.problem
    PhotoRow(name = values.first.ifBlank { values.second })
    ProfileFields(
        fields = FormFields(displayName, handle, bio),
        problem = problem,
        saving = saving,
        host = host,
        onTyping = onTyping,
    )
    if (problem != null && problem.field == null) {
        Text(
            text = stringResource(problem.message()),
            style = productType.meta,
            color = danger,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    PrimaryButton(
        text = stringResource(if (saving) Res.string.settings_saving else Res.string.settings_save),
        onClick = { onSave(values.first, values.second, values.third) },
        enabled = !saving,
        modifier = Modifier.fillMaxWidth().padding(end = Dimens.space2),
    )
    if (dirty) {
        TonalButton(
            onClick = {
                onTyping()
                displayName.setTextAndPlaceCursorAtEnd(saved.displayName.orEmpty())
                handle.setTextAndPlaceCursorAtEnd(saved.handle.orEmpty())
                bio.setTextAndPlaceCursorAtEnd(saved.bio.orEmpty())
            },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(Res.string.settings_discard), style = productType.label)
        }
    }
    if (savedCount > 0) {
        Text(
            text = stringResource(Res.string.settings_saved),
            style = productType.caption,
            color = textMuted,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    Text(
        text = stringResource(Res.string.settings_who_can_see),
        style = productType.h3,
        color = text,
        modifier = Modifier.padding(top = Dimens.space2).semantics { heading() },
    )
    WhoCanSee(state, onSwitch, onManageLists)
    Text(
        text = stringResource(Res.string.settings_switches_note),
        style = productType.meta.copy(fontWeight = FontWeight.Normal),
        color = textMuted,
    )
}

/** The three text states of the form. */
private class FormFields(
    val displayName: TextFieldState,
    val handle: TextFieldState,
    val bio: TextFieldState,
)

@Composable
private fun ProfileFields(
    fields: FormFields,
    problem: ProfileFormProblem?,
    saving: Boolean,
    host: String,
    onTyping: () -> Unit,
) {
    val displayName = fields.displayName
    val handle = fields.handle
    val bio = fields.bio
    ProfileField(
        displayName,
        stringResource(Res.string.settings_display_name),
        AuthField.DisplayName,
        problem,
        ProfileFormField.DisplayName,
        saving,
        onTyping,
    )
    ProfileField(
        handle,
        stringResource(Res.string.settings_username),
        AuthField.Handle,
        problem,
        ProfileFormField.Username,
        saving,
        onTyping,
        leading = "@",
        hint = stringResource(Res.string.settings_your_link, "$host/u/${handle.text.ifEmpty { "username" }}"),
    )
    ProfileField(
        bio,
        stringResource(Res.string.settings_bio),
        AuthField.Bio,
        problem,
        ProfileFormField.Bio,
        saving,
        onTyping,
        imeAction = ImeAction.Default,
    )
}

private fun ProfileFormProblem.message(): StringResource =
    when (this) {
        ProfileFormProblem.UsernameInvalid -> Res.string.settings_username_invalid
        ProfileFormProblem.UsernameTaken -> Res.string.settings_username_taken
        ProfileFormProblem.UsernameRequired -> Res.string.settings_username_required
        ProfileFormProblem.DisplayNameInvalid -> Res.string.settings_display_name_invalid
        ProfileFormProblem.BioInvalid -> Res.string.settings_bio_invalid
        ProfileFormProblem.Hidden -> Res.string.settings_profile_hidden
        ProfileFormProblem.TooManyRequests -> Res.string.settings_too_many_requests
        ProfileFormProblem.Network -> Res.string.settings_save_failed_network
        ProfileFormProblem.Failed -> Res.string.settings_save_failed
    }

private fun ProfileSwitchMessage.message(): StringResource =
    when (this) {
        ProfileSwitchMessage.UsernameRequired -> Res.string.settings_username_required
        ProfileSwitchMessage.Hidden -> Res.string.settings_profile_hidden
        ProfileSwitchMessage.TooManyRequests -> Res.string.settings_too_many_requests
        ProfileSwitchMessage.Failed -> Res.string.settings_switch_failed
    }

/** The photo: the initial, Change photo and Remove (off), and the words that say upload is not there yet. */
@Composable
private fun PhotoRow(name: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        ProfileAvatar(name = name, size = AVATAR_SIZE, fontSize = 24.sp)
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TonalButton(onClick = {}, enabled = false, size = ButtonSize.Compact) {
                    Text(
                        text = stringResource(Res.string.settings_photo_change),
                        style = productType.label.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
                TonalButton(onClick = {}, enabled = false, size = ButtonSize.Compact) {
                    Text(text = stringResource(Res.string.settings_photo_remove), style = productType.label)
                }
            }
            Text(text = stringResource(Res.string.settings_photo_soon), style = productType.caption, color = textMuted)
        }
    }
}

/** A text field with its used length and limit at the end of its label row, and a refusal under it. */
@Suppress("LongParameterList")
@Composable
private fun ProfileField(
    state: TextFieldState,
    label: String,
    kind: AuthField,
    problem: ProfileFormProblem?,
    field: ProfileFormField,
    readOnly: Boolean,
    onTyping: () -> Unit,
    imeAction: ImeAction = ImeAction.Next,
    leading: String? = null,
    hint: String? = null,
) {
    val own = problem?.takeIf { it.field == field }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space1)) {
        AuthTextField(
            state = state,
            label = label,
            kind = kind,
            imeAction = imeAction,
            enabled = !readOnly,
            invalid = own != null,
            leading = leading,
            hint = hint,
            labelAction = {
                Text(
                    text = "${kind.count(state.text)} / ${kind.limit()}",
                    style = productType.caption,
                    color = textMuted,
                )
            },
        )
        if (own != null) {
            Text(
                text = stringResource(own.message()),
                style = productType.meta,
                color = danger,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
    // Typing starts a new edit: the last refusal is put away.
    LaunchedEffect(state.text.toString()) { onTyping() }
}

/** How the backend counts [text] in this field: after NFC, so the count can be less than what was typed. */
private fun AuthField.count(text: CharSequence): Int =
    when (this) {
        AuthField.DisplayName -> ProfileRules.displayNameLength(text.toString())
        AuthField.Bio -> ProfileRules.bioLength(text.toString())
        else -> text.length
    }

private fun AuthField.limit(): Int =
    when (this) {
        AuthField.DisplayName -> ProfileRules.MAX_DISPLAY_NAME_LENGTH
        AuthField.Handle -> ProfileRules.MAX_HANDLE_LENGTH
        else -> ProfileRules.MAX_BIO_LENGTH
    }

@Composable
private fun WhoCanSee(
    state: ProfileSettingsState.Ready,
    onSwitch: (ProfileSwitch, Boolean) -> Unit,
    onManageLists: () -> Unit,
) {
    SettingsCard {
        SwitchRow(
            title = stringResource(Res.string.settings_public_profile),
            detail = stringResource(Res.string.settings_switch_profile_detail),
            checked = state.isPublic,
            message = state.messages[ProfileSwitch.Public],
            onChange = { onSwitch(ProfileSwitch.Public, it) },
        )
        SettingsRowDivider()
        SwitchRow(
            title = stringResource(Res.string.settings_show_games),
            detail = stringResource(Res.string.settings_show_games_detail),
            checked = state.showsGames,
            message = state.messages[ProfileSwitch.Games],
            onChange = { onSwitch(ProfileSwitch.Games, it) },
        )
        SettingsRowDivider()
        SwitchRow(
            title = stringResource(Res.string.settings_show_wishlist),
            detail = stringResource(Res.string.settings_show_wishlist_detail),
            checked = state.showsWishlist,
            message = state.messages[ProfileSwitch.Wishlist],
            onChange = { onSwitch(ProfileSwitch.Wishlist, it) },
        )
        SettingsRowDivider()
        SettingsLinkRow(
            title = stringResource(Res.string.settings_lists),
            detail = stringResource(Res.string.settings_lists_detail),
            onClick = onManageLists,
        ) {
            Text(
                text = stringResource(Res.string.settings_manage_in_library),
                style = productType.label.copy(fontWeight = FontWeight.SemiBold),
                color = text,
            )
            SettingsChevron()
        }
    }
}

/** A setting that applies at once: its name, what it does, the switch, and why it did not save. */
@Composable
private fun SwitchRow(
    title: String,
    detail: String,
    checked: Boolean,
    message: ProfileSwitchMessage?,
    onChange: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.space3),
        verticalArrangement = Arrangement.spacedBy(Dimens.space1),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
                Text(text = title, style = productType.label.copy(fontWeight = FontWeight.SemiBold), color = text)
                Text(text = detail, style = productType.meta.copy(fontWeight = FontWeight.Normal), color = textMuted)
            }
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                modifier =
                    Modifier.semantics {
                        contentDescription =
                            title
                    },
            )
        }
        if (message != null) {
            Text(
                text = stringResource(message.message()),
                style = productType.meta,
                color = danger,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

private val AVATAR_SIZE = Dimens.space16

@Preview(name = "Public profile", widthDp = 390, heightDp = 1250)
@Composable
internal fun ProfileSettingsPreview() {
    BraindanceTheme {
        ProfileSettingsContent(
            above = PageAbove("Settings") {},
            state =
                ProfileSettingsState.Ready(
                    saved =
                        OwnProfile(
                            "yellowcomet",
                            "Yellow Comet",
                            "Mostly here for long RPGs.",
                            true,
                            true,
                            false,
                            false,
                        ),
                    isPublic = true,
                    showsGames = true,
                    showsWishlist = false,
                    saving = emptySet(),
                    messages = emptyMap(),
                    form = FormSave.Idle,
                ),
            host = "braindancegg.com",
            onBackButtonPressed = {},
            onManageLists = {},
            onSave = { _, _, _ -> },
            onTyping = {},
            onSwitch = { _, _ -> },
            onRetry = {},
            modifier = Modifier.background(background),
        )
    }
}
