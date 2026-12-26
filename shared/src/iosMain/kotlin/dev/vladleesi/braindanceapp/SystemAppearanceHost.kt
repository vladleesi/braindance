// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp

import kotlinx.cinterop.ExperimentalForeignApi
import platform.UIKit.UIStatusBarStyle
import platform.UIKit.UIStatusBarStyleDarkContent
import platform.UIKit.UIStatusBarStyleLightContent
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIViewController
import platform.UIKit.addChildViewController
import platform.UIKit.didMoveToParentViewController

/**
 * Holds the app's [content] and sets the system's look to match the app. [lightIcons] picks the status bar's icons:
 * light in the dark theme and over a hero's art, dark otherwise. The app draws under the status bar, which has no
 * background of its own. [lightOverride] is the theme picked in the app, or null to follow the device; the window
 * takes it, so the keyboard and system sheets match the app.
 *
 * Compose's own view controller leaves the status bar style to a parent like this one. SwiftUI's
 * `preferredColorScheme` would set the theme too, but SwiftUI then picks the icons from the theme alone.
 */
internal class SystemAppearanceHost(
    private val content: UIViewController,
) : UIViewController(nibName = null, bundle = null) {
    var lightIcons = true
        set(value) {
            if (field == value) return
            field = value
            setNeedsStatusBarAppearanceUpdate()
            // SwiftUI's hosting controller owns the status bar and asks this controller only when told to.
            viewIfLoaded?.window?.rootViewController?.setNeedsStatusBarAppearanceUpdate()
        }

    var lightOverride: Boolean? = null
        set(value) {
            if (field == value) return
            field = value
            applyInterfaceStyle()
        }

    // The frame is a C struct, which Kotlin reaches through its foreign API.
    @OptIn(ExperimentalForeignApi::class)
    override fun viewDidLoad() {
        super.viewDidLoad()
        addChildViewController(content)
        content.view.setFrame(view.bounds)
        content.view.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        view.addSubview(content.view)
        content.didMoveToParentViewController(this)
    }

    // The view has its window from here on, before it shows.
    override fun viewIsAppearing(animated: Boolean) {
        super.viewIsAppearing(animated)
        applyInterfaceStyle()
    }

    override fun preferredStatusBarStyle(): UIStatusBarStyle =
        if (lightIcons) UIStatusBarStyleLightContent else UIStatusBarStyleDarkContent

    private fun applyInterfaceStyle() {
        viewIfLoaded?.window?.overrideUserInterfaceStyle = interfaceStyle(lightOverride)
    }
}

/** The system look for the theme picked in the app: light, dark, or the device's own when [lightOverride] is null. */
internal fun interfaceStyle(lightOverride: Boolean?): UIUserInterfaceStyle =
    when (lightOverride) {
        true -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
        false -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
        null -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
    }
