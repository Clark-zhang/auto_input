package com.roundstage.contextreader;

import android.content.Context;
import android.content.SharedPreferences;

final class ConsentStore {
    private static final String PREFS = "roundstage_consent";
    private static final String KEY_ACCEPTED_ACCESSIBILITY_DISCLOSURE = "accepted_accessibility_disclosure";

    private ConsentStore() {
    }

    static boolean hasAcceptedAccessibilityDisclosure(Context context) {
        return prefs(context).getBoolean(KEY_ACCEPTED_ACCESSIBILITY_DISCLOSURE, false);
    }

    static void acceptAccessibilityDisclosure(Context context) {
        prefs(context)
                .edit()
                .putBoolean(KEY_ACCEPTED_ACCESSIBILITY_DISCLOSURE, true)
                .apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
