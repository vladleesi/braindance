// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved


import Foundation
import SwiftUI
import shared

struct ComposeView: UIViewControllerRepresentable {
    func updateUIViewController(_ uiViewController: UIViewControllerType, context: Context) {
        // ignore
    }		

    // The shared code sets the theme and the status bar's icons itself.
    func makeUIViewController(context: Context) -> some UIViewController {
        BraindanceAppIOSKt.mainViewController()
    }
}
