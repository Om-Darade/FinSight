package com.om.finsight;

import android.app.Application;

import com.om.finsight.utils.ThemeManager;

/**
 * Application entry point ensuring saved Day/Night theme is applied before any Activity opens.
 */
public class FinSightApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ThemeManager.applySavedTheme(this);
    }
}
