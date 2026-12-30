import SpeakoKit
import SwiftUI

@main
struct SpeakoApp: App {
    var body: some Scene {
        WindowGroup { Screen().ignoresSafeArea() }
    }
}

private struct Screen: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController { MainKt.MainViewController() }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
