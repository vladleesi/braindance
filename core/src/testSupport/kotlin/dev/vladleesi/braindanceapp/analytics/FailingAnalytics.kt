// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.analytics

/** What a host registers when its counting service fails on every event: an open gate in front of a broken sink. */
fun failingAnalytics(): Analytics =
    AnalyticsGate().apply {
        open { throw IllegalStateException("The service is down") }
    }
