package com.roundstage.contextreader;

final class ReplyDraftGenerator {
    private ReplyDraftGenerator() {
    }

    static String polishLocally(Persona persona, String currentInput) {
        return polishLocally(persona, currentInput, "");
    }

    static String polishLocally(Persona persona, String currentInput, String screenContext) {
        String draft = normalize(currentInput);
        if (draft.isEmpty()) {
            return draftFromContext(persona, screenContext);
        }

        switch (persona) {
            case WIFE:
                return polishForWife(draft);
            case WORK:
            default:
                return polishForWork(draft);
        }
    }

    private static String polishForWork(String draft) {
        String polished = draft
                .replace("不行", "目前可能不太稳")
                .replace("你们", "这边")
                .replace("马上", "我尽快")
                .replace("必须", "建议先")
                .replace("吧", "一下");

        return polished + "。我先稳妥推进，并同步关键进展；还没完全确认的部分，我会再核一下，避免先说满。";
    }

    private static String polishForWife(String draft) {
        String polished = draft
                .replace("知道了", "收到啦")
                .replace("等会", "我一会儿")
                .replace("别急", "别着急，我在呢")
                .replace("行吧", "好呀");

        return polished + "。我会多想着你、照顾你的感受，也想让你知道我很爱你。";
    }

    private static String draftFromContext(Persona persona, String screenContext) {
        String context = normalize(screenContext);
        if (context.isEmpty()) {
            return "";
        }

        boolean hasClientPressure = context.contains("客户") || context.contains("催");
        String scope = hasClientPressure ? "客户那边" : "这件事";

        switch (persona) {
            case WIFE:
                return "我看到啦。你的感受我会放在心上，也会多关心你、照顾你。爱你，辛苦啦。";
            case WORK:
            default:
                return "收到，我先按稳妥口径整理一版给你。已确认的信息先同步，没完全确认的部分我会标清楚，避免对" + scope + "承诺过满。";
        }
    }

    static String summarizeContext(ScreenContextSnapshot snapshot) {
        if (snapshot == null || snapshot.isEmpty()) {
            return "还没有屏幕上下文。先开启无障碍服务，再切到聊天或网页输入框。";
        }

        String source = snapshot.appLabel.isEmpty() ? snapshot.packageName : snapshot.appLabel;
        String text = normalize(snapshot.text);
        if (text.length() > 92) {
            text = text.substring(0, 92) + "...";
        }
        return source + "：" + text;
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("\\s+", " ").trim();
    }
}
