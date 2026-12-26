// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import kotlin.test.Test
import kotlin.test.assertEquals

/** The failures only the apps raise reach the web, if ever, as an unexpected problem and never as a silent one. */
internal class OnDeviceProblemViewTest {
    @Test
    fun everyOnDeviceProblemIsAnUnexpectedOneOnTheWeb() {
        val problems =
            listOf(
                AuthProblem.GoogleFailed("x"),
                AuthProblem.GoogleClosed,
                AuthProblem.PasskeyNotSaved(AuthProblem.PasskeyNotSaved.Reason.ScreenLock, "x"),
            )

        problems.forEach { problem ->
            assertEquals(AuthProblemCode.Unexpected, problem.toView().code, problem.toString())
        }
    }
}
