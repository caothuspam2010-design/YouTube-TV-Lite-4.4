package com.youtubetv.lite44.network;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.FormBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class YouTubeOAuthManager {
    private static final String TAG = "YouTubeOAuth";
    private static final String PREFS_NAME = "yt_oauth_prefs";
    private static final String KEY_ACCESS_TOKEN = "access_token";
    private static final String KEY_REFRESH_TOKEN = "refresh_token";
    private static final String KEY_EXPIRES_AT = "expires_at_ms";

    // Điền OAuth Client ID & Secret loại "TVs and Limited Input devices" từ Google Cloud Console
    public static final String OAUTH_CLIENT_ID = "DIEN_CLIENT_ID_CUA_BAN.apps.googleusercontent.com";
    public static final String OAUTH_CLIENT_SECRET = "DIEN_CLIENT_SECRET_CUA_BAN";

    private static final String DEVICE_CODE_URL = "https://oauth2.googleapis.com/device/code";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String SCOPE = "https://www.googleapis.com/auth/youtube";

    private static YouTubeOAuthManager instance;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Context appContext;
    private volatile String accessToken;
    private volatile String refreshToken;
    private volatile long expiresAtMs;
    private final AtomicInteger pollGeneration = new AtomicInteger(0);
    private Runnable pendingPollRunnable;
    private volatile Call activePollCall;

    public static final class DeviceCodeInfo {
        public final String deviceCode;
        public final String userCode;
        public final String verificationUrl;
        public final int expiresInSec;
        public final int intervalSec;

        public DeviceCodeInfo(String deviceCode, String userCode, String verificationUrl, int expiresInSec,
                int intervalSec) {
            this.deviceCode = deviceCode;
            this.userCode = userCode;
            this.verificationUrl = verificationUrl;
            this.expiresInSec = expiresInSec;
            this.intervalSec = Math.max(5, intervalSec);
        }
    }

    public interface DeviceCodeCallback {
        void onCodeReceived(DeviceCodeInfo info);

        void onError(String error);
    }

    public interface LoginResultCallback {
        void onLoggedIn();

        void onError(String error);
    }

    public interface TokenCallback {
        void onTokenReady(String validAccessToken);

        void onUnavailable();
    }

    public static synchronized YouTubeOAuthManager getInstance() {
        if (instance == null) {
            instance = new YouTubeOAuthManager();
        }
        return instance;
    }

    public synchronized void init(Context context) {
        if (context == null) {
            return;
        }
        this.appContext = context.getApplicationContext();
        SharedPreferences sp = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        this.accessToken = sp.getString(KEY_ACCESS_TOKEN, null);
        this.refreshToken = sp.getString(KEY_REFRESH_TOKEN, null);
        this.expiresAtMs = sp.getLong(KEY_EXPIRES_AT, 0L);
    }

    public boolean isConfigured() {
        String id = OAUTH_CLIENT_ID != null ? OAUTH_CLIENT_ID.trim() : "";
        String secret = OAUTH_CLIENT_SECRET != null ? OAUTH_CLIENT_SECRET.trim() : "";
        return !id.isEmpty() && !id.startsWith("DIEN_")
                && !secret.isEmpty() && !secret.startsWith("DIEN_");
    }

    public boolean isLoggedIn() {
        return refreshToken != null && !refreshToken.trim().isEmpty();
    }

    public synchronized void logout() {
        cancelPolling();
        accessToken = null;
        refreshToken = null;
        expiresAtMs = 0L;
        if (appContext != null) {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply();
        }
    }

    public synchronized void cancelPolling() {
        pollGeneration.incrementAndGet();
        if (pendingPollRunnable != null) {
            mainHandler.removeCallbacks(pendingPollRunnable);
            pendingPollRunnable = null;
        }
        Call active = activePollCall;
        activePollCall = null;
        if (active != null) {
            try {
                active.cancel();
            } catch (Throwable ignored) {
            }
        }
    }

    private synchronized void saveTokens(String newAccess, String newRefresh, long expiresInSec) {
        if (newAccess != null && !newAccess.isEmpty()) {
            this.accessToken = newAccess;
            this.expiresAtMs = System.currentTimeMillis() + Math.max(60L, expiresInSec - 120L) * 1000L;
        }
        if (newRefresh != null && !newRefresh.isEmpty()) {
            this.refreshToken = newRefresh;
        }
        if (appContext != null) {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_ACCESS_TOKEN, this.accessToken)
                    .putString(KEY_REFRESH_TOKEN, this.refreshToken)
                    .putLong(KEY_EXPIRES_AT, this.expiresAtMs)
                    .apply();
        }
    }

    /**
     * Bước 1: Xin mã 8 ký tự để hiển thị trên màn hình TV.
     */
    public void requestDeviceCode(final DeviceCodeCallback callback) {
        final String clientId = OAUTH_CLIENT_ID != null ? OAUTH_CLIENT_ID.trim() : "";
        final String clientSecret = OAUTH_CLIENT_SECRET != null ? OAUTH_CLIENT_SECRET.trim() : "";
        if (!isConfigured() || clientId.isEmpty() || clientSecret.isEmpty()) {
            mainHandler.post(() -> callback.onError(
                    "Chưa điền OAUTH_CLIENT_ID hoặc OAUTH_CLIENT_SECRET trong YouTubeOAuthManager.java"));
            return;
        }

        cancelPolling();
        OkHttpClient client = YouTubeApi.getInstance().getOkHttpClient();
        RequestBody body = new FormBody.Builder()
                .add("client_id", clientId)
                .add("scope", SCOPE)
                .build();
        Request request = new Request.Builder()
                .url(DEVICE_CODE_URL)
                .post(body)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                String msg = "Lỗi kết nối oauth2.googleapis.com: " + e.getClass().getSimpleName() + " - "
                        + e.getMessage();
                Log.e(TAG, msg, e);
                mainHandler.post(() -> callback.onError(msg));
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try {
                    String respStr = response.body() != null ? response.body().string() : "";
                    if (!response.isSuccessful() || respStr.isEmpty()) {
                        String errDetail = "Google trả HTTP " + response.code() + "\n" + respStr;
                        Log.e(TAG, errDetail);
                        mainHandler.post(() -> callback.onError(errDetail));
                        return;
                    }
                    JsonObject json = new JsonParser().parse(respStr).getAsJsonObject();
                    String deviceCode = json.has("device_code") ? json.get("device_code").getAsString() : "";
                    String userCode = json.has("user_code") ? json.get("user_code").getAsString() : "";
                    String verifyUrl = "https://www.google.com/device";
                    if (json.has("verification_url")) {
                        verifyUrl = json.get("verification_url").getAsString();
                    } else if (json.has("verification_uri")) {
                        verifyUrl = json.get("verification_uri").getAsString();
                    }
                    if (deviceCode.isEmpty() || userCode.isEmpty()) {
                        mainHandler.post(() -> callback.onError("Phản hồi thiếu user_code:\n" + respStr));
                        return;
                    }
                    DeviceCodeInfo info = new DeviceCodeInfo(
                            deviceCode,
                            userCode,
                            verifyUrl,
                            json.has("expires_in") ? json.get("expires_in").getAsInt() : 1800,
                            json.has("interval") ? json.get("interval").getAsInt() : 5);
                    mainHandler.post(() -> callback.onCodeReceived(info));
                } catch (Exception e) {
                    mainHandler.post(() -> callback.onError("Lỗi phân tích mã TV: " + e.getMessage()));
                } finally {
                    response.close();
                }
            }
        });
    }

    /**
     * Bước 2: Tự động kiểm tra mỗi 5 giây chờ người dùng bấm xác nhận trên điện thoại.
     */
    public synchronized void startPollingForToken(final DeviceCodeInfo info, final LoginResultCallback callback) {
        cancelPolling();
        final int gen = pollGeneration.incrementAndGet();
        final long deadlineMs = System.currentTimeMillis() + info.expiresInSec * 1000L;
        pollOnce(gen, info, info.intervalSec, deadlineMs, callback);
    }

    private synchronized void pollOnce(final int gen, final DeviceCodeInfo info, final int intervalSec,
            final long deadlineMs, final LoginResultCallback callback) {
        if (gen != pollGeneration.get()) {
            return;
        }
        if (System.currentTimeMillis() > deadlineMs) {
            mainHandler.post(() -> callback.onError("Mã xác nhận đã hết hạn, vui lòng thử lại"));
            return;
        }
        Runnable task = () -> {
            if (gen != pollGeneration.get()) {
                return;
            }
            OkHttpClient client = YouTubeApi.getInstance().getOkHttpClient();
            RequestBody body = new FormBody.Builder()
                    .add("client_id", OAUTH_CLIENT_ID != null ? OAUTH_CLIENT_ID.trim() : "")
                    .add("client_secret", OAUTH_CLIENT_SECRET != null ? OAUTH_CLIENT_SECRET.trim() : "")
                    .add("device_code", info.deviceCode)
                    .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                    .build();
            Request request = new Request.Builder().url(TOKEN_URL).post(body).build();

            Call call = client.newCall(request);
            activePollCall = call;
            call.enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    if (gen != pollGeneration.get() || call.isCanceled()) {
                        return;
                    }
                    pollOnce(gen, info, intervalSec, deadlineMs, callback);
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    try {
                        if (gen != pollGeneration.get()) {
                            return;
                        }
                        String respStr = response.body() != null ? response.body().string() : "";
                        JsonObject json = new JsonParser().parse(respStr).getAsJsonObject();
                        if (response.isSuccessful() && json.has("access_token") && !json.get("access_token").isJsonNull()) {
                            if (gen != pollGeneration.get()) {
                                return;
                            }
                            String acc = json.get("access_token").getAsString();
                            String ref = (json.has("refresh_token") && !json.get("refresh_token").isJsonNull())
                                    ? json.get("refresh_token").getAsString()
                                    : null;
                            long exp = (json.has("expires_in") && !json.get("expires_in").isJsonNull())
                                    ? json.get("expires_in").getAsLong()
                                    : 3600L;
                            saveTokens(acc, ref, exp);
                            mainHandler.post(callback::onLoggedIn);
                            return;
                        }
                        String err = (json.has("error") && !json.get("error").isJsonNull())
                                ? json.get("error").getAsString()
                                : "";
                        if ("authorization_pending".equals(err)) {
                            pollOnce(gen, info, intervalSec, deadlineMs, callback);
                        } else if ("slow_down".equals(err)) {
                            pollOnce(gen, info, intervalSec + 3, deadlineMs, callback);
                        } else {
                            mainHandler.post(() -> callback.onError("Đăng nhập bị từ chối: " + err));
                        }
                    } catch (Exception e) {
                        if (gen == pollGeneration.get()) {
                            pollOnce(gen, info, intervalSec, deadlineMs, callback);
                        }
                    } finally {
                        response.close();
                    }
                }
            });
        };
        pendingPollRunnable = task;
        mainHandler.postDelayed(task, intervalSec * 1000L);
    }

    /**
     * Lấy access_token còn hạn; tự động dùng refresh_token xin lại khi sắp hết hạn.
     */
    public void getValidAccessToken(final TokenCallback callback) {
        final String currentRefresh = this.refreshToken;
        if (currentRefresh == null || currentRefresh.trim().isEmpty()) {
            callback.onUnavailable();
            return;
        }
        String current = accessToken;
        if (current != null && !current.isEmpty() && System.currentTimeMillis() < expiresAtMs) {
            callback.onTokenReady(current);
            return;
        }

        OkHttpClient client = YouTubeApi.getInstance().getOkHttpClient();
        RequestBody body = new FormBody.Builder()
                .add("client_id", OAUTH_CLIENT_ID != null ? OAUTH_CLIENT_ID.trim() : "")
                .add("client_secret", OAUTH_CLIENT_SECRET != null ? OAUTH_CLIENT_SECRET.trim() : "")
                .add("refresh_token", currentRefresh)
                .add("grant_type", "refresh_token")
                .build();
        Request request = new Request.Builder().url(TOKEN_URL).post(body).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.w(TAG, "Refresh token failed: " + e.getMessage());
                callback.onUnavailable();
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        if (response.code() == 400 || response.code() == 401) {
                            logout();
                        }
                        callback.onUnavailable();
                        return;
                    }
                    JsonObject json = new JsonParser().parse(response.body().string()).getAsJsonObject();
                    if (json.has("access_token")) {
                        String acc = json.get("access_token").getAsString();
                        long exp = json.has("expires_in") ? json.get("expires_in").getAsLong() : 3600L;
                        saveTokens(acc, null, exp);
                        callback.onTokenReady(acc);
                    } else {
                        callback.onUnavailable();
                    }
                } catch (Exception e) {
                    callback.onUnavailable();
                } finally {
                    response.close();
                }
            }
        });
    }
}
