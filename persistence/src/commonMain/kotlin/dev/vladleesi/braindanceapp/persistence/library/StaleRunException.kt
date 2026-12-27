// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.persistence.library

/** The account changed while a run was in flight: nothing it fetched may reach the database. */
internal class StaleRunException : Exception("The account changed during the run")
