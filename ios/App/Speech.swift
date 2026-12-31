import SpeakoKit
import Speech

/// Downloads iOS's own speech files for a language: the ones SFSpeechRecognizer (Audio.kt) needs to work on the phone itself.
/// By itself iOS gets them only for the learner's keyboards, some time later. SpeakoKit has a Locale of its own (Java's), Speech its own SpeechModels.
@available(iOS 26, *)
final class SpeechDownload: NSObject, SpeakoKit.SpeechModels {
    private func module(_ locale: String) async -> DictationTranscriber? {
        guard let l = await DictationTranscriber.supportedLocale(equivalentTo: Foundation.Locale(identifier: locale)) else { return nil }
        return DictationTranscriber(locale: l, preset: .shortDictation)
    }

    func offered(locale: String, done: @escaping (KotlinBoolean) -> Void) {
        Task { @MainActor in
            let found = await module(locale) != nil
            done(KotlinBoolean(bool: found))
        }
    }

    func install(locale: String, done: @escaping (KotlinBoolean) -> Void) {
        Task { @MainActor in
            do {
                guard let m = await module(locale) else { return done(KotlinBoolean(bool: false)) }
                if let request = try await AssetInventory.assetInstallationRequest(supporting: [m]) { try await request.downloadAndInstall() }
                NSLog("Speako speech files installed: %@", locale)
                done(KotlinBoolean(bool: true))
            } catch {
                NSLog("Speako speech files failed: %@ %@", locale, String(describing: error))
                done(KotlinBoolean(bool: false))
            }
        }
    }
}
