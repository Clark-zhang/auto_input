import Foundation

enum BroadcastOcrConstants {
    static let extensionBundleIdentifier = "com.roundstage.ios.broadcast"
}

struct BroadcastOcrContext: Equatable {
    var text: String
    var updatedAt: Date?
    var isActive: Bool
    var sourceApp: String
    var recognizedPageCount: Int
}

enum BroadcastOcrContextStore {
    private enum Keys {
        static let text = "roundstage.broadcastOcr.text"
        static let updatedAt = "roundstage.broadcastOcr.updatedAt"
        static let isActive = "roundstage.broadcastOcr.isActive"
        static let sourceApp = "roundstage.broadcastOcr.sourceApp"
        static let recognizedPageCount = "roundstage.broadcastOcr.recognizedPageCount"
    }

    private static let maxStoredCharacters = 6_000

    static func load() -> BroadcastOcrContext {
        let defaults = RoundstageSharedStore.defaults
        let timestamp = defaults.double(forKey: Keys.updatedAt)
        return BroadcastOcrContext(
            text: defaults.string(forKey: Keys.text) ?? "",
            updatedAt: timestamp > 0 ? Date(timeIntervalSince1970: timestamp) : nil,
            isActive: defaults.bool(forKey: Keys.isActive),
            sourceApp: defaults.string(forKey: Keys.sourceApp) ?? "",
            recognizedPageCount: defaults.integer(forKey: Keys.recognizedPageCount)
        )
    }

    static func startSession(sourceApp: String = "") {
        let defaults = RoundstageSharedStore.defaults
        defaults.set("", forKey: Keys.text)
        defaults.set(Date().timeIntervalSince1970, forKey: Keys.updatedAt)
        defaults.set(true, forKey: Keys.isActive)
        defaults.set(sourceApp, forKey: Keys.sourceApp)
        defaults.set(0, forKey: Keys.recognizedPageCount)
        defaults.synchronize()
    }

    static func updateSourceApp(_ sourceApp: String) {
        guard !sourceApp.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        let defaults = RoundstageSharedStore.defaults
        defaults.set(sourceApp, forKey: Keys.sourceApp)
        defaults.synchronize()
    }

    static func mergeRecognizedText(_ text: String, sourceApp: String = "") {
        let cleanText = cleanLines(text)
        guard !cleanText.isEmpty else { return }

        let defaults = RoundstageSharedStore.defaults
        var lines = orderedUniqueLines(from: defaults.string(forKey: Keys.text) ?? "")
        var didAddLine = false
        cleanText.split(separator: "\n", omittingEmptySubsequences: true).forEach { rawLine in
            let line = String(rawLine).trimmingCharacters(in: .whitespacesAndNewlines)
            guard !line.isEmpty, !lines.contains(line) else { return }
            lines.append(line)
            didAddLine = true
        }

        guard didAddLine else { return }

        let mergedText = limit(lines.joined(separator: "\n"), maxLength: maxStoredCharacters)
        defaults.set(mergedText, forKey: Keys.text)
        defaults.set(Date().timeIntervalSince1970, forKey: Keys.updatedAt)
        defaults.set(true, forKey: Keys.isActive)
        defaults.set(defaults.integer(forKey: Keys.recognizedPageCount) + 1, forKey: Keys.recognizedPageCount)
        if !sourceApp.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            defaults.set(sourceApp, forKey: Keys.sourceApp)
        }
        defaults.synchronize()
    }

    static func finishSession() {
        let defaults = RoundstageSharedStore.defaults
        defaults.set(false, forKey: Keys.isActive)
        defaults.set(Date().timeIntervalSince1970, forKey: Keys.updatedAt)
        defaults.synchronize()
    }

    static func clear() {
        let defaults = RoundstageSharedStore.defaults
        defaults.removeObject(forKey: Keys.text)
        defaults.removeObject(forKey: Keys.updatedAt)
        defaults.removeObject(forKey: Keys.isActive)
        defaults.removeObject(forKey: Keys.sourceApp)
        defaults.removeObject(forKey: Keys.recognizedPageCount)
        defaults.synchronize()
    }

    private static func cleanLines(_ rawText: String) -> String {
        rawText
            .split(whereSeparator: \.isNewline)
            .map { line in
                String(line)
                    .replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
                    .trimmingCharacters(in: .whitespacesAndNewlines)
            }
            .filter { !$0.isEmpty && $0.count >= 2 && !looksLikeRoundstageChrome($0) }
            .joined(separator: "\n")
    }

    private static func orderedUniqueLines(from text: String) -> [String] {
        var seen = Set<String>()
        var lines: [String] = []
        cleanLines(text).split(separator: "\n", omittingEmptySubsequences: true).forEach { rawLine in
            let line = String(rawLine)
            guard !seen.contains(line) else { return }
            seen.insert(line)
            lines.append(line)
        }
        return lines
    }

    private static func limit(_ value: String, maxLength: Int) -> String {
        guard value.count > maxLength else { return value }
        return String(value.suffix(maxLength))
    }

    private static func looksLikeRoundstageChrome(_ value: String) -> Bool {
        [
            "Roundstage",
            "Roundstage Keyboard",
            "生成",
            "润色",
            "键盘",
            "收起",
            "空格",
            "清空"
        ].contains(value)
    }
}
