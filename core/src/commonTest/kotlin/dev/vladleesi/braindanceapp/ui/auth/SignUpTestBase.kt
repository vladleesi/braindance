// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthState
import dev.vladleesi.braindanceapp.testing.ViewModelTest
import dev.vladleesi.braindanceapp.ui.profile.ProfileFormProblem
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** What every sign-up test uses: the form and the code step to start from, and a record of what the screen showed. */
abstract class SignUpTestBase : ViewModelTest() {
    internal class ProfileOutcome(
        val status: HttpStatusCode?,
        val code: String?,
        val problem: AuthProblem? = null,
        val usernameProblem: ProfileFormProblem? = null,
        val body: String? = null,
    )

    /** Every state the screen showed, with the account the session held at that moment. */
    internal fun TestScope.recordStates(
        viewModel: SignInViewModel,
        backend: SignUpBackend,
    ): List<Pair<SignInUiState, AuthState>> {
        val seen = mutableListOf<Pair<SignInUiState, AuthState>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.state.collect { seen += it to backend.repository.state.value }
        }
        return seen
    }

    internal suspend fun TestScope.advanceTimeBy60Seconds() {
        testScheduler.advanceTimeBy(RESEND_WAIT_MILLIS)
        testScheduler.runCurrent()
    }

    /** The sign-up form for [username]: an address chosen, "Create an account" opened, the username typed. */
    internal suspend fun TestScope.signUpForm(
        backend: SignUpBackend,
        username: String,
    ): SignInViewModel {
        backend.session.restore()
        val viewModel = SignInViewModel(backend.repository, backend.profiles)
        viewModel.onEmailChanged("ann@example.com")
        viewModel.continueWithEmail()
        viewModel.show(SignInStage.EmailSignUp)
        viewModel.onUsernameChanged(username)
        advanceUntilIdle()
        return viewModel
    }

    /** The code step: the code for [username]'s account was sent. */
    internal suspend fun TestScope.codeStep(
        backend: SignUpBackend,
        username: String,
    ): SignInViewModel {
        val viewModel = signUpForm(backend, username)
        assertTrue(viewModel.signUp(PASSWORD))
        advanceUntilIdle()
        assertIs<SignInStage.ConfirmEmail>(viewModel.state.value.stage)
        return viewModel
    }

    /** The stage as two runs are compared: a code step's key is random, so it never equals another run's. */
    internal fun SignInStage.withoutKey(): SignInStage =
        if (this is SignInStage.ConfirmEmail) copy(signUpKey = "") else this

    internal companion object {
        const val LOST = 10
        const val RETRIED = 3
        const val PASSWORD = "a long enough passphrase"
        const val CODE = "123456"
        private const val RESEND_WAIT_MILLIS = 60_001L
    }
}
