import Cocoa
import CoreGraphics
import ScreenCaptureKit
import Vision

struct ScreenOcrSnapshot: Equatable {
    var text: String
    var updatedAt: Date?
}

enum ScreenOcrService {
    enum OcrError: LocalizedError {
        case permissionRequired
        case noDisplay
        case emptyCapture
        case noText

        var errorDescription: String? {
            switch self {
            case .permissionRequired:
                return "需要在系统设置里允许 Roundstage 录制屏幕，然后重启输入法。"
            case .noDisplay:
                return "没有找到可读取的显示器。"
            case .emptyCapture:
                return "屏幕截图失败。"
            case .noText:
                return "屏幕 OCR 没有识别到可用文字。"
            }
        }
    }

    static func requestPermissionIfNeeded() -> Bool {
        if CGPreflightScreenCaptureAccess() {
            return true
        }
        return CGRequestScreenCaptureAccess()
    }

    static func captureCurrentScreenText() async throws -> String {
        guard requestPermissionIfNeeded() else {
            throw OcrError.permissionRequired
        }

        let image = try await captureMainDisplayImage()
        let text = try recognizeText(in: image)
        let cleanText = normalize(text)
        guard !cleanText.isEmpty else { throw OcrError.noText }
        RoundstageStore.saveScreenOcr(text: cleanText)
        return cleanText
    }

    private static func captureMainDisplayImage() async throws -> CGImage {
        do {
            let content = try await SCShareableContent.current
            guard let display = content.displays.first else { throw OcrError.noDisplay }
            let filter = SCContentFilter(display: display, excludingWindows: [])
            let configuration = SCStreamConfiguration()
            configuration.width = display.width
            configuration.height = display.height
            configuration.showsCursor = false
            return try await SCScreenshotManager.captureImage(
                contentFilter: filter,
                configuration: configuration
            )
        } catch {
            throw error
        }
    }

    private static func recognizeText(in image: CGImage) throws -> String {
        let request = VNRecognizeTextRequest()
        request.recognitionLevel = .accurate
        request.usesLanguageCorrection = true
        request.automaticallyDetectsLanguage = true
        request.recognitionLanguages = ["zh-Hans", "zh-Hant", "en-US"]

        let handler = VNImageRequestHandler(cgImage: image, options: [:])
        try handler.perform([request])

        let lines = (request.results ?? [])
            .compactMap { $0.topCandidates(1).first?.string }
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }

        return lines.joined(separator: "\n")
    }

    private static func normalize(_ value: String) -> String {
        let lines = value
            .components(separatedBy: .newlines)
            .map { $0.replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression) }
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }

        var seen = Set<String>()
        let deduplicated = lines.filter { line in
            if seen.contains(line) {
                return false
            }
            seen.insert(line)
            return true
        }

        let joined = deduplicated.joined(separator: "\n")
        guard joined.count > 3_000 else { return joined }
        return "\(joined.prefix(3_000))..."
    }
}
