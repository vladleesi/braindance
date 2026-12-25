// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp

import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIStatusBarStyleDarkContent
import platform.UIKit.UIStatusBarStyleLightContent
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import kotlin.test.Test
import kotlin.test.assertEquals

/** The host holds the app's screen and gives the system the theme and status bar icons the app asks for. */
class SystemAppearanceHostTest {
    @Test
    fun theHostShowsTheAppAndResizesItWithItsView() {
        val content = UIViewController()
        val host = SystemAppearanceHost(content = content)

        host.loadViewIfNeeded()

        // Kotlin can wrap one UIKit object twice, so the objects are compared with isEqual, not by reference.
        assertEquals(host, content.parentViewController)
        assertEquals(host.view, content.view.superview)
        assertEquals(
            UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight,
            content.view.autoresizingMask,
        )
    }

    @Test
    fun theHostStartsWithLightIconsAndFollowsWhatTheAppAsksFor() {
        val host = SystemAppearanceHost(content = UIViewController())
        assertEquals(UIStatusBarStyleLightContent, host.preferredStatusBarStyle())

        host.lightIcons = false
        assertEquals(UIStatusBarStyleDarkContent, host.preferredStatusBarStyle())

        host.lightIcons = true
        assertEquals(UIStatusBarStyleLightContent, host.preferredStatusBarStyle())
    }

    @OptIn(ExperimentalForeignApi::class)
    @Test
    fun theWindowTakesTheThemePickedInTheAppAndFollowsTheDeviceWithoutOne() {
        val host = SystemAppearanceHost(content = UIViewController())
        val window = UIWindow(frame = CGRectMake(0.0, 0.0, 390.0, 844.0))
        // Tests run without an app, so no window can show. Holding the host's view is all the host needs of one.
        window.addSubview(host.view)

        host.lightOverride = true
        assertEquals(UIUserInterfaceStyle.UIUserInterfaceStyleLight, window.overrideUserInterfaceStyle)

        host.lightOverride = false
        assertEquals(UIUserInterfaceStyle.UIUserInterfaceStyleDark, window.overrideUserInterfaceStyle)

        host.lightOverride = null
        assertEquals(UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified, window.overrideUserInterfaceStyle)
    }
}
