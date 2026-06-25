package com.roundstage.contextreader;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class RoundstageAccessibilityService extends AccessibilityService {
    private static final long MIN_CAPTURE_INTERVAL_MS = 700L;
    private static final long FRESH_CAPTURE_TOLERANCE_MS = 100L;
    private static final int MULTI_OCR_MAX_SCREENS = 3;
    private static final int MAX_MULTI_OCR_TEXT_CHARS = 6000;
    private static final long OCR_SCROLL_DURATION_MS = 260L;
    private static final long OCR_SCROLL_SETTLE_MS = 650L;
    private static final String WECHAT_PACKAGE = "com.tencent.mm";
    private static final ExecutorService OCR_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Set<String> PACKAGE_DENYLIST = new HashSet<>(Arrays.asList(
            "com.roundstage.contextreader",
            "com.android.systemui",
            "com.android.settings",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller"
    ));

    private long lastCaptureElapsed;
    private int lastTextHash;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static RoundstageAccessibilityService activeService;

    interface CaptureCallback {
        void onComplete(ScreenContextSnapshot snapshot, String status);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) {
            return;
        }

        long now = SystemClock.elapsedRealtime();
        if (now - lastCaptureElapsed < MIN_CAPTURE_INTERVAL_MS) {
            return;
        }
        lastCaptureElapsed = now;

        CharSequence packageName = event.getPackageName();
        String preferredPackage = packageName == null ? "" : packageName.toString();
        if (shouldSkipPackage(preferredPackage)) {
            return;
        }

        String trigger = eventTypeName(event.getEventType());
        if (captureEventSource(event, trigger, preferredPackage)) {
            return;
        }
        captureActiveWindow(trigger, preferredPackage);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        activeService = this;
        captureActiveWindow("service_connected", "");
    }

    @Override
    public void onDestroy() {
        if (activeService == this) {
            activeService = null;
        }
        super.onDestroy();
    }

    @Override
    public void onInterrupt() {
    }

    static boolean requestCaptureForPackage(String trigger, String preferredPackage) {
        return requestCaptureForPackage(trigger, preferredPackage, null);
    }

    static boolean requestCaptureForPackage(String trigger, String preferredPackage, CaptureCallback callback) {
        RoundstageAccessibilityService service = activeService;
        if (service == null) {
            if (callback != null) {
                callback.onComplete(ScreenContextSnapshot.EMPTY, "无障碍服务未连接，无法截图识别。");
            }
            return false;
        }
        String packageName = preferredPackage == null ? "" : preferredPackage;
        if (callback != null && shouldForceMultiOcr(trigger, packageName)) {
            service.captureWithOcr(trigger, packageName, callback, true);
            return true;
        }

        long requestStartedAt = System.currentTimeMillis();
        service.captureActiveWindow(trigger, packageName);
        ScreenContextSnapshot snapshot = ScreenContextStore.loadForPackage(service, packageName);
        if (isFreshRequestSnapshot(snapshot, requestStartedAt)) {
            if (callback != null) {
                callback.onComplete(snapshot, "已读取本次无障碍上下文。");
            }
            return true;
        }
        if (callback != null) {
            service.captureWithOcr(trigger, packageName, callback, false);
        }
        return true;
    }

    private static boolean isFreshRequestSnapshot(ScreenContextSnapshot snapshot, long requestStartedAt) {
        return snapshot != null
                && !snapshot.isEmpty()
                && snapshot.capturedAtMillis >= requestStartedAt - FRESH_CAPTURE_TOLERANCE_MS;
    }

    private static boolean shouldForceMultiOcr(String trigger, String packageName) {
        return WECHAT_PACKAGE.equals(packageName)
                && trigger != null
                && (trigger.startsWith("ime_generate") || trigger.startsWith("ime_refine"));
    }

    private boolean captureEventSource(AccessibilityEvent event, String trigger, String preferredPackage) {
        AccessibilityNodeInfo source = event.getSource();
        if (source == null) {
            return false;
        }

        try {
            CharSequence sourcePackage = source.getPackageName();
            String packageName = sourcePackage == null ? "" : sourcePackage.toString();
            if (!preferredPackage.isEmpty() && !preferredPackage.equals(packageName)) {
                return false;
            }
            return trySaveRoot(source, trigger + "_source");
        } finally {
            source.recycle();
        }
    }

    private void captureActiveWindow(String trigger, String preferredPackage) {
        if (captureFromWindows(trigger, preferredPackage, true)
                || captureFromWindows(trigger, preferredPackage, false)) {
            return;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            return;
        }

        try {
            trySaveRoot(root, trigger);
        } finally {
            root.recycle();
        }
    }

    private boolean captureFromWindows(String trigger, String preferredPackage, boolean preferredOnly) {
        List<AccessibilityWindowInfo> windows = getWindows();
        if (windows == null || windows.isEmpty()) {
            return false;
        }

        for (AccessibilityWindowInfo window : windows) {
            AccessibilityNodeInfo root = window.getRoot();
            if (root == null) {
                continue;
            }

            try {
                CharSequence rootPackage = root.getPackageName();
                String packageName = rootPackage == null ? "" : rootPackage.toString();
                if (preferredOnly && !preferredPackage.equals(packageName)) {
                    continue;
                }
                if (trySaveRoot(root, trigger)) {
                    return true;
                }
            } finally {
                root.recycle();
            }
        }
        return false;
    }

    private boolean trySaveRoot(AccessibilityNodeInfo root, String trigger) {
        CharSequence rootPackage = root.getPackageName();
        String packageName = rootPackage == null ? "" : rootPackage.toString();
        if (shouldSkipPackage(packageName)) {
            return false;
        }

        ScreenTextExtractor.ExtractionResult result = ScreenTextExtractor.extract(root);
        String text = result.text.trim();
        int textHash = (packageName + "\n" + text).hashCode();
        if (text.isEmpty() || textHash == lastTextHash) {
            return false;
        }

        lastTextHash = textHash;
        ScreenContextStore.save(
                this,
                new ScreenContextSnapshot(
                        packageName,
                        labelForPackage(packageName),
                        System.currentTimeMillis(),
                        result.sawPasswordNode ? trigger + " password_nodes_skipped" : trigger,
                        text
                )
        );
        return true;
    }

    private void captureWithOcr(String trigger, String preferredPackage, CaptureCallback callback) {
        captureWithOcr(trigger, preferredPackage, callback, true);
    }

    private void captureWithOcr(
            String trigger,
            String preferredPackage,
            CaptureCallback callback,
            boolean multiScreen
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            callback.onComplete(ScreenContextSnapshot.EMPTY, "当前 Android 版本不支持无障碍截图。");
            return;
        }

        if (!multiScreen) {
            captureSingleOcrText(trigger, (ocrText, status) -> {
                if (ocrText == null || ocrText.trim().isEmpty()) {
                    callback.onComplete(ScreenContextSnapshot.EMPTY, status);
                    return;
                }
                String packageName = preferredPackage == null ? "" : preferredPackage;
                ScreenContextSnapshot snapshot = new ScreenContextSnapshot(
                        packageName,
                        labelForPackage(packageName),
                        System.currentTimeMillis(),
                        trigger + "_vision",
                        ocrText
                );
                ScreenContextStore.save(this, snapshot);
                callback.onComplete(snapshot, "已通过截图视觉模型读取上下文。");
            });
            return;
        }

        new MultiOcrSession(trigger, preferredPackage, callback).start();
    }

    private void captureSingleOcrText(String trigger, OcrTextCallback callback) {
        takeScreenshot(Display.DEFAULT_DISPLAY, OCR_EXECUTOR, new TakeScreenshotCallback() {
            @Override
            public void onSuccess(ScreenshotResult screenshotResult) {
                Bitmap bitmap = null;
                Bitmap ocrBitmap = null;
                HardwareBuffer hardwareBuffer = screenshotResult.getHardwareBuffer();
                try {
                    Bitmap wrapped = Bitmap.wrapHardwareBuffer(hardwareBuffer, screenshotResult.getColorSpace());
                    if (wrapped == null) {
                        callback.onComplete("", "截图失败：无法创建 Bitmap。");
                        return;
                    }

                    bitmap = wrapped.copy(Bitmap.Config.ARGB_8888, false);
                    if (bitmap == null) {
                        callback.onComplete("", "截图失败：无法复制 Bitmap。");
                        return;
                    }
                    ocrBitmap = cropAboveInputMethod(bitmap);
                    runVisionTextRecognition(trigger, ocrBitmap, callback);
                } catch (Throwable error) {
                    callback.onComplete("", "截图视觉识别异常：" + error.getMessage());
                } finally {
                    if (hardwareBuffer != null) {
                        hardwareBuffer.close();
                    }
                    if (bitmap != null && bitmap != ocrBitmap) {
                        bitmap.recycle();
                    }
                }
            }

            @Override
            public void onFailure(int errorCode) {
                callback.onComplete("", "截图失败，错误码：" + errorCode);
            }
        });
    }

    private void runVisionTextRecognition(
            String trigger,
            Bitmap bitmap,
            OcrTextCallback callback
    ) {
        LargeModelClient.extractTextFromScreenshot(this, bitmap, new LargeModelClient.Callback() {
            @Override
            public void onSuccess(String text) {
                try {
                    String ocrText = cleanOcrText(text);
                    if (ocrText.trim().isEmpty()) {
                        callback.onComplete("", "视觉模型没有识别到可用文字。");
                        return;
                    }

                    callback.onComplete(ocrText, "已通过视觉模型读取第 " + trigger + " 屏。");
                } finally {
                    bitmap.recycle();
                }
            }

            @Override
            public void onError(String message) {
                try {
                    callback.onComplete("", message == null || message.trim().isEmpty()
                            ? "视觉模型识别失败。"
                            : message);
                } finally {
                    bitmap.recycle();
                }
            }
        });
    }

    private final class MultiOcrSession {
        private final String trigger;
        private final String preferredPackage;
        private final CaptureCallback callback;
        private final ArrayList<String> pages = new ArrayList<>();
        private String lastStatus = "";
        private int capturedScreens;
        private int scrollsPerformed;
        private boolean finished;

        MultiOcrSession(String trigger, String preferredPackage, CaptureCallback callback) {
            this.trigger = trigger == null ? "manual" : trigger;
            this.preferredPackage = preferredPackage == null ? "" : preferredPackage;
            this.callback = callback;
        }

        void start() {
            captureCurrentPage();
        }

        private void captureCurrentPage() {
            int screenNumber = capturedScreens + 1;
            captureSingleOcrText(String.valueOf(screenNumber), (ocrText, status) -> {
                if (finished) {
                    return;
                }
                lastStatus = status;
                if (ocrText != null && !ocrText.trim().isEmpty()) {
                    pages.add(ocrText);
                }
                capturedScreens++;
                if (capturedScreens >= MULTI_OCR_MAX_SCREENS) {
                    restoreAndFinish();
                    return;
                }
                scrollForMoreContext();
            });
        }

        private void scrollForMoreContext() {
            boolean dispatched = dispatchChatScroll(true, new GestureResultCallback() {
                @Override
                public void onCompleted(GestureDescription gestureDescription) {
                    scrollsPerformed++;
                    mainHandler.postDelayed(MultiOcrSession.this::captureCurrentPage, OCR_SCROLL_SETTLE_MS);
                }

                @Override
                public void onCancelled(GestureDescription gestureDescription) {
                    lastStatus = "截图视觉识别已完成，继续向上滚动被系统取消。";
                    restoreAndFinish();
                }
            });
            if (!dispatched) {
                lastStatus = "截图视觉识别已完成，系统拒绝继续滚动。";
                restoreAndFinish();
            }
        }

        private void restoreAndFinish() {
            restoreScrolls(scrollsPerformed, this::finish);
        }

        private void restoreScrolls(int remaining, Runnable done) {
            if (remaining <= 0) {
                OCR_EXECUTOR.execute(done);
                return;
            }
            boolean dispatched = dispatchChatScroll(false, new GestureResultCallback() {
                @Override
                public void onCompleted(GestureDescription gestureDescription) {
                    mainHandler.postDelayed(
                            () -> restoreScrolls(remaining - 1, done),
                            OCR_SCROLL_SETTLE_MS
                    );
                }

                @Override
                public void onCancelled(GestureDescription gestureDescription) {
                    OCR_EXECUTOR.execute(done);
                }
            });
            if (!dispatched) {
                OCR_EXECUTOR.execute(done);
            }
        }

        private void finish() {
            if (finished) {
                return;
            }
            finished = true;

            String text = mergeOcrPages(pages);
            if (text.trim().isEmpty()) {
                callback.onComplete(ScreenContextSnapshot.EMPTY,
                        lastStatus.isEmpty() ? "多屏视觉识别没有识别到可用文字。" : lastStatus);
                return;
            }

            ScreenContextSnapshot snapshot = new ScreenContextSnapshot(
                    preferredPackage,
                    labelForPackage(preferredPackage),
                    System.currentTimeMillis(),
                    trigger + "_multi_vision",
                    text
            );
            ScreenContextStore.save(RoundstageAccessibilityService.this, snapshot);
            callback.onComplete(
                    snapshot,
                    "已通过多屏截图视觉模型读取上下文（" + pages.size()
                            + "屏，向上滚动" + scrollsPerformed + "次）。"
            );
        }
    }

    private interface OcrTextCallback {
        void onComplete(String text, String status);
    }

    private boolean dispatchChatScroll(boolean olderMessages, GestureResultCallback callback) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            callback.onCancelled(null);
            return false;
        }

        Rect bounds = getCaptureAreaBounds();
        float x = bounds.centerX();
        float startY;
        float endY;
        if (olderMessages) {
            startY = bounds.top + bounds.height() * 0.40f;
            endY = bounds.top + bounds.height() * 0.82f;
        } else {
            startY = bounds.top + bounds.height() * 0.82f;
            endY = bounds.top + bounds.height() * 0.40f;
        }

        Path path = new Path();
        path.moveTo(x, startY);
        path.lineTo(x, endY);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, OCR_SCROLL_DURATION_MS))
                .build();
        return dispatchGesture(gesture, callback, mainHandler);
    }

    private Rect getCaptureAreaBounds() {
        int width = getResources().getDisplayMetrics().widthPixels;
        int height = getResources().getDisplayMetrics().heightPixels;
        int bottom = height;
        List<AccessibilityWindowInfo> windows = getWindows();
        if (windows != null) {
            for (AccessibilityWindowInfo window : windows) {
                if (window.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                    Rect bounds = new Rect();
                    window.getBoundsInScreen(bounds);
                    if (bounds.top > 0) {
                        bottom = Math.min(bottom, bounds.top);
                    }
                }
            }
        }
        int top = Math.max(0, Math.round(bottom * 0.18f));
        return new Rect(0, top, width, Math.max(top + 1, bottom));
    }

    private String mergeOcrPages(ArrayList<String> ocrPages) {
        LinkedHashSet<String> lines = new LinkedHashSet<>();
        int charCount = 0;
        for (int i = ocrPages.size() - 1; i >= 0; i--) {
            String[] pageLines = ocrPages.get(i).split("\\r?\\n");
            for (String pageLine : pageLines) {
                String clean = pageLine.replaceAll("\\s+", " ").trim();
                if (clean.length() < 2 || looksLikeOcrChrome(clean) || lines.contains(clean)) {
                    continue;
                }
                if (charCount + clean.length() + 1 > MAX_MULTI_OCR_TEXT_CHARS) {
                    break;
                }
                lines.add(clean);
                charCount += clean.length() + 1;
            }
        }

        StringBuilder builder = new StringBuilder();
        for (String line : lines) {
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(line);
        }
        return builder.toString();
    }

    private Bitmap cropAboveInputMethod(Bitmap bitmap) {
        int cropBottom = bitmap.getHeight();
        List<AccessibilityWindowInfo> windows = getWindows();
        if (windows != null) {
            for (AccessibilityWindowInfo window : windows) {
                if (window.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                    Rect bounds = new Rect();
                    window.getBoundsInScreen(bounds);
                    if (bounds.top > 0) {
                        cropBottom = Math.min(cropBottom, bounds.top);
                    }
                }
            }
        }

        if (cropBottom <= 0 || cropBottom >= bitmap.getHeight()) {
            return bitmap;
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), cropBottom);
    }

    private String cleanOcrText(String rawText) {
        if (rawText == null) {
            return "";
        }

        StringBuilder builder = new StringBuilder();
        String[] lines = rawText.split("\\r?\\n");
        for (String line : lines) {
            String clean = line.replaceAll("\\s+", " ").trim();
            if (clean.length() < 2 || looksLikeOcrChrome(clean)) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(clean);
        }
        return builder.toString();
    }

    private boolean looksLikeOcrChrome(String value) {
        return value.equals("Roundstage")
                || value.equals("生成")
                || value.equals("润色")
                || value.equals("键盘")
                || value.equals("Log")
                || value.equals("输入或生成文本")
                || value.equals("发送")
                || value.equals("空格")
                || value.equals("清空")
                || value.equals("收起");
    }

    private boolean shouldSkipPackage(String packageName) {
        return packageName == null
                || packageName.trim().isEmpty()
                || PACKAGE_DENYLIST.contains(packageName);
    }

    private String labelForPackage(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return "";
        }

        PackageManager packageManager = getPackageManager();
        try {
            ApplicationInfo info = packageManager.getApplicationInfo(packageName, 0);
            CharSequence label = packageManager.getApplicationLabel(info);
            return label == null ? packageName : label.toString();
        } catch (PackageManager.NameNotFoundException ignored) {
            return packageName;
        }
    }

    private String eventTypeName(int eventType) {
        switch (eventType) {
            case AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED:
                return "window_state_changed";
            case AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED:
                return "window_content_changed";
            case AccessibilityEvent.TYPE_VIEW_FOCUSED:
                return "view_focused";
            case AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED:
                return "view_text_changed";
            default:
                return "event_" + eventType;
        }
    }
}
