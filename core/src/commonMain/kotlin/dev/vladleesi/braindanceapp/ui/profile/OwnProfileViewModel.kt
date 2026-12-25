// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.data.profile.ProfileResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * The player's own username, for the links to their profile: the account menu's Your profile and the account card of
 * Settings. With a username the link opens `/u/{username}`, and without one it opens the Public profile part, where
 * they choose it. Nothing is read until a screen asks with [refresh], so a page that shows neither makes no request.
 * An answer is kept for [MAX_AGE], until the settings are saved, or until the account changes, and then the next ask
 * reads again. Another account never opens the one before. A failed read leaves the link going to the Public profile
 * part.
 */
class OwnProfileViewModel(
    private val profiles: ProfileRepository,
    private val auth: AuthRepository,
) : ViewModel() {
    private val mutableHandle = MutableStateFlow<String?>(null)

    /** The username, or null when none is chosen, it is not known yet, or nobody is signed in. */
    val handle: StateFlow<String?> = mutableHandle.asStateFlow()

    private var readUser: String? = null
    private var readAt: TimeSource.Monotonic.ValueTimeMark? = null
    private var job: Job? = null

    init {
        viewModelScope.launch {
            auth.state
                .map { (it as? AuthState.SignedIn)?.userId }
                .distinctUntilChanged()
                .collect { userId ->
                    job?.cancel()
                    mutableHandle.value = null
                    readUser = null
                    readAt = null
                }
        }
        // A save of the settings makes what was read old. The next ask reads again.
        viewModelScope.launch { profiles.writes.collect { readAt = null } }
    }

    /** Reads the settings again unless they were read a moment ago. */
    fun refresh() {
        val user = (auth.state.value as? AuthState.SignedIn)?.userId ?: return
        val last = readAt
        if (readUser == user && last != null && last.elapsedNow() < MAX_AGE) return
        job?.cancel()
        job =
            viewModelScope.launch {
                val result = profiles.mine()
                // A read that finishes after the account changed is for nobody.
                if ((auth.state.value as? AuthState.SignedIn)?.userId != user) return@launch
                if (result is ProfileResult.Done) {
                    readUser = user
                    readAt = TimeSource.Monotonic.markNow()
                    mutableHandle.value = result.value.handle
                }
            }
    }

    private companion object {
        val MAX_AGE = 30.seconds
    }
}
