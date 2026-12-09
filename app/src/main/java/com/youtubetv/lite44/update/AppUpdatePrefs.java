package com.youtubetv.lite44.update;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Stores GitHub OTA auto-update configuration (version.json URL and auto-check toggle).
 */
public final class AppUpdatePrefs {
    public static final String DEFAULT_UPDATE_URL =
            "https://raw.githubusercontent.com/caothuspam2010-design/YouTube-TV-Lite-4.4/main/version.json";

    private static final String PREF_NAME = "yt_lite_update_prefs";
    private static final String KEY_UPDATE_URL = "update_url";
    private static final String KEY_AUTO_UPDATE = "auto_update_enabled";

    private final SharedPreferences prefs;

    public AppUpdatePrefs(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public String getUpdateUrl() {
        String saved = prefs.getString(KEY_UPDATE_URL, null);
        if (AppUpdater.isValidHttpUrl(saved)) {
            return saved.trim();
        }
        return DEFAULT_UPDATE_URL;
    }

    public void setUpdateUrl(String url) {
        if (AppUpdater.isValidHttpUrl(url)) {
            prefs.edit().putString(KEY_UPDATE_URL, url.trim()).apply();
        }
    }

    public void resetDefaultUpdateUrl() {
        prefs.edit().putString(KEY_UPDATE_URL, DEFAULT_UPDATE_URL).apply();
    }

    public boolean isAutoUpdateEnabled() {
        return prefs.getBoolean(KEY_AUTO_UPDATE, true);
    }

    public void setAutoUpdateEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_UPDATE, enabled).apply();
    }
}
