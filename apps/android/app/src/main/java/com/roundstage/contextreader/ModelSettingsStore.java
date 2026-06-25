package com.roundstage.contextreader;

import android.content.Context;
import android.content.SharedPreferences;

final class ModelSettingsStore {
    private static final String PREFS = "roundstage_model_settings";
    private static final String KEY_ENDPOINT = "endpoint";
    private static final String KEY_API_KEY = "api_key";
    private static final String KEY_MODEL = "model";
    private static final String KEY_VISION_MODEL = "vision_model";
    private static final String KEY_BUNDLED_DEFAULTS_SEED_ID = "bundled_defaults_seed_id";

    private ModelSettingsStore() {
    }

    static Settings load(Context context) {
        SharedPreferences prefs = prefs(context);
        if (shouldApplyBundledDefaults(prefs)) {
            Settings settings = bundledDefaults();
            save(context, settings);
            return settings;
        }

        return new Settings(
                prefs.getString(KEY_ENDPOINT, BuildConfig.DEBUG_MODEL_ENDPOINT),
                prefs.getString(KEY_API_KEY, BuildConfig.DEBUG_MODEL_API_KEY),
                prefs.getString(KEY_MODEL, BuildConfig.DEBUG_MODEL_NAME),
                prefs.getString(KEY_VISION_MODEL, BuildConfig.DEBUG_VISION_MODEL_NAME)
        );
    }

    static void save(Context context, Settings settings) {
        prefs(context)
                .edit()
                .putString(KEY_ENDPOINT, clean(settings.endpoint))
                .putString(KEY_API_KEY, clean(settings.apiKey))
                .putString(KEY_MODEL, clean(settings.model))
                .putString(KEY_VISION_MODEL, clean(settings.visionModel))
                .putString(KEY_BUNDLED_DEFAULTS_SEED_ID, currentBundledDefaultsSeedId())
                .apply();
    }

    private static boolean shouldApplyBundledDefaults(SharedPreferences prefs) {
        return BuildConfig.BUNDLED_MODEL_SETTINGS_AVAILABLE
                && !BuildConfig.BUNDLED_MODEL_SETTINGS_SEED_ID.equals(
                        prefs.getString(KEY_BUNDLED_DEFAULTS_SEED_ID, "")
                );
    }

    private static Settings bundledDefaults() {
        return new Settings(
                BuildConfig.DEBUG_MODEL_ENDPOINT,
                BuildConfig.DEBUG_MODEL_API_KEY,
                BuildConfig.DEBUG_MODEL_NAME,
                BuildConfig.DEBUG_VISION_MODEL_NAME
        );
    }

    private static String currentBundledDefaultsSeedId() {
        return BuildConfig.BUNDLED_MODEL_SETTINGS_AVAILABLE
                ? BuildConfig.BUNDLED_MODEL_SETTINGS_SEED_ID
                : "";
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    static final class Settings {
        final String endpoint;
        final String apiKey;
        final String model;
        final String visionModel;

        Settings(String endpoint, String apiKey, String model, String visionModel) {
            this.endpoint = clean(endpoint);
            this.apiKey = clean(apiKey);
            this.model = clean(model);
            this.visionModel = clean(visionModel);
        }

        boolean isConfigured() {
            return !endpoint.isEmpty() && !apiKey.isEmpty() && !model.isEmpty();
        }

        boolean isVisionConfigured() {
            return !endpoint.isEmpty() && !apiKey.isEmpty() && !visionModel.isEmpty();
        }
    }
}
