import Foundation

enum Persona: String, CaseIterable, Identifiable {
    case work
    case partner

    var id: String { rawValue }

    var title: String {
        defaultTitle
    }

    var prompt: String {
        defaultPrompt
    }

    var defaultTitle: String {
        switch self {
        case .work:
            return "职场"
        case .partner:
            return "老婆"
        }
    }

    var defaultPrompt: String {
        switch self {
        case .work:
            return "适用于职场沟通，尤其是老板、同事、客户发来消息后需要快速回复的场景。目标是生成一条成熟、稳妥、专业、可直接发送的回复。回复原则：1. 先接住对方诉求或情绪，让对方知道已经收到。2. 只回应当前会话里的当前聊天对象，不要把其他联系人、群聊或页面里的话混入。3. 不要捏造事实，不要承诺没有依据的时间、结果、进度。4. 如果信息不完整，用“我先确认一下”“我整理后同步”“我看下具体情况”承接。5. 语气要可靠、有担当，但不要过度卑微。6. 尽量短，不要解释太多，不要像 AI。7. 如果对方是在催进度，回复要体现正在推进、会同步进展。"
        case .partner:
            return "适用于和老婆或亲密家庭成员聊天的场景。目标是生成一条温柔、真诚、有情绪价值、可直接发送的回复。回复原则：1. 先回应对方的感受，不要急着讲道理或解决问题。2. 只回应当前会话里的当前聊天对象，不要把其他联系人、群聊或页面里的话混入。3. 语气亲密、自然、真诚，不要职场腔。4. 可以表达关心、想念、感谢、心疼、爱意，但不要油腻。5. 如果对方在抱怨或撒娇，要先哄、先共情，再轻轻回应事情本身。6. 不要敷衍，不要冷冰冰地只回“好的”“知道了”。7. 不要捏造事实，不要编造自己没做过或没确认的事情。8. 回复尽量像真人微信聊天，短一点、暖一点。"
        }
    }
}

struct PersonaSettings: Equatable {
    var title: String
    var prompt: String
}

enum PersonaSettingsStore {
    private enum Keys {
        static let title = "roundstage.persona.title"
        static let prompt = "roundstage.persona.prompt"
    }

    static func load(_ persona: Persona) -> PersonaSettings {
        let defaults = RoundstageSharedStore.defaults
        let suffix = "_\(persona.rawValue)"
        return PersonaSettings(
            title: valueOrDefault(defaults.string(forKey: Keys.title + suffix), defaultValue: persona.defaultTitle),
            prompt: valueOrDefault(defaults.string(forKey: Keys.prompt + suffix), defaultValue: persona.defaultPrompt)
        )
    }

    static func save(_ settings: PersonaSettings, for persona: Persona) {
        let defaults = RoundstageSharedStore.defaults
        let suffix = "_\(persona.rawValue)"
        defaults.set(valueOrDefault(settings.title, defaultValue: persona.defaultTitle), forKey: Keys.title + suffix)
        defaults.set(valueOrDefault(settings.prompt, defaultValue: persona.defaultPrompt), forKey: Keys.prompt + suffix)
    }

    static func reset(_ persona: Persona) {
        let defaults = RoundstageSharedStore.defaults
        let suffix = "_\(persona.rawValue)"
        defaults.removeObject(forKey: Keys.title + suffix)
        defaults.removeObject(forKey: Keys.prompt + suffix)
    }

    private static func valueOrDefault(_ value: String?, defaultValue: String) -> String {
        let clean = value?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return clean.isEmpty ? defaultValue : clean
    }
}
