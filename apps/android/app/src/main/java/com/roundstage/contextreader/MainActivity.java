package com.roundstage.contextreader;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Date;

public final class MainActivity extends Activity {
    private static final int REQUEST_RECORD_AUDIO = 7001;
    private static final int COLOR_PAPER = Color.rgb(251, 250, 247);
    private static final int COLOR_PANEL = Color.WHITE;
    private static final int COLOR_INK = Color.rgb(24, 32, 27);
    private static final int COLOR_MUTED = Color.rgb(122, 129, 125);
    private static final int COLOR_GREEN = Color.rgb(45, 106, 79);
    private static final int COLOR_CORAL = Color.rgb(217, 108, 74);
    private static final String SILICONFLOW_ENDPOINT = "https://api.siliconflow.cn/v1/chat/completions";
    private static final String DEEPSEEK_FLASH_MODEL = "deepseek-ai/DeepSeek-V4-Flash";
    private static final String DEEPSEEK_V32_MODEL = "deepseek-ai/DeepSeek-V3.2";
    private static final String QWEN_VISION_MODEL = "Qwen/Qwen3-VL-32B-Instruct";
    private static final String DEEPSEEK_VL2_MODEL = "deepseek-ai/deepseek-vl2";

    private TextView statusText;
    private TextView accessibilityBadgeText;
    private TextView accessibilityGuideText;
    private TextView inputMethodStatusText;
    private TextView voicePermissionStatusText;
    private TextView consentText;
    private TextView sourceText;
    private TextView capturedAtText;
    private TextView contextText;
    private EditText modelEndpointInput;
    private EditText modelNameInput;
    private EditText visionModelNameInput;
    private EditText modelApiKeyInput;
    private final EditText[] personaTitleInputs = new EditText[Persona.values().length];
    private final EditText[] personaPromptInputs = new EditText[Persona.values().length];
    private Button settingsButton;
    private Button inputMethodPickerButton;
    private Button voicePermissionButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(getString(R.string.app_name));
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        refreshSnapshot();
    }

    private void buildUi() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(false);
        scrollView.setBackgroundColor(COLOR_PAPER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(22), dp(20), dp(28));
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        scrollView.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        TextView title = text("Roundstage", 30, COLOR_INK, true);
        root.addView(title, matchWrap());

        TextView subtitle = text("安卓输入法 + 屏幕上下文", 16, COLOR_GREEN, true);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle, matchWrap());

        LinearLayout disclosure = panel();
        disclosure.addView(text("显著说明", 18, COLOR_INK, true), matchWrap());
        TextView disclosureBody = text(
                "Roundstage 是一个输入法。输入法负责在当前输入框插入候选回复；无障碍服务负责在你手动开启后读取当前屏幕上可访问的可见文字和控件描述，用于生成不同场景下的回复上下文。它不会读取密码节点，不会自动发送消息，也不会上传或长期保存聊天内容。",
                15,
                COLOR_MUTED,
                false
        );
        disclosureBody.setLineSpacing(0, 1.15f);
        disclosureBody.setPadding(0, dp(8), 0, 0);
        disclosure.addView(disclosureBody, matchWrap());

        consentText = text("", 14, COLOR_MUTED, false);
        consentText.setPadding(0, dp(10), 0, 0);
        disclosure.addView(consentText, matchWrap());

        Button consentButton = button("我理解并同意", COLOR_GREEN);
        consentButton.setOnClickListener(view -> {
            ConsentStore.acceptAccessibilityDisclosure(this);
            refreshStatus();
            Toast.makeText(this, "已确认说明", Toast.LENGTH_SHORT).show();
        });
        disclosure.addView(consentButton, matchWrapWithTop(10));
        root.addView(disclosure, matchWrapWithTop(0));

        LinearLayout statusPanel = panel();
        LinearLayout accessibilityHeader = new LinearLayout(this);
        accessibilityHeader.setOrientation(LinearLayout.HORIZONTAL);
        accessibilityHeader.setGravity(Gravity.CENTER_VERTICAL);

        statusText = text("", 17, COLOR_INK, true);
        accessibilityHeader.addView(statusText, new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        ));

        accessibilityBadgeText = text("", 13, Color.WHITE, true);
        accessibilityBadgeText.setGravity(Gravity.CENTER);
        accessibilityBadgeText.setMinWidth(dp(68));
        accessibilityBadgeText.setPadding(dp(10), dp(5), dp(10), dp(5));
        accessibilityHeader.addView(accessibilityBadgeText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        statusPanel.addView(accessibilityHeader, matchWrap());

        accessibilityGuideText = text("", 14, COLOR_MUTED, false);
        accessibilityGuideText.setLineSpacing(0, 1.12f);
        statusPanel.addView(accessibilityGuideText, matchWrapWithTop(6));

        settingsButton = button("打开无障碍设置", COLOR_GREEN);
        settingsButton.setOnClickListener(view -> openAccessibilitySettings());
        statusPanel.addView(settingsButton, matchWrapWithTop(12));

        inputMethodStatusText = text("", 17, COLOR_INK, true);
        inputMethodStatusText.setPadding(0, dp(14), 0, 0);
        statusPanel.addView(inputMethodStatusText, matchWrap());

        Button inputMethodSettingsButton = button("启用 Roundstage 输入法", COLOR_GREEN);
        inputMethodSettingsButton.setOnClickListener(view -> openInputMethodSettings());
        statusPanel.addView(inputMethodSettingsButton, matchWrapWithTop(12));

        inputMethodPickerButton = button("切换到 Roundstage 键盘", COLOR_CORAL);
        inputMethodPickerButton.setOnClickListener(view -> showInputMethodPicker());
        statusPanel.addView(inputMethodPickerButton, matchWrapWithTop(8));

        Button mockWeChatButton = button("打开微信测试场景", COLOR_GREEN);
        mockWeChatButton.setOnClickListener(view -> openMockWeChat());
        statusPanel.addView(mockWeChatButton, matchWrapWithTop(8));

        Button appSettingsButton = button("打开应用设置", COLOR_MUTED);
        appSettingsButton.setOnClickListener(view -> openAppSettings());
        statusPanel.addView(appSettingsButton, matchWrapWithTop(8));

        voicePermissionStatusText = text("", 17, COLOR_INK, true);
        voicePermissionStatusText.setPadding(0, dp(14), 0, 0);
        statusPanel.addView(voicePermissionStatusText, matchWrap());

        voicePermissionButton = button("授权语音输入", COLOR_CORAL);
        voicePermissionButton.setOnClickListener(view -> requestVoicePermission());
        statusPanel.addView(voicePermissionButton, matchWrapWithTop(8));
        root.addView(statusPanel, matchWrapWithTop(12));

        LinearLayout modelPanel = panel();
        modelPanel.addView(text("大模型设置", 18, COLOR_INK, true), matchWrap());
        TextView modelNote = text(
                "Debug 包已内置硅基流动 OpenAI-compatible 接口。回复模型负责生成可发送文本；截图识别模型必须支持图片输入，用于把无障碍截图转成屏幕上下文。",
                14,
                COLOR_MUTED,
                false
        );
        modelNote.setLineSpacing(0, 1.12f);
        modelNote.setPadding(0, dp(8), 0, dp(8));
        modelPanel.addView(modelNote, matchWrap());

        ModelSettingsStore.Settings modelSettings = ModelSettingsStore.load(this);
        modelEndpointInput = input("接口地址", modelSettings.endpoint, false);
        modelPanel.addView(modelEndpointInput, matchWrapWithTop(6));

        modelNameInput = input("模型名", modelSettings.model, false);
        modelPanel.addView(modelNameInput, matchWrapWithTop(8));

        visionModelNameInput = input("截图识别模型（需支持多模态）", modelSettings.visionModel, false);
        modelPanel.addView(visionModelNameInput, matchWrapWithTop(8));

        modelApiKeyInput = input("API Key", modelSettings.apiKey, true);
        modelPanel.addView(modelApiKeyInput, matchWrapWithTop(8));

        TextView presetLabel = text("回复模型预设", 14, COLOR_INK, true);
        presetLabel.setPadding(0, dp(8), 0, 0);
        modelPanel.addView(presetLabel, matchWrap());

        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        Button deepSeekFlashButton = button("DeepSeek V4 Flash", COLOR_GREEN);
        deepSeekFlashButton.setOnClickListener(view -> applyModelPreset(SILICONFLOW_ENDPOINT, DEEPSEEK_FLASH_MODEL));
        presetRow.addView(deepSeekFlashButton, new LinearLayout.LayoutParams(0, dp(44), 1f));

        Button deepSeekProButton = button("DeepSeek V3.2", COLOR_CORAL);
        deepSeekProButton.setOnClickListener(view -> applyModelPreset(SILICONFLOW_ENDPOINT, DEEPSEEK_V32_MODEL));
        LinearLayout.LayoutParams proParams = new LinearLayout.LayoutParams(0, dp(44), 1f);
        proParams.leftMargin = dp(8);
        presetRow.addView(deepSeekProButton, proParams);
        modelPanel.addView(presetRow, matchWrapWithTop(6));

        TextView visionPresetLabel = text("截图识别模型预设", 14, COLOR_INK, true);
        visionPresetLabel.setPadding(0, dp(8), 0, 0);
        modelPanel.addView(visionPresetLabel, matchWrap());

        LinearLayout visionPresetRow = new LinearLayout(this);
        visionPresetRow.setOrientation(LinearLayout.HORIZONTAL);
        Button qwenVisionButton = button("Qwen3-VL 32B", COLOR_GREEN);
        qwenVisionButton.setOnClickListener(view -> applyVisionModelPreset(QWEN_VISION_MODEL));
        visionPresetRow.addView(qwenVisionButton, new LinearLayout.LayoutParams(0, dp(44), 1f));

        Button deepSeekVl2Button = button("DeepSeek VL2", COLOR_MUTED);
        deepSeekVl2Button.setOnClickListener(view -> applyVisionModelPreset(DEEPSEEK_VL2_MODEL));
        LinearLayout.LayoutParams vl2Params = new LinearLayout.LayoutParams(0, dp(44), 1f);
        vl2Params.leftMargin = dp(8);
        visionPresetRow.addView(deepSeekVl2Button, vl2Params);
        modelPanel.addView(visionPresetRow, matchWrapWithTop(6));

        Button saveModelButton = button("保存大模型设置", COLOR_GREEN);
        saveModelButton.setOnClickListener(view -> saveModelSettings());
        modelPanel.addView(saveModelButton, matchWrapWithTop(10));
        root.addView(modelPanel, matchWrapWithTop(12));

        LinearLayout personaPanel = panel();
        personaPanel.addView(text("场景模板", 18, COLOR_INK, true), matchWrap());
        TextView personaNote = text(
                "这里可以自定义输入法顶部场景按钮的标题，以及发送给大模型的场景要求。保存后，键盘里的按钮标题和生成回复的 prompt 会一起更新。",
                14,
                COLOR_MUTED,
                false
        );
        personaNote.setLineSpacing(0, 1.12f);
        personaNote.setPadding(0, dp(8), 0, dp(8));
        personaPanel.addView(personaNote, matchWrap());

        for (Persona persona : Persona.values()) {
            PersonaSettingsStore.Settings settings = PersonaSettingsStore.load(this, persona);
            TextView personaTitle = text(persona.defaultTitle, 15, COLOR_INK, true);
            personaTitle.setPadding(0, dp(8), 0, 0);
            personaPanel.addView(personaTitle, matchWrap());

            EditText titleInput = singleLineInput("按钮标题", settings.title);
            personaPanel.addView(titleInput, matchWrapWithTop(6));
            personaTitleInputs[persona.ordinal()] = titleInput;

            EditText promptInput = multiLineInput("场景要求 Prompt", settings.prompt);
            personaPanel.addView(promptInput, matchWrapWithTop(8));
            personaPromptInputs[persona.ordinal()] = promptInput;
        }

        Button savePersonaButton = button("保存场景模板", COLOR_GREEN);
        savePersonaButton.setOnClickListener(view -> savePersonaSettings());
        personaPanel.addView(savePersonaButton, matchWrapWithTop(10));

        Button resetPersonaButton = button("恢复默认模板", COLOR_MUTED);
        resetPersonaButton.setOnClickListener(view -> resetPersonaSettings());
        personaPanel.addView(resetPersonaButton, matchWrapWithTop(8));
        root.addView(personaPanel, matchWrapWithTop(12));

        LinearLayout contextPanel = panel();
        contextPanel.addView(text("最近一次屏幕上下文", 18, COLOR_INK, true), matchWrap());

        sourceText = text("", 14, COLOR_MUTED, false);
        sourceText.setPadding(0, dp(8), 0, 0);
        contextPanel.addView(sourceText, matchWrap());

        capturedAtText = text("", 14, COLOR_MUTED, false);
        contextPanel.addView(capturedAtText, matchWrap());

        contextText = text("", 17, COLOR_INK, false);
        contextText.setTextIsSelectable(true);
        contextText.setLineSpacing(0, 1.18f);
        contextText.setPadding(0, dp(14), 0, dp(10));
        contextPanel.addView(contextText, matchWrap());

        Button refreshButton = button("刷新预览", COLOR_GREEN);
        refreshButton.setOnClickListener(view -> refreshSnapshot());
        contextPanel.addView(refreshButton, matchWrapWithTop(8));

        Button copyButton = button("复制上下文", COLOR_CORAL);
        copyButton.setOnClickListener(view -> copySnapshot());
        contextPanel.addView(copyButton, matchWrapWithTop(8));

        Button clearButton = button("清空本地快照", COLOR_MUTED);
        clearButton.setOnClickListener(view -> {
            ScreenContextStore.clear(this);
            refreshSnapshot();
            Toast.makeText(this, "已清空", Toast.LENGTH_SHORT).show();
        });
        contextPanel.addView(clearButton, matchWrapWithTop(8));
        root.addView(contextPanel, matchWrapWithTop(12));

        setContentView(scrollView);
    }

    private void refreshStatus() {
        boolean enabled = AccessibilityStatus.isServiceEnabled(this);
        boolean consented = ConsentStore.hasAcceptedAccessibilityDisclosure(this);
        statusText.setText(enabled ? "无障碍服务：已开启" : "无障碍服务：未开启");
        statusText.setTextColor(enabled ? COLOR_GREEN : COLOR_CORAL);
        setStatusBadge(enabled ? "已开启" : "未开启", enabled ? COLOR_GREEN : COLOR_CORAL);
        if (enabled && consented) {
            accessibilityGuideText.setText("状态正常：切到微信或其他应用停留片刻，Roundstage 会读取当前屏幕上可访问的可见文字作为本地上下文。");
            settingsButton.setText("查看无障碍设置");
        } else if (enabled) {
            accessibilityGuideText.setText("服务已开启。继续使用前请先阅读上方显著说明，并点击“我理解并同意”。");
            settingsButton.setText("先确认用途说明");
        } else if (consented) {
            accessibilityGuideText.setText("未检测到 Roundstage Context Reader。点击下方按钮，在系统无障碍设置中找到该服务并开启。");
            settingsButton.setText("去开启无障碍服务");
        } else {
            accessibilityGuideText.setText("开启前请先阅读上方显著说明，并点击“我理解并同意”。");
            settingsButton.setText("先确认用途说明");
        }
        boolean imeEnabled = InputMethodStatus.isEnabled(this);
        boolean imeSelected = InputMethodStatus.isSelected(this);
        inputMethodStatusText.setText(imeSelected ? "输入法状态：已选中" : imeEnabled ? "输入法状态：已启用，未选中" : "输入法状态：未启用");
        inputMethodStatusText.setTextColor(imeSelected ? COLOR_GREEN : COLOR_CORAL);
        inputMethodPickerButton.setEnabled(imeEnabled);
        inputMethodPickerButton.setAlpha(imeEnabled ? 1f : 0.45f);
        boolean voiceGranted = hasVoicePermission();
        voicePermissionStatusText.setText(voiceGranted ? "语音输入：已授权" : "语音输入：未授权麦克风");
        voicePermissionStatusText.setTextColor(voiceGranted ? COLOR_GREEN : COLOR_CORAL);
        voicePermissionButton.setText(voiceGranted ? "重新查看语音权限" : "授权语音输入");
        consentText.setText(consented ? "说明状态：已确认" : "说明状态：请先确认用途说明");
        settingsButton.setEnabled(consented);
        settingsButton.setAlpha(consented ? 1f : 0.45f);
    }

    private void setStatusBadge(String label, int color) {
        accessibilityBadgeText.setText(label);
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(14));
        accessibilityBadgeText.setBackground(background);
    }

    private void refreshSnapshot() {
        ScreenContextSnapshot snapshot = ScreenContextStore.load(this);
        if (snapshot.isEmpty()) {
            sourceText.setText("来源：暂无");
            capturedAtText.setText("时间：暂无");
            contextText.setText("打开无障碍服务后，切到微信或其他应用并停留片刻，再回到这里刷新。");
            return;
        }

        String source = snapshot.appLabel.isEmpty() ? snapshot.packageName : snapshot.appLabel;
        sourceText.setText("来源：" + source + "  " + snapshot.packageName);
        capturedAtText.setText("时间：" + formatTime(snapshot.capturedAtMillis) + "  触发：" + snapshot.trigger);
        contextText.setText(snapshot.text);
    }

    private void copySnapshot() {
        ScreenContextSnapshot snapshot = ScreenContextStore.load(this);
        if (snapshot.isEmpty()) {
            Toast.makeText(this, "还没有可复制的上下文", Toast.LENGTH_SHORT).show();
            return;
        }

        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager == null) {
            Toast.makeText(this, "剪贴板不可用", Toast.LENGTH_SHORT).show();
            return;
        }

        manager.setPrimaryClip(ClipData.newPlainText("Roundstage screen context", snapshot.text));
        Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
    }

    private void openAccessibilitySettings() {
        if (!ConsentStore.hasAcceptedAccessibilityDisclosure(this)) {
            Toast.makeText(this, "请先确认用途说明", Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void openInputMethodSettings() {
        startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
    }

    private void showInputMethodPicker() {
        InputMethodManager manager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager == null) {
            Toast.makeText(this, "输入法管理器不可用", Toast.LENGTH_SHORT).show();
            return;
        }
        manager.showInputMethodPicker();
    }

    private void openMockWeChat() {
        startActivity(new Intent(this, MockWeChatActivity.class));
    }

    private void saveModelSettings() {
        ModelSettingsStore.save(
                this,
                new ModelSettingsStore.Settings(
                        modelEndpointInput.getText().toString(),
                        modelApiKeyInput.getText().toString(),
                        modelNameInput.getText().toString(),
                        visionModelNameInput.getText().toString()
                )
        );
        Toast.makeText(this, "已保存大模型设置", Toast.LENGTH_SHORT).show();
    }

    private void applyModelPreset(String endpoint, String model) {
        modelEndpointInput.setText(endpoint);
        modelNameInput.setText(model);
        Toast.makeText(this, "已选择硅基流动模型 " + model + "，记得填写硅基流动 API Key 并保存。", Toast.LENGTH_SHORT).show();
    }

    private void applyVisionModelPreset(String model) {
        visionModelNameInput.setText(model);
        Toast.makeText(this, "已选择截图识别模型 " + model + "，保存后生效。", Toast.LENGTH_SHORT).show();
    }

    private void savePersonaSettings() {
        for (Persona persona : Persona.values()) {
            EditText titleInput = personaTitleInputs[persona.ordinal()];
            EditText promptInput = personaPromptInputs[persona.ordinal()];
            PersonaSettingsStore.save(
                    this,
                    persona,
                    new PersonaSettingsStore.Settings(
                            titleInput == null ? "" : titleInput.getText().toString(),
                            promptInput == null ? "" : promptInput.getText().toString()
                    )
            );
        }
        Toast.makeText(this, "已保存场景模板", Toast.LENGTH_SHORT).show();
    }

    private void resetPersonaSettings() {
        for (Persona persona : Persona.values()) {
            PersonaSettingsStore.reset(this, persona);
            PersonaSettingsStore.Settings settings = PersonaSettingsStore.load(this, persona);
            EditText titleInput = personaTitleInputs[persona.ordinal()];
            EditText promptInput = personaPromptInputs[persona.ordinal()];
            if (titleInput != null) {
                titleInput.setText(settings.title);
            }
            if (promptInput != null) {
                promptInput.setText(settings.prompt);
            }
        }
        Toast.makeText(this, "已恢复默认模板", Toast.LENGTH_SHORT).show();
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    private boolean hasVoicePermission() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestVoicePermission() {
        if (hasVoicePermission()) {
            openAppSettings();
            return;
        }
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_RECORD_AUDIO);
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_RECORD_AUDIO) {
            return;
        }
        refreshStatus();
        boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        Toast.makeText(this, granted ? "麦克风权限已授权" : "未授权麦克风，语音输入不可用", Toast.LENGTH_SHORT).show();
    }

    private String formatTime(long millis) {
        if (millis <= 0L) {
            return "暂无";
        }
        return DateFormat.format("yyyy-MM-dd HH:mm:ss", new Date(millis)).toString();
    }

    private LinearLayout panel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(14), dp(14), dp(14));
        panel.setBackgroundColor(COLOR_PANEL);
        return panel;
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

    private Button button(String label, int color) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(Color.WHITE);
        button.setTextSize(15);
        button.setAllCaps(false);
        button.setBackgroundColor(color);
        button.setMinHeight(dp(44));
        return button;
    }

    private EditText input(String hint, String value, boolean password) {
        EditText editText = new EditText(this);
        editText.setHint(hint);
        editText.setText(value);
        editText.setTextSize(15);
        editText.setSingleLine(true);
        editText.setTextColor(COLOR_INK);
        editText.setHintTextColor(COLOR_MUTED);
        editText.setPadding(dp(10), 0, dp(10), 0);
        editText.setMinHeight(dp(44));
        editText.setInputType(password
                ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        return editText;
    }

    private EditText singleLineInput(String hint, String value) {
        EditText editText = new EditText(this);
        editText.setHint(hint);
        editText.setText(value);
        editText.setTextSize(15);
        editText.setSingleLine(true);
        editText.setTextColor(COLOR_INK);
        editText.setHintTextColor(COLOR_MUTED);
        editText.setPadding(dp(10), 0, dp(10), 0);
        editText.setMinHeight(dp(44));
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return editText;
    }

    private EditText multiLineInput(String hint, String value) {
        EditText editText = new EditText(this);
        editText.setHint(hint);
        editText.setText(value);
        editText.setTextSize(15);
        editText.setSingleLine(false);
        editText.setMinLines(4);
        editText.setGravity(Gravity.TOP | Gravity.START);
        editText.setTextColor(COLOR_INK);
        editText.setHintTextColor(COLOR_MUTED);
        editText.setPadding(dp(10), dp(8), dp(10), dp(8));
        editText.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return editText;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private LinearLayout.LayoutParams matchWrapWithTop(int topDp) {
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(topDp);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
