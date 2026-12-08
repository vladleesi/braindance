// SPDX-License-Identifier: MPL-2.0

import GoogleSignIn
import SwiftUI
import shared

struct ContentView: View {
	@State private var themeOverride: ColorScheme?

	var body: some View {
		ComposeView { themeOverride = $0 }
			.preferredColorScheme(themeOverride)
			// Compose handles system insets and the keyboard, as on Android. SwiftUI's keyboard avoidance would shrink
			// the view on top of Compose's keyboard inset and squeeze screens to their title.
			.ignoresSafeArea()
			// Universal Links to the Web app, at launch or while running; the shared code validates and opens them.
			.onOpenURL { url in
				// Google Sign-In's redirect back to the app; anything else is an app link.
				if GIDSignIn.sharedInstance.handle(url) { return }
				BraindanceAppIOSKt.openAppLink(url: url.absoluteString)
			}
	}
}

struct ContentView_Previews: PreviewProvider {
	static var previews: some View {
		ContentView()
	}
}
