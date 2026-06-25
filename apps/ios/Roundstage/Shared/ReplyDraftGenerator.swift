import Foundation

enum ReplyDraftGenerator {
    static func polishLocally(persona: Persona, draft: String, context: String = "") -> String {
        let cleanDraft = normalize(draft)
        if cleanDraft.isEmpty {
            return draftFromContext(persona: persona, context: context)
        }

        switch persona {
        case .work:
            return polishForWork(cleanDraft)
        case .partner:
            return polishForPartner(cleanDraft)
        }
    }

    private static func polishForWork(_ draft: String) -> String {
        let polished = draft
            .replacingOccurrences(of: "不行", with: "目前可能不太稳")
            .replacingOccurrences(of: "你们", with: "这边")
            .replacingOccurrences(of: "马上", with: "我尽快")
            .replacingOccurrences(of: "必须", with: "建议先")
            .replacingOccurrences(of: "吧", with: "一下")

        return "\(polished)。我先稳妥推进，并同步关键进展；还没完全确认的部分，我会再核一下，避免先说满。"
    }

    private static func polishForPartner(_ draft: String) -> String {
        let polished = draft
            .replacingOccurrences(of: "知道了", with: "收到啦")
            .replacingOccurrences(of: "等会", with: "我一会儿")
            .replacingOccurrences(of: "别急", with: "别着急，我在呢")
            .replacingOccurrences(of: "行吧", with: "好呀")

        return "\(polished)。我会多想着你、照顾你的感受，也想让你知道我很爱你。"
    }

    private static func draftFromContext(persona: Persona, context: String) -> String {
        let cleanContext = normalize(context)
        guard !cleanContext.isEmpty else { return "" }

        let hasClientPressure = cleanContext.contains("客户") || cleanContext.contains("催")
        let scope = hasClientPressure ? "客户那边" : "这件事"

        switch persona {
        case .work:
            return "收到，我先按稳妥口径整理一版给你。已确认的信息先同步，没完全确认的部分我会标清楚，避免对\(scope)承诺过满。"
        case .partner:
            return "我看到啦。你的感受我会放在心上，也会多关心你、照顾你。爱你，辛苦啦。"
        }
    }

    static func summarizeContext(_ context: String) -> String {
        let clean = normalize(context)
        if clean.isEmpty {
            return "还没有保存上下文。"
        }

        if clean.count > 92 {
            return "\(clean.prefix(92))..."
        }
        return clean
    }

    private static func normalize(_ value: String) -> String {
        value
            .replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
