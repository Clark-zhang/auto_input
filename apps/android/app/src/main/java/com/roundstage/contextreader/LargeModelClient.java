package com.roundstage.contextreader;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class LargeModelClient {
    private static final int VISION_IMAGE_MAX_SIDE = 1800;
    private static final int VISION_IMAGE_JPEG_QUALITY = 82;

    interface Callback {
        default void onRequest(String requestJson) {
        }

        default void onResponse(String responseJson) {
        }

        void onSuccess(String text);

        void onError(String message);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private LargeModelClient() {
    }

    static void polish(
            Context context,
            Persona persona,
            String draft,
            String screenContext,
            Callback callback
    ) {
        callModel(context, persona, draft, screenContext, "", false, callback);
    }

    static void refine(
            Context context,
            Persona persona,
            String draft,
            String screenContext,
            Callback callback
    ) {
        callModel(context, persona, draft, screenContext, "", true, callback);
    }

    static void generateFromVoiceInstruction(
            Context context,
            Persona persona,
            String voiceInstruction,
            String draft,
            String screenContext,
            Callback callback
    ) {
        callModel(context, persona, draft, screenContext, voiceInstruction, false, callback);
    }

    static void extractTextFromScreenshot(Context context, Bitmap bitmap, Callback callback) {
        ModelSettingsStore.Settings settings = ModelSettingsStore.load(context);
        if (!settings.isVisionConfigured()) {
            MAIN.post(() -> callback.onError("未配置支持图片输入的截图识别模型。"));
            return;
        }
        if (bitmap == null || bitmap.isRecycled()) {
            MAIN.post(() -> callback.onError("截图不可用，无法调用视觉模型识别。"));
            return;
        }

        EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                EncodedImage encodedImage = encodeBitmapForVision(bitmap);
                URL url = new URL(settings.endpoint);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(45000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setRequestProperty("Authorization", "Bearer " + settings.apiKey);

                String body = buildVisionTextRequest(settings.visionModel, encodedImage.base64).toString();
                String logBody = body.replace(
                        encodedImage.base64,
                        "<base64_jpeg_" + encodedImage.byteCount + "_bytes>"
                );
                MAIN.post(() -> callback.onRequest(logBody));
                try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(connection.getOutputStream(), StandardCharsets.UTF_8))) {
                    writer.write(body);
                }

                int code = connection.getResponseCode();
                InputStream stream = code >= 200 && code < 300
                        ? connection.getInputStream()
                        : connection.getErrorStream();
                String response = readAll(stream);
                String finalResponse = response;
                MAIN.post(() -> callback.onResponse(finalResponse));

                if (code < 200 || code >= 300) {
                    String message = "视觉模型调用失败：" + code;
                    if (!response.trim().isEmpty()) {
                        message += " " + response;
                    }
                    String finalMessage = message;
                    MAIN.post(() -> callback.onError(finalMessage));
                    return;
                }

                String text = extractMessageContent(response);
                if (text.isEmpty()) {
                    MAIN.post(() -> callback.onError("视觉模型没有识别到文字。"));
                    return;
                }

                MAIN.post(() -> callback.onSuccess(text));
            } catch (Exception error) {
                MAIN.post(() -> callback.onError("视觉模型调用异常：" + error.getMessage()));
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private static void callModel(
            Context context,
            Persona persona,
            String draft,
            String screenContext,
            String voiceInstruction,
            boolean refineOnly,
            Callback callback
    ) {
        ModelSettingsStore.Settings settings = ModelSettingsStore.load(context);
        if (!settings.isConfigured()) {
            MAIN.post(() -> callback.onError("未配置大模型，已使用本地润色兜底。"));
            return;
        }

        EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                PersonaSettingsStore.Settings personaSettings = PersonaSettingsStore.load(context, persona);
                URL url = new URL(settings.endpoint);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(30000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setRequestProperty("Authorization", "Bearer " + settings.apiKey);

                String body = buildRequest(
                        settings.model,
                        personaSettings,
                        draft,
                        screenContext,
                        voiceInstruction,
                        refineOnly
                ).toString();
                MAIN.post(() -> callback.onRequest(body));
                try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(connection.getOutputStream(), StandardCharsets.UTF_8))) {
                    writer.write(body);
                }

                int code = connection.getResponseCode();
                InputStream stream = code >= 200 && code < 300
                        ? connection.getInputStream()
                        : connection.getErrorStream();
                String response = readAll(stream);
                String finalResponse = response;
                MAIN.post(() -> callback.onResponse(finalResponse));

                if (code < 200 || code >= 300) {
                    String message = "大模型调用失败：" + code;
                    if (!response.trim().isEmpty()) {
                        message += " " + response;
                    }
                    String finalMessage = message;
                    MAIN.post(() -> callback.onError(finalMessage));
                    return;
                }

                String text = extractMessageContent(response);
                if (text.isEmpty()) {
                    MAIN.post(() -> callback.onError("大模型返回为空。"));
                    return;
                }

                MAIN.post(() -> callback.onSuccess(text));
            } catch (Exception error) {
                MAIN.post(() -> callback.onError("大模型调用异常：" + error.getMessage()));
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private static JSONObject buildRequest(
            String model,
            PersonaSettingsStore.Settings personaSettings,
            String draft,
            String screenContext,
            String voiceInstruction,
            boolean refineOnly
    ) throws Exception {
        String cleanDraft = limit(draft, 1200);
        String cleanVoiceInstruction = limit(voiceInstruction, 800);
        boolean hasDraft = !cleanDraft.isEmpty();
        boolean hasVoiceInstruction = !cleanVoiceInstruction.isEmpty();
        String system = "你是一个中文沟通输入法回复助手，会根据用户选择的场景生成或润色可发送回复。"
                + "有草稿时润色用户当前输入框里的草稿；没有草稿时，根据聊天上下文直接生成一条适合发送的回复。"
                + "回复必须站在输入法使用者本人（“我”）的立场，写给当前聊天对象。"
                + "屏幕上下文可能包含聊天列表、通知、多个联系人、历史截图或其他页面文字；只允许使用当前打开的单个会话/当前聊天标题下的消息。"
                + "不要把不同联系人、群聊或不同页面的消息合并成同一个对话上下文。"
                + "如果上下文里出现多个联系人或多个独立会话，优先回应当前会话里对方最近一条需要回复的消息，忽略其他会话；无法判断当前会话时要保持谨慎，不要替未确认对象具体回复。"
                + "如果提供了用户语音指示，它是给助手的生成要求，不是要直接发送给对方的文本；必须优先执行这条指示。"
                + "必须严格基于用户草稿和屏幕上下文，不要捏造、推断或补全没有依据的事实。"
                + "不要虚构事实，不要替用户承诺未确认事项；可以表达态度、关心和下一步动作，但不能编造事实性细节。"
                + "不要添加上下文没有出现的具体时间、数字、地点、人物、结果、原因或进度；例如不要把“今天下午”扩写成“今天下午5点前”。"
                + "只输出最终可发送文本，不要解释，不要 Markdown。"
                + "场景名称：" + personaSettings.title + "。"
                + "场景要求：" + personaSettings.prompt + "。";

        String user = (hasVoiceInstruction
                ? "用户语音指示（这是给助手的要求，不要直接复述给对方）：\n"
                + cleanVoiceInstruction
                + "\n\n"
                : "")
                + "当前聊天/屏幕上下文（只用于当前打开的会话；如包含聊天列表、其他联系人、旧截图或其他页面，请忽略非当前会话内容）：\n"
                + limit(screenContext, 1800)
                + "\n\n用户当前输入框：\n"
                + (hasDraft ? cleanDraft : "（空）")
                + "\n\n"
                + buildUserTask(hasDraft, refineOnly, hasVoiceInstruction);

        JSONArray messages = new JSONArray()
                .put(new JSONObject().put("role", "system").put("content", system))
                .put(new JSONObject().put("role", "user").put("content", user));

        JSONObject request = new JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("temperature", 0.35);

        if (supportsSiliconFlowThinkingSwitch(model)) {
            request.put("enable_thinking", false);
        }

        return request;
    }

    private static JSONObject buildVisionTextRequest(String model, String base64Image) throws Exception {
        String system = "你是手机截图文字识别助手。只负责把图片中可见、可读的文字按自然阅读顺序转写出来。"
                + "忽略系统状态栏、导航栏、Roundstage 输入法面板、键盘按钮和明显重复的装饰文字。"
                + "如果是聊天页，尽量保留聊天标题、发送者归属和消息顺序；不要把聊天列表预览、通知或其他会话入口混成当前聊天消息。"
                + "不要解释，不要 Markdown，不要补全图片里没有的内容。";
        String task = "请识别这张手机截图里的聊天文字、控件标题和关键可见文本。"
                + "按从上到下、从左到右的阅读顺序输出；每条文字单独一行。"
                + "如果可见当前聊天标题/会话名，先输出“当前会话：...”这一行。"
                + "如果能判断消息归属，用“我：...”“对方：...”或“昵称：...”标注；不能判断时保持原文。"
                + "如果同一句文字在截图里重复出现，只保留一次。";

        JSONArray content = new JSONArray()
                .put(new JSONObject()
                        .put("type", "image_url")
                        .put("image_url", new JSONObject()
                                .put("url", "data:image/jpeg;base64," + base64Image)
                                .put("detail", "high")))
                .put(new JSONObject()
                        .put("type", "text")
                        .put("text", task));

        JSONArray messages = new JSONArray()
                .put(new JSONObject().put("role", "system").put("content", system))
                .put(new JSONObject().put("role", "user").put("content", content));

        return new JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("temperature", 0)
                .put("max_tokens", 1200);
    }

    private static String extractMessageContent(String response) throws Exception {
        JSONObject json = new JSONObject(response);
        JSONArray choices = json.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            return "";
        }

        JSONObject message = choices.getJSONObject(0).optJSONObject("message");
        return message == null ? "" : message.optString("content", "").trim();
    }

    private static String buildUserTask(boolean hasDraft, boolean refineOnly, boolean hasVoiceInstruction) {
        if (hasVoiceInstruction) {
            return "请优先执行用户语音指示，只结合当前会话、当前输入框和上下文生成一条最终可发送回复。不要复述语音指示本身，不要加入没有依据的新事实。";
        }
        if (refineOnly) {
            return "请只基于用户当前输入框内容，以及明确属于当前会话的上下文进行润色和必要补充，保留原意，不要引入没有依据的新事实；如果输入框为空，请提示需要先输入内容。";
        }
        return hasDraft
                ? "请在保留原意的基础上润色，不要引入没有依据的新事实。"
                : "请识别当前会话里对方最近一条需要回应的消息，直接生成一条可以发给当前聊天对象的回复；只能基于当前会话上下文中已有的信息，不要捏造事实。";
    }

    private static boolean supportsSiliconFlowThinkingSwitch(String model) {
        return "deepseek-ai/DeepSeek-V3.2".equals(model)
                || "Pro/deepseek-ai/DeepSeek-V3.2".equals(model)
                || "deepseek-ai/DeepSeek-V3.1-Terminus".equals(model)
                || "Pro/deepseek-ai/DeepSeek-V3.1-Terminus".equals(model);
    }

    private static EncodedImage encodeBitmapForVision(Bitmap bitmap) throws Exception {
        Bitmap source = bitmap;
        Bitmap scaled = null;
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int longSide = Math.max(width, height);
        if (longSide > VISION_IMAGE_MAX_SIDE) {
            float scale = VISION_IMAGE_MAX_SIDE / (float) longSide;
            int scaledWidth = Math.max(1, Math.round(width * scale));
            int scaledHeight = Math.max(1, Math.round(height * scale));
            scaled = Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true);
            source = scaled;
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            if (!source.compress(Bitmap.CompressFormat.JPEG, VISION_IMAGE_JPEG_QUALITY, output)) {
                throw new IllegalStateException("截图压缩失败");
            }
            byte[] bytes = output.toByteArray();
            return new EncodedImage(Base64.encodeToString(bytes, Base64.NO_WRAP), bytes.length);
        } finally {
            if (scaled != null) {
                scaled.recycle();
            }
        }
    }

    private static String readAll(InputStream stream) throws Exception {
        if (stream == null) {
            return "";
        }

        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.toString();
    }

    private static String limit(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String clean = value.replaceAll("\\s+", " ").trim();
        if (clean.length() <= maxLength) {
            return clean;
        }
        return clean.substring(0, maxLength) + "...";
    }

    private static final class EncodedImage {
        final String base64;
        final int byteCount;

        EncodedImage(String base64, int byteCount) {
            this.base64 = base64;
            this.byteCount = byteCount;
        }
    }
}
