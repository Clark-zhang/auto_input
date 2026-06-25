import Foundation

enum LargeModelClient {
    enum ClientError: LocalizedError {
        case notConfigured
        case invalidEndpoint
        case httpFailure(Int, String)
        case emptyResponse

        var errorDescription: String? {
            switch self {
            case .notConfigured:
                return "未配置大模型。"
            case .invalidEndpoint:
                return "接口地址无效。"
            case let .httpFailure(code, body):
                if body.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    return "大模型调用失败：\(code)"
                }
                return "大模型调用失败：\(code) \(body)"
            case .emptyResponse:
                return "大模型没有返回可用文本。"
            }
        }
    }

    static func polish(
        settings: ModelSettings,
        persona: Persona,
        draft: String,
        screenContext: String,
        refineOnly: Bool
    ) async throws -> String {
        try await callModel(
            settings: settings,
            persona: persona,
            draft: draft,
            screenContext: screenContext,
            voiceInstruction: "",
            refineOnly: refineOnly
        )
    }

    static func generateFromVoiceInstruction(
        settings: ModelSettings,
        persona: Persona,
        instruction: String,
        draft: String,
        screenContext: String
    ) async throws -> String {
        try await callModel(
            settings: settings,
            persona: persona,
            draft: draft,
            screenContext: screenContext,
            voiceInstruction: instruction,
            refineOnly: false
        )
    }

    private static func callModel(
        settings: ModelSettings,
        persona: Persona,
        draft: String,
        screenContext: String,
        voiceInstruction: String,
        refineOnly: Bool
    ) async throws -> String {
        guard settings.isConfigured else { throw ClientError.notConfigured }
        guard let url = URL(string: settings.endpoint) else { throw ClientError.invalidEndpoint }

        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.timeoutInterval = 30
        request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        request.setValue("Bearer \(settings.apiKey)", forHTTPHeaderField: "Authorization")
        request.httpBody = try JSONEncoder().encode(buildRequest(
            model: settings.model,
            persona: persona,
            draft: draft,
            screenContext: screenContext,
            voiceInstruction: voiceInstruction,
            refineOnly: refineOnly
        ))

        let (data, response) = try await URLSession.shared.data(for: request)
        let body = String(data: data, encoding: .utf8) ?? ""

        if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw ClientError.httpFailure(http.statusCode, body)
        }

        let decoded = try JSONDecoder().decode(ChatResponse.self, from: data)
        let text = decoded.choices.first?.message.content
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        guard !text.isEmpty else { throw ClientError.emptyResponse }
        return text
    }

    private static func buildRequest(
        model: String,
        persona: Persona,
        draft: String,
        screenContext: String,
        voiceInstruction: String,
        refineOnly: Bool
    ) -> ChatRequest {
        let cleanDraft = limit(draft, maxLength: 1_200)
        let cleanVoiceInstruction = limit(voiceInstruction, maxLength: 800)
        let hasDraft = !cleanDraft.isEmpty
        let hasVoiceInstruction = !cleanVoiceInstruction.isEmpty
        let personaSettings = PersonaSettingsStore.load(persona)
        let system = """
        你是一个中文沟通输入法回复助手，会根据用户选择的场景生成或润色可发送回复。有草稿时润色用户当前输入框里的草稿；没有草稿时，根据聊天上下文直接生成一条适合发送的回复。回复必须站在输入法使用者本人（“我”）的立场，写给当前聊天对象。屏幕上下文可能包含聊天列表、通知、多个联系人、历史截图或其他页面文字；只允许使用当前打开的单个会话/当前聊天标题下的消息。不要把不同联系人、群聊或不同页面的消息合并成同一个对话上下文。如果上下文里出现多个联系人或多个独立会话，优先回应当前会话里对方最近一条需要回复的消息，忽略其他会话；无法判断当前会话时要保持谨慎，不要替未确认对象具体回复。如果提供了用户语音指示，它是给助手的生成要求，不是要直接发送给对方的文本；必须优先执行这条指示。必须严格基于用户草稿和屏幕上下文，不要捏造、推断或补全没有依据的事实。不要虚构事实，不要替用户承诺未确认事项；可以表达态度、关心和下一步动作，但不能编造事实性细节。不要添加上下文没有出现的具体时间、数字、地点、人物、结果、原因或进度；例如不要把“今天下午”扩写成“今天下午5点前”。只输出最终可发送文本，不要解释，不要 Markdown。场景名称：\(personaSettings.title)。场景要求：\(personaSettings.prompt)。
        """

        let user = """
        \(voiceInstructionBlock(cleanVoiceInstruction))
        当前聊天/屏幕上下文（只用于当前打开的会话；如包含聊天列表、其他联系人、旧截图或其他页面，请忽略非当前会话内容）：
        \(limit(screenContext, maxLength: 1_800))

        用户当前输入框：
        \(hasDraft ? cleanDraft : "（空）")

        \(buildUserTask(hasDraft: hasDraft, refineOnly: refineOnly, hasVoiceInstruction: hasVoiceInstruction))
        """

        return ChatRequest(
            model: model,
            messages: [
                ChatMessage(role: "system", content: system),
                ChatMessage(role: "user", content: user)
            ],
            temperature: 0.35,
            enableThinking: supportsSiliconFlowThinkingSwitch(model) ? false : nil
        )
    }

    private static func voiceInstructionBlock(_ instruction: String) -> String {
        guard !instruction.isEmpty else { return "" }
        return """
        用户语音指示（这是给助手的要求，不要直接复述给对方）：
        \(instruction)

        """
    }

    private static func buildUserTask(
        hasDraft: Bool,
        refineOnly: Bool,
        hasVoiceInstruction: Bool
    ) -> String {
        if hasVoiceInstruction {
            return "请优先执行用户语音指示，只结合当前会话、当前输入框和上下文生成一条最终可发送回复。不要复述语音指示本身，不要加入没有依据的新事实。"
        }

        if refineOnly {
            return "请只基于用户当前输入框内容，以及明确属于当前会话的上下文进行润色和必要补充，保留原意，不要引入没有依据的新事实；如果输入框为空，请提示需要先输入内容。"
        }

        return hasDraft
            ? "请在保留原意的基础上润色，不要引入没有依据的新事实。"
            : "请识别当前会话里对方最近一条需要回应的消息，直接生成一条可以发给当前聊天对象的回复；只能基于当前会话上下文中已有的信息，不要捏造事实。"
    }

    private static func supportsSiliconFlowThinkingSwitch(_ model: String) -> Bool {
        [
            "deepseek-ai/DeepSeek-V3.2",
            "Pro/deepseek-ai/DeepSeek-V3.2",
            "deepseek-ai/DeepSeek-V3.1-Terminus",
            "Pro/deepseek-ai/DeepSeek-V3.1-Terminus"
        ].contains(model)
    }

    private static func limit(_ value: String, maxLength: Int) -> String {
        let clean = value
            .replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard clean.count > maxLength else { return clean }
        return "\(clean.prefix(maxLength))..."
    }
}

private struct ChatRequest: Encodable {
    let model: String
    let messages: [ChatMessage]
    let temperature: Double
    let enableThinking: Bool?

    enum CodingKeys: String, CodingKey {
        case model
        case messages
        case temperature
        case enableThinking = "enable_thinking"
    }
}

private struct ChatMessage: Codable {
    let role: String
    let content: String
}

private struct ChatResponse: Decodable {
    let choices: [Choice]

    struct Choice: Decodable {
        let message: ChatMessage
    }
}
