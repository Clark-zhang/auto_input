import SwiftUI
import UIKit
import ReplayKit
import Speech
import AVFoundation

struct ContentView: View {
    @StateObject private var speechInput = SpeechInstructionRecognizer()

    @AppStorage("roundstage.privacyAcknowledged", store: RoundstageSharedStore.defaults)
    private var privacyAcknowledged = false

    @State private var endpoint = ModelSettingsStore.load().endpoint
    @State private var model = ModelSettingsStore.load().model
    @State private var apiKey = ModelSettingsStore.load().apiKey
    @State private var workTemplate = PersonaSettingsStore.load(.work)
    @State private var partnerTemplate = PersonaSettingsStore.load(.partner)
    @State private var manualContext = ManualContextStore.load().text
    @State private var broadcastContext = BroadcastOcrContextStore.load()
    @State private var selectedPersona: Persona = .work
    @State private var voiceInstruction = VoiceInstructionStore.load().instruction
    @State private var voiceOutput = VoiceInstructionStore.load().reply
    @State private var voiceSourceDraft = VoiceInstructionStore.load().sourceDraft
    @State private var voiceSourceContext = VoiceInstructionStore.load().sourceContext
    @State private var isVoiceGenerating = false
    @State private var isVoiceSheetPresented = false
    @State private var playgroundDraft = ""
    @State private var playgroundOutput = ""
    @State private var status = ""
    @State private var isGenerating = false

    var body: some View {
        NavigationStack {
            Form {
                disclosureSection
                setupSection
                modelSection
                personaTemplateSection
                broadcastOcrSection
                contextSection
                voiceInstructionSection
                playgroundSection
            }
            .navigationTitle("Roundstage")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("保存") {
                        saveAll()
                    }
                }
            }
            .onAppear {
                refreshBroadcastContext()
                refreshVoiceInstructionDraft()
            }
            .onChange(of: speechInput.transcript) { transcript in
                voiceInstruction = transcript
            }
            .onOpenURL { url in
                handleIncomingURL(url)
            }
            .sheet(isPresented: $isVoiceSheetPresented) {
                NavigationStack {
                    Form {
                        voiceInstructionSection
                    }
                    .navigationTitle("语音指示生成")
                    .toolbar {
                        ToolbarItem(placement: .topBarTrailing) {
                            Button("完成") {
                                isVoiceSheetPresented = false
                            }
                        }
                    }
                }
            }
        }
    }

    private var disclosureSection: some View {
        Section("iOS 版本边界") {
            Text("Roundstage iOS 是自定义键盘扩展。iOS 不允许第三方键盘读取其它 App 的屏幕内容，也不提供 Android AccessibilityService 那样的当前屏幕上下文能力。键盘只能读取当前输入框光标附近的文本，并使用你在主 App 手动保存的上下文。")
                .foregroundStyle(.secondary)

            Toggle("我理解并同意这个用途说明", isOn: $privacyAcknowledged)
        }
    }

    private var setupSection: some View {
        Section("启用键盘") {
            LabeledContent("状态") {
                Text(privacyAcknowledged ? "已确认说明" : "待确认说明")
                    .foregroundStyle(privacyAcknowledged ? .green : .orange)
            }

            Text("启用路径：设置 > 通用 > 键盘 > 键盘 > 添加新键盘 > Roundstage Keyboard。若要在键盘里调用在线模型，还需要打开“允许完全访问”。")
                .foregroundStyle(.secondary)

            Button("打开本 App 设置") {
                openAppSettings()
            }
        }
    }

    private var modelSection: some View {
        Section("大模型设置") {
            TextField("接口地址", text: $endpoint)
                .textInputAutocapitalization(.never)
                .keyboardType(.URL)

            TextField("模型名", text: $model)
                .textInputAutocapitalization(.never)

            SecureField("API Key", text: $apiKey)
                .textInputAutocapitalization(.never)

            HStack {
                Button("DeepSeek V4 Flash") {
                    applyPreset(modelName: ModelSettingsStore.deepSeekFlashModel)
                }
                Spacer()
                Button("DeepSeek V3.2") {
                    applyPreset(modelName: ModelSettingsStore.deepSeekV32Model)
                }
            }

            Button("保存大模型设置") {
                saveModelSettings()
            }
        }
    }

    private var contextSection: some View {
        Section("手动上下文") {
            Text("把当前聊天或网页里你愿意提供给模型的内容复制到这里保存。键盘扩展会读取这份本地上下文。")
                .foregroundStyle(.secondary)

            TextEditor(text: $manualContext)
                .frame(minHeight: 120)

            HStack {
                Button("保存上下文") {
                    ManualContextStore.save(text: manualContext)
                    status = "上下文已保存"
                }
                Spacer()
                Button("清空", role: .destructive) {
                    manualContext = ""
                    ManualContextStore.clear()
                    status = "上下文已清空"
                }
            }
        }
    }

    private var broadcastOcrSection: some View {
        Section("屏幕广播 OCR") {
            Text("开启后，iOS 会显示系统屏幕广播提示。Roundstage Broadcast 会在广播期间识别屏幕文字并保存到本地 App Group；需要更多历史内容时，请手动上滑聊天记录。")
                .foregroundStyle(.secondary)

            HStack(spacing: 12) {
                SystemBroadcastPickerButton(preferredExtension: BroadcastOcrConstants.extensionBundleIdentifier)
                    .frame(width: 44, height: 44)

                VStack(alignment: .leading, spacing: 4) {
                    Text("启动 Roundstage Broadcast")
                        .font(.subheadline.weight(.semibold))
                    Text("使用系统广播控件开始或停止屏幕 OCR")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
            }

            LabeledContent("状态") {
                Text(broadcastContext.isActive ? "广播中" : "未广播")
                    .foregroundStyle(broadcastContext.isActive ? .green : .secondary)
            }

            if broadcastContext.recognizedPageCount > 0 {
                LabeledContent("已识别帧") {
                    Text("\(broadcastContext.recognizedPageCount)")
                }
            }

            if !broadcastContext.sourceApp.isEmpty {
                LabeledContent("来源 App") {
                    Text(broadcastContext.sourceApp)
                        .lineLimit(1)
                        .truncationMode(.middle)
                }
            }

            if let updatedAt = broadcastContext.updatedAt {
                LabeledContent("更新时间") {
                    Text(formatBroadcastDate(updatedAt))
                }
            }

            if !broadcastContext.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                Text(ReplyDraftGenerator.summarizeContext(broadcastContext.text))
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .textSelection(.enabled)
            }

            HStack {
                Button("刷新广播上下文") {
                    refreshBroadcastContext()
                }
                Spacer()
                Button("清空", role: .destructive) {
                    BroadcastOcrContextStore.clear()
                    refreshBroadcastContext()
                    status = "广播 OCR 上下文已清空"
                }
            }
        }
    }

    private var personaTemplateSection: some View {
        Section("场景模板") {
            Text("这里可以自定义输入法顶部场景按钮的标题，以及发送给大模型的场景要求。保存后，键盘里的按钮标题和生成回复的 prompt 会一起更新。")
                .foregroundStyle(.secondary)

            templateFields(persona: .work, settings: $workTemplate)
            templateFields(persona: .partner, settings: $partnerTemplate)

            Button("保存场景模板") {
                savePersonaSettings()
            }

            Button("恢复默认模板", role: .destructive) {
                resetPersonaSettings()
            }
        }
    }

    @ViewBuilder
    private func templateFields(persona: Persona, settings: Binding<PersonaSettings>) -> some View {
        Text(persona.defaultTitle)
            .font(.subheadline.weight(.semibold))
            .padding(.top, 6)

        TextField("按钮标题", text: settings.title)
            .textInputAutocapitalization(.never)

        TextEditor(text: settings.prompt)
            .frame(minHeight: 140)
            .overlay(alignment: .topLeading) {
                if settings.wrappedValue.prompt.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    Text("场景要求 Prompt")
                        .foregroundStyle(.tertiary)
                        .padding(.top, 8)
                        .padding(.leading, 5)
                }
            }
    }

    private var playgroundSection: some View {
        Section("本机测试") {
            Picker("场景", selection: $selectedPersona) {
                ForEach(Persona.allCases) { persona in
                    Text(templateTitle(persona)).tag(persona)
                }
            }
            .pickerStyle(.segmented)

            TextEditor(text: $playgroundDraft)
                .frame(minHeight: 96)
                .overlay(alignment: .topLeading) {
                    if playgroundDraft.isEmpty {
                        Text("输入草稿，或留空后基于上下文生成")
                            .foregroundStyle(.tertiary)
                            .padding(.top, 8)
                            .padding(.leading, 5)
                    }
                }

            HStack {
                Button("生成") {
                    runPlayground(refineOnly: false)
                }
                .disabled(isGenerating)

                Button("润色") {
                    runPlayground(refineOnly: true)
                }
                .disabled(isGenerating || playgroundDraft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }

            if !playgroundOutput.isEmpty {
                Text(playgroundOutput)
                    .textSelection(.enabled)
            }

            if !status.isEmpty {
                Text(status)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
    }

    private var voiceInstructionSection: some View {
        Section("语音指示生成") {
            Text("iOS 自定义键盘扩展不能直接访问麦克风。请在这里录音生成回复，生成结果会保存到本地；回到键盘后点“语音”插入当前输入框。")
                .foregroundStyle(.secondary)

            Picker("场景", selection: $selectedPersona) {
                ForEach(Persona.allCases) { persona in
                    Text(templateTitle(persona)).tag(persona)
                }
            }
            .pickerStyle(.segmented)

            TextEditor(text: $voiceInstruction)
                .frame(minHeight: 96)
                .overlay(alignment: .topLeading) {
                    if voiceInstruction.isEmpty {
                        Text("说出你希望模型怎么回复，例如：帮我礼貌拒绝，但保留后续合作空间")
                            .foregroundStyle(.tertiary)
                            .padding(.top, 8)
                            .padding(.leading, 5)
                    }
                }

            if !voiceSourceDraft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                Text("来自键盘的当前输入框：\(voiceSourceDraft)")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .textSelection(.enabled)
            }

            HStack {
                Button(speechInput.isRecording ? "停止录音" : "开始语音") {
                    if speechInput.isRecording {
                        speechInput.stopRecording()
                    } else {
                        speechInput.startRecording()
                    }
                }
                .disabled(isVoiceGenerating)

                Button("清空", role: .destructive) {
                    speechInput.cancelRecording()
                    voiceInstruction = ""
                    voiceOutput = ""
                    voiceSourceDraft = ""
                    voiceSourceContext = ""
                    VoiceInstructionStore.clear()
                    status = "语音指示已清空"
                }
                .disabled(isVoiceGenerating)
            }

            Button("按语音指示生成") {
                runVoiceInstructionGeneration()
            }
            .disabled(isVoiceGenerating || voiceInstruction.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)

            if !voiceOutput.isEmpty {
                Text(voiceOutput)
                    .textSelection(.enabled)

                Button("同步到键盘") {
                    VoiceInstructionStore.save(
                        instruction: voiceInstruction,
                        reply: voiceOutput,
                        status: "已同步到键盘"
                    )
                    status = "已同步到键盘，回到输入法点“语音”插入。"
                }
            }

            if !speechInput.status.isEmpty {
                Text(speechInput.status)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
    }

    private func applyPreset(modelName: String) {
        endpoint = ModelSettingsStore.siliconFlowEndpoint
        model = modelName
        status = "已选择 \(modelName)，填写 API Key 后保存。"
    }

    private func saveAll() {
        saveModelSettings()
        savePersonaSettings()
        ManualContextStore.save(text: manualContext)
        status = "设置已保存"
    }

    private func saveModelSettings() {
        ModelSettingsStore.save(ModelSettings(endpoint: endpoint, apiKey: apiKey, model: model))
        status = "大模型设置已保存"
    }

    private func savePersonaSettings() {
        PersonaSettingsStore.save(workTemplate, for: .work)
        PersonaSettingsStore.save(partnerTemplate, for: .partner)
        status = "已保存场景模板"
    }

    private func resetPersonaSettings() {
        Persona.allCases.forEach(PersonaSettingsStore.reset)
        workTemplate = PersonaSettingsStore.load(.work)
        partnerTemplate = PersonaSettingsStore.load(.partner)
        status = "已恢复默认模板"
    }

    private func templateTitle(_ persona: Persona) -> String {
        switch persona {
        case .work:
            return workTemplate.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                ? persona.defaultTitle
                : workTemplate.title
        case .partner:
            return partnerTemplate.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                ? persona.defaultTitle
                : partnerTemplate.title
        }
    }

    private func runPlayground(refineOnly: Bool) {
        savePersonaSettings()
        let settings = ModelSettings(endpoint: endpoint, apiKey: apiKey, model: model)
        refreshBroadcastContext()
        let context = mergedPlaygroundContext()
        let draft = playgroundDraft

        isGenerating = true
        playgroundOutput = ""
        status = refineOnly ? "正在润色..." : "正在生成..."

        Task {
            let result: String
            let nextStatus: String
            do {
                result = try await LargeModelClient.polish(
                    settings: settings,
                    persona: selectedPersona,
                    draft: draft,
                    screenContext: context,
                    refineOnly: refineOnly
                )
                nextStatus = "模型返回成功"
            } catch {
                result = ReplyDraftGenerator.polishLocally(
                    persona: selectedPersona,
                    draft: draft,
                    context: context
                )
                nextStatus = result.isEmpty
                    ? (error.localizedDescription)
                    : "\(error.localizedDescription) 已使用本地兜底。"
            }

            await MainActor.run {
                playgroundOutput = result
                playgroundDraft = result
                status = nextStatus
                isGenerating = false
            }
        }
    }

    private func runVoiceInstructionGeneration() {
        speechInput.stopRecording()
        savePersonaSettings()
        refreshBroadcastContext()

        let instruction = voiceInstruction.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !instruction.isEmpty else {
            status = "请先录音或输入语音指示。"
            return
        }

        let settings = ModelSettings(endpoint: endpoint, apiKey: apiKey, model: model)
        let context = mergedVoiceContext()
        let draft = voiceSourceDraft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? playgroundDraft
            : voiceSourceDraft
        let persona = selectedPersona

        isVoiceGenerating = true
        voiceOutput = ""
        status = "正在按语音指示生成..."
        VoiceInstructionStore.save(instruction: instruction, reply: "", status: status)

        Task {
            let result: String
            let nextStatus: String
            do {
                result = try await LargeModelClient.generateFromVoiceInstruction(
                    settings: settings,
                    persona: persona,
                    instruction: instruction,
                    draft: draft,
                    screenContext: context
                )
                nextStatus = "语音指示生成成功，已同步到键盘。"
            } catch {
                result = ReplyDraftGenerator.polishLocally(
                    persona: persona,
                    draft: instruction,
                    context: context
                )
                nextStatus = result.isEmpty
                    ? error.localizedDescription
                    : "\(error.localizedDescription) 已使用本地兜底并同步到键盘。"
            }

            await MainActor.run {
                voiceOutput = result
                status = nextStatus
                isVoiceGenerating = false
                if !result.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    VoiceInstructionStore.save(
                        instruction: instruction,
                        reply: result,
                        status: nextStatus
                    )
                }
            }
        }
    }

    private func openAppSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }

    private func refreshBroadcastContext() {
        broadcastContext = BroadcastOcrContextStore.load()
    }

    private func refreshVoiceInstructionDraft() {
        let draft = VoiceInstructionStore.load()
        voiceInstruction = draft.instruction
        voiceOutput = draft.reply
        voiceSourceDraft = draft.sourceDraft
        voiceSourceContext = draft.sourceContext
    }

    private func handleIncomingURL(_ url: URL) {
        guard url.scheme == "roundstage" else { return }
        if url.host == "voice" || url.path.contains("voice") {
            refreshVoiceInstructionDraft()
            status = "已从键盘进入语音生成。"
            isVoiceSheetPresented = true
        }
    }

    private func mergedVoiceContext() -> String {
        """
        手动上下文：
        \(manualContext)

        屏幕广播 OCR 上下文：
        \(broadcastContext.text)

        键盘来源上下文：
        \(voiceSourceContext)
        """
    }

    private func mergedPlaygroundContext() -> String {
        """
        手动上下文：
        \(manualContext)

        屏幕广播 OCR 上下文：
        \(broadcastContext.text)
        """
    }

    private func formatBroadcastDate(_ date: Date) -> String {
        date.formatted(date: .abbreviated, time: .shortened)
    }
}

@MainActor
private final class SpeechInstructionRecognizer: NSObject, ObservableObject {
    @Published var transcript = ""
    @Published var status = ""
    @Published var isRecording = false

    private let audioEngine = AVAudioEngine()
    private let speechRecognizer = SFSpeechRecognizer(locale: Locale(identifier: "zh_CN"))
    private var recognitionRequest: SFSpeechAudioBufferRecognitionRequest?
    private var recognitionTask: SFSpeechRecognitionTask?
    private var ignoresRecognitionCallbacks = false

    func startRecording() {
        guard !isRecording else { return }
        status = "正在申请语音权限..."
        SFSpeechRecognizer.requestAuthorization { [weak self] speechStatus in
            AVAudioSession.sharedInstance().requestRecordPermission { micAllowed in
                DispatchQueue.main.async {
                    guard let self else { return }
                    guard speechStatus == .authorized else {
                        self.status = "未授权语音识别，请到系统设置中允许。"
                        return
                    }
                    guard micAllowed else {
                        self.status = "未授权麦克风，请到系统设置中允许。"
                        return
                    }

                    do {
                        try self.startRecordingSession()
                    } catch {
                        self.status = "语音启动失败：\(error.localizedDescription)"
                        self.stopRecording()
                    }
                }
            }
        }
    }

    func stopRecording() {
        stopAudioEngine()
        recognitionRequest?.endAudio()
        if isRecording {
            status = transcript.isEmpty ? "已停止录音。" : "正在完成识别..."
        }
        isRecording = false
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    func cancelRecording() {
        ignoresRecognitionCallbacks = true
        stopAudioEngine()
        recognitionRequest?.endAudio()
        recognitionTask?.cancel()
        recognitionRequest = nil
        recognitionTask = nil
        if isRecording {
            status = "已停止录音。"
        }
        isRecording = false
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    private func stopAudioEngine() {
        if audioEngine.isRunning {
            audioEngine.stop()
            audioEngine.inputNode.removeTap(onBus: 0)
        }
    }

    private func startRecordingSession() throws {
        guard speechRecognizer?.isAvailable == true else {
            throw NSError(
                domain: "RoundstageSpeech",
                code: 1,
                userInfo: [NSLocalizedDescriptionKey: "语音识别服务暂不可用。"]
            )
        }

        recognitionTask?.cancel()
        recognitionTask = nil
        transcript = ""
        ignoresRecognitionCallbacks = false

        let audioSession = AVAudioSession.sharedInstance()
        try audioSession.setCategory(.record, mode: .measurement, options: .duckOthers)
        try audioSession.setActive(true, options: .notifyOthersOnDeactivation)

        let request = SFSpeechAudioBufferRecognitionRequest()
        request.shouldReportPartialResults = true
        recognitionRequest = request

        let inputNode = audioEngine.inputNode
        inputNode.removeTap(onBus: 0)
        let recordingFormat = inputNode.outputFormat(forBus: 0)
        inputNode.installTap(onBus: 0, bufferSize: 1024, format: recordingFormat) { [weak self] buffer, _ in
            self?.recognitionRequest?.append(buffer)
        }

        audioEngine.prepare()
        try audioEngine.start()
        isRecording = true
        status = "正在听语音指示..."

        recognitionTask = speechRecognizer?.recognitionTask(with: request) { [weak self] result, error in
            DispatchQueue.main.async {
                guard let self else { return }
                guard !self.ignoresRecognitionCallbacks else { return }
                if let result {
                    self.transcript = result.bestTranscription.formattedString
                    self.status = result.isFinal ? "识别完成。" : "正在听语音指示..."
                }
                if let error {
                    let message = "语音识别失败：\(error.localizedDescription)"
                    self.finishRecognition(status: message)
                } else if result?.isFinal == true {
                    self.finishRecognition(status: "识别完成。")
                }
            }
        }
    }

    private func finishRecognition(status nextStatus: String) {
        stopAudioEngine()
        recognitionRequest?.endAudio()
        recognitionRequest = nil
        recognitionTask = nil
        isRecording = false
        status = nextStatus
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }
}

private struct SystemBroadcastPickerButton: UIViewRepresentable {
    let preferredExtension: String

    func makeUIView(context: Context) -> RPSystemBroadcastPickerView {
        let picker = RPSystemBroadcastPickerView(frame: .zero)
        picker.preferredExtension = preferredExtension
        picker.showsMicrophoneButton = false
        return picker
    }

    func updateUIView(_ uiView: RPSystemBroadcastPickerView, context: Context) {
        uiView.preferredExtension = preferredExtension
        uiView.showsMicrophoneButton = false
    }
}
