import Foundation

enum RoundstageSharedStore {
    static let appGroupIdentifier = "group.com.roundstage.ios"

    static var defaults: UserDefaults {
        UserDefaults(suiteName: appGroupIdentifier) ?? .standard
    }
}

struct VoiceInstructionDraft {
    let instruction: String
    let reply: String
    let status: String
    let sourceDraft: String
    let sourceContext: String
    let updatedAt: Date?

    var hasReply: Bool {
        !reply.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }
}

enum VoiceInstructionStore {
    private static let instructionKey = "roundstage.voiceInstruction.instruction"
    private static let replyKey = "roundstage.voiceInstruction.reply"
    private static let statusKey = "roundstage.voiceInstruction.status"
    private static let sourceDraftKey = "roundstage.voiceInstruction.sourceDraft"
    private static let sourceContextKey = "roundstage.voiceInstruction.sourceContext"
    private static let updatedAtKey = "roundstage.voiceInstruction.updatedAt"

    static func load() -> VoiceInstructionDraft {
        let defaults = RoundstageSharedStore.defaults
        let timestamp = defaults.double(forKey: updatedAtKey)
        return VoiceInstructionDraft(
            instruction: defaults.string(forKey: instructionKey) ?? "",
            reply: defaults.string(forKey: replyKey) ?? "",
            status: defaults.string(forKey: statusKey) ?? "",
            sourceDraft: defaults.string(forKey: sourceDraftKey) ?? "",
            sourceContext: defaults.string(forKey: sourceContextKey) ?? "",
            updatedAt: timestamp > 0 ? Date(timeIntervalSince1970: timestamp) : nil
        )
    }

    static func save(
        instruction: String,
        reply: String,
        status: String,
        sourceDraft: String? = nil,
        sourceContext: String? = nil
    ) {
        let existing = load()
        let defaults = RoundstageSharedStore.defaults
        defaults.set(instruction, forKey: instructionKey)
        defaults.set(reply, forKey: replyKey)
        defaults.set(status, forKey: statusKey)
        defaults.set(sourceDraft ?? existing.sourceDraft, forKey: sourceDraftKey)
        defaults.set(sourceContext ?? existing.sourceContext, forKey: sourceContextKey)
        defaults.set(Date().timeIntervalSince1970, forKey: updatedAtKey)
    }

    static func clear() {
        let defaults = RoundstageSharedStore.defaults
        defaults.removeObject(forKey: instructionKey)
        defaults.removeObject(forKey: replyKey)
        defaults.removeObject(forKey: statusKey)
        defaults.removeObject(forKey: sourceDraftKey)
        defaults.removeObject(forKey: sourceContextKey)
        defaults.removeObject(forKey: updatedAtKey)
    }
}
