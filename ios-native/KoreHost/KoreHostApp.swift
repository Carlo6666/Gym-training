// KORE iOS native container (SCAFFOLD, not compiled yet: requires a Mac with Xcode).
// Wraps the existing PWA (ios/ folder) in a WKWebView and adds native bridges for
// HealthKit (read-only) and Bluetooth heart-rate sensors. The web interface stays the same.

import SwiftUI

@main
struct KoreHostApp: App {
    var body: some Scene {
        WindowGroup {
            WebContainer()
                .ignoresSafeArea()
                .background(Color.black)
        }
    }
}
