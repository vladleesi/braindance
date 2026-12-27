// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import androidx.compose.ui.unit.Dp

/**
 * The smallest side a touch target has on this platform: 48 dp on Android, as Material asks, and 44 pt on iOS, as
 * Apple's guidelines do. A control that sits among others, such as a choice of two, uses it so neither is missed.
 */
internal expect val platformTouchTarget: Dp
