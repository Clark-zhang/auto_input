import Foundation

struct ModelSettings: Equatable {
    var endpoint: String
    var apiKey: String
    var model: String

    var isConfigured: Bool {
        !endpoint.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && !apiKey.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && !model.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }
}

struct ManualContext: Equatable {
    var text: String
    var updatedAt: Date?
}

struct GenerationDiagnostic: Equatable {
    var summary: String
    var ocrCharacterCount: Int
    var usedModel: Bool
    var usedFallback: Bool
    var updatedAt: Date?
}

enum RoundstageStore {
    private enum Keys {
        static let endpoint = "roundstage.model.endpoint"
        static let apiKey = "roundstage.model.apiKey"
        static let model = "roundstage.model.model"
        static let selectedPersona = "roundstage.persona.selected"
        static let personaTitle = "roundstage.persona.title"
        static let personaPrompt = "roundstage.persona.prompt"
        static let manualContext = "roundstage.manualContext.text"
        static let manualContextUpdatedAt = "roundstage.manualContext.updatedAt"
        static let screenOcr = "roundstage.screenOcr.text"
        static let screenOcrUpdatedAt = "roundstage.screenOcr.updatedAt"
        static let diagnosticSummary = "roundstage.diagnostic.summary"
        static let diagnosticOcrCharacterCount = "roundstage.diagnostic.ocrCharacterCount"
        static let diagnosticUsedModel = "roundstage.diagnostic.usedModel"
        static let diagnosticUsedFallback = "roundstage.diagnostic.usedFallback"
        static let diagnosticUpdatedAt = "roundstage.diagnostic.updatedAt"
    }

    static let siliconFlowEndpoint = "https://api.siliconflow.cn/v1/chat/completions"
    static let deepSeekFlashModel = "deepseek-ai/DeepSeek-V4-Flash"
    static let defaults = UserDefaults(suiteName: "com.roundstage.inputmethod.mac") ?? .standard

    static func bootstrapDefaults() {
        if defaults.string(forKey: Keys.endpoint) == nil {
            defaults.set(siliconFlowEndpoint, forKey: Keys.endpoint)
        }
        if defaults.string(forKey: Keys.model) == nil {
            defaults.set(deepSeekFlashModel, forKey: Keys.model)
        }
        if defaults.string(forKey: Keys.selectedPersona) == nil {
            defaults.set(Persona.work.rawValue, forKey: Keys.selectedPersona)
        }
    }

    static func loadModelSettings() -> ModelSettings {
        ModelSettings(
            endpoint: clean(defaults.string(forKey: Keys.endpoint) ?? siliconFlowEndpoint),
            apiKey: valueOrDefault(defaults.string(forKey: Keys.apiKey), defaultValue: bundledDefaultApiKey()),
            model: clean(defaults.string(forKey: Keys.model) ?? deepSeekFlashModel)
        )
    }

    static func saveModelSettings(_ settings: ModelSettings) {
        defaults.set(clean(settings.endpoint), forKey: Keys.endpoint)
        let apiKey = clean(settings.apiKey)
        if apiKey.isEmpty {
            defaults.removeObject(forKey: Keys.apiKey)
        } else {
            defaults.set(apiKey, forKey: Keys.apiKey)
        }
        defaults.set(clean(settings.model), forKey: Keys.model)
    }

    static var hasBundledDefaultApiKey: Bool {
        !bundledDefaultApiKey().isEmpty
    }

    static func loadSelectedPersona() -> Persona {
        Persona(rawValue: defaults.string(forKey: Keys.selectedPersona) ?? "") ?? .work
    }

    static func saveSelectedPersona(_ persona: Persona) {
        defaults.set(persona.rawValue, forKey: Keys.selectedPersona)
    }

    static func loadPersonaSettings(_ persona: Persona) -> PersonaSettings {
        let suffix = "_\(persona.rawValue)"
        return PersonaSettings(
            title: valueOrDefault(defaults.string(forKey: Keys.personaTitle + suffix), defaultValue: persona.defaultTitle),
            prompt: valueOrDefault(defaults.string(forKey: Keys.personaPrompt + suffix), defaultValue: persona.defaultPrompt)
        )
    }

    static func savePersonaSettings(_ settings: PersonaSettings, for persona: Persona) {
        let suffix = "_\(persona.rawValue)"
        defaults.set(valueOrDefault(settings.title, defaultValue: persona.defaultTitle), forKey: Keys.personaTitle + suffix)
        defaults.set(valueOrDefault(settings.prompt, defaultValue: persona.defaultPrompt), forKey: Keys.personaPrompt + suffix)
    }

    static func resetPersonaSettings(_ persona: Persona) {
        let suffix = "_\(persona.rawValue)"
        defaults.removeObject(forKey: Keys.personaTitle + suffix)
        defaults.removeObject(forKey: Keys.personaPrompt + suffix)
    }

    static func loadManualContext() -> ManualContext {
        let timestamp = defaults.double(forKey: Keys.manualContextUpdatedAt)
        return ManualContext(
            text: defaults.string(forKey: Keys.manualContext) ?? "",
            updatedAt: timestamp > 0 ? Date(timeIntervalSince1970: timestamp) : nil
        )
    }

    static func saveManualContext(_ text: String) {
        defaults.set(text, forKey: Keys.manualContext)
        defaults.set(Date().timeIntervalSince1970, forKey: Keys.manualContextUpdatedAt)
    }

    static func loadScreenOcr() -> ScreenOcrSnapshot {
        let timestamp = defaults.double(forKey: Keys.screenOcrUpdatedAt)
        return ScreenOcrSnapshot(
            text: defaults.string(forKey: Keys.screenOcr) ?? "",
            updatedAt: timestamp > 0 ? Date(timeIntervalSince1970: timestamp) : nil
        )
    }

    static func saveScreenOcr(text: String) {
        defaults.set(text, forKey: Keys.screenOcr)
        defaults.set(Date().timeIntervalSince1970, forKey: Keys.screenOcrUpdatedAt)
    }

    static func loadGenerationDiagnostic() -> GenerationDiagnostic {
        let timestamp = defaults.double(forKey: Keys.diagnosticUpdatedAt)
        return GenerationDiagnostic(
            summary: defaults.string(forKey: Keys.diagnosticSummary) ?? "还没有生成记录",
            ocrCharacterCount: defaults.integer(forKey: Keys.diagnosticOcrCharacterCount),
            usedModel: defaults.bool(forKey: Keys.diagnosticUsedModel),
            usedFallback: defaults.bool(forKey: Keys.diagnosticUsedFallback),
            updatedAt: timestamp > 0 ? Date(timeIntervalSince1970: timestamp) : nil
        )
    }

    static func saveGenerationDiagnostic(
        summary: String,
        ocrCharacterCount: Int,
        usedModel: Bool,
        usedFallback: Bool
    ) {
        defaults.set(summary, forKey: Keys.diagnosticSummary)
        defaults.set(ocrCharacterCount, forKey: Keys.diagnosticOcrCharacterCount)
        defaults.set(usedModel, forKey: Keys.diagnosticUsedModel)
        defaults.set(usedFallback, forKey: Keys.diagnosticUsedFallback)
        defaults.set(Date().timeIntervalSince1970, forKey: Keys.diagnosticUpdatedAt)
    }

    private static func bundledDefaultApiKey() -> String {
        clean(Bundle.main.object(forInfoDictionaryKey: "RoundstageDefaultModelApiKey") as? String ?? "")
    }

    private static func clean(_ value: String) -> String {
        value.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private static func valueOrDefault(_ value: String?, defaultValue: String) -> String {
        let cleanValue = clean(value ?? "")
        return cleanValue.isEmpty ? defaultValue : cleanValue
    }
}
