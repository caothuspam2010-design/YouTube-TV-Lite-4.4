package com.youtubetv.lite44.network;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Fetches dynamic YouTube InnerTube client versions & Piped fallback hosts from GitHub
 * ({@code remote_config.json}) with 12-hour local SharedPreferences caching.
 * Allows instant hot-fixes when YouTube rotates client versions without rebuilding the APK.
 */
public final class RemoteClientConfig {
    private static final String TAG = "RemoteClientConfig";
    public static final String DEFAULT_REMOTE_CONFIG_URL =
            "https://raw.githubusercontent.com/caothuspam2010-design/YouTube-TV-Lite-4.4/main/remote_config.json";
    private static final String PREFS_NAME = "yt_remote_config_prefs";
    private static final String KEY_CACHED_JSON = "cached_json";
    private static final String KEY_LAST_FETCH_MS = "last_fetch_ms";
    private static final long REFRESH_INTERVAL_MS = 12 * 60 * 60 * 1000L;

    public static final class ConfigSnapshot {
        public final String iosProducerVersion;
        public final String iosProducerUserAgent;
        public final String visionOsVersion;
        public final String visionOsDeviceModel;
        public final String visionOsOsVersion;
        public final String visionOsUserAgent;
        public final String androidVrVersion;
        public final String androidVrUserAgent;
        public final String iosVersion;
        public final String iosUserAgent;
        public final String androidVersion;
        public final String androidUserAgent;
        public final String webVersion;
        public final String tvHtml5Version;
        public final List<String> pipedInstances;

        public ConfigSnapshot(
                String iosProducerVersion,
                String iosProducerUserAgent,
                String visionOsVersion,
                String visionOsDeviceModel,
                String visionOsOsVersion,
                String visionOsUserAgent,
                String androidVrVersion,
                String androidVrUserAgent,
                String iosVersion,
                String iosUserAgent,
                String androidVersion,
                String androidUserAgent,
                String webVersion,
                String tvHtml5Version,
                List<String> pipedInstances) {
            this.iosProducerVersion = iosProducerVersion;
            this.iosProducerUserAgent = iosProducerUserAgent;
            this.visionOsVersion = visionOsVersion;
            this.visionOsDeviceModel = visionOsDeviceModel;
            this.visionOsOsVersion = visionOsOsVersion;
            this.visionOsUserAgent = visionOsUserAgent;
            this.androidVrVersion = androidVrVersion;
            this.androidVrUserAgent = androidVrUserAgent;
            this.iosVersion = iosVersion;
            this.iosUserAgent = iosUserAgent;
            this.androidVersion = androidVersion;
            this.androidUserAgent = androidUserAgent;
            this.webVersion = webVersion;
            this.tvHtml5Version = tvHtml5Version;
            this.pipedInstances = pipedInstances != null
                    ? Collections.unmodifiableList(new ArrayList<>(pipedInstances))
                    : Collections.emptyList();
        }
    }

    private static volatile RemoteClientConfig instance;
    private volatile ConfigSnapshot current;
    private volatile Context appContext;

    private RemoteClientConfig() {
        this.current = createDefaults();
    }

    public static RemoteClientConfig getInstance() {
        if (instance == null) {
            synchronized (RemoteClientConfig.class) {
                if (instance == null) {
                    instance = new RemoteClientConfig();
                }
            }
        }
        return instance;
    }

    public static ConfigSnapshot createDefaults() {
        return new ConfigSnapshot(
                YouTubeApi.IOS_PRODUCER_CLIENT_VERSION,
                YouTubeApi.IOS_PRODUCER_USER_AGENT,
                YouTubeApi.VISIONOS_CLIENT_VERSION,
                YouTubeApi.VISIONOS_DEVICE_MODEL,
                YouTubeApi.VISIONOS_OS_VERSION,
                YouTubeApi.VISIONOS_USER_AGENT,
                YouTubeApi.ANDROID_VR_CLIENT_VERSION,
                YouTubeApi.ANDROID_VR_USER_AGENT,
                YouTubeApi.IOS_CLIENT_VERSION,
                YouTubeApi.IOS_USER_AGENT,
                YouTubeApi.ANDROID_CLIENT_VERSION,
                YouTubeApi.ANDROID_USER_AGENT,
                "2.20260708.00.00",
                YouTubeApi.TVHTML5_CLIENT_VERSION,
                Arrays.asList("https://api.piped.private.coffee/streams/"));
    }

    public ConfigSnapshot get() {
        return current;
    }

    public void init(Context context, OkHttpClient client) {
        if (context == null) return;
        this.appContext = context.getApplicationContext();
        SharedPreferences sp = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String cachedJson = sp.getString(KEY_CACHED_JSON, null);
        if (cachedJson != null && !cachedJson.isEmpty()) {
            ConfigSnapshot parsed = parseConfigJson(cachedJson);
            if (parsed != null) {
                current = parsed;
            }
        }
        long lastFetch = sp.getLong(KEY_LAST_FETCH_MS, 0L);
        if (System.currentTimeMillis() - lastFetch >= REFRESH_INTERVAL_MS) {
            refreshAsync(client, null);
        }
    }

    public interface RefreshCallback {
        void onComplete(boolean success, String message);
    }

    public void refreshAsync(OkHttpClient client, final RefreshCallback callback) {
        if (client == null) {
            if (callback != null) callback.onComplete(false, "Client chưa sẵn sàng");
            return;
        }
        Request req = new Request.Builder()
                .url(DEFAULT_REMOTE_CONFIG_URL)
                .header("User-Agent", "YouTubeTVLite/RemoteConfig")
                .header("Accept", "application/json")
                .build();
        client.newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.w(TAG, "Remote config fetch failed: " + e.getMessage());
                if (callback != null) callback.onComplete(false, "Lỗi kết nối: " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        if (callback != null) callback.onComplete(false, "HTTP " + response.code());
                        return;
                    }
                    String body = response.body().string();
                    ConfigSnapshot parsed = parseConfigJson(body);
                    if (parsed == null) {
                        if (callback != null) callback.onComplete(false, "Định dạng remote_config.json không hợp lệ");
                        return;
                    }
                    current = parsed;
                    if (appContext != null) {
                        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                .edit()
                                .putString(KEY_CACHED_JSON, body)
                                .putLong(KEY_LAST_FETCH_MS, System.currentTimeMillis())
                                .apply();
                    }
                    Log.i(TAG, "Applied remote client config: IOS_PRODUCER=" + parsed.iosProducerVersion
                            + " VISIONOS=" + parsed.visionOsVersion
                            + " VR=" + parsed.androidVrVersion
                            + " piped=" + parsed.pipedInstances.size());
                    if (callback != null) {
                        callback.onComplete(true, "Đã cập nhật cấu hình client (IOS_PRODUCER "
                                + parsed.iosProducerVersion + ", VISIONOS " + parsed.visionOsVersion + ")");
                    }
                } catch (Throwable t) {
                    if (callback != null) callback.onComplete(false, "Lỗi đọc cấu hình: " + t.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    /**
     * Pure JVM-testable parser that merges valid remote overrides onto compiled defaults.
     */
    public static ConfigSnapshot parseConfigJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement parsed = new JsonParser().parse(json.trim());
            if (parsed == null || !parsed.isJsonObject()) {
                return null;
            }
            JsonObject obj = parsed.getAsJsonObject();
            ConfigSnapshot def = createDefaults();

            String iosProdVer = optNonEmpty(obj, "iosProducerVersion", def.iosProducerVersion);
            String iosProdUa = optNonEmpty(obj, "iosProducerUserAgent", def.iosProducerUserAgent);
            String visVer = optNonEmpty(obj, "visionOsVersion", def.visionOsVersion);
            String visModel = optNonEmpty(obj, "visionOsDeviceModel", def.visionOsDeviceModel);
            String visOsVer = optNonEmpty(obj, "visionOsOsVersion", def.visionOsOsVersion);
            String visUa = optNonEmpty(obj, "visionOsUserAgent", def.visionOsUserAgent);
            String vrVer = optNonEmpty(obj, "androidVrVersion", def.androidVrVersion);
            String vrUa = optNonEmpty(obj, "androidVrUserAgent", def.androidVrUserAgent);
            String iosVer = optNonEmpty(obj, "iosVersion", def.iosVersion);
            String iosUa = optNonEmpty(obj, "iosUserAgent", def.iosUserAgent);
            String andVer = optNonEmpty(obj, "androidVersion", def.androidVersion);
            String andUa = optNonEmpty(obj, "androidUserAgent", def.androidUserAgent);
            String webVer = optNonEmpty(obj, "webVersion", def.webVersion);
            String tvVer = optNonEmpty(obj, "tvHtml5Version", def.tvHtml5Version);

            List<String> piped = new ArrayList<>();
            if (obj.has("pipedInstances") && obj.get("pipedInstances").isJsonArray()) {
                JsonArray arr = obj.getAsJsonArray("pipedInstances");
                for (int i = 0; i < arr.size(); i++) {
                    JsonElement el = arr.get(i);
                    if (el != null && el.isJsonPrimitive()) {
                        String url = el.getAsString().trim();
                        if (url.startsWith("https://") && url.length() > 12) {
                            if (!url.endsWith("/")) {
                                url += "/";
                            }
                            if (!piped.contains(url)) {
                                piped.add(url);
                            }
                        }
                    }
                }
            }
            if (piped.isEmpty()) {
                piped.addAll(def.pipedInstances);
            }

            return new ConfigSnapshot(
                    iosProdVer, iosProdUa,
                    visVer, visModel, visOsVer, visUa,
                    vrVer, vrUa,
                    iosVer, iosUa,
                    andVer, andUa,
                    webVer, tvVer,
                    piped);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String optNonEmpty(JsonObject obj, String key, String fallback) {
        if (obj.has(key) && obj.get(key).isJsonPrimitive()) {
            String val = obj.get(key).getAsString().trim();
            if (!val.isEmpty()) {
                return val;
            }
        }
        return fallback;
    }
}
