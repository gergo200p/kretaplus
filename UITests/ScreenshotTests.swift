import XCTest

/// Visual QA: drives the app in demo mode and saves PNGs of every main screen and every
/// Wrapped slide (plus mid-animation frames). CI pushes them to the `screenshots` branch.
final class ScreenshotTests: XCTestCase {
    var app: XCUIApplication!

    override func setUp() {
        continueAfterFailure = true
        app = XCUIApplication()   // each test launches itself (see launch(tab:))
    }

    private func shot(_ name: String) {
        let s = XCUIScreen.main.screenshot()
        let att = XCTAttachment(screenshot: s)
        att.name = name
        att.lifetime = .keepAlways
        add(att)
        if let dir = ProcessInfo.processInfo.environment["SCREENSHOT_DIR"], !dir.isEmpty {
            try? FileManager.default.createDirectory(atPath: dir, withIntermediateDirectories: true)
            try? s.pngRepresentation.write(to: URL(fileURLWithPath: dir).appendingPathComponent("\(name).png"))
        }
    }

    private func wait(_ s: Double) { Thread.sleep(forTimeInterval: s) }

    /// Relaunches straight into a tab: no tab-bar queries, which time out on the slow CI simulator.
    private func launch(tab: String) {
        app.launchArguments = ["-demo", "-uitest", "-demoNow", "2026-12-09T09:12", "-startTab", tab]
        app.launch()
        wait(2.5)
    }

    private func back() {
        let b = app.navigationBars.buttons.firstMatch
        if b.waitForExistence(timeout: 2) { b.tap() } else {
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.01, dy: 0.5))
                .press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5)))
        }
        wait(0.8)
    }

    private func scroll(_ amount: CGFloat) {
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.8))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.8 - amount))
        start.press(forDuration: 0.05, thenDragTo: end)
        wait(1.0)
    }

    func test00Login() {
        app.launchArguments = ["-uitest", "-loginScreen", "-demoNow", "2026-12-09T09:12"]
        app.launch()
        wait(2.5)
        shot("00-login")
    }

    func test01Today() {
        launch(tab: "today")
        XCTAssertTrue(app.staticTexts["Ma"].waitForExistence(timeout: 15))
        wait(2.0)
        shot("01-today")
        scroll(0.45)
        shot("02-today-scrolled")
        scroll(0.5)
        shot("03-today-timetable")
    }

    func test02Grades() {
        launch(tab: "grades")
        shot("04-grades")
        scroll(0.5)
        shot("05-grades-scrolled")
        app.swipeDown(); app.swipeDown(); wait(0.6)
        let firstSubject = app.buttons["subjectRow"].firstMatch
        if firstSubject.waitForExistence(timeout: 5) { firstSubject.tap(); wait(1.6); shot("06-grade-detail"); scroll(0.55); shot("07-grade-detail-whatif") }
    }

    func test03Tests() {
        launch(tab: "tests")
        shot("08-tests")
        let firstTest = app.buttons["testRow"].firstMatch
        if firstTest.waitForExistence(timeout: 5) { firstTest.tap(); wait(1.4); shot("09-test-detail") }
    }

    func test04Inbox() {
        launch(tab: "inbox")
        shot("10-homework")
        let picker = app.segmentedControls.firstMatch
        if picker.waitForExistence(timeout: 5) {
            picker.buttons["Hiányzás"].tap(); wait(1.0); shot("11-absences")
            picker.buttons["Üzenetek"].tap(); wait(1.0); shot("12-messages")
            let msg = app.buttons["messageRow"].firstMatch
            if msg.waitForExistence(timeout: 5) { msg.tap(); wait(2.0); shot("13-message-detail"); back() }
            picker.buttons["Feljegyzés"].tap(); wait(1.0); shot("14-notes")
        }
    }

    func test05More() {
        launch(tab: "more")
        shot("15-more")
        let debug = app.buttons["debugLink"]
        var tries = 0
        while !(debug.exists && debug.isHittable) && tries < 6 { scroll(0.5); tries += 1 }
        if debug.exists { debug.tap(); wait(1.2); shot("16-debug") }
    }

    func test06Wrapped() {
        launch(tab: "more")
        let open = app.buttons["openYearWrapped"]
        XCTAssertTrue(open.waitForExistence(timeout: 5))
        open.tap()
        wait(0.45)
        for i in 1...13 {
            let kind = app.descendants(matching: .any).matching(NSPredicate(format: "identifier BEGINSWITH 'wrappedSlide.'")).firstMatch.identifier
                .replacingOccurrences(of: "wrappedSlide.", with: "")
            let name = String(format: "w%02d-%@", i, kind.isEmpty ? "slide" : kind)
            if i > 1 { shot(name + "-mid") }
            wait(5.0)   // the CI simulator runs animations late; let every slide settle
            shot(name)
            if kind == "summary" {
                let scratch = app.otherElements["scratchSummary"]
                if scratch.exists {
                    let start = scratch.coordinate(withNormalizedOffset: CGVector(dx: 0.1, dy: 0.3))
                    start.press(forDuration: 0.05, thenDragTo: scratch.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.7)))
                    wait(0.8)
                    shot(name + "-scratched")
                }
                break
            }
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.88, dy: 0.62)).tap()
            wait(0.35)
        }
    }

    func test07SemesterWrappedIntro() {
        launch(tab: "more")
        let open = app.buttons["openSemesterWrapped"]
        if open.waitForExistence(timeout: 5) {
            open.tap(); wait(5.0); shot("w-semester-01-intro")
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.88, dy: 0.62)).tap(); wait(5.0); shot("w-semester-02")
        }
    }
}
