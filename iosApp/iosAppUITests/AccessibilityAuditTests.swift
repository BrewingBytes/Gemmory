import XCTest

/// Apple's accessibility audit on each screen the iOS app has so far (design system → iOS → VoiceOver, F15:
/// `performAccessibilityAudit()` runs in the Stage 2 XCTest UI run). Every issue fails the test, unless
/// `AccessibilityAuditTests.accepted` names it with the reason; those are the design system's own decisions,
/// never a way to quiet a real problem.
final class AccessibilityAuditTests: XCTestCase {
    override func setUp() {
        continueAfterFailure = true
    }

    func testCoreScreens() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-reset", "-AppleLanguages", "(en)"]
        app.launch()

        let starter = app.descendants(matching: .any)["tile-bundled-starter"]
        XCTAssertTrue(starter.waitForExistence(timeout: 30), "the gallery didn't show the starter")
        settle()
        try audit(app, screen: "gallery")

        starter.tap()
        XCTAssertTrue(app.descendants(matching: .any)["play-canvas"].waitForExistence(timeout: 20), "the starter didn't open")
        settle()
        try audit(app, screen: "canvas")

        app.buttons["Back"].firstMatch.tap()
        XCTAssertTrue(starter.waitForExistence(timeout: 10))
        app.buttons["Settings"].firstMatch.tap()
        let howToPlay = app.descendants(matching: .any)["settings-how-to-play"]
        XCTAssertTrue(howToPlay.waitForExistence(timeout: 10), "Settings has no How to play row")
        settle()
        try audit(app, screen: "settings, music on")
        // Again without the music volume row, so its one accepted issue can't hide another on this screen.
        let music = app.descendants(matching: .any)["settings-music"]
        music.tap()
        XCTAssertTrue(app.descendants(matching: .any)["settings-music-volume"].waitForNonExistence(timeout: 5), "Music didn't turn off")
        settle()
        try audit(app, screen: "settings")
        music.tap()

        howToPlay.tap()
        XCTAssertTrue(app.descendants(matching: .any)["how-show-tips"].waitForExistence(timeout: 10), "How to play didn't open")
        settle()
        try audit(app, screen: "how-to-play")
    }

    /// Audits what shows now; each issue not [accepted] is a failure naming the screen, the kind and the element.
    private func audit(_ app: XCUIApplication, screen: String) throws {
        try app.performAccessibilityAudit(for: .all) { issue in
            let element = issue.element.map { "\($0.elementType.rawValue) '\($0.label)' \($0.identifier)" } ?? "no element"
            let line = "\(screen): \(issue.auditType) \(issue.compactDescription) — \(element)"
            if let reason = Self.accepted(issue, screen: screen) {
                print("accessibility audit, accepted (\(reason)): \(line)")
                return true
            }
            XCTFail("accessibility audit: \(line). \(issue.detailedDescription)")
            return true
        }
    }

    /// The issues the design system accepts, with why; nil for every other issue.
    private static func accepted(_ issue: XCUIAccessibilityAuditIssue, screen: String) -> String? {
        // The Music volume row's label and percentage are hidden from VoiceOver on purpose: the slider reads both
        // itself ("Music volume, 30 percent"), so they aren't read twice (design system → Settings, T42). The audit
        // sees visible text without an element. Only with the row showing; the "settings" pass without it accepts nothing.
        if screen == "settings, music on", issue.auditType == .elementDetection, issue.element == nil {
            return "music volume row read by its slider"
        }
        // The first-time coach hint is a text label, not a control (design D12): nothing to tap, so no 44 pt target.
        // Xcode 26's audit counts any element's frame as a hit area (27's doesn't flag it). Only this element.
        if screen == "canvas", issue.auditType == .hitRegion, issue.element?.identifier == "coach-hint" {
            return "coach hint is a label, not a control"
        }
        return nil
    }

    /// Past the 300 ms push and any fade-in.
    private func settle() {
        RunLoop.current.run(until: Date().addingTimeInterval(1.0))
    }
}
