// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import FirebaseAppCheck
import FirebaseCore
import FirebaseCrashlytics
import shared
import SwiftUI

@main
struct iOSApp: App {
	init() {
		// Before Firebase starts: App Check's provider must be set first, and sign-in must exist before Koin does.
		IosCredentials.shared.bridge = NativeAuth()
		AppCheck.setAppCheckProviderFactory(BraindanceAppCheckFactory())
		startCrashReporting()
	}

	var body: some Scene {
		WindowGroup {
			ContentView()
		}
	}
}

/// Starts Firebase, and with it Crashlytics, in Release builds that bundle the ignored `GoogleService-Info.plist`.
/// Debug builds and builds without the file, such as contributor builds, run without Firebase.
private func startCrashReporting() {
	#if !DEBUG
	guard Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil else { return }
	FirebaseApp.configure()
	#endif
}
