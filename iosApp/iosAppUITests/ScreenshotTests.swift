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

    /// "New from photo" (T65, design D6) with `-photo-fixture`: PHPicker runs outside the app, so a drawn photo that
    /// takes 3 s to arrive stands in for it. Cancel on "Getting your photo…" goes back with no message and the photo
    /// never arrives; a second pick goes through the real decoder, crop, Vision and converter to Preview.
    func testPhotoFlow() {
        let app = XCUIApplication()
        app.launchArguments = ["-reset", "-photo-fixture", "-AppleLanguages", "(en)"]
        app.launch()

        let newPhoto = app.buttons["New from photo"].firstMatch
        XCTAssertTrue(newPhoto.waitForExistence(timeout: 30), "the gallery has no New from photo")
        newPhoto.tap()
        let getting = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", "Getting your photo")).firstMatch
        XCTAssertTrue(getting.waitForExistence(timeout: 5), "no Getting your photo… after the picker")
        shoot("5-getting-photo")

        app.buttons["Cancel"].firstMatch.tap()
        XCTAssertTrue(newPhoto.waitForExistence(timeout: 10), "Cancel didn't go back to the gallery")
        RunLoop.current.run(until: Date().addingTimeInterval(4.0))
        XCTAssertFalse(app.buttons["Next"].exists, "a cancelled photo opened Crop")
        XCTAssertFalse(app.staticTexts["This photo couldn't be opened. Try another one."].exists, "Cancel showed a message")

        newPhoto.tap()
        let next = app.buttons["Next"].firstMatch
        XCTAssertTrue(next.waitForExistence(timeout: 20), "the photo didn't open Crop")
        settle()
        shoot("6-crop")

        next.tap()
        // Past the push and the three sizes converting.
        RunLoop.current.run(until: Date().addingTimeInterval(3.0))
        shoot("7-size")

        app.buttons["Next"].firstMatch.tap()
        XCTAssertTrue(app.descendants(matching: .any)["preview-primary"].waitForExistence(timeout: 20), "Preview didn't open")
        RunLoop.current.run(until: Date().addingTimeInterval(3.0))
        shoot("8-preview")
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
