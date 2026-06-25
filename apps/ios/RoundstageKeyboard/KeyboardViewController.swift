import UIKit

@MainActor
final class KeyboardViewController: UIInputViewController {
    private let ink = UIColor(red: 24 / 255, green: 32 / 255, blue: 27 / 255, alpha: 1)
    private let muted = UIColor(red: 122 / 255, green: 129 / 255, blue: 125 / 255, alpha: 1)
    private let green = UIColor(red: 45 / 255, green: 106 / 255, blue: 79 / 255, alpha: 1)
    private let coral = UIColor(red: 217 / 255, green: 108 / 255, blue: 74 / 255, alpha: 1)
    private let paper = UIColor(red: 251 / 255, green: 250 / 255, blue: 247 / 255, alpha: 1)
    private let line = UIColor(red: 220 / 255, green: 225 / 255, blue: 217 / 255, alpha: 1)

    private let personaBar = UIStackView()
    private let candidateView = UITextView()
    private let statusLabel = UILabel()
    private let generateButton = UIButton(type: .system)
    private let refineButton = UIButton(type: .system)
    private let voiceButton = UIButton(type: .system)
    private let keyboardButton = UIButton(type: .system)
    private let inlineKeyboard = UIStackView()
    private var candidateHeightConstraint: NSLayoutConstraint?
    private var personaButtons: [UIButton] = []
    private var selectedPersona: Persona = .work
    private var draftText = ""
    private var replacementBase = ""
    private var isGenerating = false
    private var isInlineKeyboardVisible = false

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = paper
        buildInterface()
        updatePersonaTitles()
        refreshFromHostInput()
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        updatePersonaTitles()
        refreshFromHostInput()
    }

    private func buildInterface() {
        let root = UIStackView()
        root.axis = .vertical
        root.spacing = 7
        root.translatesAutoresizingMaskIntoConstraints = false
        root.layoutMargins = UIEdgeInsets(top: 8, left: 10, bottom: 8, right: 10)
        root.isLayoutMarginsRelativeArrangement = true
        view.addSubview(root)

        NSLayoutConstraint.activate([
            root.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            root.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            root.topAnchor.constraint(equalTo: view.topAnchor),
            root.bottomAnchor.constraint(equalTo: view.bottomAnchor)
        ])

        personaBar.axis = .horizontal
        personaBar.spacing = 5
        personaBar.alignment = .fill
        personaBar.distribution = .fill
        let personaScrollView = UIScrollView()
        root.addArrangedSubview(personaScrollView)
        embedHorizontalScroll(stack: personaBar, in: personaScrollView, height: 38)
        buildPersonaButtons()

        let actionBar = UIStackView()
        actionBar.axis = .horizontal
        actionBar.spacing = 6
        actionBar.alignment = .fill
        actionBar.distribution = .fill
        let actionScrollView = UIScrollView()
        root.addArrangedSubview(actionScrollView)
        embedHorizontalScroll(stack: actionBar, in: actionScrollView, height: 36)

        configureButton(generateButton, title: "生成", color: coral)
        generateButton.addTarget(self, action: #selector(generateTapped), for: .touchUpInside)
        actionBar.addArrangedSubview(generateButton)
        generateButton.widthAnchor.constraint(equalToConstant: 46).isActive = true

        configureButton(refineButton, title: "润色", color: green)
        refineButton.addTarget(self, action: #selector(refineTapped), for: .touchUpInside)
        actionBar.addArrangedSubview(refineButton)
        refineButton.widthAnchor.constraint(equalToConstant: 46).isActive = true

        configureButton(voiceButton, title: "语音", color: green)
        voiceButton.addTarget(self, action: #selector(voiceTapped), for: .touchUpInside)
        actionBar.addArrangedSubview(voiceButton)
        voiceButton.widthAnchor.constraint(equalToConstant: 46).isActive = true

        configureButton(keyboardButton, title: "键盘", color: green)
        keyboardButton.addTarget(self, action: #selector(keyboardTapped), for: .touchUpInside)
        actionBar.addArrangedSubview(keyboardButton)
        keyboardButton.widthAnchor.constraint(equalToConstant: 46).isActive = true

        candidateView.backgroundColor = .white
        candidateView.textColor = ink
        candidateView.font = .systemFont(ofSize: 16)
        candidateView.isEditable = false
        candidateView.isScrollEnabled = true
        candidateView.textContainerInset = UIEdgeInsets(top: 8, left: 8, bottom: 8, right: 8)
        candidateView.layer.cornerRadius = 8
        candidateView.layer.borderColor = line.cgColor
        candidateView.layer.borderWidth = 1
        root.addArrangedSubview(candidateView)
        candidateHeightConstraint = candidateView.heightAnchor.constraint(equalToConstant: 156)
        candidateHeightConstraint?.isActive = true

        inlineKeyboard.axis = .vertical
        inlineKeyboard.spacing = 4
        inlineKeyboard.isHidden = true
        root.addArrangedSubview(inlineKeyboard)
        buildKeyRows(in: inlineKeyboard)

        statusLabel.font = .systemFont(ofSize: 12)
        statusLabel.textColor = muted
        statusLabel.numberOfLines = 2
        root.addArrangedSubview(statusLabel)

        refreshState(status: "iOS 只能读取当前输入框和已保存上下文。")
    }

    private func buildPersonaButtons() {
        personaButtons = Persona.allCases.map { persona in
            let button = UIButton(type: .system)
            button.tag = Persona.allCases.firstIndex(of: persona) ?? 0
            button.addTarget(self, action: #selector(personaTapped(_:)), for: .touchUpInside)
            button.heightAnchor.constraint(equalToConstant: 36).isActive = true
            button.setContentHuggingPriority(.required, for: .horizontal)
            button.setContentCompressionResistancePriority(.required, for: .horizontal)
            personaBar.addArrangedSubview(button)
            return button
        }
    }

    private func buildKeyRows(in root: UIStackView) {
        [
            ["q", "w", "e", "r", "t", "y", "u", "i", "o", "p"],
            ["a", "s", "d", "f", "g", "h", "j", "k", "l"],
            ["z", "x", "c", "v", "b", "n", "m", "⌫"],
            ["，", "。", "！", "？", "、", "↵"],
            ["清空", "空格", "收起"]
        ].forEach { labels in
            let row = UIStackView()
            row.axis = .horizontal
            row.spacing = 5
            row.distribution = .fillEqually
            root.addArrangedSubview(row)
            row.heightAnchor.constraint(equalToConstant: 38).isActive = true

            labels.forEach { label in
                let button = UIButton(type: .system)
                configureKey(button, title: label)
                button.addTarget(self, action: #selector(keyTapped(_:)), for: .touchUpInside)
                row.addArrangedSubview(button)
            }
        }
    }

    private func configureButton(_ button: UIButton, title: String, color: UIColor) {
        button.setTitle(title, for: .normal)
        button.setTitleColor(.white, for: .normal)
        button.titleLabel?.font = .boldSystemFont(ofSize: 14)
        button.backgroundColor = color
        button.layer.cornerRadius = 8
    }

    private func configureKey(_ button: UIButton, title: String) {
        button.setTitle(title, for: .normal)
        button.setTitleColor(ink, for: .normal)
        button.titleLabel?.font = .systemFont(ofSize: title.count > 1 ? 13 : 16)
        button.backgroundColor = .white
        button.layer.cornerRadius = 7
        button.layer.borderColor = line.cgColor
        button.layer.borderWidth = 1
    }

    private func refreshFromHostInput() {
        let contextBeforeCursor = textDocumentProxy.documentContextBeforeInput ?? ""
        let trimmed = contextBeforeCursor.trimmingCharacters(in: .whitespacesAndNewlines)
        if draftText.isEmpty && !trimmed.isEmpty {
            draftText = String(trimmed.suffix(500))
        }
        replacementBase = draftText
        refreshState(status: statusLabel.text ?? "")
    }

    private func refreshState(status: String) {
        candidateView.text = draftText.isEmpty ? "生成文本" : draftText
        candidateView.textColor = draftText.isEmpty ? muted : ink
        generateButton.isEnabled = !isGenerating
        refineButton.isEnabled = !isGenerating && !draftText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        voiceButton.isEnabled = !isGenerating
        keyboardButton.isEnabled = !isGenerating
        [generateButton, refineButton, voiceButton, keyboardButton].forEach { button in
            button.alpha = button.isEnabled ? 1 : 0.45
        }
        statusLabel.text = status
    }

    @objc private func personaTapped(_ sender: UIButton) {
        let index = sender.tag
        guard Persona.allCases.indices.contains(index) else { return }
        selectedPersona = Persona.allCases[index]
        updatePersonaTitles()
        refreshState(status: "场景：\(PersonaSettingsStore.load(selectedPersona).title)")
    }

    private func updatePersonaTitles() {
        for (index, persona) in Persona.allCases.enumerated() where personaButtons.indices.contains(index) {
            configurePersonaButton(personaButtons[index], persona: persona, selected: persona == selectedPersona)
        }
    }

    private func configurePersonaButton(_ button: UIButton, persona: Persona, selected: Bool) {
        var configuration = UIButton.Configuration.filled()
        configuration.title = PersonaSettingsStore.load(persona).title
        configuration.image = resizedPersonaImage(named: personaImageName(persona))
        configuration.imagePlacement = .leading
        configuration.imagePadding = 4
        configuration.contentInsets = NSDirectionalEdgeInsets(top: 4, leading: 5, bottom: 4, trailing: 6)
        configuration.baseForegroundColor = selected ? .white : ink
        configuration.baseBackgroundColor = selected ? green : .white
        configuration.background.cornerRadius = 8
        configuration.background.strokeColor = selected ? green : line
        configuration.background.strokeWidth = 1
        button.configuration = configuration
        button.titleLabel?.font = .boldSystemFont(ofSize: 12)
        button.titleLabel?.numberOfLines = 1
        button.titleLabel?.lineBreakMode = .byClipping
        button.imageView?.layer.cornerRadius = 11
        button.imageView?.clipsToBounds = true
    }

    private func embedHorizontalScroll(stack: UIStackView, in scrollView: UIScrollView, height: CGFloat) {
        scrollView.translatesAutoresizingMaskIntoConstraints = false
        scrollView.showsHorizontalScrollIndicator = false
        scrollView.alwaysBounceHorizontal = false
        scrollView.alwaysBounceVertical = false
        scrollView.addSubview(stack)

        stack.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            scrollView.heightAnchor.constraint(equalToConstant: height),
            stack.leadingAnchor.constraint(equalTo: scrollView.contentLayoutGuide.leadingAnchor),
            stack.trailingAnchor.constraint(equalTo: scrollView.contentLayoutGuide.trailingAnchor),
            stack.topAnchor.constraint(equalTo: scrollView.contentLayoutGuide.topAnchor),
            stack.bottomAnchor.constraint(equalTo: scrollView.contentLayoutGuide.bottomAnchor),
            stack.heightAnchor.constraint(equalTo: scrollView.frameLayoutGuide.heightAnchor)
        ])
    }

    private func personaImageName(_ persona: Persona) -> String {
        switch persona {
        case .work:
            return "persona_steady"
        case .partner:
            return "persona_smooth"
        }
    }

    private func resizedPersonaImage(named name: String) -> UIImage? {
        guard let image = UIImage(named: name) else { return nil }
        let size = CGSize(width: 22, height: 22)
        return UIGraphicsImageRenderer(size: size).image { _ in
            UIBezierPath(roundedRect: CGRect(origin: .zero, size: size), cornerRadius: 11).addClip()
            image.draw(in: CGRect(origin: .zero, size: size))
        }
    }

    @objc private func generateTapped() {
        runGeneration(refineOnly: false)
    }

    @objc private func refineTapped() {
        runGeneration(refineOnly: true)
    }

    @objc private func voiceTapped() {
        insertLatestVoiceReply()
    }

    @objc private func keyboardTapped() {
        setInlineKeyboardVisible(!isInlineKeyboardVisible)
    }

    @objc private func keyTapped(_ sender: UIButton) {
        guard let label = sender.title(for: .normal) else { return }
        switch label {
        case "⌫":
            if !draftText.isEmpty {
                draftText.removeLast()
            }
            textDocumentProxy.deleteBackward()
        case "↵":
            appendText("\n")
        case "空格":
            appendText(" ")
        case "清空":
            clearDraft()
        case "收起":
            setInlineKeyboardVisible(false)
        default:
            appendText(label)
        }
        replacementBase = draftText
        refreshState(status: "正在编辑当前输入框。")
    }

    private func appendText(_ text: String) {
        draftText.append(text)
        textDocumentProxy.insertText(text)
    }

    private func clearDraft() {
        let count = draftText.count
        for _ in 0..<count {
            textDocumentProxy.deleteBackward()
        }
        draftText = ""
        replacementBase = ""
    }

    private func insertLatestVoiceReply() {
        let voiceDraft = VoiceInstructionStore.load()
        let reply = voiceDraft.reply.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !reply.isEmpty else {
            openMainAppVoiceInput()
            return
        }

        draftText = reply
        replaceHostDraft(with: reply, replacing: replacementBase)
        replacementBase = reply

        let instruction = voiceDraft.instruction.trimmingCharacters(in: .whitespacesAndNewlines)
        if instruction.isEmpty {
            refreshState(status: "已插入语音生成回复。")
        } else {
            refreshState(status: "已插入语音生成回复：\(String(instruction.prefix(28)))")
        }
    }

    private func openMainAppVoiceInput() {
        refreshFromHostInput()
        let before = textDocumentProxy.documentContextBeforeInput ?? ""
        let after = textDocumentProxy.documentContextAfterInput ?? ""
        let sourceDraft = draftText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? String(before.suffix(500)).trimmingCharacters(in: .whitespacesAndNewlines)
            : draftText
        let sourceContext = """
        当前输入框光标前：
        \(before)

        当前输入框光标后：
        \(after)
        """

        VoiceInstructionStore.save(
            instruction: "",
            reply: "",
            status: "等待在主 App 录音生成",
            sourceDraft: sourceDraft,
            sourceContext: sourceContext
        )

        guard let url = URL(string: "roundstage://voice") else {
            refreshState(status: "请打开 Roundstage 主 App 进行语音生成。")
            return
        }

        extensionContext?.open(url) { [weak self] success in
            Task { @MainActor in
                self?.refreshState(status: success
                    ? "已打开 Roundstage 主 App，请录音生成后回到键盘插入。"
                    : "请打开 Roundstage 主 App 进行语音生成。")
            }
        }
    }

    private func setInlineKeyboardVisible(_ visible: Bool) {
        isInlineKeyboardVisible = visible
        inlineKeyboard.isHidden = !visible
        keyboardButton.setTitle(visible ? "收起" : "键盘", for: .normal)
        candidateHeightConstraint?.constant = visible ? 96 : 156
        view.setNeedsLayout()
    }

    private func runGeneration(refineOnly: Bool) {
        refreshFromHostInput()
        let hostDraft = draftText.trimmingCharacters(in: .whitespacesAndNewlines)
        if refineOnly && hostDraft.isEmpty {
            refreshState(status: "先输入内容再润色。")
            return
        }

        let savedContext = ManualContextStore.load().text
        let broadcastContext = BroadcastOcrContextStore.load().text
        if hostDraft.isEmpty
            && savedContext.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && broadcastContext.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            refreshState(status: "iOS 不能读取短信历史。请先输入草稿，或在主 App 保存可用上下文。")
            return
        }

        isGenerating = true
        replacementBase = draftText
        refreshState(status: refineOnly ? "正在润色..." : "正在生成...")

        let settings = ModelSettingsStore.load()
        let persona = selectedPersona
        let context = mergedContext(savedContext: savedContext, broadcastContext: broadcastContext)
        let draft = draftText

        Task {
            let result: String
            let nextStatus: String

            if hasFullAccess && settings.isConfigured {
                do {
                    result = try await LargeModelClient.polish(
                        settings: settings,
                        persona: persona,
                        draft: draft,
                        screenContext: context,
                        refineOnly: refineOnly
                    )
                    nextStatus = "模型返回成功，已写入当前输入框。"
                } catch {
                    result = ReplyDraftGenerator.polishLocally(persona: persona, draft: draft, context: context)
                    nextStatus = result.isEmpty
                        ? error.localizedDescription
                        : "\(error.localizedDescription) 已使用本地兜底。"
                }
            } else {
                result = ReplyDraftGenerator.polishLocally(persona: persona, draft: draft, context: context)
                nextStatus = hasFullAccess
                    ? "未配置模型，已使用本地兜底。"
                    : "键盘未开启完全访问，已使用本地兜底。"
            }

            await MainActor.run {
                isGenerating = false
                if result.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    refreshState(status: nextStatus)
                    return
                }
                draftText = result
                replaceHostDraft(with: result, replacing: replacementBase)
                replacementBase = result
                refreshState(status: nextStatus)
            }
        }
    }

    private func mergedContext(savedContext: String, broadcastContext: String) -> String {
        let before = textDocumentProxy.documentContextBeforeInput ?? ""
        let after = textDocumentProxy.documentContextAfterInput ?? ""
        return """
        已保存上下文（只有明确属于当前会话时使用）：
        \(savedContext)

        屏幕广播 OCR 上下文（优先使用当前打开会话；忽略其他联系人或页面）：
        \(broadcastContext)

        当前输入框光标附近：
        \(before)\(after)
        """
    }

    private func replaceHostDraft(with text: String, replacing base: String) {
        let count = base.count
        guard count > 0 else {
            textDocumentProxy.insertText(text)
            return
        }

        for _ in 0..<count {
            textDocumentProxy.deleteBackward()
        }
        textDocumentProxy.insertText(text)
    }
}
