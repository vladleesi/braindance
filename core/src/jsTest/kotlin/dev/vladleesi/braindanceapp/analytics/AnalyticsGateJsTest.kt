// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

import kotlin.test.Test

class AnalyticsGateJsTest {
    @Test
    fun aNativeErrorOfTheSinksScriptStaysInTheGate() {
        val fails: () -> Unit = js("(function () { throw new TypeError('The tag is blocked'); })")
        val gate = AnalyticsGate()
        gate.open { fails() }

        gate.track(AnalyticsEvent.ListCreate())
    }
}
