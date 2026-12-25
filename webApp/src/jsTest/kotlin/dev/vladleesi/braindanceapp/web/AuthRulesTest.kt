// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.web

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Each limit and predicate, with values that try to break it. */
internal class AuthRulesTest {
    private val rules = AuthRules()

    @Test
    fun theLimitsAreTheOnesTheOtherPlatformsUse() {
        assertEquals(6, rules.codeLength)
        assertEquals(15, rules.minPasswordLength)
        assertEquals(254, rules.maxEmail)
        assertEquals(256, rules.maxSecret)
        assertEquals(64, rules.maxRecoveryCode)
        assertEquals(100, rules.maxName)
        assertEquals(
            mapOf(
                FieldKind.Email to 254,
                FieldKind.Password to 256,
                FieldKind.NewPassword to 256,
                FieldKind.Code to 6,
                FieldKind.RecoveryCode to 64,
                FieldKind.Name to 100,
            ),
            FieldKind.entries.associateWith(rules::maxLength),
        )
    }

    @Test
    fun everyFieldCutsAHugeValueToItsLimit() {
        FieldKind.entries.forEach { field ->
            val huge = "7".repeat(100_000)

            assertEquals(rules.maxLength(field), rules.sanitize(field, huge).length, field.name)
            assertEquals("", rules.sanitize(field, ""), field.name)
        }
    }

    @Test
    fun codesKeepOnlyTheirDigits() {
        assertEquals("123456", rules.sanitize(FieldKind.Code, "123 456"))
        assertEquals("123456", rules.sanitize(FieldKind.Code, "12-34-56-78"))
        assertEquals("", rules.sanitize(FieldKind.Code, "abcdef"))
        assertEquals("12", rules.sanitize(FieldKind.Code, "1\u06632"), "digits of other scripts are not code digits")
        assertFalse(rules.isCompleteCode("\u0661\u0662\u0663\u0664\u0665\u0666"))
        // Other fields keep what was typed, spaces included.
        assertEquals("ab cd", rules.sanitize(FieldKind.RecoveryCode, "ab cd"))
    }

    @Test
    fun aCodeIsCompleteOnlyAtExactlySixDigits() {
        assertFalse(rules.isCompleteCode(""))
        assertFalse(rules.isCompleteCode("12345"))
        assertTrue(rules.isCompleteCode("123456"))
        assertFalse(rules.isCompleteCode("1234567"))
        assertFalse(rules.isCompleteCode("12345a"))
        assertFalse(rules.isCompleteCode("123 45"))
    }

    @Test
    fun thePasswordRequirementIsMetAtFifteenCharacters() {
        assertFalse(rules.meetsPasswordLength(""))
        assertFalse(rules.meetsPasswordLength("a".repeat(14)))
        assertTrue(rules.meetsPasswordLength("a".repeat(15)))
        assertTrue(rules.meetsPasswordLength("a".repeat(256)))
    }

    @Test
    fun signInAndSignUpNeedAnAddressAndAPasswordAndNothingRunning() {
        listOf(rules::canSignIn, rules::canSignUp).forEach { can ->
            assertTrue(can("ann@example.com", "x", false))
            assertFalse(can("", "x", false), "empty address")
            assertFalse(can("   ", "x", false), "blank address")
            assertFalse(can("ann@example.com", "", false), "empty password")
            assertFalse(can("ann@example.com", "x", true), "busy")
        }
        // The password's length is the backend's call: 14 characters may still be sent and refused there.
        assertTrue(rules.canSignUp("ann@example.com", "a".repeat(14), false))
    }

    @Test
    fun confirmingAndResettingNeedAWholeCode() {
        assertTrue(rules.canConfirmCode("123456", false))
        assertFalse(rules.canConfirmCode("", false))
        assertFalse(rules.canConfirmCode("12345", false))
        assertFalse(rules.canConfirmCode("12345x", false))
        assertFalse(rules.canConfirmCode("123456", true), "busy")

        assertTrue(rules.canResetPassword("123456", "x", false))
        assertFalse(rules.canResetPassword("123456", "", false))
        assertFalse(rules.canResetPassword("1234", "x", false))
        assertFalse(rules.canResetPassword("123456", "x", true))
    }

    @Test
    fun aSecondFactorCodeIsWholeAndARecoveryCodeIsAnythingButBlank() {
        assertTrue(rules.canVerifyCode("123456", recovery = false, busy = false))
        assertFalse(rules.canVerifyCode("12345", recovery = false, busy = false))
        assertFalse(rules.canVerifyCode("abcdef", recovery = false, busy = false))
        assertTrue(rules.canVerifyCode("abcd-efgh", recovery = true, busy = false))
        assertFalse(rules.canVerifyCode("   ", recovery = true, busy = false))
        assertFalse(rules.canVerifyCode("a".repeat(65), recovery = true, busy = false), "over the recovery limit")
        assertFalse(rules.canVerifyCode("123456", recovery = false, busy = true))
    }

    @Test
    fun resendingWaitsForTheCountdown() {
        assertTrue(rules.canResendCode(0, false))
        assertFalse(rules.canResendCode(1, false))
        assertFalse(rules.canResendCode(60, false))
        assertFalse(rules.canResendCode(0, true))
    }

    @Test
    fun theRemainingStepsNeedTheirInputAndNothingRunning() {
        assertTrue(rules.canContinueWithEmail(false))
        assertFalse(rules.canContinueWithEmail(true))
        assertTrue(rules.canSendResetCode("ann@example.com", false))
        assertFalse(rules.canSendResetCode(" ", false))
        assertFalse(rules.canSendResetCode("ann@example.com", true))
        assertTrue(rules.canSavePassword("x", false))
        assertFalse(rules.canSavePassword("", false))
        assertFalse(rules.canSavePassword("x", true))
        assertTrue(rules.canSendEmailCode("ann@example.com", false))
        assertFalse(rules.canSendEmailCode("", false))
        assertFalse(rules.canSendEmailCode("ann@example.com", true))
        assertTrue(rules.canDeleteAccount(understood = true, busy = false))
        assertFalse(rules.canDeleteAccount(understood = false, busy = false))
        assertFalse(rules.canDeleteAccount(understood = true, busy = true))
    }
}
