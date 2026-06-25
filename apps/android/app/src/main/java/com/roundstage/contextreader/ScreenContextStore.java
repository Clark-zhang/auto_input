package com.roundstage.contextreader;

import android.content.Context;
import android.content.SharedPreferences;

final class ScreenContextStore {
    private static final String PREFS = "roundstage_screen_context";
    private static final String KEY_PACKAGE = "package_name";
    private static final String KEY_APP_LABEL = "app_label";
    private static final String KEY_CAPTURED_AT = "captured_at";
    private static final String KEY_TRIGGER = "trigger";
    private static final String KEY_TEXT = "text";

    private ScreenContextStore() {
    }

    static void save(Context context, ScreenContextSnapshot snapshot) {
        SharedPreferences.Editor editor = prefs(context).edit()
                .putString(KEY_PACKAGE, snapshot.packageName)
                .putString(KEY_APP_LABEL, snapshot.appLabel)
                .putLong(KEY_CAPTURED_AT, snapshot.capturedAtMillis)
                .putString(KEY_TRIGGER, snapshot.trigger)
                .putString(KEY_TEXT, snapshot.text);

        String suffix = packageSuffix(snapshot.packageName);
        if (!suffix.isEmpty()) {
            editor.putString(KEY_PACKAGE + suffix, snapshot.packageName)
                    .putString(KEY_APP_LABEL + suffix, snapshot.appLabel)
                    .putLong(KEY_CAPTURED_AT + suffix, snapshot.capturedAtMillis)
                    .putString(KEY_TRIGGER + suffix, snapshot.trigger)
                    .putString(KEY_TEXT + suffix, snapshot.text);
        }
        editor.apply();
    }

    static ScreenContextSnapshot load(Context context) {
        SharedPreferences prefs = prefs(context);
        return readSnapshot(prefs, "");
    }

    static ScreenContextSnapshot loadForPackage(Context context, String packageName) {
        if (packageName == null || packageName.trim().isEmpty()) {
            return load(context);
        }

        SharedPreferences prefs = prefs(context);
        ScreenContextSnapshot packageSnapshot = readSnapshot(prefs, packageSuffix(packageName));
        if (!packageSnapshot.isEmpty()) {
            return packageSnapshot;
        }

        ScreenContextSnapshot latestSnapshot = readSnapshot(prefs, "");
        if (packageName.equals(latestSnapshot.packageName)) {
            return latestSnapshot;
        }
        return ScreenContextSnapshot.EMPTY;
    }

    private static ScreenContextSnapshot readSnapshot(SharedPreferences prefs, String suffix) {
        return new ScreenContextSnapshot(
                prefs.getString(KEY_PACKAGE + suffix, ""),
                prefs.getString(KEY_APP_LABEL + suffix, ""),
                prefs.getLong(KEY_CAPTURED_AT + suffix, 0L),
                prefs.getString(KEY_TRIGGER + suffix, ""),
                prefs.getString(KEY_TEXT + suffix, "")
        );
    }

    static void clear(Context context) {
        prefs(context).edit().clear().apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String packageSuffix(String packageName) {
        if (packageName == null || packageName.trim().isEmpty()) {
            return "";
        }
        return "_" + Integer.toHexString(packageName.hashCode());
    }
}
