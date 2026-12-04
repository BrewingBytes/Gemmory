import Security
import CryptoKit
import SwiftUI
import UIKit
import os
import GemmoryKit

/// The iOS shell: shows the shared Compose app (Stage 2, T65). `-spike` shows the Stage 0 spike instead (T59), whose
/// canvas brackets each draw in a signpost interval that the frame-gate XCTest reads (eng D12).
@main
struct GemmoryApp: App {
    var body: some Scene {
        WindowGroup {
            if ProcessInfo.processInfo.arguments.contains("-cipher-check") {
                Text(PhotoCipherCheck.run()).accessibilityIdentifier("cipher-check")
            } else {
                ComposeView()
                    .ignoresSafeArea()
            }
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let args = ProcessInfo.processInfo.arguments
        if args.contains("-spike") {
            return MainViewControllerKt.MainViewController(
                probe: SignpostProbe(), autoBench: args.contains("-bench"), reset: args.contains("-reset"))
        }
        return GemmoryViewControllerKt.GemmoryViewController(
            cipher: KeychainPhotoCipher(), reset: args.contains("-reset"), photoFixture: args.contains("-photo-fixture"))
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

/// One "draw" interval per canvas draw, in the subsystem and category `FrameGateTests` measures.
final class SignpostProbe: FrameProbe {
    static let subsystem = "com.brewingbytes.gemmory"
    static let category = "frame"
    private let signposter = OSSignposter(subsystem: subsystem, category: category)
    private var state: OSSignpostIntervalState?

    func beginDraw() {
        state = signposter.beginInterval("draw")
    }

    func endDraw() {
        if let state { signposter.endInterval("draw", state) }
        state = nil
    }
}

/// The photo canvases' cipher (iOS eng D11): AES-GCM under a 256-bit key kept in this phone's Keychain only
/// (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`, never synchronized). A backup or a Quick Start copy carries the
/// sealed files but never the key, so another phone can't open them, and the app there deletes them at launch.
final class KeychainPhotoCipher: PhotoCipher {
    private let service: String
    private let account = "photo-canvases-v1"
    private var key: SymmetricKey?
    private let lock = NSLock()

    init(service: String = "com.brewingbytes.gemmory.photo-key") {
        self.service = service
    }

    func keyReady() -> Bool {
        loadKey() != nil
    }

    func seal(plain: Data) -> Data? {
        guard let key = loadKey() else { return nil }
        return try? AES.GCM.seal(plain, using: key).combined
    }

    func open(sealed: Data) -> Data? {
        guard let key = loadKey(), let box = try? AES.GCM.SealedBox(combined: sealed) else { return nil }
        return try? AES.GCM.open(box, using: key)
    }

    /// The key, made on first use. Nil while the Keychain can't be read (before the first unlock since the phone
    /// started): nothing is made then, so a locked phone never replaces the key and orphans its own canvases.
    private func loadKey() -> SymmetricKey? {
        lock.lock()
        defer { lock.unlock() }
        if let key { return key }
        var query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var found: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &found)
        if status == errSecSuccess, let data = found as? Data, data.count == 32 {
            key = SymmetricKey(data: data)
            return key
        }
        guard status == errSecItemNotFound else { return nil }
        let fresh = SymmetricKey(size: .bits256)
        query.removeValue(forKey: kSecReturnData as String)
        query.removeValue(forKey: kSecMatchLimit as String)
        query[kSecValueData as String] = fresh.withUnsafeBytes { Data($0) }
        query[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        query[kSecAttrSynchronizable as String] = false
        guard SecItemAdd(query as CFDictionary, nil) == errSecSuccess else { return nil }
        key = fresh
        return key
    }

    /// Deletes the key (the `-cipher-check` self-check only).
    func forget() {
        lock.lock()
        defer { lock.unlock() }
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
        SecItemDelete(query as CFDictionary)
        key = nil
    }
}

/// `-cipher-check` (eng D11's test): a box sealed under one key opens under it, fails under a fresh key, and the store
/// built on it deletes such a canvas. The UI test reads the result line.
enum PhotoCipherCheck {
    static func run() -> String {
        let mine = KeychainPhotoCipher(service: "com.brewingbytes.gemmory.cipher-check-a")
        let theirs = KeychainPhotoCipher(service: "com.brewingbytes.gemmory.cipher-check-b")
        defer {
            mine.forget()
            theirs.forget()
        }
        let plain = Data("a photo's grid".utf8)
        guard mine.keyReady(), let box = mine.seal(plain: plain) else { return "cipher-check: no key" }
        guard box.range(of: plain) == nil else { return "cipher-check: plain bytes in the box" }
        guard mine.open(sealed: box) == plain else { return "cipher-check: own box didn't open" }
        guard theirs.open(sealed: box) == nil else { return "cipher-check: another key opened it" }
        let again = KeychainPhotoCipher(service: "com.brewingbytes.gemmory.cipher-check-a")
        guard again.open(sealed: box) == plain else { return "cipher-check: the key didn't persist" }
        return "cipher-check: ok"
    }
}
