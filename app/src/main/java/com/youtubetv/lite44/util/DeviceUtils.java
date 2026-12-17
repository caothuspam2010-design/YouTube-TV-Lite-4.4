package com.youtubetv.lite44.util;

import android.app.ActivityManager;
import android.app.UiModeManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.util.Log;

public class DeviceUtils {
    private static final String TAG = "DeviceUtils";
    private static final String PREFS_NAME = "youtube_tv_lite_prefs";
    private static final String KEY_ULTRA_LITE = "pref_ultra_lite";
    private static volatile Boolean sIsTv = null;

    /**
     * Determines if the current device is an Android TV / TV Box.
     * Caches the result after the first check.
     */
    public static boolean isTv(Context context) {
        if (sIsTv != null) {
            return sIsTv;
        }

        if (context == null) {
            return false;
        }

        try {
            // 1. Check UI Mode Manager
            UiModeManager uiModeManager = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
            if (uiModeManager != null && uiModeManager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) {
                sIsTv = true;
                return true;
            }

            // 2. Check Package Manager features
            PackageManager pm = context.getPackageManager();
            if (pm != null) {
                if (pm.hasSystemFeature("android.software.leanback") ||
                    pm.hasSystemFeature("android.hardware.type.television")) {
                    sIsTv = true;
                    return true;
                }

                // Heuristic: Android TV boxes often lack a touchscreen
                if (!pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)) {
                    sIsTv = true;
                    return true;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Error detecting TV mode: " + e.getMessage());
            return false;
        }

        sIsTv = false;
        return false;
    }

    /**
     * Checks if current screen orientation is portrait.
     */
    public static boolean isPortrait(Context context) {
        if (context == null) {
            return false;
        }
        return context.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
    }

    /**
     * Checks if running on a phone/touch device in portrait mode.
     */
    public static boolean isPhonePortrait(Context context) {
        return !isTv(context) && isPortrait(context);
    }

    /**
     * Returns true when SmartTube TV sidebar + shelf UI should be used:
     * true on Android TV / TV boxes, legacy KitKat boxes in landscape, or tablets (&gt;= 600dp smallestWidth)
     * in landscape. Modern phones stay in touch UI in both portrait and landscape.
     */
    public static boolean isTvUiMode(Context context) {
        if (context == null) {
            return true;
        }
        if (isTv(context)) {
            return true;
        }
        if (isPortrait(context)) {
            return false;
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.KITKAT_WATCH) {
            return true;
        }
        int smallestWidthDp = context.getResources().getConfiguration().smallestScreenWidthDp;
        return smallestWidthDp >= 600;
    }

    /**
     * Calculates optimal grid column count for video feeds:
     * - TV: 3 columns
     * - Phone Portrait: 1 column (large feed cards)
     * - Phone Landscape: 2 columns
     * - Large Tablet: 3 columns
     */
    public static int getOptimalGridSpanCount(Context context) {
        if (context == null) {
            return 3;
        }

        if (isTv(context)) {
            return 3;
        }

        if (isPortrait(context)) {
            // Check if tablet in portrait
            int widthDp = context.getResources().getConfiguration().screenWidthDp;
            if (widthDp >= 600) {
                return 2;
            }
            return 1;
        } else {
            // Landscape on phone or tablet
            int widthDp = context.getResources().getConfiguration().screenWidthDp;
            if (widthDp >= 720) {
                return 3;
            }
            return 2;
        }
    }

    /**
     * Recommends Ultra-Lite mode on KitKat (API &lt;= 20), low-RAM boxes (&lt;= 96MB heap class), or TVs,
     * while allowing modern capable phones to stream 1080p FHD cleanly by default.
     */
    public static boolean isDefaultUltraLiteRecommended(Context context) {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.KITKAT_WATCH || isTv(context)) {
            return true;
        }
        if (context == null) {
            return true;
        }
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                return am.isLowRamDevice() || am.getMemoryClass() <= 96;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * Returns whether Ultra-Lite mode is enabled, using the saved user preference or hardware default.
     */
    public static boolean isUltraLiteModeEnabled(Context context) {
        boolean recommended = isDefaultUltraLiteRecommended(context);
        if (context == null) {
            return recommended;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_ULTRA_LITE, recommended);
    }
}

