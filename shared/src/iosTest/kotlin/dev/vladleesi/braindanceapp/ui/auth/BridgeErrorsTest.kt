// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthProblem.PasskeyNotSaved.Reason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BridgeErrorsTest {
    // Google

    @Test
    fun googleCloseAndUnsupportedKeepTheirMeaning() {
        assertEquals(AuthProblem.Cancelled, googleBridgeProblem("cancelled"))
        assertEquals(AuthProblem.Unsupported, googleBridgeProblem("unsupported"))
    }

    @Test
    fun aGoogleNetworkFailureIsANetworkProblemAndNotAGoogleOne() {
        assertEquals(AuthProblem.Network, googleBridgeProblem("failed:NSURL:-1009"))
    }

    @Test
    fun otherGoogleFailuresCarryTheirDomainAndCode() {
        assertEquals(AuthProblem.GoogleFailed("GIDSignIn -2"), googleBridgeProblem("failed:GIDSignIn:-2"))
        assertEquals(AuthProblem.GoogleFailed("Other 7"), googleBridgeProblem("failed:Other:7"))
        assertEquals(AuthProblem.GoogleFailed("Response"), googleBridgeProblem("failed:Response:0"))
    }

    // Passkey creation

    @Test
    fun savingAPasskeyKeepsCancelAndUnsupported() {
        assertEquals(AuthProblem.Cancelled, passkeyCreateBridgeProblem("cancelled"))
        assertEquals(AuthProblem.Unsupported, passkeyCreateBridgeProblem("unsupported"))
    }

    @Test
    fun anExistingPasskeyIsReportedAsOneWhateverTheLock() {
        assertEquals(AuthProblem.PasskeyExists, passkeyCreateBridgeProblem("failed:ASAuthorization:1006"))
        assertEquals(AuthProblem.PasskeyExists, passkeyCreateBridgeProblem("failed:ASAuthorization:1006:nolock"))
    }

    @Test
    fun aDeviceNotSetUpForPasskeysIsNamedUnlessTheLockIsTheReason() {
        assertEquals(
            AuthProblem.PasskeyNotSaved(Reason.DeviceNotSetUp, "ASAuthorization 1010"),
            passkeyCreateBridgeProblem("failed:ASAuthorization:1010"),
        )
        assertEquals(
            AuthProblem.PasskeyNotSaved(Reason.ScreenLock, "ASAuthorization 1010"),
            passkeyCreateBridgeProblem("failed:ASAuthorization:1010:nolock"),
        )
    }

    @Test
    fun noPasscodeNamesTheLockWhateverTheUnderlyingCode() {
        assertEquals(
            AuthProblem.PasskeyNotSaved(Reason.ScreenLock, "ASAuthorization 1004"),
            passkeyCreateBridgeProblem("failed:ASAuthorization:1004:nolock"),
        )
        assertEquals(
            AuthProblem.PasskeyNotSaved(Reason.ScreenLock, "Other 3"),
            passkeyCreateBridgeProblem("failed:Other:3:nolock"),
        )
    }

    @Test
    fun otherFailuresAreOtherWithTheirCode() {
        assertEquals(
            AuthProblem.PasskeyNotSaved(Reason.Other, "ASAuthorization 1004"),
            passkeyCreateBridgeProblem("failed:ASAuthorization:1004"),
        )
        assertEquals(
            AuthProblem.PasskeyNotSaved(Reason.Other, "Options"),
            passkeyCreateBridgeProblem("failed:Options:0"),
        )
        assertEquals(
            AuthProblem.PasskeyNotSaved(Reason.Other, "Response"),
            passkeyCreateBridgeProblem("failed:Response:0"),
        )
    }

    // What the parser refuses

    @Test
    fun textThatIsNotTheGrammarBecomesTheDetailOther() {
        val notGrammar =
            listOf(
                "failed:Evil<x>:1",
                "failed:GIDSignIn:9999999",
                "failed:NSURL",
                "failed:ASAuthorization:12:nolock:extra",
                "failed",
                "",
                "The operation couldn't be completed. user@example.test tok_SECRET",
            )

        notGrammar.forEach { error ->
            assertEquals(AuthProblem.GoogleFailed("Other"), googleBridgeProblem(error), error)
            assertEquals(AuthProblem.PasskeyNotSaved(Reason.Other, "Other"), passkeyCreateBridgeProblem(error), error)
        }
        assertEquals(AuthProblem.GoogleFailed("Other"), googleBridgeProblem(null))
        assertEquals(AuthProblem.PasskeyNotSaved(Reason.Other, "Other"), passkeyCreateBridgeProblem(null))
    }

    @Test
    fun noProblemHoldsTheFreeTextOfAnError() {
        val problems =
            listOf(googleBridgeProblem("Evil user@example.test tok_SECRET"), passkeyCreateBridgeProblem("tok_SECRET"))

        problems.forEach { problem -> assertTrue("SECRET" !in problem.toString() && '@' !in problem.toString()) }
    }

    // Apple and passkey sign-in stay as they were

    @Test
    fun appleAndPasskeySignInKeepTheirMapping() {
        assertEquals(AuthProblem.Cancelled, otherBridgeProblem("cancelled"))
        assertEquals(AuthProblem.Unsupported, otherBridgeProblem("unsupported"))
        assertEquals(AuthProblem.Unexpected, otherBridgeProblem("failed:ASAuthorization:1004"))
        assertEquals(AuthProblem.Unexpected, otherBridgeProblem("failed"))
        assertEquals(AuthProblem.Unexpected, otherBridgeProblem(null))
    }
}
