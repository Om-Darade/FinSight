package com.om.finsight.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/**
 * Manages persisted Day (Light) and Night (Dark) theme state across the application.
 */
public final class ThemeManager {

    private static final String PREFS_NAME = "finsight_prefs";
    private static final String KEY_NIGHT_MODE = "night_mode";

    public static final int MODE_LIGHT = AppCompatDelegate.MODE_NIGHT_NO;
    public static final int MODE_DARK = AppCompatDelegate.MODE_NIGHT_YES;

    private ThemeManager() {
    }

    public static void applySavedTheme(Context context) {
        int savedMode = getSavedMode(context);
        if (AppCompatDelegate.getDefaultNightMode() != savedMode) {
            AppCompatDelegate.setDefaultNightMode(savedMode);
        }
    }

    public static int getSavedMode(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getInt(KEY_NIGHT_MODE, MODE_LIGHT);
    }

    public static boolean isDarkMode(Context context) {
        return getSavedMode(context) == MODE_DARK;
    }

    public static int toggleTheme(Context context) {
        int nextMode = isDarkMode(context) ? MODE_LIGHT : MODE_DARK;
        setThemeMode(context, nextMode);
        return nextMode;
    }

    public static void setThemeMode(Context context, int mode) {
        context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_NIGHT_MODE, mode)
                .apply();
        AppCompatDelegate.setDefaultNightMode(mode);
    }
}
