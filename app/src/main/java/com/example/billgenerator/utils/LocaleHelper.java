package com.example.billgenerator.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;

import java.util.Locale;

public class LocaleHelper {

    private static final String PREFS_NAME = "app_settings_prefs";
    private static final String KEY_APP_LANGUAGE = "app_language";

    public static Context onAttach(Context context) {
        String lang = getPersistedLanguage(context);
        return applyLocaleToContext(context, lang);
    }

    public static Context setLocale(Context context, String language) {
        String normalized = normalizeLanguageKey(language);
        persist(context, normalized);
        Context updated = applyLocaleToContext(context, normalized);
        syncApplicationResources(context);
        return updated;
    }

    public static String getPersistedLanguage(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String saved = preferences.getString(KEY_APP_LANGUAGE, "English");
        return normalizeLanguageKey(saved);
    }

    public static String normalizeLanguageKey(String language) {
        if (language == null) return "English";
        String trimmed = language.trim();
        if ("Hindi".equalsIgnoreCase(trimmed) || "hi".equalsIgnoreCase(trimmed)) {
            return "Hindi";
        }
        if ("Gujarati".equalsIgnoreCase(trimmed) || "gu".equalsIgnoreCase(trimmed)) {
            return "Gujarati";
        }
        return "English";
    }

    public static String getLocaleCode(String language) {
        String normalized = normalizeLanguageKey(language);
        switch (normalized) {
            case "Hindi":
                return "hi";
            case "Gujarati":
                return "gu";
            default:
                return "en";
        }
    }

    @SuppressWarnings("deprecation")
    public static void syncApplicationResources(Context context) {
        if (context == null) return;
        String language = getPersistedLanguage(context);
        String localeCode = getLocaleCode(language);
        Locale locale = new Locale(localeCode);
        Locale.setDefault(locale);

        Context appContext = context.getApplicationContext();
        if (appContext != null) {
            Resources appResources = appContext.getResources();
            Configuration appConfig = new Configuration(appResources.getConfiguration());
            appConfig.setLocale(locale);
            appConfig.setLayoutDirection(locale);
            appResources.updateConfiguration(appConfig, appResources.getDisplayMetrics());
        }
    }

    private static void persist(Context context, String language) {
        SharedPreferences preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        preferences.edit().putString(KEY_APP_LANGUAGE, language).apply();
    }

    private static Context applyLocaleToContext(Context context, String language) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            return updateResources(context, language);
        }
        return updateResourcesLegacy(context, language);
    }

    private static Context updateResources(Context context, String language) {
        String localeCode = getLocaleCode(language);
        Locale locale = Locale.forLanguageTag(localeCode);
        Locale.setDefault(locale);

        Configuration configuration = new Configuration(context.getResources().getConfiguration());
        configuration.setLocale(locale);
        configuration.setLayoutDirection(locale);

        return context.createConfigurationContext(configuration);
    }

    @SuppressWarnings("deprecation")
    private static Context updateResourcesLegacy(Context context, String language) {
        String localeCode = getLocaleCode(language);
        Locale locale = new Locale(localeCode);
        Locale.setDefault(locale);

        Resources resources = context.getResources();
        Configuration configuration = resources.getConfiguration();
        configuration.locale = locale;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            configuration.setLayoutDirection(locale);
        }

        resources.updateConfiguration(configuration, resources.getDisplayMetrics());
        return context;
    }
}
