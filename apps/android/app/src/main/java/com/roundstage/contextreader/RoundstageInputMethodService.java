package com.roundstage.contextreader;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.io.File;
import java.util.Locale;

public final class RoundstageInputMethodService extends InputMethodService {
    private static final String TAG = "RoundstageVoice";
    private static final boolean USE_CLOUD_VOICE_TRANSCRIPTION = true;
    private static final int COLOR_PANEL = Color.rgb(251, 250, 247);
    private static final int COLOR_INK = Color.rgb(24, 32, 27);
    private static final int COLOR_MUTED = Color.rgb(122, 129, 125);
    private static final int COLOR_GREEN = Color.rgb(45, 106, 79);
    private static final int COLOR_CORAL = Color.rgb(217, 108, 74);
    private static final int COLOR_LINE = Color.rgb(220, 225, 217);

    private EditText draftEditor;
    private TextView logText;
    private LinearLayout inlineKeyboard;
    private LinearLayout logPanel;
    private Button generateButton;
    private Button refineButton;
    private Button voiceButton;
    private Button keyboardButton;
    private Button logButton;
    private final View[] personaCards = new View[Persona.values().length];
    private final TextView[] personaLabels = new TextView[Persona.values().length];
    private Persona selectedPersona = Persona.WORK;
    private String candidateText = "";
    private String currentEditorPackageName = "";
    private String editorStatusHint = "";
    private String modelInputLog = "";
    private String modelOutputLog = "";
    private String contextStatusLog = "";
    private String voiceDebugLog = "";
    private boolean isSensitiveField;
    private boolean isPolishing;
    private boolean isListeningForVoice;
    private boolean isWaitingForVoiceResult;
    private boolean isTranscribingVoice;
    private boolean isInlineKeyboardVisible;
    private boolean isLogOpen;
    private SpeechRecognizer speechRecognizer;
    private MediaRecorder voiceRecorder;
    private File voiceAudioFile;
    private String latestVoiceInstruction = "";
    private int voiceRecognitionSessionId;
    private int voiceRmsLogCount;

    @Override
    public View onCreateInputView() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(COLOR_PANEL);

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(dp(10), dp(8), dp(10), dp(8));
        root.addView(main, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        LinearLayout personaBar = new LinearLayout(this);
        personaBar.setOrientation(LinearLayout.HORIZONTAL);
        personaBar.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView personaScroll = horizontalScroller();
        personaScroll.addView(personaBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(38)
        ));
        main.addView(personaScroll, matchWrap());

        for (Persona persona : Persona.values()) {
            addPersonaButton(personaBar, persona);
        }

        LinearLayout actionBar = new LinearLayout(this);
        actionBar.setOrientation(LinearLayout.HORIZONTAL);
        actionBar.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView actionScroll = horizontalScroller();
        actionScroll.addView(actionBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(38)
        ));
        LinearLayout.LayoutParams actionScrollParams = matchWrap();
        actionScrollParams.topMargin = dp(6);
        main.addView(actionScroll, actionScrollParams);

        generateButton = compactButton("生成", COLOR_CORAL);
        generateButton.setOnClickListener(view -> generateCurrentDraft());
        actionBar.addView(generateButton, fixedButtonParams(58));

        refineButton = compactButton("润色", COLOR_GREEN);
        refineButton.setOnClickListener(view -> refineCurrentDraft());
        actionBar.addView(refineButton, fixedButtonParams(58));

        voiceButton = compactButton("语音", COLOR_GREEN);
        voiceButton.setOnClickListener(view -> toggleVoiceInstructionInput());
        actionBar.addView(voiceButton, fixedButtonParams(54));

        keyboardButton = compactButton("键盘", COLOR_GREEN);
        keyboardButton.setOnClickListener(view -> setInlineKeyboardVisible(!isInlineKeyboardVisible));
        actionBar.addView(keyboardButton, fixedButtonParams(54));

        draftEditor = new EditText(this);
        draftEditor.setTextSize(16);
        draftEditor.setTextColor(COLOR_INK);
        draftEditor.setHintTextColor(COLOR_MUTED);
        draftEditor.setGravity(Gravity.TOP | Gravity.START);
        draftEditor.setSingleLine(false);
        draftEditor.setMinLines(4);
        draftEditor.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        draftEditor.setShowSoftInputOnFocus(false);
        draftEditor.setBackground(roundedBackground(Color.WHITE, COLOR_LINE, 1, 8));
        draftEditor.setPadding(dp(10), dp(8), dp(10), dp(8));
        draftEditor.setHint("生成文本");
        LinearLayout.LayoutParams draftParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(156)
        );
        draftParams.topMargin = dp(7);
        main.addView(draftEditor, draftParams);

        inlineKeyboard = new LinearLayout(this);
        inlineKeyboard.setOrientation(LinearLayout.VERTICAL);
        inlineKeyboard.setPadding(0, dp(6), 0, 0);
        main.addView(inlineKeyboard, matchWrap());
        buildInlineKeyboard();
        setInlineKeyboardVisible(false);

        buildFloatingLog(root);
        refreshKeyboard();
        return root;
    }

    @Override
    public void onDestroy() {
        releaseSpeechRecognizer();
        releaseVoiceRecorder();
        super.onDestroy();
    }

    @Override
    public void onStartInput(EditorInfo attribute, boolean restarting) {
        super.onStartInput(attribute, restarting);
        candidateText = "";
        editorStatusHint = "";
        contextStatusLog = "";
        currentEditorPackageName = attribute == null || attribute.packageName == null
                ? ""
                : attribute.packageName;
        isSensitiveField = isSensitiveInput(attribute);
        if (isSensitiveField) {
            if (draftEditor != null) {
                setEditorText("");
                draftEditor.setHint("敏感输入框已暂停");
            }
            refreshKeyboard();
            return;
        }
        requestFreshScreenContext("ime_start_input");
        loadCurrentInputIntoEditor();
        refreshKeyboard();
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        requestFreshScreenContext("ime_start_input_view");
        loadCurrentInputIntoEditor();
        refreshKeyboard();
    }

    private void addPersonaButton(LinearLayout parent, Persona persona) {
        boolean selected = persona == selectedPersona;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(5), dp(4), dp(5), dp(4));
        card.setClickable(true);
        card.setFocusable(true);
        card.setBackground(personaCardBackground(selected));
        card.setOnClickListener(view -> {
            selectedPersona = persona;
            updatePersonaButtons();
            refreshKeyboard();
        });

        ImageView avatar = new ImageView(this);
        avatar.setImageResource(persona.imageResId);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(avatar, new LinearLayout.LayoutParams(dp(24), dp(24)));

        TextView label = text(personaTitle(persona), 12, selected ? Color.WHITE : COLOR_INK, true);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setIncludeFontPadding(false);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        labelParams.leftMargin = dp(4);
        card.addView(label, labelParams);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(34)
        );
        params.rightMargin = dp(5);
        parent.addView(card, params);
        personaCards[persona.ordinal()] = card;
        personaLabels[persona.ordinal()] = label;
    }

    private void buildInlineKeyboard() {
        addKeyboardRow(new String[]{"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"});
        addKeyboardRow(new String[]{"a", "s", "d", "f", "g", "h", "j", "k", "l"});
        addKeyboardRow(new String[]{"z", "x", "c", "v", "b", "n", "m", "⌫"});
        addKeyboardRow(new String[]{"，", "。", "！", "？", "、", "←", "→", "↵", "粘贴"});

        LinearLayout spaceRow = new LinearLayout(this);
        spaceRow.setOrientation(LinearLayout.HORIZONTAL);
        addKey(spaceRow, "清空", 1.1f);
        addKey(spaceRow, "空格", 3f);
        addKey(spaceRow, "收起", 1.1f);
        inlineKeyboard.addView(spaceRow, keyRowParams());
    }

    private void addKeyboardRow(String[] labels) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (String label : labels) {
            addKey(row, label, 1f);
        }
        inlineKeyboard.addView(row, keyRowParams());
    }

    private void addKey(LinearLayout row, String label, float weight) {
        Button key = compactButton(label, Color.WHITE);
        key.setTextColor(COLOR_INK);
        key.setTextSize(label.length() > 2 ? 13 : 16);
        key.setBackground(roundedBackground(Color.WHITE, COLOR_LINE, 1, 7));
        key.setOnClickListener(view -> handleKey(label));
        if ("⌫".equals(label)) {
            key.setOnLongClickListener(view -> {
                clearEditor();
                return true;
            });
        }

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(42), weight);
        params.rightMargin = dp(5);
        row.addView(key, params);
    }

    private LinearLayout.LayoutParams keyRowParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)
        );
        params.topMargin = dp(4);
        return params;
    }

    private void buildFloatingLog(FrameLayout root) {
        logPanel = new LinearLayout(this);
        logPanel.setOrientation(LinearLayout.VERTICAL);
        logPanel.setPadding(dp(10), dp(8), dp(10), dp(8));
        logPanel.setBackground(roundedBackground(Color.WHITE, COLOR_LINE, 1, 8));

        LinearLayout logHeader = new LinearLayout(this);
        logHeader.setOrientation(LinearLayout.HORIZONTAL);
        logHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("Log", 13, COLOR_INK, true);
        logHeader.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button close = compactButton("×", COLOR_MUTED);
        close.setOnClickListener(view -> setLogOpen(false));
        logHeader.addView(close, new LinearLayout.LayoutParams(dp(34), dp(30)));
        logPanel.addView(logHeader, matchWrap());

        logText = text("", 12, COLOR_MUTED, false);
        logText.setLineSpacing(0, 1.12f);
        logText.setTextIsSelectable(true);
        ScrollView logScroll = new ScrollView(this);
        logScroll.addView(logText, matchWrap());
        logPanel.addView(logScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(180)
        ));

        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END
        );
        panelParams.leftMargin = dp(10);
        panelParams.rightMargin = dp(10);
        panelParams.bottomMargin = dp(52);
        root.addView(logPanel, panelParams);

        logButton = compactButton("Log", COLOR_MUTED);
        logButton.setOnClickListener(view -> setLogOpen(!isLogOpen));
        attachDraggableLogButton(root);
        FrameLayout.LayoutParams buttonParams = new FrameLayout.LayoutParams(
                dp(52),
                dp(36),
                Gravity.BOTTOM | Gravity.END
        );
        buttonParams.rightMargin = dp(12);
        buttonParams.bottomMargin = dp(10);
        root.addView(logButton, buttonParams);
        setLogOpen(false);
    }

    private void refreshKeyboard() {
        if (draftEditor == null || logText == null || generateButton == null
                || refineButton == null || voiceButton == null || keyboardButton == null) {
            return;
        }
        updatePersonaButtons();

        boolean accessibilityEnabled = AccessibilityStatus.isServiceEnabled(this);
        ScreenContextSnapshot rawSnapshot = accessibilityEnabled
                ? ScreenContextStore.loadForPackage(this, currentEditorPackageName)
                : null;
        ScreenContextSnapshot snapshot = usableSnapshot(rawSnapshot);
        String currentInput = readCurrentInput();
        String editorDraft = draftEditor.getText().toString();
        boolean hasDraft = !currentInput.trim().isEmpty() || !editorDraft.trim().isEmpty();
        boolean hasContext = hasUsableContext(snapshot);
        updateLog(accessibilityEnabled, rawSnapshot, snapshot, currentInput, hasDraft, hasContext);

        if (isSensitiveField) {
            setGenerateEnabled(false);
            setRefineEnabled(false);
            setVoiceEnabled(false);
            setKeyboardEnabled(false);
            return;
        }

        if (isListeningForVoice || isWaitingForVoiceResult || isTranscribingVoice) {
            draftEditor.setHint(isListeningForVoice
                    ? "正在录音语音指示"
                    : isTranscribingVoice ? "正在转写语音" : "正在识别语音");
            setGenerateEnabled(false);
            setRefineEnabled(false);
            setVoiceEnabled(isListeningForVoice);
            setKeyboardEnabled(false);
            return;
        }

        if (isPolishing) {
            draftEditor.setHint("正在生成");
            setGenerateEnabled(false);
            setRefineEnabled(false);
            setVoiceEnabled(false);
            setKeyboardEnabled(false);
            return;
        }

        draftEditor.setHint(editorStatusHint.isEmpty()
                ? (hasContext ? "生成文本" : "输入或生成文本")
                : editorStatusHint);
        setGenerateEnabled(hasDraft || hasContext || accessibilityEnabled);
        setRefineEnabled(hasDraft);
        setVoiceEnabled(true);
        setKeyboardEnabled(true);
    }

    private void updateLog(
            boolean accessibilityEnabled,
            ScreenContextSnapshot rawSnapshot,
            ScreenContextSnapshot usableSnapshot,
            String currentInput,
            boolean hasDraft,
            boolean hasContext
    ) {
        StringBuilder builder = new StringBuilder();
        builder.append("场景：").append(personaTitle(selectedPersona)).append('\n');
        builder.append("无障碍：").append(accessibilityEnabled ? "已开启" : "未开启").append('\n');
        builder.append("输入框 App：").append(currentEditorPackageName.isEmpty() ? "未知" : currentEditorPackageName).append('\n');
        builder.append("输入框：").append(currentInput.trim().isEmpty() ? "空" : limit(currentInput, 80)).append('\n');
        builder.append("生成按钮：")
                .append(generateButtonStatusText(accessibilityEnabled, hasDraft, hasContext))
                .append('\n');
        if (!contextStatusLog.isEmpty()) {
            builder.append("读取状态：").append(contextStatusLog).append('\n');
        }
        builder.append("上下文：");
        if (accessibilityEnabled) {
            if (rawSnapshot == null || rawSnapshot.isEmpty()) {
                builder.append("暂未读取到当前屏幕文字。");
            } else {
                builder.append(ReplyDraftGenerator.summarizeContext(rawSnapshot));
                builder.append('\n').append("上下文来源：").append(contextMeta(rawSnapshot));
                String ignoredReason = contextIgnoredReason(rawSnapshot, usableSnapshot);
                if (!ignoredReason.isEmpty()) {
                    builder.append('\n').append("上下文状态：已忽略，").append(ignoredReason);
                }
            }
        } else {
            builder.append("回到主界面按引导开启后可读取当前屏幕上下文。");
        }
        if (isPolishing) {
            builder.append('\n').append("状态：正在生成");
        } else if (isListeningForVoice) {
            builder.append('\n').append("状态：正在录音语音指示");
        } else if (isTranscribingVoice) {
            builder.append('\n').append("状态：正在转写语音");
        } else if (isWaitingForVoiceResult) {
            builder.append('\n').append("状态：正在识别语音");
        }
        if (!voiceDebugLog.isEmpty()) {
            builder.append("\n\n语音日志：\n").append(voiceDebugLog);
        }
        if (!modelInputLog.isEmpty()) {
            builder.append("\n\n大模型输入：\n").append(modelInputLog);
        }
        if (!modelOutputLog.isEmpty()) {
            builder.append("\n\n大模型输出：\n").append(modelOutputLog);
        }
        logText.setText(builder.toString());
    }

    private String generateButtonStatusText(boolean accessibilityEnabled, boolean hasDraft, boolean hasContext) {
        if (isSensitiveField) {
            return "不可用（敏感输入框）";
        }
        if (isListeningForVoice) {
            return "不可用（正在录音语音指示）";
        }
        if (isWaitingForVoiceResult) {
            return "不可用（正在识别语音）";
        }
        if (isTranscribingVoice) {
            return "不可用（正在转写语音）";
        }
        if (isPolishing) {
            return "不可用（正在生成）";
        }
        if (hasDraft) {
            return "可用（有输入框内容或草稿）";
        }
        if (hasContext) {
            return "可用（有屏幕上下文）";
        }
        if (accessibilityEnabled) {
            return "可用（可尝试读取屏幕上下文）";
        }
        return "不可用（没有草稿，且无障碍服务未开启）";
    }

    private void loadCurrentInputIntoEditor() {
        if (draftEditor == null || isSensitiveField) {
            return;
        }
        setEditorText(readCurrentInput());
    }

    private String readCurrentInput() {
        InputConnection connection = getCurrentInputConnection();
        if (connection == null) {
            return "";
        }

        ExtractedText extracted = connection.getExtractedText(new ExtractedTextRequest(), 0);
        if (extracted != null && extracted.text != null) {
            return extracted.text.toString();
        }

        CharSequence before = connection.getTextBeforeCursor(120, 0);
        CharSequence after = connection.getTextAfterCursor(120, 0);
        return String.valueOf(before == null ? "" : before)
                + String.valueOf(after == null ? "" : after);
    }

    private void generateCurrentDraft() {
        if (isSensitiveField || isPolishing) {
            return;
        }

        String editorDraft = draftEditor == null ? "" : draftEditor.getText().toString();
        String draft = editorDraft.trim().isEmpty() ? readCurrentInput() : editorDraft;

        isPolishing = true;
        editorStatusHint = "正在读取屏幕上下文...";
        contextStatusLog = editorStatusHint;
        draftEditor.setHint(editorStatusHint);
        setGenerateEnabled(false);
        setRefineEnabled(false);
        setKeyboardEnabled(false);
        modelInputLog = "";
        modelOutputLog = "";
        refreshKeyboard();

        requestFreshScreenContext("ime_generate", (snapshot, status) -> runOnImeUi(() -> {
            ScreenContextSnapshot usable = usableSnapshot(snapshot);
            continueGenerateCurrentDraft(draft, usable, status);
        }));
    }

    private void continueGenerateCurrentDraft(
            String draft,
            ScreenContextSnapshot snapshot,
            String contextStatus
    ) {
        if (draft.trim().isEmpty() && !hasUsableContext(snapshot)) {
            isPolishing = false;
            editorStatusHint = AccessibilityStatus.isServiceEnabled(this)
                    ? "没有读到当前微信上下文：" + contextStatus
                    : "无障碍服务未开启，无法读取聊天上下文。";
            modelOutputLog = editorStatusHint;
            refreshKeyboard();
            return;
        }

        contextStatusLog = contextStatus == null ? "" : contextStatus;
        editorStatusHint = "";
        draftEditor.setHint("正在生成");
        modelInputLog = "等待请求...";
        modelOutputLog = "";
        refreshKeyboard();

        LargeModelClient.polish(
                this,
                selectedPersona,
                draft,
                snapshot == null ? "" : snapshot.text,
                new LargeModelClient.Callback() {
                    @Override
                    public void onRequest(String requestJson) {
                        modelInputLog = limitLog(requestJson);
                        refreshKeyboard();
                    }

                    @Override
                    public void onResponse(String responseJson) {
                        modelOutputLog = limitLog(responseJson);
                        refreshKeyboard();
                    }

                    @Override
                    public void onSuccess(String text) {
                        isPolishing = false;
                        candidateText = text.trim();
                        setEditorText(candidateText);
                        replaceCurrentDraft(candidateText);
                        refreshKeyboard();
                    }

                    @Override
                    public void onError(String message) {
                        isPolishing = false;
                        if ("等待请求...".equals(modelInputLog)) {
                            modelInputLog = "未发送请求。";
                        }
                        if (modelOutputLog.isEmpty()) {
                            modelOutputLog = limitLog(message);
                        }
                        candidateText = ReplyDraftGenerator.polishLocally(
                                selectedPersona,
                                draft,
                                snapshot == null ? "" : snapshot.text
                        );
                        if (candidateText.trim().isEmpty()) {
                            draftEditor.setHint(message);
                        } else {
                            setEditorText(candidateText);
                            replaceCurrentDraft(candidateText);
                        }
                        refreshKeyboard();
                    }
                }
        );
    }

    private void refineCurrentDraft() {
        if (isSensitiveField || isPolishing) {
            return;
        }

        String currentInput = readCurrentInput();
        String editorDraft = draftEditor == null ? "" : draftEditor.getText().toString();
        String draft = currentInput.trim().isEmpty() ? editorDraft : currentInput;
        if (draft.trim().isEmpty()) {
            editorStatusHint = "先输入内容再润色";
            draftEditor.setHint(editorStatusHint);
            refreshKeyboard();
            return;
        }

        isPolishing = true;
        editorStatusHint = "正在读取屏幕上下文...";
        contextStatusLog = editorStatusHint;
        draftEditor.setHint(editorStatusHint);
        setGenerateEnabled(false);
        setRefineEnabled(false);
        setKeyboardEnabled(false);
        modelInputLog = "";
        modelOutputLog = "";
        refreshKeyboard();

        requestFreshScreenContext("ime_refine", (snapshot, status) -> runOnImeUi(() -> {
            ScreenContextSnapshot usable = usableSnapshot(snapshot);
            continueRefineCurrentDraft(draft, usable, status);
        }));
    }

    private void toggleVoiceInstructionInput() {
        if (isListeningForVoice) {
            stopVoiceListening();
            return;
        }
        startVoiceListening();
    }

    private void startVoiceListening() {
        resetVoiceDebugLog();
        logVoice("startVoiceListening: sensitive=" + isSensitiveField + ", polishing=" + isPolishing);
        if (isSensitiveField || isPolishing) {
            logVoice("startVoiceListening ignored");
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            logVoice("missing RECORD_AUDIO permission");
            editorStatusHint = "请先授权麦克风，再点语音";
            refreshKeyboard();
            Intent intent = new Intent(this, VoicePermissionActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            return;
        }
        if (USE_CLOUD_VOICE_TRANSCRIPTION) {
            startCloudVoiceRecording();
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            logVoice("SpeechRecognizer.isRecognitionAvailable=false");
            editorStatusHint = "系统语音识别不可用";
            refreshKeyboard();
            return;
        }

        releaseSpeechRecognizer();
        latestVoiceInstruction = "";
        isWaitingForVoiceResult = false;
        final int sessionId = ++voiceRecognitionSessionId;
        logVoice("create recognizer session=" + sessionId);
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {
                logVoice("onReadyForSpeech session=" + sessionId + " params=" + bundleKeySummary(params));
                editorStatusHint = "正在听语音指示";
                refreshKeyboard();
            }

            @Override
            public void onBeginningOfSpeech() {
                logVoice("onBeginningOfSpeech session=" + sessionId);
                editorStatusHint = "正在听语音指示";
                refreshKeyboard();
            }

            @Override
            public void onRmsChanged(float rmsdB) {
                if (rmsdB > 1.5f && voiceRmsLogCount < 8) {
                    voiceRmsLogCount++;
                    logVoice("onRmsChanged session=" + sessionId + " rms=" + rmsdB);
                }
            }

            @Override
            public void onBufferReceived(byte[] buffer) {
                logVoice("onBufferReceived session=" + sessionId + " bytes=" + (buffer == null ? 0 : buffer.length));
            }

            @Override
            public void onEndOfSpeech() {
                logVoice("onEndOfSpeech session=" + sessionId + " latest=" + quotedForLog(latestVoiceInstruction));
                markWaitingForVoiceResult(sessionId);
            }

            @Override
            public void onError(int error) {
                isListeningForVoice = false;
                isWaitingForVoiceResult = false;
                String instruction = currentVoiceInstruction();
                logVoice("onError session=" + sessionId
                        + " code=" + error
                        + " text=" + speechErrorText(error)
                        + " fallbackInstruction=" + quotedForLog(instruction));
                releaseSpeechRecognizer();
                if (!instruction.isEmpty()
                        && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                        && error != SpeechRecognizer.ERROR_NETWORK
                        && error != SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                    runVoiceInstructionGeneration(instruction);
                    return;
                }
                editorStatusHint = speechErrorText(error);
                modelOutputLog = editorStatusHint;
                refreshKeyboard();
            }

            @Override
            public void onResults(Bundle results) {
                isListeningForVoice = false;
                isWaitingForVoiceResult = false;
                String instruction = bestSpeechResult(results);
                logVoice("onResults session=" + sessionId
                        + " bundle=" + bundleKeySummary(results)
                        + " result=" + quotedForLog(instruction));
                if (instruction.trim().isEmpty()) {
                    instruction = currentVoiceInstruction();
                    logVoice("onResults fallback latest=" + quotedForLog(instruction));
                }
                releaseSpeechRecognizer();
                if (instruction.trim().isEmpty()) {
                    editorStatusHint = "没有识别到语音指示";
                    refreshKeyboard();
                    return;
                }
                runVoiceInstructionGeneration(instruction);
            }

            @Override
            public void onPartialResults(Bundle partialResults) {
                String partial = bestSpeechResult(partialResults);
                logVoice("onPartialResults session=" + sessionId
                        + " bundle=" + bundleKeySummary(partialResults)
                        + " partial=" + quotedForLog(partial));
                if (!partial.trim().isEmpty()) {
                    latestVoiceInstruction = partial.trim();
                    setEditorText(partial);
                    editorStatusHint = "正在听语音指示";
                    refreshKeyboard();
                }
            }

            @Override
            public void onEvent(int eventType, Bundle params) {
                logVoice("onEvent session=" + sessionId
                        + " type=" + eventType
                        + " params=" + bundleKeySummary(params));
            }
        });

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.SIMPLIFIED_CHINESE.toLanguageTag());
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "请说出生成回复的指示");
        logVoice("recognizer intent language=" + Locale.SIMPLIFIED_CHINESE.toLanguageTag()
                + ", partialResults=true");

        try {
            isListeningForVoice = true;
            isWaitingForVoiceResult = false;
            editorStatusHint = "正在启动语音识别";
            modelInputLog = "";
            modelOutputLog = "";
            refreshKeyboard();
            speechRecognizer.startListening(intent);
            logVoice("startListening called session=" + sessionId);
        } catch (Exception error) {
            isListeningForVoice = false;
            releaseSpeechRecognizer();
            logVoice("startListening exception=" + error.getClass().getSimpleName()
                    + ": " + error.getMessage());
            editorStatusHint = "语音识别启动失败：" + error.getMessage();
            refreshKeyboard();
        }
    }

    private void stopVoiceListening() {
        if (voiceRecorder != null || voiceAudioFile != null) {
            stopCloudVoiceRecording();
            return;
        }
        logVoice("stopVoiceListening session=" + voiceRecognitionSessionId
                + " latest=" + quotedForLog(latestVoiceInstruction));
        if (speechRecognizer != null) {
            speechRecognizer.stopListening();
            logVoice("stopListening called");
        } else {
            logVoice("stopListening skipped: recognizer=null");
        }
        markWaitingForVoiceResult(voiceRecognitionSessionId);
    }

    private void startCloudVoiceRecording() {
        releaseSpeechRecognizer();
        releaseVoiceRecorder();
        latestVoiceInstruction = "";
        isWaitingForVoiceResult = false;
        isTranscribingVoice = false;
        int sessionId = ++voiceRecognitionSessionId;
        try {
            File file = File.createTempFile("roundstage_voice_", ".m4a", getCacheDir());
            MediaRecorder recorder = new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioSamplingRate(44100);
            recorder.setAudioEncodingBitRate(96000);
            recorder.setOutputFile(file.getAbsolutePath());
            recorder.prepare();
            recorder.start();

            voiceRecorder = recorder;
            voiceAudioFile = file;
            isListeningForVoice = true;
            editorStatusHint = "正在录音语音指示";
            modelInputLog = "";
            modelOutputLog = "";
            logVoice("cloud recording started session=" + sessionId
                    + " file=" + file.getAbsolutePath());
            refreshKeyboard();
        } catch (Exception error) {
            isListeningForVoice = false;
            releaseVoiceRecorder();
            editorStatusHint = "录音启动失败：" + error.getMessage();
            logVoice("cloud recording start exception=" + error.getClass().getSimpleName()
                    + ": " + error.getMessage());
            refreshKeyboard();
        }
    }

    private void stopCloudVoiceRecording() {
        int sessionId = voiceRecognitionSessionId;
        File file = voiceAudioFile;
        logVoice("stopCloudVoiceRecording session=" + sessionId
                + " file=" + (file == null ? "null" : file.getAbsolutePath()));
        try {
            if (voiceRecorder != null) {
                voiceRecorder.stop();
            }
        } catch (RuntimeException error) {
            logVoice("voiceRecorder.stop exception=" + error.getClass().getSimpleName()
                    + ": " + error.getMessage());
        } finally {
            releaseVoiceRecorder();
        }

        isListeningForVoice = false;
        if (file == null || !file.exists() || file.length() <= 0L) {
            editorStatusHint = "录音文件为空，请重试。";
            logVoice("cloud recording empty file");
            refreshKeyboard();
            return;
        }

        isTranscribingVoice = true;
        editorStatusHint = "正在转写语音";
        logVoice("cloud recording stopped bytes=" + file.length());
        refreshKeyboard();

        VoiceTranscriptionClient.transcribe(this, file, new VoiceTranscriptionClient.Callback() {
            @Override
            public void onRequest(String message) {
                logVoice("asr onRequest " + message);
                modelInputLog = limitLog(message);
                refreshKeyboard();
            }

            @Override
            public void onResponse(String responseJson) {
                logVoice("asr onResponse " + quotedForLog(responseJson));
                modelOutputLog = limitLog(responseJson);
                refreshKeyboard();
            }

            @Override
            public void onSuccess(String text) {
                isTranscribingVoice = false;
                latestVoiceInstruction = text == null ? "" : text.trim();
                deleteVoiceFile(file);
                logVoice("asr onSuccess text=" + quotedForLog(latestVoiceInstruction));
                if (latestVoiceInstruction.isEmpty()) {
                    editorStatusHint = "没有识别到语音指示";
                    refreshKeyboard();
                    return;
                }
                setEditorText(latestVoiceInstruction);
                editorStatusHint = "语音识别完成：" + limit(latestVoiceInstruction, 40);
                modelInputLog = "语音识别完成：\n" + latestVoiceInstruction;
                refreshKeyboard();
                runVoiceInstructionGeneration(latestVoiceInstruction);
            }

            @Override
            public void onError(String message) {
                isTranscribingVoice = false;
                deleteVoiceFile(file);
                editorStatusHint = message == null || message.trim().isEmpty()
                        ? "语音转写失败"
                        : message;
                modelOutputLog = limitLog(editorStatusHint);
                logVoice("asr onError " + quotedForLog(editorStatusHint));
                refreshKeyboard();
            }
        });
    }

    private void markWaitingForVoiceResult(int sessionId) {
        if (sessionId != voiceRecognitionSessionId) {
            logVoice("markWaiting ignored oldSession=" + sessionId
                    + " current=" + voiceRecognitionSessionId);
            return;
        }
        isListeningForVoice = false;
        isWaitingForVoiceResult = true;
        editorStatusHint = "正在识别语音";
        logVoice("waitingForResult session=" + sessionId
                + " latest=" + quotedForLog(latestVoiceInstruction));
        refreshKeyboard();
        scheduleVoiceResultFallback(sessionId);
    }

    private void scheduleVoiceResultFallback(int sessionId) {
        if (draftEditor == null) {
            return;
        }
        draftEditor.postDelayed(() -> {
            if (sessionId != voiceRecognitionSessionId
                    || !isWaitingForVoiceResult
                    || isListeningForVoice
                    || isPolishing) {
                logVoice("fallback skipped session=" + sessionId
                        + " current=" + voiceRecognitionSessionId
                        + " waiting=" + isWaitingForVoiceResult
                        + " listening=" + isListeningForVoice
                        + " polishing=" + isPolishing);
                return;
            }
            String instruction = currentVoiceInstruction();
            isWaitingForVoiceResult = false;
            releaseSpeechRecognizer();
            logVoice("fallback fired session=" + sessionId
                    + " instruction=" + quotedForLog(instruction));
            if (instruction.isEmpty()) {
                editorStatusHint = "没有识别到语音指示";
                refreshKeyboard();
                return;
            }
            runVoiceInstructionGeneration(instruction);
        }, 1600L);
    }

    private void runVoiceInstructionGeneration(String instruction) {
        logVoice("runVoiceInstructionGeneration instruction=" + quotedForLog(instruction));
        if (isSensitiveField || isPolishing) {
            logVoice("runVoiceInstructionGeneration ignored: sensitive="
                    + isSensitiveField + ", polishing=" + isPolishing);
            return;
        }

        String currentInput = readCurrentInput();
        setEditorText(instruction);
        isPolishing = true;
        editorStatusHint = "正在发送给大模型生成回复...";
        contextStatusLog = "正在读取屏幕上下文...";
        modelInputLog = "语音识别内容：\n" + instruction + "\n\n下一步：正在读取屏幕上下文并发送给大模型。";
        modelOutputLog = "";
        refreshKeyboard();

        requestFreshScreenContext("ime_voice_instruction", (snapshot, status) -> runOnImeUi(() -> {
            ScreenContextSnapshot usable = usableSnapshot(snapshot);
            logVoice("screenContext complete status=" + status
                    + ", usable=" + (usable != null && !usable.isEmpty()));
            continueVoiceInstructionGeneration(instruction, currentInput, usable, status);
        }));
    }

    private void continueVoiceInstructionGeneration(
            String instruction,
            String draft,
            ScreenContextSnapshot snapshot,
            String contextStatus
    ) {
        contextStatusLog = contextStatus == null ? "" : contextStatus;
        editorStatusHint = "正在发送给大模型生成回复...";
        draftEditor.setHint(editorStatusHint);
        modelInputLog = "语音识别内容：\n" + instruction
                + "\n\n屏幕上下文状态：\n" + contextStatusLog
                + "\n\n下一步：正在发送给大模型生成回复。";
        modelOutputLog = "";
        logVoice("call model instruction=" + quotedForLog(instruction)
                + ", draftLength=" + (draft == null ? 0 : draft.length())
                + ", contextLength=" + (snapshot == null || snapshot.text == null ? 0 : snapshot.text.length()));
        refreshKeyboard();

        LargeModelClient.generateFromVoiceInstruction(
                this,
                selectedPersona,
                instruction,
                draft,
                snapshot == null ? "" : snapshot.text,
                new LargeModelClient.Callback() {
                    @Override
                    public void onRequest(String requestJson) {
                        logVoice("model onRequest length=" + (requestJson == null ? 0 : requestJson.length()));
                        modelInputLog = limitLog(requestJson);
                        refreshKeyboard();
                    }

                    @Override
                    public void onResponse(String responseJson) {
                        logVoice("model onResponse length=" + (responseJson == null ? 0 : responseJson.length()));
                        modelOutputLog = limitLog(responseJson);
                        refreshKeyboard();
                    }

                    @Override
                    public void onSuccess(String text) {
                        logVoice("model onSuccess text=" + quotedForLog(text));
                        isPolishing = false;
                        candidateText = text.trim();
                        setEditorText(candidateText);
                        replaceCurrentDraft(candidateText);
                        refreshKeyboard();
                    }

                    @Override
                    public void onError(String message) {
                        logVoice("model onError message=" + quotedForLog(message));
                        isPolishing = false;
                        if ("等待请求...".equals(modelInputLog)) {
                            modelInputLog = "未发送请求。语音指示：" + instruction;
                        }
                        if (modelOutputLog.isEmpty()) {
                            modelOutputLog = limitLog(message);
                        }
                        candidateText = ReplyDraftGenerator.polishLocally(
                                selectedPersona,
                                instruction,
                                snapshot == null ? "" : snapshot.text
                        );
                        if (candidateText.trim().isEmpty()) {
                            draftEditor.setHint(message);
                        } else {
                            setEditorText(candidateText);
                            replaceCurrentDraft(candidateText);
                        }
                        refreshKeyboard();
                    }
                }
        );
    }

    private void continueRefineCurrentDraft(
            String draft,
            ScreenContextSnapshot snapshot,
            String contextStatus
    ) {
        contextStatusLog = contextStatus == null ? "" : contextStatus;
        editorStatusHint = "";
        draftEditor.setHint("正在润色");
        modelInputLog = "等待请求...";
        modelOutputLog = "";
        refreshKeyboard();

        LargeModelClient.refine(
                this,
                selectedPersona,
                draft,
                snapshot == null ? "" : snapshot.text,
                new LargeModelClient.Callback() {
                    @Override
                    public void onRequest(String requestJson) {
                        modelInputLog = limitLog(requestJson);
                        refreshKeyboard();
                    }

                    @Override
                    public void onResponse(String responseJson) {
                        modelOutputLog = limitLog(responseJson);
                        refreshKeyboard();
                    }

                    @Override
                    public void onSuccess(String text) {
                        isPolishing = false;
                        candidateText = text.trim();
                        setEditorText(candidateText);
                        replaceCurrentDraft(candidateText);
                        refreshKeyboard();
                    }

                    @Override
                    public void onError(String message) {
                        isPolishing = false;
                        if ("等待请求...".equals(modelInputLog)) {
                            modelInputLog = "未发送请求。";
                        }
                        if (modelOutputLog.isEmpty()) {
                            modelOutputLog = limitLog(message);
                        }
                        candidateText = ReplyDraftGenerator.polishLocally(
                                selectedPersona,
                                draft,
                                snapshot == null ? "" : snapshot.text
                        );
                        if (candidateText.trim().isEmpty()) {
                            draftEditor.setHint(message);
                        } else {
                            setEditorText(candidateText);
                            replaceCurrentDraft(candidateText);
                        }
                        refreshKeyboard();
                    }
                }
        );
    }

    private void replaceCurrentDraft(String text) {
        String nextText = text == null ? "" : text;
        InputConnection connection = getCurrentInputConnection();
        if (connection == null) {
            return;
        }

        ExtractedText extracted = connection.getExtractedText(new ExtractedTextRequest(), 0);
        if (extracted == null || extracted.text == null || extracted.text.length() == 0) {
            if (!nextText.isEmpty()) {
                connection.commitText(nextText, 1);
            }
            return;
        }

        connection.beginBatchEdit();
        try {
            connection.setSelection(0, extracted.text.length());
            connection.commitText(nextText, 1);
        } finally {
            connection.endBatchEdit();
        }
    }

    private void handleKey(String label) {
        if (isSensitiveField || draftEditor == null) {
            return;
        }

        switch (label) {
            case "⌫":
                deleteEditorText();
                break;
            case "←":
                moveEditorCursor(-1);
                break;
            case "→":
                moveEditorCursor(1);
                break;
            case "↵":
                insertEditorText("\n");
                break;
            case "空格":
                insertEditorText(" ");
                break;
            case "清空":
                clearEditor();
                break;
            case "收起":
                setInlineKeyboardVisible(false);
                break;
            case "粘贴":
                pasteClipboardText();
                break;
            default:
                insertEditorText(label);
                break;
        }
    }

    private void insertEditorText(String value) {
        editorStatusHint = "";
        Editable editable = draftEditor.getText();
        int start = Math.max(0, draftEditor.getSelectionStart());
        int end = Math.max(0, draftEditor.getSelectionEnd());
        int min = Math.min(start, end);
        int max = Math.max(start, end);
        editable.replace(min, max, value);
        draftEditor.setSelection(min + value.length());
        syncEditorToInput();
    }

    private void deleteEditorText() {
        editorStatusHint = "";
        Editable editable = draftEditor.getText();
        int start = Math.max(0, draftEditor.getSelectionStart());
        int end = Math.max(0, draftEditor.getSelectionEnd());
        int min = Math.min(start, end);
        int max = Math.max(start, end);
        if (min != max) {
            editable.delete(min, max);
            draftEditor.setSelection(min);
        } else if (min > 0) {
            editable.delete(min - 1, min);
            draftEditor.setSelection(min - 1);
        }
        syncEditorToInput();
    }

    private void moveEditorCursor(int delta) {
        int cursor = draftEditor.getSelectionStart();
        if (cursor < 0) {
            cursor = draftEditor.length();
        }
        int next = Math.max(0, Math.min(draftEditor.length(), cursor + delta));
        draftEditor.setSelection(next);
    }

    private void clearEditor() {
        editorStatusHint = "";
        setEditorText("");
        syncEditorToInput();
    }

    private void pasteClipboardText() {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        if (clipboard == null || !clipboard.hasPrimaryClip()) {
            return;
        }
        ClipData clipData = clipboard.getPrimaryClip();
        if (clipData == null || clipData.getItemCount() == 0) {
            return;
        }
        CharSequence text = clipData.getItemAt(0).coerceToText(this);
        if (text != null && text.length() > 0) {
            insertEditorText(text.toString());
        }
    }

    private void syncEditorToInput() {
        if (draftEditor == null || isSensitiveField) {
            return;
        }
        replaceCurrentDraft(draftEditor.getText().toString());
        candidateText = draftEditor.getText().toString().trim();
        refreshKeyboard();
    }

    private void setEditorText(String text) {
        if (draftEditor == null) {
            return;
        }
        editorStatusHint = "";
        String value = text == null ? "" : text;
        draftEditor.setText(value);
        draftEditor.setSelection(draftEditor.length());
    }

    private void setInlineKeyboardVisible(boolean visible) {
        isInlineKeyboardVisible = visible;
        if (inlineKeyboard != null) {
            inlineKeyboard.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
        if (keyboardButton != null) {
            keyboardButton.setText(visible ? "收起" : "键盘");
        }
        if (draftEditor != null) {
            ViewGroup.LayoutParams params = draftEditor.getLayoutParams();
            params.height = dp(visible ? 96 : 156);
            draftEditor.setLayoutParams(params);
        }
    }

    private void setLogOpen(boolean open) {
        isLogOpen = open;
        if (logPanel != null) {
            logPanel.setVisibility(open ? View.VISIBLE : View.GONE);
        }
        if (logButton != null) {
            logButton.setText(open ? "×" : "Log");
        }
    }

    private void attachDraggableLogButton(FrameLayout root) {
        final float[] downRawX = new float[1];
        final float[] downRawY = new float[1];
        final float[] startX = new float[1];
        final float[] startY = new float[1];
        final boolean[] moved = new boolean[1];

        logButton.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX[0] = event.getRawX();
                    downRawY[0] = event.getRawY();
                    startX[0] = view.getX();
                    startY[0] = view.getY();
                    moved[0] = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - downRawX[0];
                    float dy = event.getRawY() - downRawY[0];
                    if (Math.abs(dx) > dp(4) || Math.abs(dy) > dp(4)) {
                        moved[0] = true;
                    }
                    int maxX = Math.max(0, root.getWidth() - view.getWidth() - dp(8));
                    int maxY = Math.max(0, root.getHeight() - view.getHeight() - dp(8));
                    view.setX(Math.max(dp(8), Math.min(maxX, startX[0] + dx)));
                    view.setY(Math.max(dp(8), Math.min(maxY, startY[0] + dy)));
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved[0]) {
                        view.performClick();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    return true;
                default:
                    return false;
            }
        });
    }

    private void updatePersonaButtons() {
        for (Persona persona : Persona.values()) {
            boolean selected = persona == selectedPersona;
            View card = personaCards[persona.ordinal()];
            if (card != null) {
                card.setBackground(personaCardBackground(selected));
            }
            TextView label = personaLabels[persona.ordinal()];
            if (label != null) {
                label.setText(personaTitle(persona));
                label.setTextColor(selected ? Color.WHITE : COLOR_INK);
            }
        }
    }

    private String personaTitle(Persona persona) {
        return PersonaSettingsStore.load(this, persona).title;
    }

    private GradientDrawable personaCardBackground(boolean selected) {
        return roundedBackground(
                selected ? COLOR_GREEN : Color.WHITE,
                selected ? COLOR_GREEN : COLOR_LINE,
                1,
                8
        );
    }

    private void setGenerateEnabled(boolean enabled) {
        generateButton.setEnabled(enabled);
        generateButton.setAlpha(enabled ? 1f : 0.45f);
    }

    private void setRefineEnabled(boolean enabled) {
        refineButton.setEnabled(enabled);
        refineButton.setAlpha(enabled ? 1f : 0.45f);
    }

    private void setVoiceEnabled(boolean enabled) {
        voiceButton.setEnabled(enabled);
        voiceButton.setAlpha(enabled ? 1f : 0.45f);
        voiceButton.setText(isListeningForVoice ? "停止" : isTranscribingVoice ? "转写" : "语音");
    }

    private void setKeyboardEnabled(boolean enabled) {
        keyboardButton.setEnabled(enabled);
        keyboardButton.setAlpha(enabled ? 1f : 0.45f);
    }

    private boolean hasUsableContext(ScreenContextSnapshot snapshot) {
        return snapshot != null && !snapshot.isEmpty();
    }

    private void requestFreshScreenContext(String trigger) {
        if (!AccessibilityStatus.isServiceEnabled(this) || currentEditorPackageName.isEmpty()) {
            return;
        }
        RoundstageAccessibilityService.requestCaptureForPackage(trigger, currentEditorPackageName);
    }

    private void requestFreshScreenContext(
            String trigger,
            RoundstageAccessibilityService.CaptureCallback callback
    ) {
        if (!AccessibilityStatus.isServiceEnabled(this) || currentEditorPackageName.isEmpty()) {
            callback.onComplete(ScreenContextSnapshot.EMPTY, "无障碍服务未开启或当前输入框 App 未知。");
            return;
        }
        RoundstageAccessibilityService.requestCaptureForPackage(
                trigger,
                currentEditorPackageName,
                callback
        );
    }

    private void runOnImeUi(Runnable runnable) {
        if (draftEditor == null) {
            return;
        }
        draftEditor.post(runnable);
    }

    private String bestSpeechResult(Bundle results) {
        if (results == null) {
            return "";
        }
        ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches == null || matches.isEmpty()) {
            return "";
        }
        return matches.get(0) == null ? "" : matches.get(0).trim();
    }

    private String currentVoiceInstruction() {
        return latestVoiceInstruction == null
                ? ""
                : latestVoiceInstruction.replaceAll("\\s+", " ").trim();
    }

    private void resetVoiceDebugLog() {
        voiceDebugLog = "";
        voiceRmsLogCount = 0;
    }

    private void logVoice(String message) {
        String clean = message == null ? "" : message.replaceAll("\\s+", " ").trim();
        Log.d(TAG, clean);
        if (clean.isEmpty()) {
            return;
        }
        String next = voiceDebugLog.isEmpty()
                ? clean
                : voiceDebugLog + "\n" + clean;
        voiceDebugLog = limitLog(next);
    }

    private String bundleKeySummary(Bundle bundle) {
        if (bundle == null) {
            return "null";
        }
        return bundle.keySet().toString();
    }

    private String quotedForLog(String value) {
        String clean = value == null ? "" : value.replaceAll("\\s+", " ").trim();
        if (clean.length() > 160) {
            clean = clean.substring(0, 160) + "...";
        }
        return "\"" + clean + "\"";
    }

    private void releaseSpeechRecognizer() {
        if (speechRecognizer == null) {
            return;
        }
        logVoice("releaseSpeechRecognizer");
        speechRecognizer.destroy();
        speechRecognizer = null;
    }

    private void releaseVoiceRecorder() {
        if (voiceRecorder == null) {
            return;
        }
        try {
            voiceRecorder.reset();
        } catch (RuntimeException ignored) {
        }
        voiceRecorder.release();
        voiceRecorder = null;
    }

    private void deleteVoiceFile(File file) {
        if (file != null && file.exists() && !file.delete()) {
            logVoice("delete voice file failed path=" + file.getAbsolutePath());
        }
        if (voiceAudioFile == file) {
            voiceAudioFile = null;
        }
    }

    private String speechErrorText(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO:
                return "语音录制失败，请重试。";
            case SpeechRecognizer.ERROR_CLIENT:
                return "语音识别被取消。";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "没有麦克风权限，请先授权。";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "语音识别网络异常，请重试。";
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "没有识别到语音指示。";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "语音识别正忙，请稍后再试。";
            case SpeechRecognizer.ERROR_SERVER:
                return "语音识别服务异常，请重试。";
            case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS:
                return "语音识别请求过于频繁，请稍后再试。";
            default:
                return "语音识别失败：" + error;
        }
    }

    private ScreenContextSnapshot usableSnapshot(ScreenContextSnapshot snapshot) {
        if (snapshot == null || snapshot.isEmpty()) {
            return null;
        }
        if (!currentEditorPackageName.isEmpty()
                && !snapshot.packageName.isEmpty()
                && !currentEditorPackageName.equals(snapshot.packageName)) {
            return null;
        }
        return snapshot;
    }

    private String contextIgnoredReason(ScreenContextSnapshot rawSnapshot, ScreenContextSnapshot usableSnapshot) {
        if (rawSnapshot == null || rawSnapshot.isEmpty() || usableSnapshot != null) {
            return "";
        }
        if (!currentEditorPackageName.isEmpty()
                && !rawSnapshot.packageName.isEmpty()
                && !currentEditorPackageName.equals(rawSnapshot.packageName)) {
            String source = rawSnapshot.appLabel.isEmpty() ? rawSnapshot.packageName : rawSnapshot.appLabel;
            return "来源 " + source + "，不是当前输入框 App。";
        }
        return "没有可用文本。";
    }

    private String contextMeta(ScreenContextSnapshot snapshot) {
        StringBuilder builder = new StringBuilder();
        String source = snapshot.appLabel.isEmpty() ? snapshot.packageName : snapshot.appLabel;
        builder.append(source.isEmpty() ? "未知" : source);
        String age = contextAgeText(snapshot.capturedAtMillis);
        if (!age.isEmpty()) {
            builder.append(" · ").append(age);
        }
        if (!snapshot.trigger.isEmpty()) {
            builder.append(" · ").append(snapshot.trigger);
        }
        return builder.toString();
    }

    private String contextAgeText(long capturedAtMillis) {
        if (capturedAtMillis <= 0L) {
            return "";
        }
        long ageMillis = Math.max(0L, System.currentTimeMillis() - capturedAtMillis);
        long seconds = ageMillis / 1000L;
        if (seconds < 2L) {
            return "刚刚";
        }
        if (seconds < 60L) {
            return seconds + "秒前";
        }
        long minutes = seconds / 60L;
        if (minutes < 60L) {
            return minutes + "分钟前";
        }
        long hours = minutes / 60L;
        if (hours < 24L) {
            return hours + "小时前";
        }
        return (hours / 24L) + "天前";
    }

    private boolean isSensitiveInput(EditorInfo info) {
        if (info == null) {
            return false;
        }
        int inputClass = info.inputType & InputType.TYPE_MASK_CLASS;
        int variation = info.inputType & InputType.TYPE_MASK_VARIATION;
        if (inputClass == InputType.TYPE_CLASS_TEXT) {
            return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                    || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
        }
        if (inputClass == InputType.TYPE_CLASS_NUMBER) {
            return variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        }
        return false;
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView textView = new TextView(this);
        textView.setText(value);
        textView.setTextSize(sp);
        textView.setTextColor(color);
        textView.setIncludeFontPadding(true);
        if (bold) {
            textView.setTypeface(textView.getTypeface(), android.graphics.Typeface.BOLD);
        }
        return textView;
    }

    private Button compactButton(String label, int color) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(12);
        button.setTextColor(Color.WHITE);
        button.setAllCaps(false);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setMinimumHeight(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(4), 0, dp(4), 0);
        button.setBackground(roundedBackground(color, color, 1, 7));
        return button;
    }

    private HorizontalScrollView horizontalScroller() {
        HorizontalScrollView scrollView = new HorizontalScrollView(this);
        scrollView.setHorizontalScrollBarEnabled(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scrollView.setFillViewport(false);
        return scrollView;
    }

    private LinearLayout.LayoutParams fixedButtonParams(int widthDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(widthDp), dp(34));
        params.leftMargin = dp(5);
        return params;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private GradientDrawable roundedBackground(int color, int strokeColor, int strokeDp, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setStroke(dp(strokeDp), strokeColor);
        return drawable;
    }

    private String limit(String value, int maxLength) {
        String clean = value == null ? "" : value.replaceAll("\\s+", " ").trim();
        if (clean.length() <= maxLength) {
            return clean;
        }
        return clean.substring(0, maxLength) + "...";
    }

    private String limitLog(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "";
        }
        String clean = value.trim();
        if (clean.length() <= 1800) {
            return clean;
        }
        return clean.substring(0, 1800) + "\n...";
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
