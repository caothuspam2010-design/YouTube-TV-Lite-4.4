package com.youtubetv.lite44;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.multidex.MultiDexApplication;

import com.youtubetv.lite44.network.TLSSocketFactory;
import com.youtubetv.lite44.network.TrustAllManager;
import com.youtubetv.lite44.network.YouTubeApi;
import com.youtubetv.lite44.util.AppErrorLogger;

public class YouTubeTVApp extends MultiDexApplication {
    private static final String CRASH_PREFS = "yt_crash_guard_prefs";
    private static final String KEY_LAST_CRASH_RESTART_MS = "last_crash_restart_ms";
    private static final long CRASH_LOOP_COOLDOWN_MS = 60_000L;

    private static YouTubeTVApp instance;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;

        // Initialize YouTubeApi (also initializes YouTubeOAuthManager & prewarms VisionOS visitorData)
        try {
            YouTubeApi.getInstance().init(this);
        } catch (Throwable ignored) {}

        // Enable vector drawables on KitKat
        AppCompatDelegate.setCompatVectorFromResourcesEnabled(true);

        // Optimize JVM HTTP connection pooling and keep-alive for KitKat
        try {
            System.setProperty("http.keepAlive", "true");
            System.setProperty("http.maxConnections", "20");
        } catch (Throwable ignored) {}

        // Only override global HttpsURLConnection TLS on Android <= 5.1 (where system CA certs expired);
        // keep standard system certificate & hostname verification intact on Android 6.0+ (API 23+).
        if (Build.VERSION.SDK_INT <= 22) {
            try {
                TLSSocketFactory tlsSocketFactory = new TLSSocketFactory();
                TrustAllManager trustAll = new TrustAllManager();
                javax.net.ssl.HttpsURLConnection.setDefaultSSLSocketFactory(tlsSocketFactory);
                javax.net.ssl.HttpsURLConnection.setDefaultHostnameVerifier(trustAll);
            } catch (Exception e) {
                android.util.Log.e("YouTubeTVApp", "Error configuring global TLS for KitKat", e);
            }
        }

        final Thread.UncaughtExceptionHandler defaultHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable ex) {
                android.util.Log.e("YouTubeTVCrash", "FATAL CRASH on thread " + thread.getName(), ex);
                try {
                    AppErrorLogger.getInstance(YouTubeTVApp.this).recordCrash(null, thread, ex);
                } catch (Throwable ignored) {}

                // Self-healing with crash-loop guard: only auto-restart if > 60s since last auto-restart
                boolean shouldRestart = false;
                try {
                    SharedPreferences sp = getSharedPreferences(CRASH_PREFS, MODE_PRIVATE);
                    long now = System.currentTimeMillis();
                    long lastRestart = sp.getLong(KEY_LAST_CRASH_RESTART_MS, 0L);
                    if (now - lastRestart > CRASH_LOOP_COOLDOWN_MS) {
                        sp.edit().putLong(KEY_LAST_CRASH_RESTART_MS, now).commit();
                        shouldRestart = true;
                    }
                } catch (Throwable ignored) {}

                if (shouldRestart && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    try {
                        android.content.Intent restartIntent = new android.content.Intent(
                                YouTubeTVApp.this, com.youtubetv.lite44.ui.MainActivity.class);
                        restartIntent.addFlags(
                                android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        restartIntent.putExtra("crash_recovered", true);
                        startActivity(restartIntent);
                        android.os.Process.killProcess(android.os.Process.myPid());
                        System.exit(10);
                        return;
                    } catch (Throwable ignored) {}
                }

                if (defaultHandler != null) {
                    defaultHandler.uncaughtException(thread, ex);
                }
            }
        });
    }

    public static YouTubeTVApp getInstance() {
        return instance;
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_MODERATE) {
            try {
                com.bumptech.glide.Glide.get(this).clearMemory();
            } catch (Throwable ignored) {}
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        try {
            com.bumptech.glide.Glide.get(this).clearMemory();
        } catch (Throwable ignored) {}
    }
}
