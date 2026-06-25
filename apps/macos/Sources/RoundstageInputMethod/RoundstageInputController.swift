import Cocoa
import InputMethodKit

private enum TriggerCommand {
    case generate
    case polish
}

@objc(RoundstageInputController)
final class RoundstageInputController: IMKInputController {
    private var recentText = ""
    private var isGenerating = false

    @objc(inputText:client:)
    override func inputText(_ string: String!, client sender: Any!) -> Bool {
        let string = string ?? ""
        guard let sender else { return false }
        guard !string.isEmpty else { return false }
        if isGenerating {
            NSSound.beep()
            return true
        }
        insert(string, client: sender)
        rememberInsertedText(string)
        return true
    }

    @objc(handleEvent:client:)
    override func handle(_ event: NSEvent!, client sender: Any!) -> Bool {
        guard let event, let sender, event.type == .keyDown else { return false }
        if isGenerating {
            NSSound.beep()
            return true
        }

        if let command = shortcutCommand(for: event) {
            run(command: command, client: sender)
            return true
        }

        let flags = event.modifierFlags.intersection(.deviceIndependentFlagsMask)
        if flags.contains(.command) || flags.contains(.control) {
            return false
        }

        guard let text = event.characters, isPlainTextInput(text) else {
            return false
        }

        insert(text, client: sender)
        rememberInsertedText(text)
        return true
    }

    @objc(didCommandBySelector:client:)
    override func didCommand(by selector: Selector!, client sender: Any!) -> Bool {
        guard let selector else { return false }
        if selector == #selector(NSResponder.deleteBackward(_:)) {
            if !recentText.isEmpty {
                recentText.removeLast()
            }
            return false
        }
        return false
    }

    override func commitComposition(_ sender: Any!) {
    }

    override func menu() -> NSMenu! {
        let menu = NSMenu(title: "Roundstage")
        let generateItem = NSMenuItem(title: "生成回复", action: #selector(generateFromMenu(_:)), keyEquivalent: "g")
        generateItem.keyEquivalentModifierMask = [.command, .option]
        menu.addItem(generateItem)

        let polishItem = NSMenuItem(title: "润色草稿", action: #selector(polishFromMenu(_:)), keyEquivalent: "p")
        polishItem.keyEquivalentModifierMask = [.command, .option]
        menu.addItem(polishItem)

        menu.addItem(.separator())
        menu.addItem(withTitle: "打开 Roundstage 设置...", action: #selector(openSettings(_:)), keyEquivalent: "")
        menu.addItem(.separator())
        menu.addItem(withTitle: "快捷键：⌘⌥G 生成，⌘⌥P 润色", action: nil, keyEquivalent: "")
        return menu
    }

    @objc private func openSettings(_ sender: Any?) {
        Task { @MainActor in
            SettingsWindowController.shared.show()
        }
    }

    @objc private func generateFromMenu(_ sender: Any?) {
        runFromMenu(.generate, sender: sender)
    }

    @objc private func polishFromMenu(_ sender: Any?) {
        runFromMenu(.polish, sender: sender)
    }

    private func runFromMenu(_ command: TriggerCommand, sender: Any?) {
        if let dictionary = sender as? [AnyHashable: Any],
           let client = dictionary[kIMKCommandClientName as String] {
            run(command: command, client: client)
            return
        }

        if let client = client() {
            run(command: command, client: client)
        }
    }

    private func shortcutCommand(for event: NSEvent) -> TriggerCommand? {
        let flags = event.modifierFlags.intersection(.deviceIndependentFlagsMask)
        guard flags.contains(.command),
              flags.contains(.option),
              !flags.contains(.control),
              let key = event.charactersIgnoringModifiers?.lowercased()
        else {
            return nil
        }

        switch key {
        case "g":
            return .generate
        case "p":
            return .polish
        default:
            return nil
        }
    }

    private func isPlainTextInput(_ text: String) -> Bool {
        guard !text.isEmpty else { return false }
        return text.unicodeScalars.allSatisfy { scalar in
            if scalar.value == 9 || scalar.value == 10 || scalar.value == 13 {
                return true
            }
            if scalar.value < 32 {
                return false
            }
            return !(0xF700...0xF8FF).contains(scalar.value)
        }
    }

    private func run(command: TriggerCommand, client sender: Any) {
        let persona = RoundstageStore.loadSelectedPersona()
        let modelSettings = RoundstageStore.loadModelSettings()
        let manualContext = RoundstageStore.loadManualContext().text
        let contextBeforeCursor = contextBeforeCursor(from: sender, maxLength: 1_800)
        let draft = draftBeforeCursor(from: contextBeforeCursor)
        let replacementRange = command == .polish ? replacementRangeForDraft(draft, client: sender) : nil

        if command == .polish && draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            insert("请先输入要润色的内容。", client: sender)
            return
        }

        isGenerating = true
        Task { @MainActor in
            SettingsWindowController.shared.showStatus("正在读取屏幕 OCR...")
        }

        Task {
            let screenOcrText: String
            let ocrStatus: String?
            do {
                screenOcrText = try await ScreenOcrService.captureCurrentScreenText()
                ocrStatus = nil
            } catch {
                screenOcrText = ""
                ocrStatus = error.localizedDescription
            }

            let context = """
            手动上下文（只有明确属于当前会话时使用）：
            \(manualContext)

            当前屏幕 OCR 上下文（优先使用当前打开会话；忽略其他联系人或页面）：
            \(screenOcrText)

            当前输入框光标前：
            \(contextBeforeCursor)
            """

            let result: String
            let status: String
            let usedModel: Bool
            let usedFallback: Bool
            if modelSettings.isConfigured {
                do {
                    result = try await LargeModelClient.polish(
                        settings: modelSettings,
                        persona: persona,
                        draft: command == .polish ? draft : "",
                        screenContext: context,
                        refineOnly: command == .polish
                    )
                    status = ocrStatus.map { "模型返回成功。屏幕 OCR 未使用：\($0)" } ?? "屏幕 OCR 已读取，模型返回成功"
                    usedModel = true
                    usedFallback = false
                } catch {
                    result = ReplyDraftGenerator.polishLocally(
                        persona: persona,
                        draft: command == .polish ? draft : "",
                        context: context
                    )
                    let prefix = ocrStatus.map { "屏幕 OCR 未使用：\($0) " } ?? ""
                    status = result.isEmpty ? "\(prefix)\(error.localizedDescription)" : "\(prefix)\(error.localizedDescription) 已使用本地兜底"
                    usedModel = false
                    usedFallback = true
                }
            } else {
                result = ReplyDraftGenerator.polishLocally(
                    persona: persona,
                    draft: command == .polish ? draft : "",
                    context: context
                )
                let prefix = ocrStatus.map { "屏幕 OCR 未使用：\($0) " } ?? "屏幕 OCR 已读取。"
                status = "\(prefix)未配置模型，已使用本地兜底"
                usedModel = false
                usedFallback = true
            }

            await MainActor.run {
                self.isGenerating = false
                RoundstageStore.saveGenerationDiagnostic(
                    summary: status,
                    ocrCharacterCount: screenOcrText.count,
                    usedModel: usedModel,
                    usedFallback: usedFallback
                )
                SettingsWindowController.shared.showStatus(status)
                let cleanResult = result.trimmingCharacters(in: .whitespacesAndNewlines)
                guard !cleanResult.isEmpty else {
                    NSSound.beep()
                    return
                }
                self.insert(cleanResult, client: sender, replacementRange: replacementRange)
                self.recentText = cleanResult
            }
        }
    }

    private func insert(_ text: String, client sender: Any, replacementRange: NSRange? = nil) {
        guard let textClient = sender as? IMKTextInput else { return }
        let range = replacementRange ?? NSRange(location: NSNotFound, length: 0)
        textClient.insertText(text, replacementRange: range)
    }

    private func contextBeforeCursor(from sender: Any, maxLength: Int) -> String {
        guard let textClient = sender as? IMKTextInput else { return recentText }
        let selectedRange = textClient.selectedRange()
        guard selectedRange.location != NSNotFound, selectedRange.location > 0 else {
            return recentText
        }

        let length = min(maxLength, selectedRange.location)
        let range = NSRange(location: selectedRange.location - length, length: length)
        return textClient.attributedSubstring(from: range)?.string ?? recentText
    }

    private func draftBeforeCursor(from context: String) -> String {
        let source = context.isEmpty ? recentText : context
        let separators = CharacterSet.newlines.union(CharacterSet(charactersIn: "。！？!?"))
        let pieces = source.components(separatedBy: separators)
        let draft = pieces.last ?? source
        let clean = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        if clean.isEmpty {
            return String(source.suffix(500)).trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return String(clean.suffix(500))
    }

    private func replacementRangeForDraft(_ draft: String, client sender: Any) -> NSRange? {
        guard let textClient = sender as? IMKTextInput else { return nil }
        let selectedRange = textClient.selectedRange()
        guard selectedRange.location != NSNotFound else { return nil }
        let length = (draft as NSString).length
        guard length > 0, selectedRange.location >= length else { return nil }
        return NSRange(location: selectedRange.location - length, length: length)
    }

    private func rememberInsertedText(_ text: String) {
        recentText.append(text)
        if recentText.count > 2_000 {
            recentText = String(recentText.suffix(2_000))
        }
    }
}
