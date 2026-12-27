// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.analytics.Analytics
import dev.vladleesi.braindanceapp.analytics.AnalyticsEvent
import dev.vladleesi.braindanceapp.analytics.PublicContent
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.library.LibraryReadFailure
import dev.vladleesi.braindanceapp.data.profile.OwnProfile
import dev.vladleesi.braindanceapp.data.profile.ProfileProblem
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.data.profile.ProfileResult
import dev.vladleesi.braindanceapp.data.profile.ProfileRules
import dev.vladleesi.braindanceapp.ui.common.ScreenViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Settings' Public profile: the player's own settings, the text form, and the three switches.
 *
 * The form's text lives in the screen, which asks for [save] with what it holds, and compares it with the saved
 * values for Discard and Save ([ProfileRules.isChanged]). A switch saves at once, one field alone. Tapped again while a
 * save is on its way, the last choice wins and goes out after the one in flight. A failure puts the switch back and
 * says why, and a failure that leaves the truth open (offline, a server error) reads the settings again in the
 * background. An answer that comes after another account signed in is dropped. A saved form also tells [auth] the
 * profile's new names, so the account menu and Settings show them without reading the account again. [analytics] hears
 * of the profile becoming public once the backend confirmed it, and of no other switch.
 */
class ProfileSettingsViewModel(
    private val profiles: ProfileRepository,
    private val auth: AuthRepository,
    private val analytics: Analytics = Analytics.None,
) : ScreenViewModel() {
    private val read = MutableStateFlow<Read>(Read.Idle)
    private val wanted = MutableStateFlow<Map<ProfileSwitch, Boolean>>(emptyMap())
    private val messages = MutableStateFlow<Map<ProfileSwitch, ProfileSwitchMessage>>(emptyMap())
    private val form = MutableStateFlow<FormSave>(FormSave.Idle)

    // Grows whenever the account changes, so an answer for the account before is told apart.
    private var epoch = 0
    private var loadJob: Job? = null
    private val sending = mutableSetOf<ProfileSwitch>()
    private var savedCount = 0

    val state: StateFlow<ProfileSettingsState> =
        combine(read, wanted, messages, form) { read, wanted, messages, form ->
            when (read) {
                Read.Idle -> ProfileSettingsState.Idle
                Read.Loading -> ProfileSettingsState.Loading
                is Read.Failed -> ProfileSettingsState.Failed(read.failure)
                is Read.Done ->
                    ProfileSettingsState.Ready(
                        saved = read.profile,
                        isPublic = wanted[ProfileSwitch.Public] ?: read.profile.isPublic,
                        showsGames = wanted[ProfileSwitch.Games] ?: read.profile.showsGames,
                        showsWishlist = wanted[ProfileSwitch.Wishlist] ?: read.profile.showsWishlist,
                        saving = wanted.keys,
                        messages = messages,
                        form = form,
                        account = read.account,
                    )
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ProfileSettingsState.Idle)

    override fun onLoad() {
        viewModelScope.launch {
            auth.state
                .map { (it as? AuthState.SignedIn)?.userId }
                .distinctUntilChanged()
                .collect(::follow)
        }
    }

    override fun onRefresh() = readSettings()

    /** Reads the settings again after a failure. */
    fun retry() = readSettings()

    /** Takes back the message under [switch]. */
    fun dismiss(switch: ProfileSwitch) = messages.update { it - switch }

    /**
     * Saves what the form holds: only the fields that changed. Nothing is sent when nothing changed or a value is
     * refused here first. A save already running ignores the call.
     */
    fun save(
        displayName: String,
        username: String,
        bio: String,
    ) {
        val saved = (read.value as? Read.Done)?.profile ?: return
        if (form.value == FormSave.Saving) return
        val cleanName = ProfileRules.cleanDisplayName(displayName)
        val cleanHandle = ProfileRules.cleanHandle(username).takeIf { username.isNotBlank() }
        val cleanBio = ProfileRules.cleanBio(bio)
        val refused =
            when {
                username.isNotBlank() && cleanHandle == null -> ProfileFormProblem.UsernameInvalid
                cleanName == null -> ProfileFormProblem.DisplayNameInvalid
                cleanBio == null -> ProfileFormProblem.BioInvalid
                else -> null
            }
        if (refused != null) {
            form.value = FormSave.Failed(refused)
            return
        }
        if (!ProfileRules.isChanged(saved, displayName, username, bio)) {
            form.value = FormSave.Idle
            return
        }
        // The first change needs a username, and a username cannot be taken away, so a blank one is never sent.
        if (username.isBlank()) {
            form.value = FormSave.Failed(ProfileFormProblem.UsernameRequired)
            return
        }
        val started = epoch
        // The account that asked, taken before the request: the answer may come after another account signed in.
        val savingUser = (auth.state.value as? AuthState.SignedIn)?.userId ?: return
        form.value = FormSave.Saving
        viewModelScope.launch {
            val result =
                profiles.change(
                    handle = cleanHandle?.takeIf { it != saved.handle },
                    displayName = cleanName?.takeIf { it != saved.displayName.orEmpty() },
                    bio = cleanBio?.takeIf { it != saved.bio.orEmpty() },
                )
            if (epoch != started) return@launch
            when (result) {
                is ProfileResult.Done -> {
                    read.value = Read.Done(result.value, started)
                    form.value = FormSave.Saved(++savedCount)
                    // Only the form's answer carries the name just saved. A switch's answer can carry an older one. A
                    // session store that refuses the write does not undo the save: the account card follows the cache.
                    auth.profileSaved(savingUser, result.value.displayName, result.value.handle)
                }
                is ProfileResult.Failed -> form.value = FormSave.Failed(result.problem.toFormProblem())
            }
        }
    }

    /** Puts a failed or finished save away, such as when the player starts typing again. */
    fun clearSave() {
        if (form.value != FormSave.Saving) form.value = FormSave.Idle
    }

    /** Turns [switch] on or off. It shows the new value at once and saves in the background. */
    fun setSwitch(
        switch: ProfileSwitch,
        on: Boolean,
    ) {
        val saved = (read.value as? Read.Done)?.profile ?: return
        messages.update { it - switch }
        wanted.update { it + (switch to on) }
        if (!sending.add(switch)) return
        val started = epoch
        viewModelScope.launch { send(switch, started, saved) }
    }

    private suspend fun send(
        switch: ProfileSwitch,
        started: Int,
        first: OwnProfile,
    ) {
        try {
            var current = first
            while (epoch == started) {
                val choice = wanted.value[switch] ?: return
                if (choice == current.valueOf(switch)) {
                    wanted.update { it - switch }
                    return
                }
                when (
                    val result =
                        profiles.change(
                            isPublic = choice.takeIf { switch == ProfileSwitch.Public },
                            showsGames =
                                choice.takeIf {
                                    switch ==
                                        ProfileSwitch.Games
                                },
                            showsWishlist = choice.takeIf { switch == ProfileSwitch.Wishlist },
                        )
                ) {
                    is ProfileResult.Done -> {
                        if (epoch != started) return
                        // This switch is sent only when its choice differs from what was last known, so an answer of
                        // public is news. What the backend answers decides, never the press.
                        val becamePublic = switch == ProfileSwitch.Public && result.value.isPublic
                        if (becamePublic) analytics.track(AnalyticsEvent.MakePublic(PublicContent.Profile))
                        current = result.value
                        read.value = Read.Done(result.value, started)
                    }
                    is ProfileResult.Failed -> {
                        if (epoch != started) return
                        wanted.update { it - switch }
                        messages.update { it + (switch to result.problem.toSwitchMessage()) }
                        if (result.problem.leavesTheTruthOpen()) readAgain(started)
                        return
                    }
                }
            }
        } finally {
            // After the account changed, [sending] already belongs to the next one: its own switches stay in it.
            if (epoch == started) sending.remove(switch)
        }
    }

    private fun readAgain(started: Int) {
        viewModelScope.launch {
            val result = profiles.mine()
            if (epoch == started && result is ProfileResult.Done) read.value = Read.Done(result.value, started)
        }
    }

    private fun follow(userId: String?) {
        epoch++
        loadJob?.cancel()
        sending.clear()
        wanted.value = emptyMap()
        messages.value = emptyMap()
        form.value = FormSave.Idle
        // Whatever was read belongs to the account before: nothing of it shows or saves while the next one is read.
        read.value = Read.Idle
        if (userId != null) readSettings()
    }

    private fun readSettings() {
        if (auth.state.value !is AuthState.SignedIn) return
        val started = epoch
        loadJob?.cancel()
        if (read.value !is Read.Done) read.value = Read.Loading
        loadJob =
            viewModelScope.launch {
                val result = profiles.mine()
                if (epoch != started) return@launch
                read.value =
                    when (result) {
                        is ProfileResult.Done -> Read.Done(result.value, started)
                        is ProfileResult.Failed ->
                            if (read.value is Read.Done) {
                                read.value
                            } else {
                                Read.Failed(
                                    result.problem.toFailure(),
                                )
                            }
                    }
            }
    }

    private sealed interface Read {
        data object Idle : Read

        data object Loading : Read

        data class Failed(
            val failure: LibraryReadFailure,
        ) : Read

        data class Done(
            val profile: OwnProfile,
            val account: Int,
        ) : Read
    }
}

private fun OwnProfile.valueOf(switch: ProfileSwitch): Boolean =
    when (switch) {
        ProfileSwitch.Public -> isPublic
        ProfileSwitch.Games -> showsGames
        ProfileSwitch.Wishlist -> showsWishlist
    }

private fun ProfileProblem.toFormProblem(): ProfileFormProblem =
    when (this) {
        ProfileProblem.HandleRequired -> ProfileFormProblem.UsernameRequired
        ProfileProblem.HandleTaken -> ProfileFormProblem.UsernameTaken
        ProfileProblem.ProfileHidden -> ProfileFormProblem.Hidden
        is ProfileProblem.Invalid ->
            when (code) {
                "invalid_handle" -> ProfileFormProblem.UsernameInvalid
                "invalid_display_name" -> ProfileFormProblem.DisplayNameInvalid
                "invalid_bio" -> ProfileFormProblem.BioInvalid
                else -> ProfileFormProblem.Failed
            }
        ProfileProblem.Network -> ProfileFormProblem.Network
        is ProfileProblem.RateLimited -> ProfileFormProblem.TooManyRequests
        else -> ProfileFormProblem.Failed
    }

private fun ProfileProblem.toSwitchMessage(): ProfileSwitchMessage =
    when (this) {
        ProfileProblem.HandleRequired -> ProfileSwitchMessage.UsernameRequired
        ProfileProblem.ProfileHidden -> ProfileSwitchMessage.Hidden
        is ProfileProblem.RateLimited -> ProfileSwitchMessage.TooManyRequests
        else -> ProfileSwitchMessage.Failed
    }

// A 400, 403, 409, or 429 says nothing was changed. Offline, an error, and an answer that cannot be read leave it open.
private fun ProfileProblem.leavesTheTruthOpen(): Boolean =
    when (this) {
        ProfileProblem.Network, is ProfileProblem.Unavailable, is ProfileProblem.Unknown -> true
        else -> false
    }

private fun ProfileProblem.toFailure(): LibraryReadFailure =
    when (this) {
        ProfileProblem.Network -> LibraryReadFailure.Network
        ProfileProblem.SessionEnded -> LibraryReadFailure.SignedOut
        is ProfileProblem.RateLimited -> LibraryReadFailure.TooManyRequests
        is ProfileProblem.Unavailable -> LibraryReadFailure.Unavailable
        else -> LibraryReadFailure.Unreadable
    }
