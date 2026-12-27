// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.system

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** Medium width in the Material window size classes: tablets, landscape phones, and unfolded foldables. */
private val LARGE_WINDOW_WIDTH = 600.dp

/** Extra-large width in the Material window size classes: the widest tablets and desktop-sized windows. */
private val EXTRA_LARGE_WINDOW_WIDTH = 1600.dp

/**
 * Whether the app's window is at least medium width. It follows the window rather than the device, so it updates when
 * the window is resized, such as in split screen, or the device rotates.
 */
@Composable
fun isLargeWindow(): Boolean = windowWidth() >= LARGE_WINDOW_WIDTH

/** Whether the app's window is in Material's extra-large class, 1600 dp and wider. Like [isLargeWindow], it updates. */
@Composable
fun isExtraLargeWindow(): Boolean = windowWidth() >= EXTRA_LARGE_WINDOW_WIDTH

/** The app window's height. Like [isLargeWindow], it updates when the window is resized or the device rotates. */
@Composable
internal fun windowHeight(): Dp = windowSize().height

@Composable
private fun windowWidth(): Dp = windowSize().width

/**
 * The app window's current size, read during composition, so everything that uses it follows a resize or a rotation
 * in the same frame.
 */
@Composable
internal expect fun windowSize(): DpSize
