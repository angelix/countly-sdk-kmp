// The sample's iOS app: a SwiftUI app whose one screen is the shared Compose screen. The screen keeps clear of
// the system bars and the keyboard itself, so it gets the whole window. The app delegate takes what the system
// tells the app about push.
import SwiftUI

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    var body: some Scene {
        WindowGroup {
            ContentView()
                .ignoresSafeArea()
        }
    }
}
