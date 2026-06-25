package com.roundstage.contextreader;

import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

final class InputMethodStatus {
    private InputMethodStatus() {
    }

    static String imeId(Context context) {
        return new ComponentName(context, RoundstageInputMethodService.class).flattenToShortString();
    }

    static boolean isEnabled(Context context) {
        InputMethodManager manager = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager == null) {
            return false;
        }

        String expected = imeId(context);
        for (InputMethodInfo info : manager.getEnabledInputMethodList()) {
            if (expected.equals(info.getId())) {
                return true;
            }
        }
        return false;
    }

    static boolean isSelected(Context context) {
        try {
            String selected = Settings.Secure.getString(
                    context.getContentResolver(),
                    Settings.Secure.DEFAULT_INPUT_METHOD
            );
            return imeId(context).equals(selected);
        } catch (SecurityException ignored) {
            return false;
        }
    }
}
