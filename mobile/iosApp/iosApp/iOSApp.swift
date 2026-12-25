import SwiftUI
import Shared

@main
struct iOSApp: App {
    init() {
        KoinKt.doInitKoin()
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                .onOpenURL { url in
                    // Bridges an incoming interiorai:// deep link (e.g. from an email CTA) into
                    // the shared Compose Multiplatform nav graph - see DeepLinkDispatcher.kt.
                    // Fires for both a cold launch via the link and an already-running app.
                    DeepLinkDispatcher.shared.dispatch(url: url.absoluteString)
                }
        }
    }
}