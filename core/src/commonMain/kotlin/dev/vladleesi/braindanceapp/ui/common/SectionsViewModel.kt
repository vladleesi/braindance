// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.common

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.Outcome
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * A screen of sections that load and fail on their own, such as Home's shelves. Each section [S] has one running load:
 * starting it again cancels the load before, so an older response never replaces a newer one. The screen tells the
 * holder when the app stops and comes back, and sections that failed meanwhile load again.
 */
abstract class SectionsViewModel<S : Any> : ScreenViewModel() {
    // Sections whose load was still running when the app went to the background, and whether the app is in front now.
    // A load that spans a stop can fail only because the connection died while the app was frozen, so when it fails
    // after the app is back, it is asked for once more.
    private val loadsAcrossStop = mutableSetOf<S>()
    private var inFront = true

    /** Every section with its state, for what the stop and return rules look at. */
    protected abstract val sectionStates: Map<S, StateFlow<SectionState<*>>>

    /** Loads [section] again from the start. */
    protected abstract fun reload(section: S)

    /** The app left the screen: whatever is loading now is remembered, see [loadsAcrossStop]. */
    fun appStopped() {
        inFront = false
        sectionStates.forEach { (section, state) ->
            if (state.value is SectionState.Loading) loadsAcrossStop += section
        }
    }

    /** The app is back: loads again what failed meanwhile ([reloadFailedSections]). */
    open fun appResumed() {
        inFront = true
        reloadFailedSections()
    }

    /**
     * Loads again every section that ended in an error, once, when the app comes back to the screen. A section that is
     * loading or has its cards is left as it is, and one that is already loading again from an earlier return is not
     * started a second time, so rapid returns keep one load per section.
     */
    fun reloadFailedSections() {
        sectionStates.forEach { (section, state) -> if (state.value is SectionState.Error) reload(section) }
    }

    protected fun <T> loadSection(
        section: S,
        previous: Job?,
        state: MutableStateFlow<SectionState<T>>,
        load: suspend () -> Outcome<List<T>>,
    ): Job {
        previous?.cancel()
        return viewModelScope.launch {
            state.value = SectionState.Loading
            // A mark from an older load does not belong to this one.
            loadsAcrossStop.remove(section)
            val outcome = load()
            val spannedStop = loadsAcrossStop.remove(section)
            state.value =
                when (outcome) {
                    is Outcome.Success -> SectionState.Success(outcome.value)
                    is Outcome.Failure -> SectionState.Error(outcome.error)
                }
            // Failed after the app came back from a stop: ask once more. The flag was cleared above, so a second
            // failure stays an error, and the section's job is replaced, never doubled.
            if (spannedStop && inFront && state.value is SectionState.Error) reload(section)
        }
    }
}
