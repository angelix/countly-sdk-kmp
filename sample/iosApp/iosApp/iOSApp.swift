// The sample's iOS app: a SwiftUI app whose one screen is the shared Compose screen. The screen keeps clear of
// the system bars and the keyboard itself, so it gets the whole window.
import SwiftUI

@main
struct iOSApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
                .ignoresSafeArea()
        }
    }
}
