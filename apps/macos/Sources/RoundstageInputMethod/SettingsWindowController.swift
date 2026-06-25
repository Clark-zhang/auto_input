import Cocoa

final class SettingsWindowController: NSWindowController {
    static let shared = SettingsWindowController()

    private let endpointField = NSTextField()
    private let apiKeyField = NSSecureTextField()
    private let modelField = NSTextField()
    private let personaPopup = NSPopUpButton()
    private let personaTitleField = NSTextField()
    private let personaPromptView = NSTextView()
    private let manualContextView = NSTextView()
    private let statusLabel = NSTextField(labelWithString: "")
    private let diagnosticLabel = NSTextField(labelWithString: "")

    private var selectedPersona: Persona {
        let index = personaPopup.indexOfSelectedItem
        guard Persona.allCases.indices.contains(index) else { return .work }
        return Persona.allCases[index]
    }

    private init() {
        let window = NSWindow(
            contentRect: NSRect(x: 0, y: 0, width: 760, height: 720),
            styleMask: [.titled, .closable, .miniaturizable, .resizable],
            backing: .buffered,
            defer: false
        )
        window.title = "Roundstage Mac 输入法设置"
        window.minSize = NSSize(width: 620, height: 560)
        super.init(window: window)
        buildInterface(in: window)
        loadValues()
    }

    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    func show() {
        loadValues()
        window?.center()
        window?.makeKeyAndOrderFront(nil)
        NSApp.activate(ignoringOtherApps: true)
    }

    func showStatus(_ text: String) {
        statusLabel.stringValue = text
        diagnosticLabel.stringValue = formatDiagnostic(RoundstageStore.loadGenerationDiagnostic())
    }

    private func buildInterface(in window: NSWindow) {
        let root = NSStackView()
        root.orientation = .vertical
        root.alignment = .leading
        root.distribution = .fill
        root.spacing = 14
        root.edgeInsets = NSEdgeInsets(top: 20, left: 22, bottom: 20, right: 22)
        root.translatesAutoresizingMaskIntoConstraints = false
        window.contentView?.addSubview(root)

        NSLayoutConstraint.activate([
            root.leadingAnchor.constraint(equalTo: window.contentView!.leadingAnchor),
            root.trailingAnchor.constraint(equalTo: window.contentView!.trailingAnchor),
            root.topAnchor.constraint(equalTo: window.contentView!.topAnchor),
            root.bottomAnchor.constraint(equalTo: window.contentView!.bottomAnchor)
        ])

        func addFullWidthRow(_ view: NSView) {
            root.addArrangedSubview(view)
            view.translatesAutoresizingMaskIntoConstraints = false
            view.widthAnchor.constraint(equalTo: root.widthAnchor, constant: -44).isActive = true
        }

        let title = NSTextField(labelWithString: "Roundstage Mac 输入法")
        title.font = .boldSystemFont(ofSize: 20)
        title.alignment = .center
        addFullWidthRow(title)

        let help = NSTextField(labelWithString: "切到 Roundstage 输入法后，按 ⌘⌥G 生成回复，按 ⌘⌥P 润色光标前的草稿。API Key 可通过 LocalSecrets.xcconfig 在打包时注入。")
        help.textColor = .secondaryLabelColor
        help.alignment = .center
        help.lineBreakMode = .byWordWrapping
        help.maximumNumberOfLines = 2
        addFullWidthRow(help)

        addFullWidthRow(labeledField("接口地址", endpointField))
        addFullWidthRow(labeledField("API Key", apiKeyField, placeholder: "可留空，默认使用 LocalSecrets.xcconfig 打包值"))
        addFullWidthRow(labeledField("模型", modelField))

        personaPopup.removeAllItems()
        personaPopup.addItems(withTitles: Persona.allCases.map { $0.defaultTitle })
        personaPopup.target = self
        personaPopup.action = #selector(personaChanged)
        addFullWidthRow(labeledControl("场景", personaPopup))

        addFullWidthRow(labeledField("场景名称", personaTitleField))
        addFullWidthRow(labeledTextView("场景提示词", personaPromptView, height: 110))
        addFullWidthRow(labeledTextView("手动上下文", manualContextView, height: 125))

        diagnosticLabel.textColor = .secondaryLabelColor
        diagnosticLabel.lineBreakMode = .byWordWrapping
        diagnosticLabel.maximumNumberOfLines = 2
        addFullWidthRow(labeledControl("最近一次", diagnosticLabel))

        let buttons = NSStackView()
        buttons.orientation = .horizontal
        buttons.spacing = 10
        buttons.alignment = .centerY
        buttons.distribution = .fill

        let saveButton = NSButton(title: "保存设置", target: self, action: #selector(saveTapped))
        saveButton.bezelStyle = .rounded
        saveButton.keyEquivalent = "\r"
        buttons.addArrangedSubview(saveButton)

        let testButton = NSButton(title: "本地兜底预览", target: self, action: #selector(localPreviewTapped))
        testButton.bezelStyle = .rounded
        buttons.addArrangedSubview(testButton)

        let resetButton = NSButton(title: "恢复默认提示词", target: self, action: #selector(resetPersonaTapped))
        resetButton.bezelStyle = .rounded
        buttons.addArrangedSubview(resetButton)

        let ocrButton = NSButton(title: "测试屏幕 OCR", target: self, action: #selector(testScreenOcrTapped))
        ocrButton.bezelStyle = .rounded
        buttons.addArrangedSubview(ocrButton)

        let permissionButton = NSButton(title: "屏幕录制权限", target: self, action: #selector(openScreenCapturePrivacy))
        permissionButton.bezelStyle = .rounded
        buttons.addArrangedSubview(permissionButton)

        statusLabel.textColor = .secondaryLabelColor
        statusLabel.lineBreakMode = .byTruncatingTail
        statusLabel.setContentHuggingPriority(.defaultLow, for: .horizontal)
        buttons.addArrangedSubview(statusLabel)
        addFullWidthRow(buttons)
    }

    private func labeledField(_ title: String, _ field: NSTextField, placeholder: String? = nil) -> NSView {
        field.placeholderString = placeholder ?? title
        field.font = .systemFont(ofSize: 13)
        return labeledControl(title, field)
    }

    private func labeledControl(_ title: String, _ control: NSView) -> NSView {
        let label = NSTextField(labelWithString: title)
        label.font = .systemFont(ofSize: 12, weight: .medium)
        label.textColor = .secondaryLabelColor
        label.widthAnchor.constraint(equalToConstant: 86).isActive = true

        let row = NSStackView(views: [label, control])
        row.orientation = .horizontal
        row.spacing = 10
        row.alignment = .centerY
        row.distribution = .fill
        row.translatesAutoresizingMaskIntoConstraints = false
        control.translatesAutoresizingMaskIntoConstraints = false
        control.setContentHuggingPriority(.defaultLow, for: .horizontal)
        control.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        control.heightAnchor.constraint(greaterThanOrEqualToConstant: 28).isActive = true
        return row
    }

    private func labeledTextView(_ title: String, _ textView: NSTextView, height: CGFloat) -> NSView {
        let label = NSTextField(labelWithString: title)
        label.font = .systemFont(ofSize: 12, weight: .medium)
        label.textColor = .secondaryLabelColor
        label.widthAnchor.constraint(equalToConstant: 86).isActive = true

        let scroll = NSScrollView()
        scroll.hasVerticalScroller = true
        scroll.borderType = .bezelBorder
        scroll.documentView = textView
        scroll.heightAnchor.constraint(equalToConstant: height).isActive = true
        scroll.setContentHuggingPriority(.defaultLow, for: .horizontal)
        scroll.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        textView.font = .systemFont(ofSize: 13)
        textView.isRichText = false
        textView.allowsUndo = true
        textView.minSize = NSSize(width: 300, height: height)
        textView.maxSize = NSSize(width: CGFloat.greatestFiniteMagnitude, height: CGFloat.greatestFiniteMagnitude)
        textView.isHorizontallyResizable = false
        textView.isVerticallyResizable = true
        textView.autoresizingMask = [.width]
        textView.textContainer?.widthTracksTextView = true

        let row = NSStackView(views: [label, scroll])
        row.orientation = .horizontal
        row.spacing = 10
        row.alignment = .top
        row.distribution = .fill
        row.translatesAutoresizingMaskIntoConstraints = false
        return row
    }

    private func loadValues() {
        let settings = RoundstageStore.loadModelSettings()
        endpointField.stringValue = settings.endpoint
        apiKeyField.stringValue = settings.apiKey
        modelField.stringValue = settings.model

        let persona = RoundstageStore.loadSelectedPersona()
        let index = Persona.allCases.firstIndex(of: persona) ?? 0
        personaPopup.selectItem(at: index)
        loadPersonaValues(persona)

        manualContextView.string = RoundstageStore.loadManualContext().text
        if settings.isConfigured {
            statusLabel.stringValue = RoundstageStore.hasBundledDefaultApiKey ? "模型已配置，API Key 来自 secret 或本地设置" : "模型已配置"
        } else {
            statusLabel.stringValue = "未配置 API Key 时会使用本地兜底"
        }
        diagnosticLabel.stringValue = formatDiagnostic(RoundstageStore.loadGenerationDiagnostic())
    }

    private func loadPersonaValues(_ persona: Persona) {
        let settings = RoundstageStore.loadPersonaSettings(persona)
        personaTitleField.stringValue = settings.title
        personaPromptView.string = settings.prompt
    }

    private func formatDiagnostic(_ diagnostic: GenerationDiagnostic) -> String {
        let route: String
        if diagnostic.usedModel {
            route = "模型"
        } else if diagnostic.usedFallback {
            route = "本地兜底"
        } else {
            route = "未生成"
        }

        let timeText: String
        if let updatedAt = diagnostic.updatedAt {
            let formatter = DateFormatter()
            formatter.dateFormat = "HH:mm:ss"
            timeText = formatter.string(from: updatedAt)
        } else {
            timeText = "--:--:--"
        }

        return "\(timeText) · \(route) · OCR \(diagnostic.ocrCharacterCount) 字 · \(diagnostic.summary)"
    }

    @objc private func personaChanged() {
        RoundstageStore.saveSelectedPersona(selectedPersona)
        loadPersonaValues(selectedPersona)
    }

    @objc private func saveTapped() {
        RoundstageStore.saveModelSettings(ModelSettings(
            endpoint: endpointField.stringValue,
            apiKey: apiKeyField.stringValue,
            model: modelField.stringValue
        ))
        RoundstageStore.saveSelectedPersona(selectedPersona)
        RoundstageStore.savePersonaSettings(
            PersonaSettings(title: personaTitleField.stringValue, prompt: personaPromptView.string),
            for: selectedPersona
        )
        RoundstageStore.saveManualContext(manualContextView.string)
        statusLabel.stringValue = "已保存"
    }

    @objc private func localPreviewTapped() {
        let preview = ReplyDraftGenerator.polishLocally(
            persona: selectedPersona,
            draft: "",
            context: manualContextView.string
        )
        statusLabel.stringValue = preview.isEmpty ? "手动上下文为空，暂无预览" : preview
    }

    @objc private func resetPersonaTapped() {
        RoundstageStore.resetPersonaSettings(selectedPersona)
        loadPersonaValues(selectedPersona)
        statusLabel.stringValue = "已恢复当前场景默认提示词"
    }

    @objc private func testScreenOcrTapped() {
        statusLabel.stringValue = "正在读取屏幕 OCR..."
        Task {
            do {
                let text = try await ScreenOcrService.captureCurrentScreenText()
                await MainActor.run {
                    self.statusLabel.stringValue = "屏幕 OCR 成功，识别到 \(text.count) 个字符"
                    self.diagnosticLabel.stringValue = self.formatDiagnostic(RoundstageStore.loadGenerationDiagnostic())
                }
            } catch {
                await MainActor.run {
                    self.statusLabel.stringValue = error.localizedDescription
                }
            }
        }
    }

    @objc private func openScreenCapturePrivacy() {
        guard let url = URL(string: "x-apple.systempreferences:com.apple.preference.security?Privacy_ScreenCapture") else {
            return
        }
        NSWorkspace.shared.open(url)
    }
}
