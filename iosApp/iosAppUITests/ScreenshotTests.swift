import XCTest

/// Screenshots for PR bodies (T60, AGENTS.md: every PR shows what it changes). Each screen is attached as
/// `screen-<n>-<name>`; `ios.yml` exports the attachments from each simulator's result bundle and uploads them as the
/// `ios-screenshots` artifact (docs/agents/workflow.md → iOS). A PR that adds or changes a screen adds a shot here.
/// Since Stage 2 (T65) these are the app's own screens, from a fresh install's gallery.
final class ScreenshotTests: XCTestCase {
    override func setUp() {
        continueAfterFailure = false
    }

    func testScreens() {
        let app = XCUIApplication()
        app.launchArguments = ["-reset", "-AppleLanguages", "(en)"]
        app.launch()

        let starter = app.descendants(matching: .any)["tile-bundled-starter"]
        XCTAssertTrue(starter.waitForExistence(timeout: 30), "the gallery didn't show the starter")
        settle()
        shoot("1-gallery")

        starter.tap()
        XCTAssertTrue(app.descendants(matching: .any)["play-canvas"].waitForExistence(timeout: 20), "the starter didn't open")
        settle()
        shoot("2-canvas")

        app.buttons["Back"].firstMatch.tap()
        XCTAssertTrue(starter.waitForExistence(timeout: 10))
        app.buttons["Settings"].firstMatch.tap()
        let howToPlay = app.descendants(matching: .any)["settings-how-to-play"]
        XCTAssertTrue(howToPlay.waitForExistence(timeout: 10), "Settings has no How to play row")
        settle()
        shoot("3-settings")

        howToPlay.tap()
        XCTAssertTrue(app.descendants(matching: .any)["how-show-tips"].waitForExistence(timeout: 10), "How to play didn't open")
        settle()
        shoot("4-how-to-play")
    }

    /// Past the 300 ms push and any fade-in.
    private func settle() {
        RunLoop.current.run(until: Date().addingTimeInterval(1.0))
    }

    private func shoot(_ name: String) {
        let attachment = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        attachment.name = "screen-\(name)"
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
