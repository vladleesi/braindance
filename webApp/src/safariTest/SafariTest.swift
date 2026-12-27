// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import XCTest

/// The web app in Safari on an iPhone Simulator, with real touches. Chrome's phone view shows none of what these check:
/// Safari enlarges a page at a small text field, and has its own bars and gestures.
/// It reads the sample data of a fixture build, at the address in SITE. See "Validation" in docs/development.md.
final class SafariTest: XCTestCase {
    private let site = ProcessInfo.processInfo.environment["SITE"] ?? "http://localhost:8090"
    private let safari = XCUIApplication(bundleIdentifier: "com.apple.mobilesafari")

    override func setUp() {
        continueAfterFailure = false
        // Safari answers the tests only when they started it.
        safari.launch()
        XCTAssertTrue(safari.wait(for: .runningForeground, timeout: 30))
    }

    private func open(_ path: String) {
        safari.open(URL(string: site + path)!)
    }

    /// The first element of the page that a predicate matches, once it is there.
    private func find(_ type: XCUIElement.ElementType, _ format: String, _ value: String) -> XCUIElement {
        let match = safari.webViews.descendants(matching: type)
            .matching(NSPredicate(format: format, value)).firstMatch
        XCTAssertTrue(match.waitForExistence(timeout: 30), "the page has no \(value)")
        return match
    }

    /// Waits until [condition] holds, for a page that is still moving.
    private func wait(_ message: String, until condition: @escaping () -> Bool) {
        let held = expectation(for: NSPredicate { _, _ in condition() }, evaluatedWith: nil)
        XCTAssertEqual(XCTWaiter().wait(for: [held], timeout: 10), .completed, message)
    }

    private func openScreenshot() -> XCUIElement {
        open("/games/101")
        let thumb = find(.button, "label BEGINSWITH %@", "Screenshot 2 ")
        while !thumb.isHittable { safari.webViews.firstMatch.swipeUp(velocity: 400) }
        thumb.tap()
        find(.button, "label BEGINSWITH %@", "Open full screen, Screenshot 2").tap()
        return find(.button, "label == %@", "Zoom in")
    }

    /// The page was enlarged by about a seventh, and it and every next page stayed cut at the right.
    func testTappingSearchDoesNotEnlargeThePage() {
        open("/discover")
        let field = find(.searchField, "label CONTAINS[c] %@", "search")
        let before = field.frame.width
        field.tap()
        XCTAssertTrue(safari.keyboards.firstMatch.waitForExistence(timeout: 10))
        // Safari takes about a third of a second to enlarge a page, and nothing tells when it will not.
        Thread.sleep(forTimeInterval: 1.5)
        XCTAssertEqual(field.frame.width, before, accuracy: 1)
    }

    func testAScreenshotZoomsWithTwoFingersAndWithADoubleTap() {
        let zoomIn = openScreenshot()
        let page = safari.webViews.firstMatch
        page.pinch(withScale: 2.5, velocity: 2)
        find(.button, "label == %@", "Zoom out").tap()
        wait("the button shows all of it") { zoomIn.exists }
        // XCTest's own doubleTap reaches a web page as one touch. Two taps are about a third of a second apart.
        let middle = page.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.45))
        middle.tap()
        middle.tap()
        _ = find(.button, "label == %@", "Zoom out")
    }

    func testTheBottomBarLeadsFromAGameToSearch() {
        open("/games/101")
        _ = find(.link, "label == %@", "Wishlist")
        let discover = find(.link, "label == %@", "Discover")
        wait("the bar is in view before any scroll") { discover.isHittable }
        safari.webViews.firstMatch.swipeUp(velocity: 400)
        XCTAssertTrue(discover.isHittable, "and after one")
        discover.tap()
        _ = find(.searchField, "label CONTAINS[c] %@", "search")
    }

    func testASheetCoversTheBottomBarAndGivesItBack() {
        open("/changelog")
        let bar = find(.link, "label == %@", "Discover")
        wait("the bar is in view") { bar.isHittable }
        // The bar cannot be pressed under a dialog wherever that stands, so what is checked is the sheet's place.
        let place = bar.frame
        find(.any, "label MATCHES %@", "Release [0-9].*").tap()
        let sheet = find(.any, "label == %@", "Releases, web dialog")
        wait("the sheet stands on the screen's edge, over the bar") {
            sheet.frame.minY < place.minY && sheet.frame.maxY > place.maxY
        }
        find(.button, "label == %@", "Close").tap()
        wait("the bar is as it was") { bar.exists && bar.isHittable }
    }
}
