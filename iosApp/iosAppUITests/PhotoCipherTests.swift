import XCTest

/// The Swift photo cipher (iOS eng D11): its box opens under its own key, survives a new instance (the Keychain), and
/// doesn't open under another key. The store's side (deleted on another phone, kept while locked, the launch sweep and
/// the BackupRules mirror) is `SealedFileStoreTest` in composeApp.
final class PhotoCipherTests: XCTestCase {
    func testABoxOpensOnlyUnderItsOwnKey() {
        let app = XCUIApplication()
        app.launchArguments = ["-cipher-check"]
        app.launch()
        let line = app.staticTexts["cipher-check"]
        XCTAssertTrue(line.waitForExistence(timeout: 20))
        XCTAssertEqual(line.label, "cipher-check: ok")
    }
}
