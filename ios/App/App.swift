import SpeakoKit
import SwiftUI

@main
struct SpeakoApp: App {
    init() { if #available(iOS 26, *) { AudioKt.speechModels = SpeechDownload() } }
    var body: some Scene {
        WindowGroup { Screen().ignoresSafeArea() }
    }
}

// SpeakoKit has a Context of its own (Android's), so SwiftUI's is written in full.
private struct Screen: UIViewControllerRepresentable {
    func makeUIViewController(context: UIViewControllerRepresentableContext<Screen>) -> UIViewController { MainKt.MainViewController() }
    func updateUIViewController(_ controller: UIViewController, context: UIViewControllerRepresentableContext<Screen>) {}
}
