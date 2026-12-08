import FirebaseAnalytics
import FirebaseCore
import FirebaseCrashlytics
import GemmoryKit
import UIKit
import UserMessagingPlatform

/// Firebase on iOS (Stage 2, T65, eng D15), split as on Android: Crashlytics always on (design D17), Analytics only
/// under UMP consent (R3-7). Info.plist keeps Analytics' collection off with every consent type denied until Kotlin
/// applies the saved consent, and collects no IDFA or IDFV (no AdSupport, IDFV collection off).
enum FirebaseStart {
    /// Builds that send: Release on a phone (TestFlight, the App Store). Never a simulator, where CI runs the Release
    /// UI tests; a Debug build only with `-firebase` (the forced Kotlin crash check, README → iOS), as Android's debug
    /// builds send only with `-Pgemmory.firebaseInDebug=true`.
    static var sends: Bool {
        #if DEBUG
        return ProcessInfo.processInfo.arguments.contains("-firebase")
        #elseif targetEnvironment(simulator)
        return false
        #else
        return true
        #endif
    }

    /// Starts Firebase where the build sends. Before the Kotlin app is built, so its first non-fatal can be sent.
    static func startIfSending() -> Bool {
        guard sends else { return false }
        FirebaseApp.configure()
        Crashlytics.crashlytics().setCrashlyticsCollectionEnabled(true)
        return true
    }
}

/// Firebase Analytics for the Kotlin app's `IosFirebaseAnalytics`. Values arrive as Strings and Kotlin Longs
/// (`NSNumber`s), as Firebase takes them.
final class FirebaseAnalyticsSink: AnalyticsSink {
    func logEvent(name: String, params: [String: Any]) {
        Analytics.logEvent(name, parameters: params.isEmpty ? nil : params)
    }

    func setUserProperty(name: String, value: String) {
        Analytics.setUserProperty(value, forName: name)
    }

    func setConsent(analyticsStorage: Bool, adStorage: Bool, adUserData: Bool, adPersonalization: Bool) {
        func status(_ granted: Bool) -> FirebaseAnalytics.ConsentStatus { granted ? .granted : .denied }
        Analytics.setConsent([
            .analyticsStorage: status(analyticsStorage),
            .adStorage: status(adStorage),
            .adUserData: status(adUserData),
            .adPersonalization: status(adPersonalization),
        ])
    }

    func setCollectionEnabled(enabled: Bool) {
        Analytics.setAnalyticsCollectionEnabled(enabled)
    }
}

/// Google's UMP for the Kotlin app's `IosConsent` (Android's `ConsentManager` rules). The forms are presented over the
/// window's top view controller. Not child-directed: the app is for adults. Debug builds can pretend to be in the EEA
/// (`-ump-eea`) or a regulated US state (`-ump-us-state`), as Android's `-Pgemmory.umpDebugEea` does; simulators are
/// UMP test devices on their own.
final class UmpConsentForms: ConsentForms {
    private var info: ConsentInformation { ConsentInformation.shared }

    func requestUpdate(done: @escaping (String?) -> Void) {
        let parameters = RequestParameters()
        parameters.isTaggedForUnderAgeOfConsent = false
        #if DEBUG
        let args = ProcessInfo.processInfo.arguments
        if args.contains("-ump-eea") || args.contains("-ump-us-state") {
            let debug = DebugSettings()
            debug.geography = args.contains("-ump-eea") ? .EEA : .regulatedUSState
            parameters.debugSettings = debug
        }
        #endif
        info.requestConsentInfoUpdate(with: parameters) { error in
            DispatchQueue.main.async { done(error?.localizedDescription) }
        }
    }

    func loadAndShowIfRequired(done: @escaping (String?) -> Void) {
        ConsentForm.loadAndPresentIfRequired(from: Self.topController()) { error in
            DispatchQueue.main.async { done(error?.localizedDescription) }
        }
    }

    func showPrivacyOptions(done: @escaping (String?) -> Void) {
        ConsentForm.presentPrivacyOptionsForm(from: Self.topController()) { error in
            DispatchQueue.main.async { done(error?.localizedDescription) }
        }
    }

    func canRequestAds() -> Bool { info.canRequestAds }

    func statusRequired() -> Bool { info.consentStatus == .required }

    func statusNotRequired() -> Bool { info.consentStatus == .notRequired }

    func privacyOptionsRequired() -> Bool { info.privacyOptionsRequirementStatus == .required }

    /// The controller on top of the key window (the Compose view, or whatever it presents); nil lets UMP find one.
    private static func topController() -> UIViewController? {
        let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
        var top = scene?.windows.first { $0.isKeyWindow }?.rootViewController
        while let presented = top?.presentedViewController { top = presented }
        return top
    }
}
