import CoreMedia
import CoreVideo
import Foundation
import ImageIO
import ReplayKit
import Vision

final class SampleHandler: RPBroadcastSampleHandler {
    private let recognitionQueue = DispatchQueue(label: "com.roundstage.broadcast.ocr")
    private let stateLock = NSLock()
    private let minimumFrameInterval: TimeInterval = 1.25

    private var lastRecognitionStartedAt = Date.distantPast
    private var isRecognizing = false
    private var lastFingerprint = ""
    private var currentAppBundleID = ""

    override func broadcastStarted(withSetupInfo setupInfo: [String: NSObject]?) {
        BroadcastOcrContextStore.startSession()
    }

    override func broadcastAnnotated(withApplicationInfo applicationInfo: [AnyHashable: Any]) {
        guard let bundleID = applicationInfo[RPApplicationInfoBundleIdentifierKey] as? String else { return }
        currentAppBundleID = bundleID
        BroadcastOcrContextStore.updateSourceApp(bundleID)
    }

    override func broadcastFinished() {
        BroadcastOcrContextStore.finishSession()
    }

    override func processSampleBuffer(
        _ sampleBuffer: CMSampleBuffer,
        with sampleBufferType: RPSampleBufferType
    ) {
        guard sampleBufferType == .video,
              let imageBuffer = CMSampleBufferGetImageBuffer(sampleBuffer),
              shouldRecognizeNextFrame()
        else {
            return
        }

        let pixelBuffer = imageBuffer
        let orientation = sampleOrientation(from: sampleBuffer)
        recognitionQueue.async { [weak self, pixelBuffer, orientation] in
            guard let self else { return }

            defer {
                self.finishFrameRecognition()
            }

            self.recognizeText(in: pixelBuffer, orientation: orientation)
        }
    }

    private func shouldRecognizeNextFrame() -> Bool {
        stateLock.lock()
        defer { stateLock.unlock() }

        let now = Date()
        guard !isRecognizing, now.timeIntervalSince(lastRecognitionStartedAt) >= minimumFrameInterval else {
            return false
        }

        isRecognizing = true
        lastRecognitionStartedAt = now
        return true
    }

    private func finishFrameRecognition() {
        stateLock.lock()
        isRecognizing = false
        stateLock.unlock()
    }

    private func recognizeText(in imageBuffer: CVPixelBuffer, orientation: CGImagePropertyOrientation) {
        let request = VNRecognizeTextRequest { [weak self] request, _ in
            self?.handleRecognitionResult(request)
        }
        request.recognitionLevel = .accurate
        request.recognitionLanguages = ["zh-Hans", "en-US"]
        request.usesLanguageCorrection = true
        request.minimumTextHeight = 0.012

        let handler = VNImageRequestHandler(cvPixelBuffer: imageBuffer, orientation: orientation, options: [:])
        try? handler.perform([request])
    }

    private func sampleOrientation(from sampleBuffer: CMSampleBuffer) -> CGImagePropertyOrientation {
        guard let rawOrientation = CMGetAttachment(
            sampleBuffer,
            key: RPVideoSampleOrientationKey as CFString,
            attachmentModeOut: nil
        ) as? NSNumber else {
            return .up
        }

        return CGImagePropertyOrientation(rawValue: rawOrientation.uint32Value) ?? .up
    }

    private func handleRecognitionResult(_ request: VNRequest) {
        guard let observations = request.results as? [VNRecognizedTextObservation] else { return }

        let lines = observations
            .sorted { first, second in
                let yDelta = abs(first.boundingBox.midY - second.boundingBox.midY)
                if yDelta > 0.02 {
                    return first.boundingBox.midY > second.boundingBox.midY
                }
                return first.boundingBox.minX < second.boundingBox.minX
            }
            .compactMap { $0.topCandidates(1).first?.string }
            .map(cleanLine)
            .filter { !$0.isEmpty }

        let text = lines.joined(separator: "\n")
        let fingerprint = text.replacingOccurrences(of: "\\s+", with: "", options: .regularExpression)
        guard fingerprint.count >= 8, fingerprint != lastFingerprint else { return }

        lastFingerprint = fingerprint
        BroadcastOcrContextStore.mergeRecognizedText(text, sourceApp: currentAppBundleID)
    }

    private func cleanLine(_ line: String) -> String {
        line
            .replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
