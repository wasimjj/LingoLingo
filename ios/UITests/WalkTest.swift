import XCTest

/// Uses the app like a new learner: sets it up, looks at the main screens, does a whole lesson, has a conversation, and opens the app again.
/// Every screen is written to $SHOTS as a picture. Whatever goes wrong is noted and the walk goes on; the notes fail the test at the end.
@MainActor final class WalkTest: XCTestCase {
    private struct Node { let label: String; let frame: CGRect; let type: XCUIElement.ElementType }

    private let app = XCUIApplication()
    private var problems: [String] = []
    private var pictures = 0
    private let began = Date()
    private let folder = URL(fileURLWithPath: ProcessInfo.processInfo.environment["SHOTS"] ?? NSTemporaryDirectory())
    /// What means what, both ways: French to English and English to French.
    private var meaning: [String: Set<String>] = [:]

    func testWalk() throws {
        continueAfterFailure = true
        try readLessons()
        app.launchArguments = ["-walk"] // Main.kt then shows the screens' texts to this test
        let start = Date()
        app.launch()
        guard wait("Get started", 90) else { note("The welcome screen did not come"); return finish() }
        log("Welcome screen after \(seconds(since: start)) s")
        shot("welcome")

        for (button, name) in [("Get started", "learn"), ("Continue", "native"), ("Continue", "why"), ("Continue", "level"), ("Continue", "goal"), ("Start learning", "home")] {
            tap(button); pause(2); shot(name)
        }

        tap("Learn"); pause(2); shot("path")
        tap("Practice"); pause(2); shot("practice")
        tap("Me"); pause(2); shot("me")
        for screen in ["Progress", "Profile", "Settings"] { tap(screen, scroll: true); pause(2); shot(screen.lowercased()); if screen == "Progress" { swipeBack() } else { back() } }

        tap("Practice"); pause(1)
        conversation("Meeting your neighbour")

        tap("Home"); pause(1)
        lesson()

        app.terminate(); app.launch()
        if wait("Learn", 60) { pause(2); shot("opened-again") } else { note("The app did not open again") }
        if find("Get started") != nil { note("The learner was forgotten after closing the app") }
        urdu()
        finish()
    }

    /// Right to left, going back is a swipe from the right edge; the left edge does nothing.
    private func urdu() {
        app.terminate(); app.launchArguments = ["-walk", "-lang=ur"]; app.launch()
        guard wait("مشق", 60) else { return note("The app did not open in Urdu") }
        tap("میں"); pause(2); shot("urdu-me")
        tap("ترقی اور کامیابیاں"); pause(2); shot("urdu-progress")
        if exact("مشق", in: nodes()) != nil { return note("Progress did not open in Urdu") }
        point(0.01, 0.5).press(forDuration: 0.05, thenDragTo: point(0.6, 0.5)); pause(1)
        if exact("مشق", in: nodes()) != nil { return note("In Urdu, swiping from the left edge went back") }
        point(0.99, 0.5).press(forDuration: 0.05, thenDragTo: point(0.4, 0.5)); pause(1)
        if exact("مشق", in: nodes()) == nil { note("In Urdu, swiping from the right edge did not go back") }
        shot("urdu-back")
    }

    // MARK: a lesson

    private func lesson() {
        if !tap("Start lesson") { return }
        pause(2)
        var seen = Set<String>(), last = "", same = 0, asked = 0
        let until = Date().addingTimeInterval(9 * 60)
        while Date() < until {
            guard alive() else { return }
            let now = nodes(), text = now.map(\.label).joined(separator: " | ")
            if text.contains("Lesson complete!") { pause(2); shot("lesson-complete"); log("Lesson finished, \(asked) questions answered"); return }
            same = text == last ? same + 1 : 0; last = text
            if same == 6 { note("Stuck in the lesson"); return }

            if let n = find("Continue to part", in: now) { shot("part-complete"); press(n); pause(2); continue }
            if let n = exact("Start", in: now) { if seen.insert("intro").inserted { shot("lesson-intro") }; press(n); pause(1); continue }
            if let n = exact("Continue", in: now) { if seen.insert("feedback").inserted { shot("feedback") }; press(n); pause(1); continue }
            guard let title = now.first(where: { n in Self.questions.contains { n.label.hasPrefix($0) } }) else {
                if same >= 2, let n = exact("Got it", in: now) ?? exact("Later", in: now) ?? exact("Done", in: now) { shot("in-between"); press(n) }
                pause(1); continue
            }
            if let kind = Self.questions.first(where: { title.label.hasPrefix($0) }), seen.insert(kind).inserted { shot("question") }
            asked += 1
            if let n = exact("Can't listen now", in: now) ?? exact("Can't speak now", in: now) { press(n); pause(1); continue }
            answer(title, now, second: same > 0)
            if let check = exact("Check", in: nodes()) { press(check) }
            pause(1)
        }
        note("The lesson took too long")
    }

    private static let questions = ["Which one is", "What does this mean", "How do you say this", "Say this sentence", "Tap the matching pairs", "Translate this sentence",
                                    "Write the translation", "Tap what you hear", "Fill in the blank", "Fill in the crossword", "Is it true"]

    private func answer(_ title: Node, _ now: [Node], second: Bool) {
        let floor = exact("Check", in: now)?.frame.minY ?? .infinity
        let area = now.filter { $0.frame.minY >= title.frame.maxY - 2 && $0.frame.maxY <= floor + 2 }.sorted { $0.frame.minY < $1.frame.minY }
        let tiles = area.filter { $0.label.hasPrefix("Add ") }
        if title.label.hasPrefix("Tap the matching") {
            let middle = app.frame.midX
            for left in area where left.frame.midX < middle {
                for right in area where right.frame.midX > middle && (second || meaning[plain(left.label)]?.contains(plain(right.label)) == true) { press(left); press(right) }
            }
        } else if title.label.hasPrefix("Fill in the crossword") {
            for _ in 0..<60 { guard let hint = find("Show a letter of word") else { break }; press(hint) }
        } else if !tiles.isEmpty {
            let words = answer(in: area)?.split(separator: " ").map(String.init) ?? []
            var used = 0
            for word in words {
                guard let tile = nodes().first(where: { $0.label.hasPrefix("Add ") && plain(String($0.label.dropFirst(4))) == word }) else { continue }
                press(tile); used += 1
            }
            if used == 0 { press(tiles[0]) }
        } else if let field = area.first(where: { $0.label.hasPrefix("Type the translation") }) {
            press(field); pause(1)
            shot("keyboard"); type(answer(in: area) ?? "hello"); shot("typed")
        } else {
            let asked = title.label.split(whereSeparator: { "“”".contains($0) }).dropFirst().first.map(String.init)
            let prompts = [asked].compactMap { $0 } + area.map(\.label)
            var known: Node?
            for p in prompts where known == nil { let right = meaning[plain(p)] ?? []; known = area.last(where: { right.contains(plain($0.label)) }) }
            if let option = known ?? area.last(where: { $0.frame.height >= 40 && $0.frame.width > 100 }) { press(option) }
        }
    }

    /// The translation of the first thing on the page that has one.
    private func answer(in area: [Node]) -> String? {
        for n in area { if let t = meaning[plain(n.label)]?.first { return t } }
        return nil
    }

    // MARK: a conversation

    private func conversation(_ title: String) {
        if !tap(title, scroll: true) { return }
        pause(2); shot("conversation-before")
        if !tap("Start conversation") { return }
        pause(3); shot("conversation")
        for turn in 0..<16 {
            guard alive() else { return }
            let now = nodes()
            if find("Conversation complete!", in: now) != nil { closeRewards(); shot("conversation-complete"); tap("Done"); pause(1); return }
            // The suggested answers stand next to Hint, above the answer field.
            if let hint = exact("Hint", in: now), let field = find("Your answer in", in: now) {
                let chips = now.filter { $0.type == .button && $0.label != "Hint" && $0.frame.maxY <= field.frame.minY && $0.frame.minY >= hint.frame.minY - 130 && $0.frame.height < 60 && $0.label.count > 2 && !$0.label.hasPrefix("Hear") }
                if chips.isEmpty { press(hint) } else { press(chips[turn % chips.count]); pause(1); if turn == 0 { shot("conversation-answer") }; tap("Send") }
            }
            pause(3)
        }
        note("The conversation did not end"); back()
    }

    // MARK: reading and touching the screen

    private func nodes() -> [Node] {
        guard let root = try? app.snapshot() else { return [] }
        var all: [Node] = []
        func add(_ s: XCUIElementSnapshot) {
            if s.elementType == .keyboard { return }
            let label = s.label.isEmpty ? (s.value as? String ?? "") : s.label
            if !label.isEmpty && s.elementType != .application && root.frame.contains(CGPoint(x: s.frame.midX, y: s.frame.midY)) { all.append(Node(label: label.replacingOccurrences(of: "’", with: "'"), frame: s.frame, type: s.elementType)) }
            s.children.forEach(add)
        }
        add(root)
        return all
    }

    /// The lowest one on the screen: a tab before a title with the same word. Of two in the same place, the smaller.
    private func lowest(_ found: [Node]) -> Node? { found.max { ($0.frame.midY, -$0.frame.width) < ($1.frame.midY, -$1.frame.width) } }
    private func exact(_ text: String, in now: [Node]) -> Node? { lowest(now.filter { $0.label == text }) }
    private func find(_ text: String, in now: [Node]) -> Node? {
        exact(text, in: now) ?? lowest(now.filter { $0.label.hasPrefix(text) }) ?? lowest(now.filter { $0.label.contains(text) })
    }
    private func find(_ text: String) -> Node? { find(text, in: nodes()) }

    private func wait(_ text: String, _ time: TimeInterval) -> Bool {
        let until = Date().addingTimeInterval(time)
        while Date() < until { if find(text) != nil { return true }; pause(0.3) }
        return false
    }

    @discardableResult private func tap(_ text: String, scroll: Bool = false) -> Bool {
        guard alive() else { return false }
        closeRewards()
        for _ in 0..<(scroll ? 14 : 20) {
            if let n = find(text) {
                pause(0.3) // a screen that slides in has to stand still first
                press(find(text) ?? n)
                return true
            }
            if scroll { point(0.5, 0.7).press(forDuration: 0.05, thenDragTo: point(0.5, 0.35)) }
            pause(0.5)
        }
        note("Not found: \(text)")
        return false
    }

    /// Taps the places of the keyboard's keys: XCTest's own typing doesn't find the focus in a Compose text field, and its own tap on a key fails there too.
    private func type(_ text: String) {
        let tip = app.keyboards.buttons["Continue"] // a new simulator first explains swipe typing
        if tip.exists { tip.tap(); pause(1) }
        for letter in text {
            let key = app.keyboards.keys.matching(NSPredicate(format: "label ==[c] %@", letter == " " ? "space" : String(letter))).firstMatch
            if key.exists { press(Node(label: key.label, frame: key.frame, type: .key)) } else { note("No key for: \(letter)"); return }
        }
    }

    /// The windows for a new achievement or item lie over everything else.
    private func closeRewards() {
        for _ in 0..<5 {
            let now = nodes()
            guard now.contains(where: { $0.label.hasPrefix("Achievement unlocked!") || $0.label.hasPrefix("New item unlocked") }), let n = exact("Continue", in: now) else { return }
            shot("reward"); press(n); pause(1)
        }
    }

    private func press(_ n: Node) { app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: n.frame.midX, dy: n.frame.midY)).tap() }
    private func point(_ x: CGFloat, _ y: CGFloat) -> XCUICoordinate { app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y)) }
    private func back() { tap("Back"); pause(1) }
    private func swipeBack() {
        point(0.01, 0.5).press(forDuration: 0.05, thenDragTo: point(0.6, 0.5)); pause(1)
        if exact("Practice", in: nodes()) == nil { note("Swiping from the edge did not go back"); back() } // the tabs are only on the main screens
    }
    private func pause(_ s: TimeInterval) { Thread.sleep(forTimeInterval: s) }

    private func alive() -> Bool {
        if app.state == .runningForeground { return true }
        note("The app closed by itself"); app.launch()
        _ = wait("Learn", 60)
        return false
    }

    // MARK: what is written down

    private func shot(_ name: String) {
        pictures += 1
        let file = String(format: "%02d-%@", pictures, name)
        try? app.screenshot().image.jpegData(compressionQuality: 0.7)?.write(to: folder.appendingPathComponent(file + ".jpg"))
        let list = nodes().map { "\($0.type.rawValue) \($0.frame.integral) \($0.label)" }.joined(separator: "\n")
        try? list.write(to: folder.appendingPathComponent(file + ".txt"), atomically: true, encoding: .utf8)
        log("picture \(file)")
    }

    private func note(_ problem: String) { problems.append(problem); log("PROBLEM: " + problem); shot("problem") }

    private var lines = ""
    private func log(_ line: String) {
        lines += "\(seconds(since: began)) s  \(line)\n"
        try? lines.write(to: folder.appendingPathComponent("walk.txt"), atomically: true, encoding: .utf8)
    }
    private func seconds(since: Date) -> String { String(format: "%.1f", Date().timeIntervalSince(since)) }

    private func finish() {
        log("Finished, problems: \(problems.count)")
        XCTAssertTrue(problems.isEmpty, problems.joined(separator: "\n"))
    }

    /// Letters and spaces only, without a list number in front.
    private func plain(_ s: String) -> String {
        s.lowercased().replacingOccurrences(of: "’", with: "'").replacingOccurrences(of: "[^\\p{L}\\p{N}' ]+", with: " ", options: .regularExpression)
            .replacingOccurrences(of: "^ *[0-9] +", with: "", options: .regularExpression)
            .split(separator: " ").joined(separator: " ")
    }

    private func readLessons() throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "fr-en-s01", withExtension: "json"))
        let pack = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any])
        func pair(_ a: String, _ b: String) { meaning[plain(a), default: []].insert(plain(b)); meaning[plain(b), default: []].insert(plain(a)) }
        for case let v as [String: Any] in (pack["vocab"] as? [String: Any] ?? [:]).values {
            for g in v["gloss"] as? [String] ?? [] { if let t = v["text"] as? String { pair(t, g) } }
        }
        for case let s as [String: Any] in (pack["sentences"] as? [String: Any] ?? [:]).values {
            if let t = s["text"] as? String, let tr = s["tr"] as? String { pair(t, tr) }
        }
        XCTAssertGreaterThan(meaning.count, 100)
    }
}
