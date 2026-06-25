package com.roundstage.contextreader;

import android.content.Context;
import android.content.SharedPreferences;

final class PersonaSettingsStore {
    private static final String PREFS = "roundstage_persona_settings";
    private static final String KEY_TITLE = "title";
    private static final String KEY_PROMPT = "prompt";

    private PersonaSettingsStore() {
    }

    static Settings load(Context context, Persona persona) {
        SharedPreferences prefs = prefs(context);
        String suffix = suffix(persona);
        return new Settings(
                valueOrDefault(prefs.getString(KEY_TITLE + suffix, ""), persona.defaultTitle),
                valueOrDefault(prefs.getString(KEY_PROMPT + suffix, ""), persona.defaultPrompt)
        );
    }

    static void save(Context context, Persona persona, Settings settings) {
        prefs(context)
                .edit()
                .putString(KEY_TITLE + suffix(persona), valueOrDefault(settings.title, persona.defaultTitle))
                .putString(KEY_PROMPT + suffix(persona), valueOrDefault(settings.prompt, persona.defaultPrompt))
                .apply();
    }

    static void reset(Context context, Persona persona) {
        prefs(context)
                .edit()
                .remove(KEY_TITLE + suffix(persona))
                .remove(KEY_PROMPT + suffix(persona))
                .apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String suffix(Persona persona) {
        return "_" + persona.name().toLowerCase();
    }

    private static String valueOrDefault(String value, String defaultValue) {
        String clean = clean(value);
        return clean.isEmpty() ? defaultValue : clean;
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    static final class Settings {
        final String title;
        final String prompt;

        Settings(String title, String prompt) {
            this.title = clean(title);
            this.prompt = clean(prompt);
        }
    }
}
