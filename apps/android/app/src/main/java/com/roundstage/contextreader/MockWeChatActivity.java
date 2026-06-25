package com.roundstage.contextreader;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public final class MockWeChatActivity extends Activity {
    private static final int COLOR_BACKGROUND = Color.rgb(237, 237, 237);
    private static final int COLOR_BAR = Color.rgb(245, 245, 245);
    private static final int COLOR_INK = Color.rgb(25, 25, 25);
    private static final int COLOR_MUTED = Color.rgb(116, 116, 116);
    private static final int COLOR_LINE = Color.rgb(218, 218, 218);
    private static final int COLOR_THEIR_BUBBLE = Color.WHITE;
    private static final int COLOR_MY_BUBBLE = Color.rgb(149, 236, 105);
    private static final String MOCK_PACKAGE = "com.tencent.mm.mock";
    private static final String MOCK_LABEL = "微信测试";

    private final List<ChatLine> chatLines = new ArrayList<>();
    private LinearLayout messageList;
    private ScrollView messageScroll;
    private EditText input;
    private Button sendButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        seedChat();
        buildUi();
        saveMockContext("mock_wechat_opened");
    }

    @Override
    protected void onResume() {
        super.onResume();
        saveMockContext("mock_wechat_resumed");
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(COLOR_BACKGROUND);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), 0, dp(12), 0);
        topBar.setBackgroundColor(COLOR_BAR);
        root.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(54)
        ));

        Button back = new Button(this);
        back.setText("‹");
        back.setTextSize(28);
        back.setTextColor(COLOR_INK);
        back.setAllCaps(false);
        back.setBackgroundColor(Color.TRANSPARENT);
        back.setOnClickListener(view -> finish());
        topBar.addView(back, new LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout titleBlock = new LinearLayout(this);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        titleBlock.setGravity(Gravity.CENTER);
        TextView title = text("林总", 17, COLOR_INK, true);
        title.setGravity(Gravity.CENTER);
        titleBlock.addView(title, matchWrap());
        TextView subtitle = text("微信测试", 12, COLOR_MUTED, false);
        subtitle.setGravity(Gravity.CENTER);
        titleBlock.addView(subtitle, matchWrap());
        topBar.addView(titleBlock, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView menu = text("···", 20, COLOR_INK, true);
        menu.setGravity(Gravity.CENTER);
        topBar.addView(menu, new LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT));

        messageScroll = new ScrollView(this);
        messageScroll.setFillViewport(true);
        messageScroll.setPadding(0, dp(8), 0, dp(8));
        messageList = new LinearLayout(this);
        messageList.setOrientation(LinearLayout.VERTICAL);
        messageList.setPadding(dp(12), dp(10), dp(12), dp(12));
        messageScroll.addView(messageList, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        root.addView(messageScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        LinearLayout inputBar = new LinearLayout(this);
        inputBar.setOrientation(LinearLayout.HORIZONTAL);
        inputBar.setGravity(Gravity.CENTER_VERTICAL);
        inputBar.setPadding(dp(10), dp(8), dp(10), dp(8));
        inputBar.setBackgroundColor(COLOR_BAR);
        root.addView(inputBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        input = new EditText(this);
        input.setHint("发消息");
        input.setSingleLine(false);
        input.setMaxLines(3);
        input.setTextSize(16);
        input.setTextColor(COLOR_INK);
        input.setHintTextColor(COLOR_MUTED);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setBackground(rounded(Color.WHITE, COLOR_LINE, 6));
        input.setPadding(dp(12), dp(8), dp(12), dp(8));
        input.setOnFocusChangeListener((view, hasFocus) -> {
            if (hasFocus) {
                saveMockContext("mock_wechat_input_focused");
            }
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                sendButton.setEnabled(s.toString().trim().length() > 0);
                sendButton.setAlpha(sendButton.isEnabled() ? 1f : 0.45f);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        inputBar.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        sendButton = new Button(this);
        sendButton.setText("发送");
        sendButton.setTextSize(14);
        sendButton.setTextColor(Color.WHITE);
        sendButton.setAllCaps(false);
        sendButton.setBackgroundColor(Color.rgb(7, 193, 96));
        sendButton.setEnabled(false);
        sendButton.setAlpha(0.45f);
        sendButton.setOnClickListener(view -> sendCurrentMessage());
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(dp(70), dp(42));
        sendParams.leftMargin = dp(8);
        inputBar.addView(sendButton, sendParams);

        setContentView(root);
        renderMessages();
        input.requestFocus();
        input.postDelayed(() -> {
            InputMethodManager manager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (manager != null) {
                manager.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
            }
        }, 250);
    }

    private void seedChat() {
        chatLines.clear();
        chatLines.add(new ChatLine("林总", "这个方案今天下午能不能给我一个确定版本？客户那边催得比较紧。", false));
        chatLines.add(new ChatLine("我", "我还在看，感觉有几个点没完全确认。", true));
        chatLines.add(new ChatLine("林总", "先别等太久，至少给一个可以同步给客户的说法。", false));
        chatLines.add(new ChatLine("林总", "你看能不能先给我一版稳一点的回复？", false));
    }

    private void renderMessages() {
        messageList.removeAllViews();
        TextView time = text("14:26", 12, COLOR_MUTED, false);
        time.setGravity(Gravity.CENTER);
        messageList.addView(time, matchWrap());

        for (ChatLine line : chatLines) {
            addMessageBubble(line);
        }

        messageScroll.post(() -> messageScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void addMessageBubble(ChatLine line) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(line.mine ? Gravity.RIGHT : Gravity.LEFT);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rowParams.topMargin = dp(12);

        TextView name = text(line.sender, 12, COLOR_MUTED, false);
        row.addView(name, wrap());

        TextView bubble = text(line.text, 16, COLOR_INK, false);
        bubble.setLineSpacing(0, 1.12f);
        bubble.setPadding(dp(12), dp(8), dp(12), dp(8));
        bubble.setBackground(rounded(line.mine ? COLOR_MY_BUBBLE : COLOR_THEIR_BUBBLE, Color.TRANSPARENT, 8));
        bubble.setMaxWidth(getResources().getDisplayMetrics().widthPixels - dp(112));
        LinearLayout.LayoutParams bubbleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        bubbleParams.topMargin = dp(4);
        row.addView(bubble, bubbleParams);
        messageList.addView(row, rowParams);
    }

    private void sendCurrentMessage() {
        String value = input.getText().toString().trim();
        if (value.isEmpty()) {
            return;
        }

        chatLines.add(new ChatLine("我", value, true));
        input.setText("");
        renderMessages();
        saveMockContext("mock_wechat_message_sent");
    }

    private void saveMockContext(String trigger) {
        ScreenContextStore.save(
                this,
                new ScreenContextSnapshot(
                        MOCK_PACKAGE,
                        MOCK_LABEL,
                        System.currentTimeMillis(),
                        trigger,
                        buildContextText()
                )
        );
    }

    private String buildContextText() {
        StringBuilder builder = new StringBuilder();
        builder.append("微信测试聊天：林总 与 我");
        for (ChatLine line : chatLines) {
            builder.append('\n').append(line.sender).append("：").append(line.text);
        }
        return builder.toString();
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView textView = new TextView(this);
        textView.setText(value);
        textView.setTextSize(sp);
        textView.setTextColor(color);
        textView.setIncludeFontPadding(true);
        if (bold) {
            textView.setTypeface(textView.getTypeface(), Typeface.BOLD);
        }
        return textView;
    }

    private GradientDrawable rounded(int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fillColor);
        drawable.setCornerRadius(dp(radiusDp));
        if (strokeColor != Color.TRANSPARENT) {
            drawable.setStroke(dp(1), strokeColor);
        }
        return drawable;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class ChatLine {
        final String sender;
        final String text;
        final boolean mine;

        ChatLine(String sender, String text, boolean mine) {
            this.sender = sender;
            this.text = text;
            this.mine = mine;
        }
    }
}
