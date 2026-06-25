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

enum ModelSettingsStore {
    private enum Keys {
        static let endpoint = "roundstage.model.endpoint"
        static let apiKey = "roundstage.model.apiKey"
        static let model = "roundstage.model.model"
    }

    static let siliconFlowEndpoint = "https://api.siliconflow.cn/v1/chat/completions"
    static let deepSeekFlashModel = "deepseek-ai/DeepSeek-V4-Flash"
    static let deepSeekV32Model = "deepseek-ai/DeepSeek-V3.2"
    private static let bundledApiKeyInfoKey = "RoundstageDefaultModelApiKey"

    static func load() -> ModelSettings {
        let defaults = RoundstageSharedStore.defaults
        return ModelSettings(
            endpoint: defaults.string(forKey: Keys.endpoint) ?? siliconFlowEndpoint,
            apiKey: valueOrDefault(defaults.string(forKey: Keys.apiKey), defaultValue: bundledDefaultApiKey()),
            model: defaults.string(forKey: Keys.model) ?? deepSeekFlashModel
        )
    }

    static func save(_ settings: ModelSettings) {
        let defaults = RoundstageSharedStore.defaults
        defaults.set(clean(settings.endpoint), forKey: Keys.endpoint)
        defaults.set(clean(settings.apiKey), forKey: Keys.apiKey)
        defaults.set(clean(settings.model), forKey: Keys.model)
    }

    private static func clean(_ value: String) -> String {
        value.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private static func bundledDefaultApiKey() -> String {
        clean(Bundle.main.object(forInfoDictionaryKey: bundledApiKeyInfoKey) as? String ?? "")
    }

    private static func valueOrDefault(_ value: String?, defaultValue: String) -> String {
        let cleanValue = clean(value ?? "")
        return cleanValue.isEmpty ? defaultValue : cleanValue
    }
}

struct ManualContext: Equatable {
    var text: String
    var updatedAt: Date?
}

enum ManualContextStore {
    private enum Keys {
        static let text = "roundstage.manualContext.text"
        static let updatedAt = "roundstage.manualContext.updatedAt"
    }

    static func load() -> ManualContext {
        let defaults = RoundstageSharedStore.defaults
        let timestamp = defaults.double(forKey: Keys.updatedAt)
        return ManualContext(
            text: defaults.string(forKey: Keys.text) ?? "",
            updatedAt: timestamp > 0 ? Date(timeIntervalSince1970: timestamp) : nil
        )
    }

    static func save(text: String) {
        let defaults = RoundstageSharedStore.defaults
        defaults.set(text, forKey: Keys.text)
        defaults.set(Date().timeIntervalSince1970, forKey: Keys.updatedAt)
    }

    static func clear() {
        let defaults = RoundstageSharedStore.defaults
        defaults.removeObject(forKey: Keys.text)
        defaults.removeObject(forKey: Keys.updatedAt)
    }
}
