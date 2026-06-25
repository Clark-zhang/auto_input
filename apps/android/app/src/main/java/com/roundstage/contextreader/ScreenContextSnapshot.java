package com.roundstage.contextreader;

final class ScreenContextSnapshot {
    static final ScreenContextSnapshot EMPTY = new ScreenContextSnapshot("", "", 0L, "", "");

    final String packageName;
    final String appLabel;
    final long capturedAtMillis;
    final String trigger;
    final String text;

    ScreenContextSnapshot(
            String packageName,
            String appLabel,
            long capturedAtMillis,
            String trigger,
            String text
    ) {
        this.packageName = packageName == null ? "" : packageName;
        this.appLabel = appLabel == null ? "" : appLabel;
        this.capturedAtMillis = capturedAtMillis;
        this.trigger = trigger == null ? "" : trigger;
        this.text = text == null ? "" : text;
    }

    boolean isEmpty() {
        return text.trim().isEmpty();
    }
}
