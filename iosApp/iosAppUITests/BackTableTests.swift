import XCTest

/// The design D2 back table in the app (design system → iOS → Back): the left-edge swipe goes back from Settings and
/// How to play, and does nothing on the canvas, where it would fight pan and paint. `EdgeSwipeTest` pins the whole table.
final class BackTableTests: XCTestCase {
    override func setUp() {
        continueAfterFailure = false
    }

    func testEdgeSwipeGoesBackExceptOnTheCanvas() {
        let app = XCUIApplication()
        app.launchArguments = ["-reset", "-skip-consent", "-AppleLanguages", "(en)"]
        app.launch()
        let starter = app.descendants(matching: .any)["tile-bundled-starter"]
        XCTAssertTrue(starter.waitForExistence(timeout: 30))

        app.buttons["Settings"].firstMatch.tap()
        let howToPlay = app.descendants(matching: .any)["settings-how-to-play"]
        XCTAssertTrue(howToPlay.waitForExistence(timeout: 10))
        howToPlay.tap()
        XCTAssertTrue(app.descendants(matching: .any)["how-show-tips"].waitForExistence(timeout: 10))
        edgeSwipe(app)
        XCTAssertTrue(howToPlay.waitForExistence(timeout: 5), "the swipe didn't go back to Settings")
        edgeSwipe(app)
        XCTAssertTrue(starter.waitForExistence(timeout: 5), "the swipe didn't go back to the gallery")

        starter.tap()
        let canvas = app.descendants(matching: .any)["play-canvas"]
        XCTAssertTrue(canvas.waitForExistence(timeout: 20))
        edgeSwipe(app)
        RunLoop.current.run(until: Date().addingTimeInterval(1.0))
        XCTAssertTrue(canvas.exists, "the swipe left the canvas")
        XCTAssertFalse(starter.isHittable, "the gallery came back under the canvas")
    }

    private func edgeSwipe(_ app: XCUIApplication) {
        let window = app.windows.firstMatch
        let start = window.coordinate(withNormalizedOffset: CGVector(dx: 0.005, dy: 0.5))
        let end = window.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5))
        start.press(forDuration: 0.05, thenDragTo: end, withVelocity: .fast, thenHoldForDuration: 0)
    }
}
