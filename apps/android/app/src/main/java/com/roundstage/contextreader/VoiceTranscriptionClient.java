package com.roundstage.contextreader;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class VoiceTranscriptionClient {
    interface Callback {
        default void onRequest(String message) {
        }

        default void onResponse(String responseJson) {
        }

        void onSuccess(String text);

        void onError(String message);
    }

    private static final String DEFAULT_TRANSCRIPTION_ENDPOINT = "https://api.siliconflow.cn/v1/audio/transcriptions";
    private static final String DEFAULT_TRANSCRIPTION_MODEL = "FunAudioLLM/SenseVoiceSmall";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private VoiceTranscriptionClient() {
    }

    static void transcribe(Context context, File audioFile, Callback callback) {
        ModelSettingsStore.Settings settings = ModelSettingsStore.load(context);
        if (!settings.isConfigured()) {
            MAIN.post(() -> callback.onError("未配置大模型 API Key，无法转写语音。"));
            return;
        }
        if (audioFile == null || !audioFile.exists() || audioFile.length() <= 0L) {
            MAIN.post(() -> callback.onError("录音文件为空，无法转写。"));
            return;
        }

        EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                String endpoint = transcriptionEndpoint(settings.endpoint);
                String boundary = "RoundstageVoice-" + UUID.randomUUID();
                URL url = new URL(endpoint);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(60000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Authorization", "Bearer " + settings.apiKey);
                connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

                String requestSummary = "POST " + endpoint
                        + " model=" + DEFAULT_TRANSCRIPTION_MODEL
                        + " fileBytes=" + audioFile.length();
                MAIN.post(() -> callback.onRequest(requestSummary));

                try (OutputStream output = connection.getOutputStream()) {
                    writeTextPart(output, boundary, "model", DEFAULT_TRANSCRIPTION_MODEL);
                    writeFilePart(output, boundary, "file", audioFile);
                    output.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
                    output.flush();
                }

                int code = connection.getResponseCode();
                InputStream stream = code >= 200 && code < 300
                        ? connection.getInputStream()
                        : connection.getErrorStream();
                String response = readAll(stream);
                MAIN.post(() -> callback.onResponse(response));

                if (code < 200 || code >= 300) {
                    String message = "语音转写失败：" + code;
                    if (!response.trim().isEmpty()) {
                        message += " " + response;
                    }
                    String finalMessage = message;
                    MAIN.post(() -> callback.onError(finalMessage));
                    return;
                }

                String text = new JSONObject(response).optString("text", "").trim();
                if (text.isEmpty()) {
                    MAIN.post(() -> callback.onError("语音转写返回为空。"));
                    return;
                }
                MAIN.post(() -> callback.onSuccess(text));
            } catch (Exception error) {
                MAIN.post(() -> callback.onError("语音转写异常：" + error.getMessage()));
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private static String transcriptionEndpoint(String chatEndpoint) {
        String endpoint = chatEndpoint == null ? "" : chatEndpoint.trim();
        if (endpoint.isEmpty()) {
            return DEFAULT_TRANSCRIPTION_ENDPOINT;
        }
        if (endpoint.endsWith("/chat/completions")) {
            return endpoint.substring(0, endpoint.length() - "/chat/completions".length())
                    + "/audio/transcriptions";
        }
        int versionIndex = endpoint.indexOf("/v1");
        if (versionIndex >= 0) {
            return endpoint.substring(0, versionIndex + "/v1".length()) + "/audio/transcriptions";
        }
        return DEFAULT_TRANSCRIPTION_ENDPOINT;
    }

    private static void writeTextPart(OutputStream output, String boundary, String name, String value) throws Exception {
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
        writer.write("--" + boundary + "\r\n");
        writer.write("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n");
        writer.write(value);
        writer.write("\r\n");
        writer.flush();
    }

    private static void writeFilePart(OutputStream output, String boundary, String name, File file) throws Exception {
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
        writer.write("--" + boundary + "\r\n");
        writer.write("Content-Disposition: form-data; name=\"" + name + "\"; filename=\"roundstage_voice.m4a\"\r\n");
        writer.write("Content-Type: audio/mp4\r\n\r\n");
        writer.flush();

        byte[] buffer = new byte[8192];
        try (BufferedInputStream input = new BufferedInputStream(new FileInputStream(file))) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
        }
        output.write("\r\n".getBytes(StandardCharsets.UTF_8));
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
}
