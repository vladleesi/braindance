// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialCustomException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialInterruptedException
import androidx.credentials.exceptions.CreateCredentialNoCreateOptionException
import androidx.credentials.exceptions.CreateCredentialProviderConfigurationException
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.CreateCredentialUnsupportedException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.domerrors.AbortError
import androidx.credentials.exceptions.domerrors.ConstraintError
import androidx.credentials.exceptions.domerrors.DataError
import androidx.credentials.exceptions.domerrors.DomError
import androidx.credentials.exceptions.domerrors.EncodingError
import androidx.credentials.exceptions.domerrors.InvalidStateError
import androidx.credentials.exceptions.domerrors.NetworkError
import androidx.credentials.exceptions.domerrors.NotAllowedError
import androidx.credentials.exceptions.domerrors.NotFoundError
import androidx.credentials.exceptions.domerrors.NotReadableError
import androidx.credentials.exceptions.domerrors.NotSupportedError
import androidx.credentials.exceptions.domerrors.SecurityError
import androidx.credentials.exceptions.domerrors.TimeoutError
import androidx.credentials.exceptions.domerrors.UnknownError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import androidx.credentials.exceptions.publickeycredential.GetPublicKeyCredentialDomException
import dev.vladleesi.braindanceapp.data.auth.AuthProblem
import dev.vladleesi.braindanceapp.data.auth.AuthProblem.PasskeyNotSaved.Reason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a platform error message can hold, which must never reach a problem: an address and a token. */
private const val SENSITIVE_MESSAGE = "user@example.test tok_SECRET"

private val detailPattern = Regex("^[A-Za-z]+( -?[0-9]{1,6})?$")

class CredentialProblemsTest {
    // Google

    @Test
    fun aClosedGoogleSheetIsReportedAndNotSilent() {
        assertEquals(
            AuthProblem.GoogleClosed,
            googleSignInProblem(GetCredentialCancellationException(SENSITIVE_MESSAGE)),
        )
    }

    @Test
    fun everyOtherGoogleFailureNamesItsClass() {
        val expected =
            listOf(
                NoCredentialException(SENSITIVE_MESSAGE) to "NoCredential",
                GetCredentialInterruptedException(SENSITIVE_MESSAGE) to "Interrupted",
                GetCredentialProviderConfigurationException(SENSITIVE_MESSAGE) to "ProviderConfiguration",
                GetCredentialUnsupportedException(SENSITIVE_MESSAGE) to "Unsupported",
                GetCredentialUnknownException(SENSITIVE_MESSAGE) to "Unknown",
                GetCredentialCustomException("custom.type", SENSITIVE_MESSAGE) to "Custom",
                otherGetFailure() to "Other",
            )

        expected.forEach { (error, detail) ->
            assertEquals(AuthProblem.GoogleFailed(detail), googleSignInProblem(error), detail)
        }
    }

    @Test
    fun aGoogleCredentialOfTheWrongTypeAndAnUnreadableTokenHaveTheirOwnCodes() {
        assertEquals("WrongCredential", googleWrongCredential.detail)
        assertEquals("TokenParsing", googleTokenParsing.detail)
    }

    // Passkey sign-in stays as it was

    @Test
    fun passkeySignInKeepsItsMapping() {
        assertEquals(AuthProblem.Cancelled, passkeySignInProblem(GetCredentialCancellationException()))
        assertEquals(AuthProblem.Unsupported, passkeySignInProblem(NoCredentialException()))
        assertEquals(AuthProblem.Unexpected, passkeySignInProblem(GetCredentialInterruptedException()))
        assertEquals(AuthProblem.Unexpected, passkeySignInProblem(GetCredentialProviderConfigurationException()))
        assertEquals(AuthProblem.Unexpected, passkeySignInProblem(otherGetFailure()))
    }

    // Saving a passkey

    @Test
    fun cancellingAndAnExistingPasskeyAreTheSameWithOrWithoutALock() {
        listOf(true, false).forEach { lock ->
            assertEquals(AuthProblem.Cancelled, passkeySaveProblem(CreateCredentialCancellationException(), lock))
            assertEquals(AuthProblem.PasskeyExists, passkeySaveProblem(dom(InvalidStateError()), lock))
        }
    }

    @Test
    fun aDeviceThatCannotSaveAPasskeyIsNotBlamedOnTheLock() {
        listOf(true, false).forEach { lock ->
            assertEquals(
                AuthProblem.PasskeyNotSaved(Reason.NotSupportedHere, "ProviderConfiguration"),
                passkeySaveProblem(CreateCredentialProviderConfigurationException(), lock),
            )
            assertEquals(
                AuthProblem.PasskeyNotSaved(Reason.NotSupportedHere, "Unsupported"),
                passkeySaveProblem(CreateCredentialUnsupportedException(), lock),
            )
            assertEquals(
                AuthProblem.PasskeyNotSaved(Reason.Interrupted, "Interrupted"),
                passkeySaveProblem(CreateCredentialInterruptedException(), lock),
            )
        }
    }

    @Test
    fun noCreateOptionNamesTheLockOnlyWhenThereIsNone() {
        val error = CreateCredentialNoCreateOptionException()

        assertEquals(
            AuthProblem.PasskeyNotSaved(Reason.DeviceNotSetUp, "NoCreateOption"),
            passkeySaveProblem(error, true),
        )
        assertEquals(AuthProblem.PasskeyNotSaved(Reason.ScreenLock, "NoCreateOption"), passkeySaveProblem(error, false))
    }

    @Test
    fun anUnspecificFailureWithALockIsOtherAndWithoutOneNamesTheLock() {
        val failures =
            mapOf<CreateCredentialException, String>(
                CreateCredentialUnknownException() to "Unknown",
                CreateCredentialCustomException("custom.type") to "Custom",
            ) + domDetails().map { (error, detail) -> dom(error) to detail }

        failures.forEach { (error, detail) ->
            assertEquals(AuthProblem.PasskeyNotSaved(Reason.Other, detail), passkeySaveProblem(error, true), detail)
            assertEquals(
                AuthProblem.PasskeyNotSaved(Reason.ScreenLock, detail),
                passkeySaveProblem(error, false),
                detail,
            )
        }
    }

    @Test
    fun aDomErrorWeDoNotListIsDomOther() {
        assertEquals(
            AuthProblem.PasskeyNotSaved(Reason.Other, "DomOther"),
            passkeySaveProblem(dom(NotFoundError()), screenLockSet = true),
        )
    }

    @Test
    fun aWrongAnswerIsOtherWhateverTheLock() {
        assertEquals(Reason.Other, passkeyWrongResponse.reason)
        assertEquals("WrongResponse", passkeyWrongResponse.detail)
    }

    // What a problem may hold

    @Test
    fun noProblemKeepsTheMessageAndEveryDetailIsAFixedCode() {
        val problems =
            googleErrors().map(::googleSignInProblem) +
                createErrors().flatMap { error -> listOf(true, false).map { passkeySaveProblem(error, it) } } +
                listOf(googleWrongCredential, googleTokenParsing, passkeyWrongResponse)

        problems.forEach { problem ->
            val text = problem.toString()
            assertFalse('@' in text, text)
            assertFalse("SECRET" in text, text)
            val detail = (problem as? AuthProblem.OnDevice)?.detail
            if (detail != null) assertTrue(detailPattern.matches(detail), "detail $detail of $text")
        }
    }

    private fun googleErrors(): List<GetCredentialException> =
        listOf(
            GetCredentialCancellationException(SENSITIVE_MESSAGE),
            NoCredentialException(SENSITIVE_MESSAGE),
            GetCredentialInterruptedException(SENSITIVE_MESSAGE),
            GetCredentialProviderConfigurationException(SENSITIVE_MESSAGE),
            GetCredentialUnsupportedException(SENSITIVE_MESSAGE),
            GetCredentialUnknownException(SENSITIVE_MESSAGE),
            GetCredentialCustomException("custom.type", SENSITIVE_MESSAGE),
            otherGetFailure(),
        )

    private fun createErrors(): List<CreateCredentialException> =
        listOf(
            CreateCredentialCancellationException(SENSITIVE_MESSAGE),
            CreateCredentialProviderConfigurationException(SENSITIVE_MESSAGE),
            CreateCredentialUnsupportedException(SENSITIVE_MESSAGE),
            CreateCredentialInterruptedException(SENSITIVE_MESSAGE),
            CreateCredentialNoCreateOptionException(SENSITIVE_MESSAGE),
            CreateCredentialUnknownException(SENSITIVE_MESSAGE),
            CreateCredentialCustomException("custom.type", SENSITIVE_MESSAGE),
        ) + domDetails().map { (error, _) -> dom(error) } + dom(InvalidStateError())

    /** One of each DOM error the mapping lists, with the code it must get. */
    private fun domDetails(): List<Pair<DomError, String>> =
        listOf(
            NotAllowedError() to "NotAllowedError",
            SecurityError() to "SecurityError",
            ConstraintError() to "ConstraintError",
            NotSupportedError() to "NotSupportedError",
            AbortError() to "AbortError",
            DataError() to "DataError",
            EncodingError() to "EncodingError",
            NotReadableError() to "NotReadableError",
            TimeoutError() to "TimeoutError",
            UnknownError() to "UnknownError",
            NetworkError() to "NetworkError",
        )

    private fun dom(error: DomError) = CreatePublicKeyCredentialDomException(error, SENSITIVE_MESSAGE)

    /**
     * A get failure the mapping does not list. Credential Manager's classes have no public constructor to subclass, but
     * this one is public. There is none for saving a passkey, so that mapping's last branch is not reached by a test.
     */
    private fun otherGetFailure(): GetCredentialException =
        GetPublicKeyCredentialDomException(UnknownError(), SENSITIVE_MESSAGE)
}
