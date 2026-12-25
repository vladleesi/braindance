// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import androidx.lifecycle.viewModelScope
import dev.vladleesi.braindanceapp.data.auth.AuthRepository
import dev.vladleesi.braindanceapp.data.profile.ProfileRepository
import dev.vladleesi.braindanceapp.navigation.AppPage
import dev.vladleesi.braindanceapp.ui.profile.PublicProfileState
import dev.vladleesi.braindanceapp.ui.profile.PublicProfileViewModel
import kotlin.js.JsExport

/** Someone's public profile: one page of it, read from the API with no sign-in. */
@JsExport
class UserScreen internal constructor(
    page: AppPage.User,
    profiles: ProfileRepository,
    auth: AuthRepository,
    private val origins: WebOrigins,
) {
    private val scope = HolderScope()
    private val viewModel =
        scope.viewModel("user") { PublicProfileViewModel(page.handle, page.section, page.listId, profiles, auth) }
    private val view =
        DerivedView(viewModel.state.value) { state: PublicProfileState ->
            UserView(state, page.handle, page.section.toFacade(), page.listId, origins)
        }

    val state: Observable<UserView> = view.observable

    init {
        viewModel.load()
        view.follow(viewModel.viewModelScope, viewModel.state)
    }

    fun setSort(sort: LibrarySortKey) {
        if (!scope.disposed) viewModel.setSort(sort.toSort())
    }

    /** Narrows the Games tab to one status, or to all of them with null. */
    fun setStatus(status: LibraryStatusKey?) {
        if (!scope.disposed) viewModel.setStatus(status?.toStatus())
    }

    fun loadMore() {
        if (!scope.disposed) viewModel.loadMore()
    }

    fun retry() {
        if (!scope.disposed) viewModel.retry()
    }

    fun dispose() = scope.dispose()
}
