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
        app.launchArguments = ["-reset", "-skip-consent", "-AppleLanguages", "(en)"]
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
        // The first canvas started the music (D24), so the gallery shows the one-time chip (T65 PR 4). Only where the
        // simulator has an audio route: without one the music can't start, and the chip never shows (as on Android).
        if app.descendants(matching: .any)["gallery-music-chip"].waitForExistence(timeout: 5) {
            settle()
            shoot("2b-music-chip")
        }
        // Not while the canvas still slides away: the button has no frame yet then (AccessibilityAuditTests).
        XCTAssertTrue(app.descendants(matching: .any)["play-canvas"].waitForNonExistence(timeout: 10), "the canvas didn't close")
        let settings = app.buttons["Settings"].firstMatch
        XCTAssertTrue(settings.wait(for: \.isHittable, toEqual: true, timeout: 10), "Settings can't be tapped")
        settings.tap()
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
    /// takes 8 s to arrive stands in for it. Cancel on "Getting your photo…" goes back with no message and the photo
    /// never arrives; a second pick goes through the real decoder, crop, Vision and converter to Preview.
    func testPhotoFlow() {
        let app = XCUIApplication()
        app.launchArguments = ["-reset", "-skip-consent", "-photo-fixture", "-AppleLanguages", "(en)"]
        app.launch()

        let newPhoto = app.buttons["New from photo"].firstMatch
        XCTAssertTrue(newPhoto.waitForExistence(timeout: 30), "the gallery has no New from photo")
        newPhoto.tap()
        let getting = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", "Getting your photo")).firstMatch
        XCTAssertTrue(getting.waitForExistence(timeout: 5), "no Getting your photo… after the picker")
        shoot("5-getting-photo")

        app.buttons["Cancel"].firstMatch.tap()
        XCTAssertTrue(newPhoto.waitForExistence(timeout: 10), "Cancel didn't go back to the gallery")
        // Past the moment the cancelled photo would have arrived (the fixture's 8 s).
        RunLoop.current.run(until: Date().addingTimeInterval(9.0))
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

    /// Share progress (T65, design D4/D5): one gem on the starter offers it; the shared sheet shows while the encode
    /// runs, then the system share sheet opens with the video, and closing it is back on the canvas with no message.
    func testShareFlow() {
        let app = XCUIApplication()
        app.launchArguments = ["-reset", "-skip-consent", "-AppleLanguages", "(en)"]
        app.launch()

        let starter = app.descendants(matching: .any)["tile-bundled-starter"]
        XCTAssertTrue(starter.waitForExistence(timeout: 30), "the gallery didn't show the starter")
        starter.tap()
        let canvas = app.descendants(matching: .any)["play-canvas"]
        XCTAssertTrue(canvas.waitForExistence(timeout: 20), "the starter didn't open")
        settle()

        // Taps across the canvas until one lands on the selected color (a wrong color changes nothing).
        let share = app.descendants(matching: .any)["share-progress"]
        outer: for row in 1..<12 {
            for column in 1..<12 {
                canvas.coordinate(withNormalizedOffset: CGVector(dx: Double(column) / 12, dy: Double(row) / 12)).tap()
                if share.exists { break outer }
            }
        }
        XCTAssertTrue(share.waitForExistence(timeout: 5), "no gem placed, so no Share progress")
        share.tap()
        let making = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", "Making your video")).firstMatch
        XCTAssertTrue(making.waitForExistence(timeout: 5), "no Making your video sheet")
        shoot("9-share-making")

        // The system sheet, with the video as a file to save or send.
        let sheet = app.otherElements["ActivityListView"]
        // Seconds on a free simulator; a loaded CI runner can take minutes (the video is drawn on the CPU).
        XCTAssertTrue(sheet.waitForExistence(timeout: 180), "the share sheet didn't open")
        settle()
        XCTAssertFalse(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", ".wm.")).firstMatch.exists,
                       "the sheet's header shows the cache file's name, not the picture's")
        shoot("10-share-sheet")

        let close = app.buttons["Close"].firstMatch
        if close.exists { close.tap() } else { app.swipeDown() }
        XCTAssertTrue(canvas.waitForExistence(timeout: 10), "closing the share sheet left the canvas")
        settle()
        XCTAssertFalse(making.exists, "the progress sheet stayed after sharing")
        shoot("11-share-back")
    }

    /// "Where did you find Gemmory?" (T56, T65 PR 7) on a fresh install's first finish. `-first-run` counts the launch
    /// as a fresh install's (with T56's consent as granted, as Android's tests do) and adds a one-color 8×6 photo canvas,
    /// so taps across it finish it. The row shows under Done, the sheet lists the answers, and an answer leaves the
    /// thanks line with the photo canvas it paid.
    func testWhereFound() {
        let app = XCUIApplication()
        app.launchArguments = ["-reset", "-skip-consent", "-first-run", "-AppleLanguages", "(en)"]
        app.launch()

        let myPhotos = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", "My Photos")).firstMatch
        XCTAssertTrue(myPhotos.waitForExistence(timeout: 30), "the gallery has no My Photos tab")
        myPhotos.tap()
        let tile = app.descendants(matching: .any)["tile-photo-first-run-red"]
        XCTAssertTrue(tile.waitForExistence(timeout: 20), "My Photos didn't show the -first-run canvas")
        tile.tap()
        let canvas = app.descendants(matching: .any)["play-canvas"]
        XCTAssertTrue(canvas.waitForExistence(timeout: 20), "the canvas didn't open")
        settle()

        // Every cell is the one color, so a tap on each of the 48 cells finishes it. The canvas opens at fit: square
        // cells of min(width / 8, height / 6), capped at 48 pt (ViewState.MAX_ZOOM_DP), the picture centered, so on an
        // iPad it's a 384 pt block in the middle, not the canvas's width. The taps go through the app, at the canvas's
        // frame read once: the last gem takes the canvas away, so a tap through it would fail. Stop once it's gone, so
        // no tap lands on the completion.
        let row = app.descendants(matching: .any)["where-found-row"]
        let fresh = app.descendants(matching: .any)["completion-fresh"]
        let frame = canvas.frame
        let cell = min(frame.width / 8, frame.height / 6, 48)
        let origin = app.coordinate(withNormalizedOffset: .zero)
        outer: for y in 0..<6 {
            for x in 0..<8 {
                if fresh.exists || !canvas.exists { break outer }
                origin.withOffset(CGVector(dx: frame.midX + (Double(x) - 3.5) * cell,
                                           dy: frame.midY + (Double(y) - 2.5) * cell)).tap()
            }
        }
        XCTAssertTrue(fresh.waitForExistence(timeout: 20), "the canvas didn't finish")
        XCTAssertTrue(row.waitForExistence(timeout: 20), "a first finish didn't ask where Gemmory was found")
        XCTAssertTrue(row.wait(for: \.isHittable, toEqual: true, timeout: 20), "the row never became tappable")
        settle()
        shoot("12-where-found-row")

        row.tap()
        let friend = app.descendants(matching: .any)["where-found-answer-friend"]
        XCTAssertTrue(friend.waitForExistence(timeout: 10), "the answer sheet didn't open")
        XCTAssertTrue(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", "App Store")).firstMatch.exists,
                      "the search answer names the App Store on iOS")
        settle()
        shoot("13-where-found-sheet")

        friend.tap()
        let thanks = app.descendants(matching: .any)["where-found-thanks"]
        XCTAssertTrue(thanks.waitForExistence(timeout: 10), "no thanks line after an answer")
        settle()
        XCTAssertTrue(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", "1 photo canvas added")).firstMatch.exists,
                      "the answer didn't pay its photo canvas")
        shoot("14-where-found-thanks")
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
