// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.auth

import dev.vladleesi.braindanceapp.data.auth.SecondFactorMethod
import dev.vladleesi.braindanceapp.data.auth.firstToOffer
import kotlin.test.Test
import kotlin.test.assertEquals

class SecondFactorMethodsParsingTest {
    private val app = SecondFactorMethod.AuthenticatorApp
    private val recovery = SecondFactorMethod.RecoveryCode
    private val passkey = SecondFactorMethod.Passkey

    @Test
    fun theNamesTheBackendUsesGiveTheirMethods() {
        assertEquals(setOf(app, recovery), parseSecondFactorMethods("otp,recovery"))
        assertEquals(setOf(app, recovery, passkey), parseSecondFactorMethods("otp,recovery,passkey"))
        assertEquals(setOf(recovery, passkey), parseSecondFactorMethods("recovery,passkey"))
        assertEquals(setOf(passkey), parseSecondFactorMethods("passkey"))
    }

    @Test
    fun unknownNamesAreIgnoredAndRepeatsCollapse() {
        assertEquals(setOf(app, passkey), parseSecondFactorMethods("otp,sms,passkey,otp,passkey"))
    }

    @Test
    fun namesMatchExactlyAsInTheJsonAnswer() {
        listOf("OTP", "Otp", " otp", "otp ", "app", "authenticator", "recovery_code", "Passkey").forEach {
            assertEquals(DefaultSecondFactorMethods, parseSecondFactorMethods(it), "'$it' is not a name")
        }
        assertEquals(setOf(app, recovery), parseSecondFactorMethods("OTP,otp,recovery,"))
    }

    @Test
    fun aMissingEmptyOrUnusableValueOffersTheAppAndRecoveryCodes() {
        listOf(null, "", ",", ",,", "sms", "sms,email", "constructor,__proto__").forEach {
            assertEquals(setOf(app, recovery), parseSecondFactorMethods(it), "'$it'")
        }
    }

    @Test
    fun aValueLongerThanSixtyFourCharactersIsNotRead() {
        val padded = "otp,passkey," + "x".repeat(53)
        assertEquals(65, padded.length)
        assertEquals(DefaultSecondFactorMethods, parseSecondFactorMethods(padded))
        assertEquals(DefaultSecondFactorMethods, parseSecondFactorMethods("passkey,".repeat(1000)))

        val atTheLimit = "passkey," + "x".repeat(55)
        assertEquals(63, atTheLimit.length)
        assertEquals(setOf(passkey), parseSecondFactorMethods(atTheLimit))
    }

    @Test
    fun theAppComesFirstElseTheFirstInOrder() {
        assertEquals(app, setOf(passkey, recovery, app).firstToOffer())
        assertEquals(recovery, setOf(passkey, recovery).firstToOffer())
        assertEquals(passkey, setOf(passkey).firstToOffer())
        assertEquals(app, emptySet<SecondFactorMethod>().firstToOffer())
    }

    @Test
    fun withoutPasskeySupportThePasskeyGoesAndTheFirstMethodIsAUsableOne() {
        assertEquals(setOf(app, recovery), setOf(app, recovery, passkey).usableWith(passkeysSupported = false))
        assertEquals(setOf(recovery), setOf(recovery, passkey).usableWith(passkeysSupported = false))
        assertEquals(recovery, setOf(recovery, passkey).usableWith(false).firstToOffer())
    }

    @Test
    fun aPasskeyOnlyAddressOnAPlatformWithoutPasskeysOffersTheAppAndRecoveryCodes() {
        val tampered = parseSecondFactorMethods("passkey")

        assertEquals(setOf(app, recovery), tampered.usableWith(passkeysSupported = false))
        assertEquals(app, tampered.usableWith(false).firstToOffer())
    }

    @Test
    fun aPlatformWithPasskeysShowsTheMethodsAsTheyAre() {
        listOf(setOf(app, recovery, passkey), setOf(passkey), setOf(app, recovery)).forEach {
            assertEquals(it, it.usableWith(passkeysSupported = true))
        }
        assertEquals(passkey, setOf(passkey).usableWith(true).firstToOffer())
    }
}
