package com.youtubetv.lite44.network;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.youtubetv.lite44.model.CaptionTrack;
import com.youtubetv.lite44.model.ChannelPageResult;
import com.youtubetv.lite44.model.NextVideoResult;
import com.youtubetv.lite44.model.StreamOption;
import com.youtubetv.lite44.model.VideoItem;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.security.Provider;
import java.security.SecureRandom;
import java.security.Security;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import org.conscrypt.Conscrypt;

import okhttp3.Cache;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.ConnectionPool;
import okhttp3.ConnectionSpec;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.TlsVersion;

public class YouTubeApi {
    private static final String TAG = "YouTubeApi";
    private static YouTubeApi instance;
    private volatile OkHttpClient okHttpClient;
    private volatile OkHttpClient mediaOkHttpClient;
    private final Handler mainHandler;
    private volatile String preferredGl = "VN";
    private volatile String preferredHl = "vi";

    private static final MediaType JSON_MEDIA = MediaType.parse("application/json; charset=utf-8");

    public static final String ANDROID_CLIENT_VERSION = "20.15.35";
    public static final String ANDROID_USER_AGENT = "com.google.android.youtube/" + ANDROID_CLIENT_VERSION
            + " (Linux; U; Android 11) gzip";

    public static final String VISIONOS_CLIENT_NAME = "VISIONOS";
    public static final String VISIONOS_CLIENT_VERSION = "1.02";
    public static final String VISIONOS_DEVICE_MODEL = "RealityDevice17,1";
    public static final String VISIONOS_OS_VERSION = "26.5.23O471";
    public static final String VISIONOS_USER_AGENT = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15";

    public static final String IOS_PRODUCER_CLIENT_NAME = "IOS_PRODUCER";
    public static final String IOS_PRODUCER_CLIENT_VERSION = "0.147.945";
    public static final String IOS_PRODUCER_USER_AGENT =
            "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";

    public static final String ANDROID_VR_CLIENT_NAME = "ANDROID_VR";
    public static final String ANDROID_VR_CLIENT_VERSION = "1.62.27";
    public static final String ANDROID_VR_USER_AGENT =
            "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";

    public static final String IOS_CLIENT_NAME = "IOS";
    public static final String IOS_CLIENT_VERSION = "20.10.4";
    public static final String IOS_USER_AGENT =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";

    public static final String TVHTML5_CLIENT_NAME = "TVHTML5";
    public static final String TVHTML5_CLIENT_VERSION = "7.20260707.07.00";
    public static final String TVHTML5_USER_AGENT =
            "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version";

    private static final String WEB_CLIENT_VERSION = "2.20260708.00.00";

    // Client order: 3 = IOS_PRODUCER (primary - H.264+AAC, supports Made-for-Kids & Live, no 60s 403),
    // 0 = VISIONOS (1.02), 2 = ANDROID_VR (1.62.27), 1 = IOS.
    private volatile int activePrimaryProfile = 3;

    public synchronized String rotateClientProfileOn403() {
        switch (activePrimaryProfile) {
            case 3:
                activePrimaryProfile = 0; // IOS_PRODUCER -> VISIONOS
                break;
            case 0:
                activePrimaryProfile = 2; // VISIONOS -> ANDROID_VR
                break;
            case 2:
                activePrimaryProfile = 1; // ANDROID_VR -> IOS
                break;
            case 1:
            default:
                activePrimaryProfile = 3; // IOS -> IOS_PRODUCER
                break;
        }
        Log.w(TAG, "Rotated YouTube primary client profile on 403 -> " + getActiveClientProfileName());
        return getActiveClientProfileName();
    }

    public synchronized void resetPrimaryClientProfile() {
        activePrimaryProfile = 3;
    }

    public String getActiveClientProfileName() {
        switch (activePrimaryProfile) {
            case 3:
                return IOS_PRODUCER_CLIENT_NAME;
            case 1:
                return IOS_CLIENT_NAME;
            case 2:
                return ANDROID_VR_CLIENT_NAME;
            case 0:
            default:
                return VISIONOS_CLIENT_NAME;
        }
    }

    private static final String CPN_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final long PRIMARY_CLIENT_TIMEOUT_MS = 12000L;
    private static final long COMPANION_ANDROID_GRACE_MS = 800L;

    public static final String DEFAULT_VISIONOS_VISITOR_DATA = "CgtBSmd3bWc2Y2tGNCirydvXBjIKCgJWThIEGgAgUWKrAgqoAkN0c0JDQVVTalFFQkRCNlBESzd2SFlnblNxT2w3SFo1MlNGQjM2d2FkTDZBeXd2YVdVdTNJam5xMmFaNlk2b1lZZHBjZ0FoN1ozeEZqSlZLc295LXEyTzZYdVQ5ZFFZY0QtOEJGREFrZEJmWFlzWUpiOU05SEdyazRDRUpUakVNN2Z6aHFNanUyNUNZUXhXYnJVTWNyNDdsWE9PbjV2WnFIY1JmN0h0OVpiVFk0c1AxTG9wY0tsd1lZa01faU41Tk1vbVhoVjBvQlRKRkFSeFk5V3BPbks3RVM0UG12cXR3dWh2S1pleE5HQWRNM0FrZ1p4WXQwc1VKYlFFUWNhcC1mdzBXTnFkU3I5bFRjQjFJclN5VmZoTDRPS3pGRFpQdkk3THRkbVlI";

    private static final String PREFS_NAME = "yt_api_prefs";
    private static final String APP_PREFS_NAME = "youtube_tv_lite_prefs";
    public static final String KEY_REGION_GL = "pref_region_gl";
    public static final String KEY_LANG_HL = "pref_lang_hl";
    private static final String KEY_VISION_VISITOR_DATA = "vision_visitor_data";
    private static final int MAX_HLS_CACHE_ENTRIES = 64;
    private static final long HTTP_CACHE_SIZE_BYTES = 12L * 1024L * 1024L;
    private static final Map<String, String> S_HLS_URL_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Pattern RESOLUTION_P_PATTERN = Pattern.compile("(\\d{3,4})p", Pattern.CASE_INSENSITIVE);
    private final ExecutorService parseExecutor = Executors.newFixedThreadPool(2, new ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "yt-api-worker");
            t.setDaemon(true);
            return t;
        }
    });
    private volatile Context appContext;
    private volatile String cachedVisionOsVisitorData = null;

    public String getPreferredGl() {
        return preferredGl;
    }

    public String getPreferredHl() {
        return preferredHl;
    }

    public void setRegionAndLanguage(Context context, String gl, String hl) {
        if (gl != null && !gl.trim().isEmpty()) {
            preferredGl = gl.trim().toUpperCase(Locale.US);
        }
        if (hl != null && !hl.trim().isEmpty()) {
            preferredHl = hl.trim().toLowerCase(Locale.US);
        }
        Context ctx = context != null ? context.getApplicationContext() : appContext;
        if (ctx != null) {
            try {
                ctx.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_REGION_GL, preferredGl)
                        .putString(KEY_LANG_HL, preferredHl)
                        .apply();
            } catch (Throwable ignored) {
            }
        }
    }

    public void clearHttpDiskCache() {
        try {
            Cache cache = okHttpClient.cache();
            if (cache != null) {
                cache.evictAll();
            }
        } catch (Throwable ignored) {
        }
    }

    public synchronized void init(Context context) {
        if (context != null) {
            this.appContext = context.getApplicationContext();
            YouTubeOAuthManager.getInstance().init(this.appContext);
            try {
                SharedPreferences appSp = appContext.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE);
                preferredGl = appSp.getString(KEY_REGION_GL, "VN");
                preferredHl = appSp.getString(KEY_LANG_HL, "vi");
            } catch (Throwable ignored) {
            }
            try {
                if (okHttpClient.cache() == null) {
                    File cacheDir = new File(appContext.getCacheDir(), "yt_http_cache");
                    okHttpClient = okHttpClient.newBuilder()
                            .cache(new Cache(cacheDir, HTTP_CACHE_SIZE_BYTES))
                            .build();
                }
            } catch (Throwable ignored) {
            }
            try {
                SharedPreferences sp = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                String saved = sp.getString(KEY_VISION_VISITOR_DATA, null);
                if (saved != null && !saved.trim().isEmpty()) {
                    cachedVisionOsVisitorData = saved.trim();
                    Log.d(TAG, "Loaded cached VisionOS visitorData from SharedPreferences");
                }
            } catch (Exception ignored) {
            }
            try {
                RemoteClientConfig.getInstance().init(this.appContext, okHttpClient);
            } catch (Throwable ignored) {
            }
        }
        ensureVisitorDataPrewarmed();
    }

    public void ensureVisitorDataPrewarmed() {
        if (cachedVisionOsVisitorData == null || cachedVisionOsVisitorData.isEmpty()) {
            fetchVisionOsVisitorData(new ApiCallback<String>() {
                @Override
                public void onSuccess(String result) {
                    Log.d(TAG, "Prewarmed VisionOS visitorData successfully");
                }

                @Override
                public void onError(String error) {
                    Log.w(TAG, "Failed to prewarm VisionOS visitorData: " + error);
                }
            });
        }
    }

    public void clearCachedHlsUrl(String videoId) {
        if (videoId != null && !videoId.isEmpty()) {
            S_HLS_URL_CACHE.remove(videoId);
        }
    }

    public synchronized void clearVisionOsVisitorData() {
        cachedVisionOsVisitorData = null;
        if (appContext != null) {
            try {
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit().remove(KEY_VISION_VISITOR_DATA).apply();
            } catch (Exception ignored) {
            }
        }
    }

    public static String resolveUserAgentForClient(String clientName) {
        String norm = normalizeClientName(clientName);
        if (IOS_PRODUCER_CLIENT_NAME.equals(norm)) {
            return IOS_PRODUCER_USER_AGENT;
        }
        if (TVHTML5_CLIENT_NAME.equals(norm)) {
            return TVHTML5_USER_AGENT;
        }
        if (ANDROID_VR_CLIENT_NAME.equals(norm)) {
            return ANDROID_VR_USER_AGENT;
        }
        if (IOS_CLIENT_NAME.equals(norm)) {
            return IOS_USER_AGENT;
        }
        if ("ANDROID".equals(norm)) {
            return ANDROID_USER_AGENT;
        }
        return VISIONOS_USER_AGENT;
    }

    public static String resolvePlaybackUserAgent(String url, String fallbackUserAgent) {
        if (url != null) {
            if (hasClientQueryParam(url, TVHTML5_CLIENT_NAME) || url.contains("/c/TVHTML5/")) {
                return TVHTML5_USER_AGENT;
            }
            if (hasClientQueryParam(url, IOS_PRODUCER_CLIENT_NAME) || url.contains("/c/IOS_PRODUCER/")) {
                return IOS_PRODUCER_USER_AGENT;
            }
            if (hasClientQueryParam(url, ANDROID_VR_CLIENT_NAME) || url.contains("/c/ANDROID_VR/")) {
                return ANDROID_VR_USER_AGENT;
            }
            if (hasClientQueryParam(url, IOS_CLIENT_NAME) || url.contains("/c/IOS/")) {
                return IOS_USER_AGENT;
            }
            if (hasClientQueryParam(url, "WEB") || url.contains("/c/WEB/")
                    || hasClientQueryParam(url, "MWEB") || url.contains("/c/MWEB/")
                    || hasClientQueryParam(url, "WEB_EMBEDDED_PLAYER")
                    || hasClientQueryParam(url, VISIONOS_CLIENT_NAME)
                    || url.contains("/c/" + VISIONOS_CLIENT_NAME + "/")) {
                return VISIONOS_USER_AGENT;
            }
            if (url.contains("/manifest/hls_")
                    || url.contains("manifest.googlevideo.com")
                    || url.contains("/seg.ts")
                    || url.contains(".m3u8")
                    || url.contains("/file/seg.ts")) {
                if (IOS_PRODUCER_USER_AGENT.equals(fallbackUserAgent)
                        || IOS_USER_AGENT.equals(fallbackUserAgent)) {
                    return fallbackUserAgent;
                }
                return VISIONOS_USER_AGENT;
            }
            if (hasClientQueryParam(url, "ANDROID") || url.contains("/c/ANDROID/")) {
                return ANDROID_USER_AGENT;
            }
        }
        return (fallbackUserAgent != null && !fallbackUserAgent.isEmpty())
                ? fallbackUserAgent
                : VISIONOS_USER_AGENT;
    }

    private static boolean hasClientQueryParam(String url, String clientName) {
        String token = "c=" + clientName;
        int idx = url.indexOf(token);
        while (idx >= 0) {
            boolean validStart = (idx == 0) || url.charAt(idx - 1) == '?' || url.charAt(idx - 1) == '&';
            int end = idx + token.length();
            boolean validEnd = (end == url.length()) || url.charAt(end) == '&' || url.charAt(end) == '#';
            if (validStart && validEnd) {
                return true;
            }
            idx = url.indexOf(token, idx + 1);
        }
        return false;
    }

    public interface ApiCallback<T> {
        void onSuccess(T result);

        void onError(String error);
    }

    public static String normalizeClientName(String raw) {
        if (raw == null) {
            return "";
        }
        String u = raw.trim().toUpperCase(Locale.US);
        if ("VR".equals(u) || "ANDROID_VR".equals(u)) {
            return ANDROID_VR_CLIENT_NAME;
        }
        if ("VIS".equals(u) || "VISIONOS".equals(u)) {
            return VISIONOS_CLIENT_NAME;
        }
        if ("IOSP".equals(u) || "IOS_PRODUCER".equals(u)) {
            return IOS_PRODUCER_CLIENT_NAME;
        }
        if ("IOS".equals(u)) {
            return IOS_CLIENT_NAME;
        }
        if ("TV".equals(u) || "TVHTML5".equals(u)) {
            return TVHTML5_CLIENT_NAME;
        }
        if ("AND".equals(u) || "ANDROID".equals(u)) {
            return "ANDROID";
        }
        if ("PIPED".equals(u) || "PROXY".equals(u)) {
            return "PIPED";
        }
        return u;
    }

    public static class StreamListResult {
        public final List<StreamOption> options;
        public final int defaultIndex;
        public final String title;
        public final String channel;
        public final List<CaptionTrack> captions;
        public final boolean isLive;
        public final String viewCountText;
        public final String publishDate;
        public final String sourceClient;
        public final String clientTrace;
        public final List<String> permanentlyFailedClients;

        public StreamListResult(List<StreamOption> options, int defaultIndex, String title, String channel,
                List<CaptionTrack> captions, boolean isLive, String viewCountText, String publishDate,
                String sourceClient, String clientTrace) {
            this(options, defaultIndex, title, channel, captions, isLive, viewCountText, publishDate,
                    sourceClient, clientTrace, null);
        }

        public StreamListResult(List<StreamOption> options, int defaultIndex, String title, String channel,
                List<CaptionTrack> captions, boolean isLive, String viewCountText, String publishDate,
                String sourceClient, String clientTrace, List<String> permanentlyFailedClients) {
            this.options = options;
            this.defaultIndex = defaultIndex;
            this.title = title != null ? title : "";
            this.channel = channel != null ? channel : "";
            this.captions = captions != null ? captions : new ArrayList<CaptionTrack>();
            this.isLive = isLive;
            this.viewCountText = viewCountText != null ? viewCountText : "";
            this.publishDate = publishDate != null ? publishDate : "";
            this.sourceClient = sourceClient != null ? sourceClient : "";
            this.clientTrace = clientTrace != null ? clientTrace : "";
            this.permanentlyFailedClients = permanentlyFailedClients != null
                    ? new ArrayList<>(permanentlyFailedClients)
                    : new ArrayList<String>();
        }

        public StreamListResult(List<StreamOption> options, int defaultIndex, String title, String channel,
                List<CaptionTrack> captions, boolean isLive, String viewCountText, String publishDate) {
            this(options, defaultIndex, title, channel, captions, isLive, viewCountText, publishDate, "", "");
        }

        public StreamListResult(List<StreamOption> options, int defaultIndex, String title, String channel,
                List<CaptionTrack> captions, boolean isLive) {
            this(options, defaultIndex, title, channel, captions, isLive, "", "", "", "");
        }

        public StreamListResult(List<StreamOption> options, int defaultIndex, String title, String channel) {
            this(options, defaultIndex, title, channel, null, false, "", "", "", "");
        }
    }

    public static synchronized YouTubeApi getInstance() {
        if (instance == null) {
            instance = new YouTubeApi();
        }
        return instance;
    }

    private YouTubeApi() {
        mainHandler = new Handler(Looper.getMainLooper());

        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .dns(new FallbackDns())
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .connectionPool(new ConnectionPool(8, 5, TimeUnit.MINUTES))
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true);

        // Enforce Conscrypt BoringSSL (TLS 1.3 + TLS 1.2 + SNI + HTTP/1.1) with real X.509 certificate
        // verification (ModernTrustManager bundling ISRG, GTS, DigiCert, Sectigo, USERTrust, GlobalSign, SSL.com).
        if (Build.VERSION.SDK_INT <= 22) {
            Provider conscryptProvider = null;
            try {
                conscryptProvider = Conscrypt.newProvider();
                Security.insertProviderAt(conscryptProvider, 1);
            } catch (Throwable t) {
                Log.w(TAG, "Không nạp được Conscrypt provider trước TrustManager: " + t.getMessage());
            }

            X509TrustManager activeTrustManager = null;
            boolean usingVerifiedTrustManager = false;
            try {
                activeTrustManager = ModernTrustManager.createDefault();
                usingVerifiedTrustManager = true;
            } catch (Throwable tmErr) {
                Log.w(TAG, "ModernTrustManager init failed, using legacy fallback: " + tmErr.getMessage());
                activeTrustManager = new TrustAllManager();
            }

            boolean conscryptReady = false;
            if (conscryptProvider != null) {
                try {
                    SSLContext sslContext = SSLContext.getInstance("TLS", conscryptProvider);
                    sslContext.init(null, new TrustManager[] { activeTrustManager }, new SecureRandom());

                    TLSSocketFactory conscryptSocketFactory = new TLSSocketFactory(sslContext);
                    builder.sslSocketFactory(conscryptSocketFactory, activeTrustManager);
                    if (!usingVerifiedTrustManager && activeTrustManager instanceof TrustAllManager) {
                        builder.hostnameVerifier((TrustAllManager) activeTrustManager);
                    }
                    builder.protocols(Collections.singletonList(Protocol.HTTP_1_1));

                    ConnectionSpec modernSpec = new ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                            .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
                            .allEnabledCipherSuites()
                            .build();
                    builder.connectionSpecs(Arrays.asList(modernSpec, ConnectionSpec.COMPATIBLE_TLS, ConnectionSpec.CLEARTEXT));

                    conscryptReady = true;
                    Log.i(TAG, "Đã bật Conscrypt BoringSSL (TLS 1.3/1.2 + xác thực chứng chỉ CA hiện đại) cho Android 4.4");
                } catch (Throwable t) {
                    Log.w(TAG, "Không tạo được SSLContext Conscrypt, dùng TLSSocketFactory dự phòng: " + t.getMessage());
                }
            }

            if (!conscryptReady) {
                try {
                    TLSSocketFactory tlsSocketFactory = new TLSSocketFactory(new TrustManager[] { activeTrustManager });
                    builder.sslSocketFactory(tlsSocketFactory, activeTrustManager);
                    if (!usingVerifiedTrustManager && activeTrustManager instanceof TrustAllManager) {
                        builder.hostnameVerifier((TrustAllManager) activeTrustManager);
                    }
                    builder.protocols(Collections.singletonList(Protocol.HTTP_1_1));

                    ConnectionSpec tls12Spec = new ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                            .tlsVersions(TlsVersion.TLS_1_2)
                            .allEnabledCipherSuites()
                            .build();
                    builder.connectionSpecs(Arrays.asList(tls12Spec, ConnectionSpec.CLEARTEXT));
                } catch (Exception e) {
                    Log.e(TAG, "Error configuring fallback TLS 1.2 for KitKat", e);
                }
            }
        }

        okHttpClient = builder.build();
        mediaOkHttpClient = okHttpClient.newBuilder()
                .cache(null)
                .connectionPool(new ConnectionPool(6, 5, TimeUnit.MINUTES))
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .build();
    }

    public OkHttpClient getOkHttpClient() {
        return okHttpClient;
    }

    /**
     * Dedicated uncached OkHttpClient for ExoPlayer video/audio media streaming so large video chunks
     * never evict the API HTTP disk cache or contend with API dispatcher slots.
     */
    public OkHttpClient getMediaOkHttpClient() {
        return mediaOkHttpClient;
    }

    public static final String TAG_FEED_CALL = "yt_feed_call";
    public static final String TAG_RELATED_CALL = "yt_related_call";
    public static final String TAG_SUGGEST_CALL = "yt_suggest_call";
    public static final String TAG_CHANNEL_CALL = "yt_channel_call";

    public void cancelCallsByTag(Object tag) {
        if (tag == null) {
            return;
        }
        try {
            for (Call call : okHttpClient.dispatcher().queuedCalls()) {
                if (tag.equals(call.request().tag())) {
                    call.cancel();
                }
            }
            for (Call call : okHttpClient.dispatcher().runningCalls()) {
                if (tag.equals(call.request().tag())) {
                    call.cancel();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Search videos on YouTube using InnerTube Web API.
     */
    public void searchVideos(final String query, final ApiCallback<List<VideoItem>> callback) {
        searchVideosWithTag(query, TAG_FEED_CALL, callback);
    }

    public void searchVideosWithTag(final String query, final Object requestTag, final ApiCallback<List<VideoItem>> callback) {
        try {
            JsonObject root = new JsonObject();
            JsonObject context = new JsonObject();
            JsonObject client = new JsonObject();

            client.addProperty("clientName", "WEB");
            client.addProperty("clientVersion", RemoteClientConfig.getInstance().get().webVersion);
            client.addProperty("hl", preferredHl);
            client.addProperty("gl", preferredGl);
            context.add("client", client);
            root.add("context", context);
            root.addProperty("query", query);

            RequestBody body = RequestBody.create(JSON_MEDIA, root.toString());
            Request.Builder rb = new Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
                    .post(body)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
            if (requestTag != null) {
                rb.tag(requestTag);
            }
            Request request = rb.build();

            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    if (call.isCanceled()) {
                        return;
                    }
                    postError(callback, "Lỗi kết nối mạng: " + e.getMessage());
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            postError(callback, "YouTube phản hồi mã lỗi: " + response.code());
                            return;
                        }
                        String respStr = response.body().string();
                        List<VideoItem> items = parseSearchResults(respStr);
                        postSuccess(callback, items);
                    } catch (Exception e) {
                        Log.e(TAG, "Error parsing search results", e);
                        postError(callback, "Lỗi xử lý dữ liệu: " + e.getMessage());
                    } finally {
                        response.close();
                    }
                }
            });
        } catch (Exception e) {
            postError(callback, "Lỗi tạo yêu cầu: " + e.getMessage());
        }
    }

    private List<VideoItem> parseSearchResults(String jsonStr) {
        List<VideoItem> list = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        try {
            JsonObject root = new JsonParser().parse(jsonStr).getAsJsonObject();
            JsonObject contents = root.getAsJsonObject("contents");
            if (contents == null)
                return list;

            JsonObject twoCol = contents.getAsJsonObject("twoColumnSearchResultsRenderer");
            if (twoCol == null)
                return list;

            JsonObject primary = twoCol.getAsJsonObject("primaryContents");
            if (primary == null)
                return list;

            JsonObject sectionList = primary.getAsJsonObject("sectionListRenderer");
            if (sectionList == null)
                return list;

            JsonArray secContents = sectionList.getAsJsonArray("contents");
            if (secContents == null)
                return list;

            for (JsonElement secEl : secContents) {
                JsonObject secObj = secEl.getAsJsonObject();
                if (!secObj.has("itemSectionRenderer"))
                    continue;

                JsonObject itemSec = secObj.getAsJsonObject("itemSectionRenderer");
                JsonArray items = itemSec.getAsJsonArray("contents");
                if (items == null)
                    continue;

                for (JsonElement itemEl : items) {
                    JsonObject itemObj = itemEl.getAsJsonObject();
                    if (itemObj.has("videoRenderer")) {
                        VideoItem item = parseSingleVideoRenderer(itemObj.getAsJsonObject("videoRenderer"));
                        if (item != null && seenIds.add(item.getVideoId())) {
                            list.add(item);
                        }
                    } else if (itemObj.has("compactVideoRenderer")) {
                        VideoItem item = parseSingleVideoRenderer(itemObj.getAsJsonObject("compactVideoRenderer"));
                        if (item != null && seenIds.add(item.getVideoId())) {
                            list.add(item);
                        }
                    } else if (itemObj.has("shelfRenderer")) {
                        JsonObject shelf = itemObj.getAsJsonObject("shelfRenderer");
                        if (shelf.has("content")) {
                            JsonObject content = shelf.getAsJsonObject("content");
                            if (content.has("verticalListRenderer")
                                    && content.getAsJsonObject("verticalListRenderer").has("items")) {
                                JsonArray subItems = content.getAsJsonObject("verticalListRenderer")
                                        .getAsJsonArray("items");
                                for (JsonElement subEl : subItems) {
                                    JsonObject subObj = subEl.getAsJsonObject();
                                    if (subObj.has("videoRenderer")) {
                                        VideoItem item = parseSingleVideoRenderer(
                                                subObj.getAsJsonObject("videoRenderer"));
                                        if (item != null && seenIds.add(item.getVideoId())) {
                                            list.add(item);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in parseSearchResults", e);
        }
        return list;
    }

    private static String extractRunsOrSimpleText(JsonObject obj) {
        if (obj == null) {
            return "";
        }
        if (obj.has("runs")) {
            JsonArray runs = obj.getAsJsonArray("runs");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < runs.size(); i++) {
                JsonElement el = runs.get(i);
                if (el != null && el.isJsonObject()) {
                    JsonObject runObj = el.getAsJsonObject();
                    if (runObj.has("text") && !runObj.get("text").isJsonNull()) {
                        sb.append(runObj.get("text").getAsString());
                    }
                }
            }
            return sb.toString().trim();
        }
        if (obj.has("simpleText") && !obj.get("simpleText").isJsonNull()) {
            return obj.get("simpleText").getAsString().trim();
        }
        return "";
    }

    private VideoItem parseSingleVideoRenderer(JsonObject v) {
        return InnerTubeContentParser.parseVideoRendererObject(v);
    }

    /**
     * Get video streams with all available resolutions (1080p, 720p, 480p, 360p,
     * 240p, 144p).
     * Uses the selected primary player client plus an Android companion response.
     * The unauthenticated primary defaults to ANDROID_VR and rotates on HTTP 403.
     */
    public void getVideoStreams(final String videoId, final ApiCallback<StreamListResult> callback) {
        new DualStreamCoordinator(videoId, callback, false).start();
    }

    /**
     * Re-resolve a stream after a media HTTP 403 without repeating an OAuth/TVHTML5
     * player response that may have produced the rejected CDN URL.
     */
    public void refreshVideoStreamsUnauthenticated(
            final String videoId,
            final ApiCallback<StreamListResult> callback) {
        new DualStreamCoordinator(videoId, callback, true).start();
    }

    /**
     * Query ONLY a single YouTube player client with zero hidden fallback to
     * other clients, zero companion stream mixing, and zero cross-client HLS caching.
     */
    public void getVideoStreamsForSingleClient(
            final String videoId,
            final String clientName,
            final ApiCallback<StreamListResult> callback) {
        final String targetClient = normalizeClientName(clientName);
        if (videoId == null || videoId.trim().isEmpty()) {
            postError(callback, targetClient + ": videoId trống");
            return;
        }
        Log.i(TAG, "Trying ONLY " + targetClient + " for videoId=" + videoId);
        ApiCallback<JsonObject> singleCallback = new ApiCallback<JsonObject>() {
            @Override
            public void onSuccess(JsonObject result) {
                if (!isPlayablePlayerJson(result)) {
                    String reason = extractPlayabilityReason(result, "Không khả dụng");
                    postError(callback, targetClient + ": " + reason);
                    return;
                }
                try {
                    StreamListResult parsed = parsePlayerResponses(
                            result, null, targetClient, targetClient + "(only)", false);
                    if (parsed != null && parsed.options != null && !parsed.options.isEmpty()) {
                        postSuccess(callback, parsed);
                    } else {
                        postError(callback, targetClient + ": không có luồng phát tương thích");
                    }
                } catch (Throwable t) {
                    Log.e(TAG, "Lỗi phân tích luồng từ " + targetClient, t);
                    postError(callback, targetClient + ": lỗi phân tích dữ liệu");
                }
            }

            @Override
            public void onError(String error) {
                postError(callback, error != null ? error : (targetClient + ": lỗi tải dữ liệu"));
            }
        };

        if (IOS_PRODUCER_CLIENT_NAME.equals(targetClient)) {
            requestIosProducerPlayerJson(videoId, singleCallback);
        } else if (ANDROID_VR_CLIENT_NAME.equals(targetClient)) {
            requestAndroidVrPlayerJson(videoId, singleCallback);
        } else if (VISIONOS_CLIENT_NAME.equals(targetClient)) {
            requestVisionOsPlayerJson(videoId, true, singleCallback);
        } else if (IOS_CLIENT_NAME.equals(targetClient)) {
            requestIosPlayerJson(videoId, singleCallback);
        } else {
            postError(callback, "Client không hỗ trợ độc lập: " + targetClient);
        }
    }

    /**
     * Alias matching v2.1.8 strict single-client API contract.
     */
    public void refreshVideoStreamsForClient(
            final String videoId,
            final String clientName,
            final ApiCallback<StreamListResult> callback) {
        getVideoStreamsForSingleClient(videoId, clientName, callback);
    }

    /** Returns a deterministic recovery order after the actual failed URL client. */
    public static String getRecoveryClientForStage(String failedClientTag, int stage) {
        if (stage < 0 || stage > 2) {
            return null;
        }
        final String[] order = {
                IOS_PRODUCER_CLIENT_NAME,
                VISIONOS_CLIENT_NAME,
                ANDROID_VR_CLIENT_NAME,
                IOS_CLIENT_NAME
        };
        String failed = normalizeClientName(failedClientTag);
        int failedIndex = -1;
        for (int i = 0; i < order.length; i++) {
            if (order[i].equalsIgnoreCase(failed)) {
                failedIndex = i;
                break;
            }
        }
        if (failedIndex < 0) {
            return order[stage];
        }
        return order[(failedIndex + stage + 1) % order.length];
    }

    private static final class PrimaryJsonOutcome {
        final JsonObject json;
        final String sourceClient;
        final String trace;
        final List<String> permanentlyFailedClients;

        PrimaryJsonOutcome(JsonObject json, String sourceClient, String trace) {
            this(json, sourceClient, trace, null);
        }

        PrimaryJsonOutcome(JsonObject json, String sourceClient, String trace, List<String> permanentlyFailedClients) {
            this.json = json;
            this.sourceClient = sourceClient != null ? sourceClient : "";
            this.trace = trace != null ? trace : "";
            this.permanentlyFailedClients = permanentlyFailedClients != null
                    ? new ArrayList<>(permanentlyFailedClients)
                    : new ArrayList<String>();
        }
    }

    private final class DualStreamCoordinator {
        private final String videoId;
        private final ApiCallback<StreamListResult> callback;
        private final boolean forceUnauthenticated;
        private boolean finished;
        private boolean primaryDone;
        private boolean androidDone;
        private JsonObject primaryJson;
        private String primarySourceClient = "";
        private String primaryClientTrace = "";
        private List<String> primaryPermanentlyFailedClients = new ArrayList<>();
        private JsonObject androidJson;
        private String primaryError;
        private String androidError;
        private Runnable primaryTimeoutTask;
        private Runnable companionTimeoutTask;

        DualStreamCoordinator(String videoId, ApiCallback<StreamListResult> callback,
                boolean forceUnauthenticated) {
            this.videoId = videoId;
            this.callback = callback;
            this.forceUnauthenticated = forceUnauthenticated;
        }

        void start() {
            // Give the selected primary client up to 8 seconds before finalizing
            // with the companion Android response.
            primaryTimeoutTask = new Runnable() {
                @Override
                public void run() {
                    onPrimaryTimeout();
                }
            };
            mainHandler.postDelayed(primaryTimeoutTask, PRIMARY_CLIENT_TIMEOUT_MS);

            ApiCallback<PrimaryJsonOutcome> primaryCallback = new ApiCallback<PrimaryJsonOutcome>() {
                @Override
                public void onSuccess(PrimaryJsonOutcome outcome) {
                    onPrimaryCompleted(
                            outcome != null ? outcome.json : null,
                            outcome != null ? outcome.sourceClient : "",
                            outcome != null ? outcome.trace : "",
                            outcome != null ? outcome.permanentlyFailedClients : null,
                            null);
                }

                @Override
                public void onError(String error) {
                    onPrimaryCompleted(null, "", "", null, error);
                }
            };
            if (forceUnauthenticated) {
                requestUnauthenticatedPrimaryJsonWithTrace(videoId, primaryCallback);
            } else {
                requestPrimaryClientJsonWithTrace(videoId, primaryCallback);
            }

            requestAndroidPlayerJson(videoId, ANDROID_CLIENT_VERSION, new ApiCallback<JsonObject>() {
                @Override
                public void onSuccess(JsonObject result) {
                    onAndroidCompleted(result, null);
                }

                @Override
                public void onError(String error) {
                    onAndroidCompleted(null, error);
                }
            });
        }

        private synchronized void onPrimaryCompleted(
                JsonObject result,
                String sourceClient,
                String trace,
                List<String> permanentlyFailed,
                String error) {
            if (finished) {
                return;
            }
            if (primaryTimeoutTask != null) {
                mainHandler.removeCallbacks(primaryTimeoutTask);
                primaryTimeoutTask = null;
            }
            primaryDone = true;
            primaryJson = result;
            primarySourceClient = sourceClient != null ? sourceClient : "";
            primaryClientTrace = trace != null ? trace : "";
            primaryPermanentlyFailedClients = permanentlyFailed != null
                    ? new ArrayList<>(permanentlyFailed)
                    : new ArrayList<String>();
            primaryError = error;

            if (androidDone || (isPlayablePlayerJson(primaryJson)
                    && IOS_PRODUCER_CLIENT_NAME.equals(primarySourceClient))) {
                finalizeNowLocked();
                return;
            }
            long graceMs = isPlayablePlayerJson(primaryJson)
                    ? COMPANION_ANDROID_GRACE_MS
                    : PRIMARY_CLIENT_TIMEOUT_MS;
            companionTimeoutTask = new Runnable() {
                @Override
                public void run() {
                    onCompanionGraceExpired();
                }
            };
            mainHandler.postDelayed(companionTimeoutTask, graceMs);
        }

        private synchronized void onAndroidCompleted(JsonObject result, String error) {
            if (finished) {
                return;
            }
            androidDone = true;
            androidJson = result;
            androidError = error;

            if (primaryDone) {
                finalizeNowLocked();
            }
        }

        private synchronized void onPrimaryTimeout() {
            if (finished) {
                return;
            }
            Log.w(TAG, "Primary player request timed out after " + PRIMARY_CLIENT_TIMEOUT_MS
                    + "ms; finalizing with available streams");
            finalizeNowLocked();
        }

        private synchronized void onCompanionGraceExpired() {
            if (finished) {
                return;
            }
            finalizeNowLocked();
        }

        private void finalizeNowLocked() {
            finished = true;
            if (primaryTimeoutTask != null) {
                mainHandler.removeCallbacks(primaryTimeoutTask);
                primaryTimeoutTask = null;
            }
            if (companionTimeoutTask != null) {
                mainHandler.removeCallbacks(companionTimeoutTask);
                companionTimeoutTask = null;
            }

            final JsonObject pJson = this.primaryJson;
            final JsonObject aJson = this.androidJson;
            final String pSource = this.primarySourceClient;
            final String pTrace = this.primaryClientTrace;
            final List<String> pFailed = new ArrayList<>(this.primaryPermanentlyFailedClients);
            final String pErr = this.primaryError;
            final String aErr = this.androidError;

            parseExecutor.execute(() -> {
                StreamListResult parsed = null;
                try {
                    String effectiveSource = isPlayablePlayerJson(pJson)
                            ? pSource
                            : (isPlayablePlayerJson(aJson) ? "ANDROID" : "");
                    parsed = parsePlayerResponses(
                            pJson, aJson, effectiveSource, pTrace, false, pFailed);
                } catch (Throwable t) {
                    Log.e(TAG, "Lỗi phân tích phản hồi trình phát cho " + videoId, t);
                }
                if (parsed != null && parsed.options != null && !parsed.options.isEmpty()) {
                    postSuccess(callback, parsed);
                    return;
                }

                String reason = (pErr != null && !pErr.isEmpty()) ? pErr : extractPlayabilityReason(pJson, null);
                if (reason == null || reason.isEmpty()) {
                    reason = extractPlayabilityReason(aJson, null);
                }
                if (reason == null || reason.isEmpty()) {
                    reason = aErr;
                }
                if (reason == null || reason.isEmpty()) {
                    reason = (pTrace != null && !pTrace.isEmpty()) ? pTrace : "Không tìm thấy luồng phát hợp lệ";
                }
                fallbackToInvidious(videoId, callback, reason);
            });
        }
    }

    private void fetchVisionOsVisitorData(final ApiCallback<String> callback) {
        String existing = cachedVisionOsVisitorData;
        if (existing != null && !existing.isEmpty()) {
            callback.onSuccess(existing);
            return;
        }
        try {
            JsonObject context = new JsonObject();
            JsonObject client = new JsonObject();
            client.addProperty("clientName", "WEB");
            client.addProperty("clientVersion", RemoteClientConfig.getInstance().get().webVersion);
            client.addProperty("hl", preferredHl);
            client.addProperty("gl", preferredGl);
            context.add("client", client);
            JsonObject root = new JsonObject();
            root.add("context", context);

            Request request = new Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
                    .post(RequestBody.create(JSON_MEDIA, root.toString()))
                    .addHeader("Content-Type", "application/json")
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .build();

            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    callback.onError("Lỗi visitor_id: " + e.getMessage());
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            callback.onError("HTTP visitor_id: " + response.code());
                            return;
                        }
                        String respStr = response.body().string();
                        JsonObject json = new JsonParser().parse(respStr).getAsJsonObject();
                        String visitorData = null;
                        if (json.has("responseContext")) {
                            JsonObject rc = json.getAsJsonObject("responseContext");
                            if (rc.has("visitorData")) {
                                visitorData = rc.get("visitorData").getAsString();
                            }
                        }
                        if (visitorData != null && !visitorData.isEmpty()) {
                            cachedVisionOsVisitorData = visitorData;
                            if (appContext != null) {
                                try {
                                    appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                            .edit().putString(KEY_VISION_VISITOR_DATA, visitorData).apply();
                                } catch (Exception ignored) {
                                }
                            }
                            callback.onSuccess(visitorData);
                        } else {
                            callback.onError("Thiếu visitorData VISIONOS");
                        }
                    } catch (Exception e) {
                        callback.onError("Lỗi phân tích visitor_id: " + e.getMessage());
                    } finally {
                        response.close();
                    }
                }
            });
        } catch (Exception e) {
            callback.onError("Lỗi tạo yêu cầu visitor_id: " + e.getMessage());
        }
    }

    private void requestPrimaryClientJsonWithTrace(final String videoId, final ApiCallback<PrimaryJsonOutcome> callback) {
        if (YouTubeOAuthManager.getInstance().isLoggedIn()) {
            requestTvHtml5PlayerJson(videoId, new ApiCallback<JsonObject>() {
                @Override
                public void onSuccess(JsonObject result) {
                    if (isPlayablePlayerJson(result)) {
                        callback.onSuccess(new PrimaryJsonOutcome(result, TVHTML5_CLIENT_NAME, "TVHTML5(ok)"));
                    } else {
                        String reason = extractPlayabilityReason(result, "unplayable");
                        Log.w(TAG, "TVHTML5 không phát được (" + reason + "), dự phòng luồng unauth ("
                                + getActiveClientProfileName() + ")");
                        requestUnauthenticatedPrimaryJsonWithTrace(videoId, new ApiCallback<PrimaryJsonOutcome>() {
                            @Override
                            public void onSuccess(PrimaryJsonOutcome out) {
                                callback.onSuccess(new PrimaryJsonOutcome(
                                        out.json, out.sourceClient, "TVHTML5(" + reason + ") -> " + out.trace,
                                        out.permanentlyFailedClients));
                            }

                            @Override
                            public void onError(String error) {
                                callback.onError("TVHTML5(" + reason + ") -> " + error);
                            }
                        });
                    }
                }

                @Override
                public void onError(String error) {
                    Log.w(TAG, "TVHTML5 lỗi (" + error + "), dự phòng luồng unauth ("
                            + getActiveClientProfileName() + ")");
                    requestUnauthenticatedPrimaryJsonWithTrace(videoId, new ApiCallback<PrimaryJsonOutcome>() {
                        @Override
                        public void onSuccess(PrimaryJsonOutcome out) {
                            callback.onSuccess(new PrimaryJsonOutcome(
                                    out.json, out.sourceClient, "TVHTML5(err) -> " + out.trace,
                                    out.permanentlyFailedClients));
                        }

                        @Override
                        public void onError(String err2) {
                            callback.onError("TVHTML5(err) -> " + err2);
                        }
                    });
                }
            });
            return;
        }
        requestUnauthenticatedPrimaryJsonWithTrace(videoId, callback);
    }

    private void requestUnauthenticatedPrimaryJsonWithTrace(
            final String videoId,
            final ApiCallback<PrimaryJsonOutcome> callback) {
        final int profile = activePrimaryProfile;
        final String[] order;
        if (profile == 3) {
            order = new String[] {
                    IOS_PRODUCER_CLIENT_NAME, VISIONOS_CLIENT_NAME, ANDROID_VR_CLIENT_NAME, IOS_CLIENT_NAME };
        } else if (profile == 1) {
            order = new String[] {
                    IOS_CLIENT_NAME, IOS_PRODUCER_CLIENT_NAME, VISIONOS_CLIENT_NAME, ANDROID_VR_CLIENT_NAME };
        } else if (profile == 2) {
            order = new String[] {
                    ANDROID_VR_CLIENT_NAME, IOS_PRODUCER_CLIENT_NAME, VISIONOS_CLIENT_NAME, IOS_CLIENT_NAME };
        } else {
            order = new String[] {
                    VISIONOS_CLIENT_NAME, IOS_PRODUCER_CLIENT_NAME, ANDROID_VR_CLIENT_NAME, IOS_CLIENT_NAME };
        }
        requestClientOrderWithFallbackTrace(videoId, order, 0, "", new ArrayList<String>(), callback);
    }

    private void requestClientOrderWithFallbackTrace(
            final String videoId,
            final String[] order,
            final int index,
            final String prefixTrace,
            final List<String> permanentlyFailed,
            final ApiCallback<PrimaryJsonOutcome> callback) {
        if (index >= order.length) {
            callback.onError(prefixTrace.isEmpty() ? "Tất cả client dự phòng đều thất bại" : prefixTrace);
            return;
        }
        final String clientName = order[index];
        ApiCallback<JsonObject> singleCb = new ApiCallback<JsonObject>() {
            @Override
            public void onSuccess(JsonObject result) {
                if (isPlayablePlayerJson(result)) {
                    String t = prefixTrace.isEmpty()
                            ? (clientName + "(ok)")
                            : (prefixTrace + " -> " + clientName + "(ok)");
                    callback.onSuccess(new PrimaryJsonOutcome(result, clientName, t, permanentlyFailed));
                } else {
                    String reason = extractPlayabilityReason(result, "unplayable");
                    if (isPermanentBlockStatus(result) && !permanentlyFailed.contains(clientName)) {
                        permanentlyFailed.add(clientName);
                    }
                    String nextTrace = prefixTrace.isEmpty()
                            ? (clientName + "(" + reason + ")")
                            : (prefixTrace + " -> " + clientName + "(" + reason + ")");
                    if (index + 1 < order.length) {
                        Log.w(TAG, clientName + " không phát được (" + reason + "), chuyển sang " + order[index + 1]);
                        requestClientOrderWithFallbackTrace(
                                videoId, order, index + 1, nextTrace, permanentlyFailed, callback);
                    } else {
                        callback.onError(nextTrace);
                    }
                }
            }

            @Override
            public void onError(String error) {
                String errText = error != null ? error : "error";
                String nextTrace = prefixTrace.isEmpty()
                        ? (clientName + "(err:" + errText + ")")
                        : (prefixTrace + " -> " + clientName + "(err:" + errText + ")");
                if (index + 1 < order.length) {
                    Log.w(TAG, clientName + " lỗi (" + errText + "), chuyển sang " + order[index + 1]);
                    requestClientOrderWithFallbackTrace(
                            videoId, order, index + 1, nextTrace, permanentlyFailed, callback);
                } else {
                    callback.onError(nextTrace);
                }
            }
        };

        if (IOS_PRODUCER_CLIENT_NAME.equals(clientName)) {
            requestIosProducerPlayerJson(videoId, singleCb);
        } else if (ANDROID_VR_CLIENT_NAME.equals(clientName)) {
            requestAndroidVrPlayerJson(videoId, singleCb);
        } else if (IOS_CLIENT_NAME.equals(clientName)) {
            requestIosPlayerJson(videoId, singleCb);
        } else {
            requestVisionOsPlayerJson(videoId, true, singleCb);
        }
    }

    private void requestTvHtml5PlayerJson(final String videoId, final ApiCallback<JsonObject> callback) {
        YouTubeOAuthManager.getInstance().getValidAccessToken(new YouTubeOAuthManager.TokenCallback() {
            @Override
            public void onTokenReady(final String accessToken) {
                parseExecutor.execute(() -> {
                    TvPlayerJsDecryptor decryptor = TvPlayerJsDecryptor.getInstance();
                    decryptor.ensureLoaded(okHttpClient);
                    int sts = decryptor.getSignatureTimestamp();
                    try {
                        JsonObject client = new JsonObject();
                        client.addProperty("clientName", TVHTML5_CLIENT_NAME);
                        client.addProperty("clientVersion", TVHTML5_CLIENT_VERSION);
                        client.addProperty("userAgent", TVHTML5_USER_AGENT);
                        client.addProperty("hl", "vi");
                        client.addProperty("gl", "VN");

                        JsonObject context = new JsonObject();
                        context.add("client", client);

                        JsonObject root = new JsonObject();
                        root.add("context", context);
                        root.addProperty("videoId", videoId);
                        root.addProperty("cpn", randomAlphaNum(16));
                        root.addProperty("contentCheckOk", true);
                        root.addProperty("racyCheckOk", true);
                        if (sts > 0) {
                            JsonObject contentPb = new JsonObject();
                            contentPb.addProperty("signatureTimestamp", sts);
                            JsonObject pbContext = new JsonObject();
                            pbContext.add("contentPlaybackContext", contentPb);
                            root.add("playbackContext", pbContext);
                        }

                        Request request = new Request.Builder()
                                .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                                .post(RequestBody.create(JSON_MEDIA, root.toString()))
                                .addHeader("Content-Type", "application/json")
                                .addHeader("User-Agent", TVHTML5_USER_AGENT)
                                .addHeader("Authorization", "Bearer " + accessToken)
                                .addHeader("Origin", "https://www.youtube.com")
                                .addHeader("Referer", "https://www.youtube.com/tv")
                                .addHeader("X-YouTube-Client-Name", "7")
                                .addHeader("X-YouTube-Client-Version", TVHTML5_CLIENT_VERSION)
                                .build();

                        executeSimplePlayerRequest(request, "TVHTML5", callback);
                    } catch (Exception e) {
                        callback.onError("Lỗi tạo yêu cầu TVHTML5: " + e.getMessage());
                    }
                });
            }

            @Override
            public void onUnavailable() {
                callback.onError("Chưa đăng nhập OAuth TVHTML5");
            }
        });
    }

    private void requestAndroidVrPlayerJson(final String videoId, final ApiCallback<JsonObject> callback) {
        // Call ANDROID_VR without poisoned WEB/VISIONOS visitorData first.
        executeAndroidVrPlayerCall(videoId, null, new ApiCallback<JsonObject>() {
            @Override
            public void onSuccess(JsonObject result) {
                if (isPlayablePlayerJson(result) || isPermanentBlockStatus(result)) {
                    callback.onSuccess(result);
                    return;
                }
                // Only if unplayable and non-permanent, retry once with a native ANDROID_VR visitor_id.
                fetchAndroidVrVisitorData(new ApiCallback<String>() {
                    @Override
                    public void onSuccess(String vrVisitorData) {
                        executeAndroidVrPlayerCall(videoId, vrVisitorData, callback);
                    }

                    @Override
                    public void onError(String error) {
                        callback.onSuccess(result);
                    }
                });
            }

            @Override
            public void onError(String error) {
                callback.onError(error);
            }
        });
    }

    private void fetchAndroidVrVisitorData(final ApiCallback<String> callback) {
        try {
            JsonObject client = new JsonObject();
            client.addProperty("clientName", ANDROID_VR_CLIENT_NAME);
            client.addProperty("clientVersion", ANDROID_VR_CLIENT_VERSION);
            client.addProperty("deviceMake", "Oculus");
            client.addProperty("deviceModel", "Quest 3");
            client.addProperty("osName", "Android");
            client.addProperty("osVersion", "12L");
            client.addProperty("androidSdkVersion", 32);
            client.addProperty("userAgent", ANDROID_VR_USER_AGENT);
            client.addProperty("hl", "vi");
            client.addProperty("gl", "VN");
            JsonObject context = new JsonObject();
            context.add("client", client);
            JsonObject root = new JsonObject();
            root.add("context", context);

            Request request = new Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
                    .post(RequestBody.create(JSON_MEDIA, root.toString()))
                    .addHeader("Content-Type", "application/json")
                    .addHeader("User-Agent", ANDROID_VR_USER_AGENT)
                    .addHeader("X-YouTube-Client-Name", "28")
                    .addHeader("X-YouTube-Client-Version", ANDROID_VR_CLIENT_VERSION)
                    .build();

            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    callback.onError(e.getMessage());
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            callback.onError("HTTP " + response.code());
                            return;
                        }
                        JsonObject json = new JsonParser().parse(response.body().string()).getAsJsonObject();
                        String vd = "";
                        if (json.has("responseContext") && json.getAsJsonObject("responseContext").has("visitorData")) {
                            vd = json.getAsJsonObject("responseContext").get("visitorData").getAsString();
                        }
                        if (!vd.isEmpty()) {
                            callback.onSuccess(vd);
                        } else {
                            callback.onError("missing visitorData");
                        }
                    } catch (Exception e) {
                        callback.onError(e.getMessage());
                    } finally {
                        response.close();
                    }
                }
            });
        } catch (Exception e) {
            callback.onError(e.getMessage());
        }
    }

    private void executeAndroidVrPlayerCall(final String videoId, final String visitorData,
            final ApiCallback<JsonObject> callback) {
        try {
            RemoteClientConfig.ConfigSnapshot rc = RemoteClientConfig.getInstance().get();
            JsonObject client = new JsonObject();
            client.addProperty("clientName", ANDROID_VR_CLIENT_NAME);
            client.addProperty("clientVersion", rc.androidVrVersion);
            client.addProperty("deviceMake", "Oculus");
            client.addProperty("deviceModel", "Quest 3");
            client.addProperty("osName", "Android");
            client.addProperty("osVersion", "12L");
            client.addProperty("androidSdkVersion", 32);
            client.addProperty("userAgent", rc.androidVrUserAgent);
            if (visitorData != null && !visitorData.isEmpty()) {
                client.addProperty("visitorData", visitorData);
            }
            client.addProperty("hl", preferredHl);
            client.addProperty("gl", preferredGl);

            JsonObject context = new JsonObject();
            context.add("client", client);

            JsonObject root = new JsonObject();
            root.add("context", context);
            root.addProperty("videoId", videoId);
            root.addProperty("cpn", randomAlphaNum(16));
            root.addProperty("contentCheckOk", true);
            root.addProperty("racyCheckOk", true);

            Request.Builder rb = new Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .post(RequestBody.create(JSON_MEDIA, root.toString()))
                    .addHeader("Content-Type", "application/json")
                    .addHeader("User-Agent", rc.androidVrUserAgent)
                    .addHeader("X-YouTube-Client-Name", "28")
                    .addHeader("X-YouTube-Client-Version", rc.androidVrVersion);
            if (visitorData != null && !visitorData.isEmpty()) {
                rb.addHeader("X-Goog-Visitor-Id", visitorData);
            }

            executeSimplePlayerRequest(rb.build(), "ANDROID_VR", callback);
        } catch (Exception e) {
            callback.onError("Lỗi tạo yêu cầu ANDROID_VR: " + e.getMessage());
        }
    }

    private void requestIosProducerPlayerJson(final String videoId, final ApiCallback<JsonObject> callback) {
        executeIosProducerPlayerCall(videoId, null, new ApiCallback<JsonObject>() {
            @Override
            public void onSuccess(JsonObject result) {
                if (isPlayablePlayerJson(result) || isPermanentBlockStatus(result)) {
                    callback.onSuccess(result);
                    return;
                }
                fetchVisionOsVisitorData(new ApiCallback<String>() {
                    @Override
                    public void onSuccess(String freshVisitorData) {
                        executeIosProducerPlayerCall(videoId, freshVisitorData, callback);
                    }

                    @Override
                    public void onError(String error) {
                        callback.onSuccess(result);
                    }
                });
            }

            @Override
            public void onError(final String firstError) {
                Log.w(TAG, "IOS_PRODUCER lỗi tạm thời (" + firstError + "), thử lại 1 lần...");
                mainHandler.postDelayed(() -> executeIosProducerPlayerCall(videoId, null, new ApiCallback<JsonObject>() {
                    @Override
                    public void onSuccess(JsonObject retryResult) {
                        callback.onSuccess(retryResult);
                    }

                    @Override
                    public void onError(String retryError) {
                        callback.onError(retryError != null && !retryError.isEmpty() ? retryError : firstError);
                    }
                }), 300L);
            }
        });
    }

    private void executeIosProducerPlayerCall(
            final String videoId,
            final String visitorData,
            final ApiCallback<JsonObject> callback) {
        try {
            RemoteClientConfig.ConfigSnapshot rc = RemoteClientConfig.getInstance().get();
            JsonObject client = new JsonObject();
            client.addProperty("clientName", IOS_PRODUCER_CLIENT_NAME);
            client.addProperty("clientVersion", rc.iosProducerVersion);
            client.addProperty("deviceMake", "Apple");
            client.addProperty("deviceModel", "iPhone16,2");
            client.addProperty("osName", "iPhone");
            client.addProperty("osVersion", "18.3.2.22D82");
            client.addProperty("userAgent", rc.iosProducerUserAgent);
            if (visitorData != null && !visitorData.isEmpty()) {
                client.addProperty("visitorData", visitorData);
            }
            client.addProperty("hl", preferredHl);
            client.addProperty("gl", preferredGl);

            JsonObject context = new JsonObject();
            context.add("client", client);

            JsonObject root = new JsonObject();
            root.add("context", context);
            root.addProperty("videoId", videoId);
            root.addProperty("cpn", randomAlphaNum(16));
            root.addProperty("contentCheckOk", true);
            root.addProperty("racyCheckOk", true);

            Request.Builder rb = new Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .post(RequestBody.create(JSON_MEDIA, root.toString()))
                    .addHeader("Content-Type", "application/json")
                    .addHeader("User-Agent", rc.iosProducerUserAgent)
                    .addHeader("X-YouTube-Client-Name", "92")
                    .addHeader("X-YouTube-Client-Version", rc.iosProducerVersion);
            if (visitorData != null && !visitorData.isEmpty()) {
                rb.addHeader("X-Goog-Visitor-Id", visitorData);
            }

            executeSimplePlayerRequest(rb.build(), IOS_PRODUCER_CLIENT_NAME, callback);
        } catch (Exception e) {
            callback.onError("Lỗi tạo yêu cầu IOS_PRODUCER: " + e.getMessage());
        }
    }

    private void requestIosPlayerJson(final String videoId, final ApiCallback<JsonObject> callback) {
        try {
            RemoteClientConfig.ConfigSnapshot rc = RemoteClientConfig.getInstance().get();
            JsonObject client = new JsonObject();
            client.addProperty("clientName", IOS_CLIENT_NAME);
            client.addProperty("clientVersion", rc.iosVersion);
            client.addProperty("deviceMake", "Apple");
            client.addProperty("deviceModel", "iPhone16,2");
            client.addProperty("osName", "iPhone");
            client.addProperty("osVersion", "18.3.2.22D82");
            client.addProperty("userAgent", rc.iosUserAgent);
            client.addProperty("hl", preferredHl);
            client.addProperty("gl", preferredGl);

            JsonObject context = new JsonObject();
            context.add("client", client);

            JsonObject root = new JsonObject();
            root.add("context", context);
            root.addProperty("videoId", videoId);
            root.addProperty("cpn", randomAlphaNum(16));
            root.addProperty("contentCheckOk", true);
            root.addProperty("racyCheckOk", true);

            Request request = new Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .post(RequestBody.create(JSON_MEDIA, root.toString()))
                    .addHeader("Content-Type", "application/json")
                    .addHeader("User-Agent", rc.iosUserAgent)
                    .addHeader("X-YouTube-Client-Name", "5")
                    .addHeader("X-YouTube-Client-Version", rc.iosVersion)
                    .build();

            executeSimplePlayerRequest(request, "IOS", callback);
        } catch (Exception e) {
            callback.onError("Lỗi tạo yêu cầu IOS: " + e.getMessage());
        }
    }

    private void executeSimplePlayerRequest(Request request, final String label, final ApiCallback<JsonObject> callback) {
        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                callback.onError("Lỗi kết nối " + label + ": " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        callback.onError("Mã phản hồi " + label + ": " + response.code());
                        return;
                    }
                    String respStr = response.body().string();
                    JsonObject json = new JsonParser().parse(respStr).getAsJsonObject();
                    callback.onSuccess(json);
                } catch (Exception e) {
                    callback.onError("Lỗi phân tích " + label + ": " + e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private void requestVisionOsPlayerJson(
            final String videoId,
            final boolean allowVisitorRefresh,
            final ApiCallback<JsonObject> callback) {
        String visitor = cachedVisionOsVisitorData;
        if (visitor != null && !visitor.trim().isEmpty()) {
            executeVisionOsPlayerCall(videoId, visitor, allowVisitorRefresh, callback);
            return;
        }

        fetchVisionOsVisitorData(new ApiCallback<String>() {
            @Override
            public void onSuccess(String freshVisitorData) {
                executeVisionOsPlayerCall(videoId, freshVisitorData, false, callback);
            }

            @Override
            public void onError(String error) {
                Log.w(TAG, "Không lấy được visitorData mới, dùng mặc định tạm thời: " + error);
                executeVisionOsPlayerCall(videoId, DEFAULT_VISIONOS_VISITOR_DATA, false, callback);
            }
        });
    }

    private void executeVisionOsPlayerCall(
            final String videoId,
            final String visitorData,
            final boolean allowVisitorRefresh,
            final ApiCallback<JsonObject> callback) {
        try {
            JsonObject context = new JsonObject();
            context.add("client", buildVisionOsClientJson(visitorData));
            JsonObject reqMeta = new JsonObject();
            reqMeta.add("internalExperimentFlags", new JsonArray());
            reqMeta.addProperty("useSsl", true);
            context.add("request", reqMeta);

            JsonObject root = new JsonObject();
            root.add("context", context);
            root.addProperty("videoId", videoId);
            root.addProperty("cpn", randomAlphaNum(16));
            root.addProperty("contentCheckOk", true);
            root.addProperty("racyCheckOk", true);

            RemoteClientConfig.ConfigSnapshot rc = RemoteClientConfig.getInstance().get();
            String url = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false";
            Request.Builder reqBuilder = new Request.Builder()
                    .url(url)
                    .post(RequestBody.create(JSON_MEDIA, root.toString()))
                    .addHeader("Content-Type", "application/json")
                    .addHeader("User-Agent", rc.visionOsUserAgent)
                    .addHeader("X-YouTube-Client-Name", "101")
                    .addHeader("X-YouTube-Client-Version", rc.visionOsVersion)
                    .addHeader("Origin", "https://www.youtube.com")
                    .addHeader("Referer", "https://www.youtube.com/");
            if (visitorData != null && !visitorData.trim().isEmpty()) {
                reqBuilder.addHeader("X-Goog-Visitor-Id", visitorData.trim());
            }
            Request request = reqBuilder.build();

            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    callback.onError("Lỗi kết nối VISIONOS: " + e.getMessage());
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            if (allowVisitorRefresh) {
                                clearVisionOsVisitorData();
                                fetchVisionOsVisitorData(new ApiCallback<String>() {
                                    @Override
                                    public void onSuccess(String freshVisitorData) {
                                        executeVisionOsPlayerCall(videoId, freshVisitorData, false, callback);
                                    }

                                    @Override
                                    public void onError(String error) {
                                        callback.onError("Mã phản hồi VISIONOS: " + response.code());
                                    }
                                });
                                return;
                            }
                            callback.onError("Mã phản hồi VISIONOS: " + response.code());
                            return;
                        }
                        String respStr = response.body().string();
                        JsonObject json = new JsonParser().parse(respStr).getAsJsonObject();
                        if (!isPlayablePlayerJson(json) && allowVisitorRefresh && !isPermanentBlockStatus(json)) {
                            Log.w(TAG,
                                    "VisionOS player not playable, clearing visitorData and retrying with fresh visitorData...");
                            clearVisionOsVisitorData();
                            fetchVisionOsVisitorData(new ApiCallback<String>() {
                                @Override
                                public void onSuccess(String freshVisitorData) {
                                    executeVisionOsPlayerCall(videoId, freshVisitorData, false, callback);
                                }

                                @Override
                                public void onError(String error) {
                                    callback.onSuccess(json);
                                }
                            });
                            return;
                        }
                        callback.onSuccess(json);
                    } catch (Exception e) {
                        callback.onError("Lỗi phân tích VISIONOS: " + e.getMessage());
                    } finally {
                        response.close();
                    }
                }
            });
        } catch (Exception e) {
            callback.onError("Lỗi tạo yêu cầu VISIONOS: " + e.getMessage());
        }
    }

    private void requestAndroidPlayerJson(
            final String videoId,
            final String clientVersion,
            final ApiCallback<JsonObject> callback) {
        try {
            JsonObject context = new JsonObject();
            context.add("client", buildAndroidClientJson(clientVersion));
            JsonObject root = new JsonObject();
            root.add("context", context);
            root.addProperty("videoId", videoId);
            root.addProperty("contentCheckOk", true);
            root.addProperty("racyCheckOk", true);

            String ua = "com.google.android.youtube/" + clientVersion + " (Linux; U; Android 11) gzip";
            Request request = new Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .post(RequestBody.create(JSON_MEDIA, root.toString()))
                    .addHeader("Content-Type", "application/json")
                    .addHeader("User-Agent", ua)
                    .addHeader("X-YouTube-Client-Name", "3")
                    .addHeader("X-YouTube-Client-Version", clientVersion)
                    .build();

            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    callback.onError("Lỗi kết nối YouTube: " + e.getMessage());
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            callback.onError("Mã phản hồi YouTube: " + response.code());
                            return;
                        }
                        String respStr = response.body().string();
                        JsonObject json = new JsonParser().parse(respStr).getAsJsonObject();
                        callback.onSuccess(json);
                    } catch (Exception e) {
                        callback.onError("Lỗi phân tích luồng phát");
                    } finally {
                        response.close();
                    }
                }
            });
        } catch (Exception e) {
            callback.onError("Lỗi tạo yêu cầu: " + e.getMessage());
        }
    }

    private static JsonObject buildVisionOsClientJson(String visitorData) {
        RemoteClientConfig.ConfigSnapshot rc = RemoteClientConfig.getInstance().get();
        JsonObject client = new JsonObject();
        client.addProperty("clientName", VISIONOS_CLIENT_NAME);
        client.addProperty("clientVersion", rc.visionOsVersion);
        client.addProperty("clientScreen", "WATCH");
        client.addProperty("platform", "MOBILE");
        if (visitorData != null && !visitorData.isEmpty()) {
            client.addProperty("visitorData", visitorData);
        }
        client.addProperty("deviceMake", "Apple");
        client.addProperty("deviceModel", rc.visionOsDeviceModel);
        client.addProperty("osName", "visionOS");
        client.addProperty("osVersion", rc.visionOsOsVersion);
        client.addProperty("userAgent", rc.visionOsUserAgent);
        client.addProperty("hl", "vi");
        client.addProperty("gl", "VN");
        client.addProperty("utcOffsetMinutes", 0);
        return client;
    }

    private static JsonObject buildAndroidClientJson(String clientVersion) {
        JsonObject client = new JsonObject();
        client.addProperty("clientName", "ANDROID");
        client.addProperty("clientVersion", clientVersion);
        client.addProperty("androidSdkVersion", 30);
        client.addProperty("userAgent",
                "com.google.android.youtube/" + clientVersion + " (Linux; U; Android 11) gzip");
        client.addProperty("osName", "Android");
        client.addProperty("osVersion", "11");
        client.addProperty("hl", "vi");
        client.addProperty("gl", "VN");
        return client;
    }

    private static String randomAlphaNum(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(CPN_ALPHABET.charAt(SECURE_RANDOM.nextInt(CPN_ALPHABET.length())));
        }
        return sb.toString();
    }

    private static String optString(JsonObject obj, String key, String fallback) {
        if (obj == null || !obj.has(key)) {
            return fallback;
        }
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return el.getAsString();
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static int optInt(JsonObject obj, String key, int fallback) {
        if (obj == null || !obj.has(key)) {
            return fallback;
        }
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return el.getAsInt();
        } catch (Exception ignored) {
            try {
                return Integer.parseInt(el.getAsString().trim());
            } catch (Exception ignored2) {
                return fallback;
            }
        }
    }

    private static boolean optBoolean(JsonObject obj, String key, boolean fallback) {
        if (obj == null || !obj.has(key)) {
            return fallback;
        }
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return el.getAsBoolean();
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static double optDouble(JsonObject obj, String key, double fallback) {
        if (obj == null || !obj.has(key)) {
            return fallback;
        }
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return el.getAsDouble();
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static JsonObject optObject(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) {
            return null;
        }
        JsonElement el = obj.get(key);
        return (el != null && el.isJsonObject()) ? el.getAsJsonObject() : null;
    }

    private static JsonArray optArray(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) {
            return null;
        }
        JsonElement el = obj.get(key);
        return (el != null && el.isJsonArray()) ? el.getAsJsonArray() : null;
    }

    public static boolean isPlayablePlayerJson(JsonObject json) {
        JsonObject sd = optObject(json, "streamingData");
        if (json == null || sd == null) {
            return false;
        }
        JsonObject statusObj = optObject(json, "playabilityStatus");
        if (statusObj != null) {
            String status = optString(statusObj, "status", "");
            if (!"OK".equalsIgnoreCase(status)) {
                return false;
            }
        }
        return hasUsableStreamInStreamingData(sd);
    }

    private static boolean hasUsableStreamInStreamingData(JsonObject sd) {
        if (sd == null) {
            return false;
        }
        String hls = optString(sd, "hlsManifestUrl", "");
        if (hls != null && !hls.trim().isEmpty()) {
            return true;
        }
        if (hasDirectOrCipherUrl(optArray(sd, "formats"))) {
            return true;
        }
        return hasDirectOrCipherUrl(optArray(sd, "adaptiveFormats"));
    }

    private static boolean hasDirectOrCipherUrl(JsonArray formats) {
        if (formats == null) {
            return false;
        }
        for (JsonElement el : formats) {
            if (el == null || !el.isJsonObject()) {
                continue;
            }
            JsonObject f = el.getAsJsonObject();
            String url = optString(f, "url", "");
            if (url != null && !url.trim().isEmpty()) {
                return true;
            }
            String sigCipher = optString(f, "signatureCipher", "");
            if (sigCipher != null && !sigCipher.trim().isEmpty()) {
                return true;
            }
            String cipher = optString(f, "cipher", "");
            if (cipher != null && !cipher.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPermanentBlockStatus(JsonObject json) {
        JsonObject statusObj = optObject(json, "playabilityStatus");
        if (statusObj == null) {
            return false;
        }
        String status = optString(statusObj, "status", "");
        String reason = optString(statusObj, "reason", "");
        String lowerReason = reason.toLowerCase(Locale.ROOT);
        // Bot challenge / sign-in requirement is NOT permanent! It is resolved by
        // refreshing visitorData
        if (lowerReason.contains("robot")
                || lowerReason.contains("xác nhận")
                || lowerReason.contains("sign in")
                || lowerReason.contains("đăng nhập")
                || "LOGIN_REQUIRED".equalsIgnoreCase(status)) {
            return false;
        }
        return "UNPLAYABLE".equalsIgnoreCase(status);
    }

    public static String extractPlayabilityReason(JsonObject json, String fallback) {
        JsonObject statusObj = optObject(json, "playabilityStatus");
        if (statusObj != null) {
            String status = optString(statusObj, "status", "");
            if (!"OK".equalsIgnoreCase(status)) {
                return optString(statusObj, "reason", "Video không hỗ trợ");
            }
        }
        JsonObject sd = optObject(json, "streamingData");
        if (sd != null && !hasUsableStreamInStreamingData(sd)) {
            return "SABR-only (không có URL phát)";
        }
        return fallback;
    }

    public static StreamListResult parsePlayerResponses(
            JsonObject primaryJson,
            JsonObject progressiveFallbackJson) {
        return parsePlayerResponses(primaryJson, progressiveFallbackJson, "", "", true);
    }

    public static StreamListResult parsePlayerResponses(
            JsonObject primaryJson,
            JsonObject progressiveFallbackJson,
            String sourceClient,
            String clientTrace,
            boolean allowCachedHls) {
        return parsePlayerResponses(primaryJson, progressiveFallbackJson, sourceClient, clientTrace, allowCachedHls,
                null);
    }

    public static StreamListResult parsePlayerResponses(
            JsonObject primaryJson,
            JsonObject progressiveFallbackJson,
            String sourceClient,
            String clientTrace,
            boolean allowCachedHls,
            List<String> permanentlyFailedClients) {
        JsonObject effectivePrimary = isPlayablePlayerJson(primaryJson)
                ? primaryJson
                : (isPlayablePlayerJson(progressiveFallbackJson) ? progressiveFallbackJson : null);
        if (effectivePrimary == null) {
            return null;
        }
        JsonObject companion = (effectivePrimary == primaryJson && isPlayablePlayerJson(progressiveFallbackJson))
                ? progressiveFallbackJson
                : null;

        String videoTitle = "";
        String author = "";
        String videoIdStr = "";
        String viewCountFormatted = "";
        String publishDateText = "";
        double durationSeconds = 0.0;
        boolean vdIsLive = false;
        JsonObject vd = optObject(effectivePrimary, "videoDetails");
        if (vd != null) {
            videoIdStr = optString(vd, "videoId", "");
            videoTitle = optString(vd, "title", "");
            author = optString(vd, "author", "");
            vdIsLive = optBoolean(vd, "isLive", false);
            String rawViews = optString(vd, "viewCount", "");
            if (!rawViews.isEmpty()) {
                viewCountFormatted = formatVietnameseViewCount(rawViews);
            }
            String lenStr = optString(vd, "lengthSeconds", "");
            if (!lenStr.isEmpty()) {
                try {
                    durationSeconds = Double.parseDouble(lenStr);
                } catch (Exception ignored) {
                }
            }
        }
        JsonObject micro = optObject(effectivePrimary, "microformat");
        if (micro != null) {
            try {
                JsonObject pmr = optObject(micro, "playerMicroformatRenderer");
                if (pmr != null) {
                    String pub = optString(pmr, "publishDate", "");
                    if (!pub.isEmpty()) {
                        publishDateText = formatPublishDateText(pub);
                    } else {
                        String up = optString(pmr, "uploadDate", "");
                        if (!up.isEmpty()) {
                            publishDateText = formatPublishDateText(up);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }

        List<CaptionTrack> captionTracks = parseCaptionTracks(effectivePrimary);
        if (captionTracks.isEmpty() && companion != null) {
            captionTracks = parseCaptionTracks(companion);
        }

        JsonObject sd = optObject(effectivePrimary, "streamingData");
        if (sd == null) {
            return null;
        }
        Map<String, StreamOption> qualityMap = new HashMap<>();
        Map<String, Integer> qualityFpsMap = new HashMap<>();

        String hlsManifestUrl = optString(sd, "hlsManifestUrl", null);
        if (hlsManifestUrl != null && !hlsManifestUrl.trim().isEmpty()) {
            if (!videoIdStr.isEmpty()) {
                if (S_HLS_URL_CACHE.size() >= MAX_HLS_CACHE_ENTRIES) {
                    S_HLS_URL_CACHE.clear();
                }
                S_HLS_URL_CACHE.put(videoIdStr, hlsManifestUrl);
            }
        } else if (allowCachedHls && !videoIdStr.isEmpty()) {
            hlsManifestUrl = S_HLS_URL_CACHE.get(videoIdStr);
        }

        // Keep adaptive streams bound to the selected primary client. Mixing adaptive
        // URLs from different client contexts can produce incompatible URL/header pairs.
        // The companion response is only used as a progressive fallback below.
        JsonArray adaptive = optArray(sd, "adaptiveFormats");
        if (adaptive != null) {
            AudioTrackSelection bestAudio = selectBestAacAudio(adaptive);
            if (bestAudio != null) {
                parseAdaptiveVideoStreams(adaptive, bestAudio, durationSeconds, qualityMap, qualityFpsMap,
                        hlsManifestUrl);
            }
        }

        JsonArray primaryFormats = optArray(sd, "formats");
        if (primaryFormats != null) {
            parseProgressiveFormats(primaryFormats, qualityMap, qualityFpsMap, hlsManifestUrl, false);
        }
        boolean primaryProducedStream = !qualityMap.isEmpty()
                || (hlsManifestUrl != null && !hlsManifestUrl.isEmpty());
        if (!primaryProducedStream && companion != null) {
            String fallbackTrace = (clientTrace != null && !clientTrace.isEmpty())
                    ? (clientTrace + " -> ANDROID(fallback)")
                    : "ANDROID(fallback)";
            return parsePlayerResponses(
                    companion, null, "ANDROID", fallbackTrace, allowCachedHls, permanentlyFailedClients);
        }

        JsonObject compSd = optObject(companion, "streamingData");
        JsonArray compFormats = optArray(compSd, "formats");
        if (compFormats != null) {
            parseProgressiveFormats(compFormats, qualityMap, qualityFpsMap, null, true);
        }

        // Some player clients return hlsManifestUrl on ordinary VODs alongside
        // adaptiveFormats. Treat it as LIVE only when videoDetails says live or when
        // no playable non-HLS stream exists.
        boolean isLive = vdIsLive || (qualityMap.isEmpty() && hlsManifestUrl != null && !hlsManifestUrl.isEmpty());
        if (isLive && hlsManifestUrl != null && !hlsManifestUrl.isEmpty()) {
            qualityMap.put("LIVE",
                    new StreamOption("LIVE", hlsManifestUrl, "🔴 Trực tiếp (HLS Live Stream)", true));
        }

        List<StreamOption> sortedList = sortStreamOptions(qualityMap.values());
        if (sortedList.isEmpty()) {
            return null;
        }
        int defIdx = pickDefaultStreamIndex(sortedList, isLive);
        return new StreamListResult(sortedList, defIdx, videoTitle, author, captionTracks, isLive,
                viewCountFormatted, publishDateText, sourceClient, clientTrace, permanentlyFailedClients);
    }

    public static String formatVietnameseViewCount(String rawCount) {
        if (rawCount == null) {
            return "";
        }
        String digits = rawCount.trim().replace(",", "").replace(".", "");
        if (digits.isEmpty()) {
            return "";
        }
        try {
            long count = Long.parseLong(digits);
            if (count >= 1_000_000_000L) {
                return String.format(new Locale("vi", "VN"), "%.1f T lượt xem", count / 1_000_000_000.0);
            }
            if (count >= 1_000_000L) {
                return String.format(new Locale("vi", "VN"), "%.1f Tr lượt xem", count / 1_000_000.0)
                        .replace(",0 Tr", " Tr");
            }
            if (count >= 1_000L) {
                return String.format(new Locale("vi", "VN"), "%.0f N lượt xem", count / 1_000.0);
            }
            return count + " lượt xem";
        } catch (NumberFormatException ignored) {
            return rawCount.trim();
        }
    }

    public static String formatPublishDateText(String isoDate) {
        if (isoDate == null || isoDate.trim().isEmpty()) {
            return "";
        }
        String clean = isoDate.trim();
        if (clean.length() >= 10 && clean.charAt(4) == '-' && clean.charAt(7) == '-') {
            try {
                int y = Integer.parseInt(clean.substring(0, 4));
                int m = Integer.parseInt(clean.substring(5, 7));
                int d = Integer.parseInt(clean.substring(8, 10));
                return d + " thg " + m + ", " + y;
            } catch (Exception ignored) {
            }
        }
        return clean;
    }

    private static List<CaptionTrack> parseCaptionTracks(JsonObject resJson) {
        List<CaptionTrack> captionTracks = new ArrayList<>();
        if (resJson == null || !resJson.has("captions")) {
            return captionTracks;
        }
        try {
            JsonObject capObj = resJson.getAsJsonObject("captions");
            if (capObj.has("playerCaptionsTracklistRenderer")) {
                JsonObject renderer = capObj.getAsJsonObject("playerCaptionsTracklistRenderer");
                if (renderer.has("captionTracks")) {
                    JsonArray tracks = renderer.getAsJsonArray("captionTracks");
                    for (JsonElement el : tracks) {
                        JsonObject tr = el.getAsJsonObject();
                        if (tr.has("baseUrl")) {
                            String base = tr.get("baseUrl").getAsString();
                            String lang = tr.has("languageCode") ? tr.get("languageCode").getAsString() : "";
                            String name = lang;
                            if (tr.has("name")) {
                                JsonObject nameObj = tr.getAsJsonObject("name");
                                if (nameObj.has("simpleText")) {
                                    name = nameObj.get("simpleText").getAsString();
                                } else if (nameObj.has("runs") && nameObj.getAsJsonArray("runs").size() > 0) {
                                    name = nameObj.getAsJsonArray("runs").get(0).getAsJsonObject()
                                            .get("text").getAsString();
                                }
                            }
                            captionTracks.add(new CaptionTrack(lang, name, base));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return captionTracks;
    }

    private static final class AudioTrackSelection {
        final String url;
        final String mime;
        final int bitrate;
        final int itag;
        final String initRange;
        final String indexRange;

        AudioTrackSelection(String url, String mime, int bitrate, int itag, String initRange, String indexRange) {
            this.url = url;
            this.mime = mime;
            this.bitrate = bitrate;
            this.itag = itag;
            this.initRange = initRange;
            this.indexRange = indexRange;
        }
    }

    private static String extractResolvedFormatUrl(JsonObject formatObj) {
        if (formatObj == null) {
            return null;
        }
        String directUrl = optString(formatObj, "url", null);
        String cipher = optString(formatObj, "signatureCipher", null);
        if (cipher == null || cipher.isEmpty()) {
            cipher = optString(formatObj, "cipher", null);
        }
        return TvPlayerJsDecryptor.getInstance().resolveStreamUrl(directUrl, cipher);
    }

    private static AudioTrackSelection selectBestAacAudio(JsonArray adaptive) {
        JsonObject default140 = null;
        String default140Url = null;
        JsonObject fallback140 = null;
        String fallback140Url = null;
        JsonObject fallbackMp4a = null;
        String fallbackMp4aUrl = null;

        for (JsonElement el : adaptive) {
            if (el == null || !el.isJsonObject()) {
                continue;
            }
            JsonObject af = el.getAsJsonObject();
            int itag = optInt(af, "itag", 0);
            String mime = optString(af, "mimeType", "");
            boolean isMp4a = mime.contains("mp4a")
                    || (mime.contains("audio/mp4") && !mime.contains("opus") && !mime.contains("webm"));
            if (itag != 140 && !isMp4a) {
                continue;
            }
            if (itag != 140 && fallbackMp4a != null) {
                continue;
            }
            JsonObject audioTrackObj = optObject(af, "audioTrack");
            boolean isDefaultTrack = optBoolean(audioTrackObj, "audioIsDefault", false);
            if (itag == 140 && !isDefaultTrack && fallback140 != null) {
                continue;
            }

            String resolvedUrl = extractResolvedFormatUrl(af);
            if (resolvedUrl == null) {
                continue;
            }

            if (itag == 140) {
                if (isDefaultTrack) {
                    default140 = af;
                    default140Url = resolvedUrl;
                    break;
                }
                if (fallback140 == null) {
                    fallback140 = af;
                    fallback140Url = resolvedUrl;
                }
            } else if (isMp4a && fallbackMp4a == null) {
                fallbackMp4a = af;
                fallbackMp4aUrl = resolvedUrl;
            }
        }

        JsonObject chosen = default140 != null ? default140 : (fallback140 != null ? fallback140 : fallbackMp4a);
        String chosenUrl = default140 != null ? default140Url : (fallback140 != null ? fallback140Url : fallbackMp4aUrl);
        if (chosen == null || chosenUrl == null) {
            return null;
        }
        int chosenItag = optInt(chosen, "itag", 140);
        String chosenMime = optString(chosen, "mimeType", "audio/mp4; codecs=\"mp4a.40.2\"");
        int chosenBitrate = optInt(chosen, "bitrate", 128000);
        return new AudioTrackSelection(
                chosenUrl,
                chosenMime,
                chosenBitrate,
                chosenItag > 0 ? chosenItag : 140,
                extractRangeString(chosen, "initRange"),
                extractRangeString(chosen, "indexRange"));
    }

    private static void parseAdaptiveVideoStreams(
            JsonArray adaptive,
            AudioTrackSelection bestAudio,
            double durationSeconds,
            Map<String, StreamOption> qualityMap,
            Map<String, Integer> qualityFpsMap,
            String hlsManifestUrl) {
        for (JsonElement el : adaptive) {
            if (el == null || !el.isJsonObject()) {
                continue;
            }
            JsonObject af = el.getAsJsonObject();
            String mime = optString(af, "mimeType", "");
            String lowerMime = mime.toLowerCase(Locale.US);
            boolean isAvc = lowerMime.contains("avc1") || lowerMime.contains("mp4v")
                    || (lowerMime.contains("video/mp4") && !lowerMime.contains("vp9")
                            && !lowerMime.contains("vp09") && !lowerMime.contains("av01"));
            if (!isAvc) {
                continue;
            }

            int itag = optInt(af, "itag", 0);
            String qLabel = optString(af, "qualityLabel", "");
            int fps = optInt(af, "fps", 30);
            int vBitrate = optInt(af, "bitrate", 1000000);
            int width = optInt(af, "width", 1280);
            int height = optInt(af, "height", 720);

            String canonicalLabel = normalizeAdaptiveQualityLabel(qLabel, height);
            if (canonicalLabel.isEmpty()) {
                continue;
            }
            String key = canonicalLabel + "_H.264";
            StreamOption existing = qualityMap.get(key);
            int existingFps = qualityFpsMap.containsKey(key) ? qualityFpsMap.get(key) : 60;
            if (!shouldReplaceStreamCandidate(existing, existingFps, itag, qLabel, fps, vBitrate, false)) {
                continue;
            }

            String vUrl = extractResolvedFormatUrl(af);
            if (vUrl == null) {
                continue;
            }

            double durSec = durationSeconds;
            String approxDurStr = optString(af, "approxDurationMs", "");
            if (!approxDurStr.isEmpty()) {
                try {
                    durSec = Double.parseDouble(approxDurStr) / 1000.0;
                } catch (Exception ignored) {
                }
            }

            String displayLabel = (isHighFrameRateStream(itag, qLabel, fps) && !qLabel.isEmpty())
                    ? qLabel
                    : canonicalLabel;
            String desc = formatQualityDescription(displayLabel, "H.264");
            StreamOption opt = new StreamOption(
                    displayLabel, vUrl, bestAudio.url, false, itag, desc,
                    mime, vBitrate, width, height,
                    extractRangeString(af, "initRange"),
                    extractRangeString(af, "indexRange"),
                    bestAudio.mime, bestAudio.bitrate, bestAudio.initRange, bestAudio.indexRange,
                    bestAudio.itag, durSec, "H.264", false, hlsManifestUrl);
            qualityMap.put(key, opt);
            qualityFpsMap.put(key, fps > 0 ? fps : (isHighFrameRateStream(itag, qLabel, fps) ? 60 : 30));
        }
    }

    private static void parseProgressiveFormats(
            JsonArray formats,
            Map<String, StreamOption> qualityMap,
            Map<String, Integer> qualityFpsMap,
            String hlsManifestUrl,
            boolean isCompanion) {
        for (JsonElement fEl : formats) {
            if (fEl == null || !fEl.isJsonObject()) {
                continue;
            }
            JsonObject f = fEl.getAsJsonObject();
            String mime = optString(f, "mimeType", "");
            String lowerMime = mime.toLowerCase(Locale.US);
            if (!lowerMime.isEmpty() && (lowerMime.contains("webm") || lowerMime.contains("vp9")
                    || lowerMime.contains("vp09") || lowerMime.contains("av01"))) {
                continue;
            }
            int itag = optInt(f, "itag", 0);
            int width = optInt(f, "width", 0);
            int height = optInt(f, "height", 0);
            String qLabel = optString(f, "qualityLabel", itag == 22 ? "720p" : "360p");
            int fps = optInt(f, "fps", 30);
            int vBitrate = optInt(f, "bitrate", 0);
            int effectiveBitrate = vBitrate > 0 ? vBitrate : (itag == 22 ? 1200000 : 500000);

            String canonicalLabel = normalizeAdaptiveQualityLabel(qLabel, height);
            if (canonicalLabel.isEmpty()) {
                continue;
            }
            String key = canonicalLabel + "_H.264";
            StreamOption existing = qualityMap.get(key);
            if (isCompanion && existing != null && existing.isProgressive()) {
                continue;
            }
            int existingFps = qualityFpsMap.containsKey(key) ? qualityFpsMap.get(key) : 60;
            if (!shouldReplaceStreamCandidate(existing, existingFps, itag, qLabel, fps, effectiveBitrate, true)) {
                continue;
            }
            String url = extractResolvedFormatUrl(f);
            if (url == null) {
                continue;
            }
            String effectiveHls = (hlsManifestUrl != null && !hlsManifestUrl.isEmpty())
                    ? hlsManifestUrl
                    : (existing != null ? existing.getHlsUrl() : null);
            String desc = formatQualityDescription(canonicalLabel, "H.264");
            qualityMap.put(key,
                    new StreamOption(
                            canonicalLabel, url, null, true, itag, desc,
                            !mime.isEmpty() ? mime : "video/mp4",
                            effectiveBitrate, width, height,
                            null, null,
                            "audio/mp4", 0, null, null, 0, 0.0,
                            "H.264", false, effectiveHls));
            qualityFpsMap.put(key, fps > 0 ? fps : 30);
        }
    }

    private static String extractRangeString(JsonObject obj, String fieldName) {
        JsonObject rangeObj = optObject(obj, fieldName);
        if (rangeObj == null) {
            return null;
        }
        String start = optString(rangeObj, "start", "");
        String end = optString(rangeObj, "end", "");
        if (!start.isEmpty() && !end.isEmpty()) {
            return start.trim() + "-" + end.trim();
        }
        return null;
    }

    private static List<StreamOption> sortStreamOptions(java.util.Collection<StreamOption> options) {
        List<StreamOption> sortedList = new ArrayList<>(options);
        Collections.sort(sortedList, new Comparator<StreamOption>() {
            @Override
            public int compare(StreamOption o1, StreamOption o2) {
                int h1 = extractResolutionHeight(o1.getQualityLabel());
                int h2 = extractResolutionHeight(o2.getQualityLabel());
                if (h1 != h2) {
                    return Integer.compare(h2, h1);
                }
                boolean highFps1 = isHighFrameRateStream(o1.getItag(), o1.getQualityLabel(), 0);
                boolean highFps2 = isHighFrameRateStream(o2.getItag(), o2.getQualityLabel(), 0);
                if (highFps1 != highFps2) {
                    return highFps1 ? 1 : -1;
                }
                if (o1.isH264() && !o2.isH264())
                    return -1;
                if (!o1.isH264() && o2.isH264())
                    return 1;
                return Integer.compare(o2.getVideoBitrate(), o1.getVideoBitrate());
            }
        });
        return sortedList;
    }

    private static int pickDefaultStreamIndex(List<StreamOption> sortedList, boolean isLive) {
        int defIdx = 0;
        for (int i = 0; i < sortedList.size(); i++) {
            StreamOption opt = sortedList.get(i);
            String q = opt.getQualityLabel() != null ? opt.getQualityLabel().toLowerCase(Locale.US) : "";
            if (q.contains("720") && opt.isH264()) {
                defIdx = i;
                break;
            }
        }
        String firstQ = (!sortedList.isEmpty() && sortedList.get(0).getQualityLabel() != null)
                ? sortedList.get(0).getQualityLabel().toLowerCase(Locale.US)
                : "";
        if (defIdx == 0 && !firstQ.contains("720")) {
            for (int i = 0; i < sortedList.size(); i++) {
                StreamOption opt = sortedList.get(i);
                String q = opt.getQualityLabel() != null ? opt.getQualityLabel().toLowerCase(Locale.US) : "";
                if (q.contains("1080") && opt.isH264()) {
                    defIdx = i;
                    break;
                }
            }
        }
        if (isLive) {
            for (int i = 0; i < sortedList.size(); i++) {
                if (sortedList.get(i).isLive()) {
                    defIdx = i;
                    break;
                }
            }
        }
        return defIdx;
    }

    private static final String[] PIPED_INSTANCES = {
            "https://api.piped.private.coffee/streams/"
    };

    public static String formatPipedFallbackError(String originalError, String pipedError) {
        String orig = originalError != null ? originalError.trim() : "";
        String piped = pipedError != null ? pipedError.trim() : "";
        if (orig.isEmpty()) {
            return !piped.isEmpty() ? piped : "Không thể tải luồng phát";
        }
        if (piped.isEmpty() || orig.equals(piped)) {
            return orig;
        }
        return orig + " | " + piped;
    }

    public void getPipedHdStreams(final String videoId, final ApiCallback<StreamListResult> callback) {
        fetchPipedStreamsAtIndex(videoId, 0, callback, "", "Không thể tải từ Piped Proxy");
    }

    private void fetchPipedStreamsAtIndex(final String videoId, final int index,
            final ApiCallback<StreamListResult> callback, final String originalError, final String lastPipedError) {
        List<String> pipedList = RemoteClientConfig.getInstance().get().pipedInstances;
        if (pipedList == null || pipedList.isEmpty()) {
            pipedList = Arrays.asList(PIPED_INSTANCES);
        }
        if (index >= pipedList.size()) {
            postError(callback, formatPipedFallbackError(originalError, lastPipedError));
            return;
        }
        Request request = new Request.Builder()
                .url(pipedList.get(index) + videoId)
                .header("User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "vi-VN,vi;q=0.9,en;q=0.8")
                .build();

        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                fetchPipedStreamsAtIndex(videoId, index + 1, callback, originalError,
                        "Piped lỗi mạng: " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        fetchPipedStreamsAtIndex(videoId, index + 1, callback, originalError,
                                "Piped HTTP " + response.code());
                        return;
                    }
                    JsonObject root = new JsonParser().parse(response.body().string()).getAsJsonObject();
                    String title = optString(root, "title", "");
                    String uploader = optString(root, "uploader", "");
                    double durSec = optDouble(root, "duration", 0.0);
                    boolean pipedLivestream = optBoolean(root, "livestream", false);

                    // 1. Chọn luồng audio M4A (AAC) tốt nhất
                    String bestAudioUrl = null;
                    int bestAudioBitrate = 0;
                    JsonArray aStreams = optArray(root, "audioStreams");
                    if (aStreams != null) {
                        for (JsonElement el : aStreams) {
                            if (el == null || !el.isJsonObject()) continue;
                            JsonObject as = el.getAsJsonObject();
                            String aUrl = optString(as, "url", "");
                            if (aUrl.isEmpty()) continue;
                            String mime = optString(as, "mimeType", "").toLowerCase(Locale.US);
                            if (!mime.contains("mp4") && !mime.contains("m4a")) continue;
                            int br = optInt(as, "bitrate", 128000);
                            if (bestAudioUrl == null || br > bestAudioBitrate) {
                                bestAudioUrl = aUrl;
                                bestAudioBitrate = br;
                            }
                        }
                    }

                    // 2. Lấy cả luồng tách HD (480p/720p/1080p H.264 <= 30fps) lẫn luồng gộp 360p
                    Map<String, StreamOption> map = new HashMap<>();
                    JsonArray vStreams = optArray(root, "videoStreams");
                    if (vStreams != null) {
                        for (JsonElement el : vStreams) {
                            if (el == null || !el.isJsonObject()) continue;
                            JsonObject vs = el.getAsJsonObject();
                            String vUrl = optString(vs, "url", "");
                            if (vUrl.isEmpty()) continue;
                            String mime = optString(vs, "mimeType", "").toLowerCase(Locale.US);
                            String codec = optString(vs, "codec", "").toLowerCase(Locale.US);
                            if (mime.contains("webm") || mime.contains("vp9") || mime.contains("vp09")
                                    || mime.contains("av01") || codec.contains("vp9") || codec.contains("vp09")
                                    || codec.contains("av01")) {
                                continue;
                            }

                            int fps = optInt(vs, "fps", 30);
                            if (fps > 30) continue;

                            boolean videoOnly = optBoolean(vs, "videoOnly", false);
                            String qLabel = optString(vs, "quality", "360p");
                            int h = extractResolutionHeight(qLabel);
                            if (h <= 0 || h > 1080) continue;
                            String key = h + "p";
                            int br = optInt(vs, "bitrate", 0);
                            int w = optInt(vs, "width", (int) Math.round(h * 16.0 / 9.0));

                            if (!videoOnly) {
                                map.put(key, new StreamOption(key, vUrl, null, true, 18,
                                        formatQualityDescription(key, "H.264") + " [Proxy]"));
                            } else if (bestAudioUrl != null && !map.containsKey(key)
                                    && (codec.isEmpty() || codec.startsWith("avc"))) {
                                map.put(key, new StreamOption(
                                        key, vUrl, bestAudioUrl, false, 0,
                                        formatQualityDescription(key, "H.264") + " [Proxy]",
                                        "video/mp4", br, w, h, null, null,
                                        "audio/mp4", bestAudioBitrate, null, null, 140,
                                        durSec, "H.264", false, null));
                            }
                        }
                    }

                    String hls = optString(root, "hls", "").trim();
                    boolean isLive = !hls.isEmpty() && (pipedLivestream || map.isEmpty());
                    if (isLive) {
                        map.put("LIVE", new StreamOption("LIVE", hls, "🔴 Trực tiếp (HLS Live)", true));
                    }

                    List<StreamOption> sorted = sortStreamOptions(map.values());
                    if (!sorted.isEmpty()) {
                        int defIdx = pickDefaultStreamIndex(sorted, isLive);
                        postSuccess(callback, new StreamListResult(
                                sorted, defIdx, title, uploader, null, isLive, "", "", "PIPED", "PIPED(ok)"));
                    } else {
                        fetchPipedStreamsAtIndex(videoId, index + 1, callback, originalError,
                                "Piped không có luồng H.264");
                    }
                } catch (Exception e) {
                    fetchPipedStreamsAtIndex(videoId, index + 1, callback, originalError, e.getMessage());
                } finally {
                    response.close();
                }
            }
        });
    }

    private void fallbackToInvidious(final String videoId, final ApiCallback<StreamListResult> callback,
            final String originalError) {
        fetchPipedStreamsAtIndex(videoId, 0, callback, originalError, "");
    }

    public static String normalizeAdaptiveQualityLabel(String qLabel, int height) {
        if (qLabel != null && !qLabel.trim().isEmpty()) {
            int parsedH = extractResolutionHeight(qLabel);
            if (parsedH > 0) {
                return parsedH + "p";
            }
            return qLabel.trim();
        }
        return height > 0 ? height + "p" : "";
    }

    public static boolean isHighFrameRateStream(int itag, String qualityLabel, int fps) {
        if (fps > 30) {
            return true;
        }
        if (itag == 298 || itag == 299 || itag == 304 || itag == 305) {
            return true;
        }
        if (qualityLabel != null) {
            String lower = qualityLabel.toLowerCase(Locale.US);
            return lower.contains("p60") || lower.contains("p50") || lower.contains("p48");
        }
        return false;
    }

    /**
     * Prefers <= 30fps streams (e.g., itag 136/137) over 60fps streams (e.g., itag
     * 298/299) at the
     * same resolution so Android 4.4 KitKat VPU hardware decoders stay within H.264
     * macroblock limits.
     */
    public static boolean shouldReplaceStreamCandidate(
            StreamOption existing,
            int existingFps,
            int candidateItag,
            String candidateLabel,
            int candidateFps,
            int candidateBitrate) {
        return shouldReplaceStreamCandidate(
                existing, existingFps, candidateItag, candidateLabel, candidateFps, candidateBitrate, false);
    }

    /**
     * Same as
     * {@link #shouldReplaceStreamCandidate(StreamOption, int, int, String, int, int)},
     * also preferring muxed progressive streams (e.g., itag 18) over adaptive
     * streams at <= 30fps
     * to avoid dual-track demux overhead when a muxed stream is available.
     */
    public static boolean shouldReplaceStreamCandidate(
            StreamOption existing,
            int existingFps,
            int candidateItag,
            String candidateLabel,
            int candidateFps,
            int candidateBitrate,
            boolean candidateProgressive) {
        if (existing == null) {
            return true;
        }
        boolean existingHighFps = isHighFrameRateStream(
                existing.getItag(), existing.getQualityLabel(), existingFps);
        boolean candidateHighFps = isHighFrameRateStream(candidateItag, candidateLabel, candidateFps);
        if (existingHighFps != candidateHighFps) {
            return !candidateHighFps;
        }
        if (existing.isProgressive() != candidateProgressive) {
            // NEVER let a raw progressive stream replace an HLS-backed stream (except 360p
            // itag 18)
            // HLS pre-signed segments contain /ratebypass/yes/ and eliminate YouTube's 50s
            // GVS 403 throttling.
            if (existing.getHlsUrl() != null && !existing.getHlsUrl().isEmpty() && candidateItag != 18) {
                return false;
            }
            return candidateProgressive;
        }
        return candidateBitrate > existing.getVideoBitrate();
    }

    public static int extractResolutionHeight(String label) {
        if (label == null || label.trim().isEmpty()) {
            return 0;
        }
        Matcher pMatcher = RESOLUTION_P_PATTERN.matcher(label);
        if (pMatcher.find()) {
            try {
                return Integer.parseInt(pMatcher.group(1));
            } catch (NumberFormatException ignored) {
            }
        }
        if (label.contains("2160"))
            return 2160;
        if (label.contains("1440"))
            return 1440;
        if (label.contains("1080"))
            return 1080;
        if (label.contains("720"))
            return 720;
        if (label.contains("480"))
            return 480;
        if (label.contains("360"))
            return 360;
        if (label.contains("240"))
            return 240;
        if (label.contains("144"))
            return 144;
        try {
            String digits = label.replaceAll("[^0-9]", "");
            if (!digits.isEmpty())
                return Integer.parseInt(digits);
        } catch (Exception ignored) {
        }
        return 0;
    }

    public static String formatQualityDescription(String qLabel, String codec) {
        if (qLabel == null)
            return "";
        String clean = qLabel.trim();
        boolean isVp9 = "VP9".equalsIgnoreCase(codec);
        String codecTag = isVp9 ? " • VP9" : " • H.264";
        int height = extractResolutionHeight(clean);
        if (height >= 2160) {
            return clean + codecTag + (isVp9 ? " (Nén cao)" : " (4K UHD)");
        } else if (height >= 1440) {
            return clean + codecTag + (isVp9 ? " (Nén cao)" : " (2K QHD)");
        } else if (height == 1080) {
            return "1080p FHD" + codecTag + (isVp9 ? " (Nén cao)" : " (Siêu nét ★)");
        } else if (height == 720) {
            return "720p HD" + codecTag + (isVp9 ? " (Nén cao)" : " (Cực mượt)");
        } else if (height == 480) {
            return "480p SD" + codecTag + (isVp9 ? " (Nén cao)" : " (Ổn định)");
        } else if (height == 360) {
            return "360p" + codecTag + (isVp9 ? " (Tiết kiệm data)" : " (Cơ bản)");
        } else if (height == 240 || height == 144) {
            return clean + codecTag + " (Mạng yếu)";
        }
        return clean + codecTag;
    }

    public static String formatQualityDescription(String qLabel) {
        return formatQualityDescription(qLabel, "H.264");
    }

    public static boolean isHardwareVp9Supported() {
        try {
            int count = MediaCodecList.getCodecCount();
            for (int i = 0; i < count; i++) {
                MediaCodecInfo info = MediaCodecList.getCodecInfoAt(i);
                if (info.isEncoder())
                    continue;
                for (String type : info.getSupportedTypes()) {
                    if (type.equalsIgnoreCase("video/x-vnd.on2.vp9") || type.equalsIgnoreCase("video/vp9")) {
                        String name = info.getName().toLowerCase(Locale.US);
                        if (!name.startsWith("omx.google.") && !name.contains(".sw.") && !name.contains("ffmpeg")) {
                            return true;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * Fetches genuine YouTube related videos, video chapters, full description, channelId,
     * subscriber count, like count, and top comments via a single InnerTube {@code /next} call.
     * Falls back to 1 clean search query only if {@code /next} returns no related items.
     */
    public void getNextVideoDetails(final VideoItem currentVideo, final ApiCallback<NextVideoResult> callback) {
        if (currentVideo == null || currentVideo.getVideoId().isEmpty()) {
            postSuccess(callback, new NextVideoResult(null, null, null, "", "", "", "", "", ""));
            return;
        }
        try {
            JsonObject client = new JsonObject();
            client.addProperty("clientName", "WEB");
            client.addProperty("clientVersion", RemoteClientConfig.getInstance().get().webVersion);
            client.addProperty("hl", preferredHl);
            client.addProperty("gl", preferredGl);
            JsonObject context = new JsonObject();
            context.add("client", client);
            JsonObject root = new JsonObject();
            root.add("context", context);
            root.addProperty("videoId", currentVideo.getVideoId());

            Request request = new Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/next?prettyPrint=false")
                    .post(RequestBody.create(JSON_MEDIA, root.toString()))
                    .tag(TAG_RELATED_CALL)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .build();

            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    if (call.isCanceled()) return;
                    fallbackRelatedSearch(currentVideo, null, callback);
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            fallbackRelatedSearch(currentVideo, null, callback);
                            return;
                        }
                        String respStr = response.body().string();
                        NextVideoResult next = InnerTubeContentParser.parseNextResponse(respStr);
                        if (!next.relatedVideos.isEmpty()) {
                            postSuccess(callback, next);
                        } else {
                            fallbackRelatedSearch(currentVideo, next, callback);
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "Error parsing /next: " + t.getMessage());
                        fallbackRelatedSearch(currentVideo, null, callback);
                    } finally {
                        response.close();
                    }
                }
            });
        } catch (Throwable t) {
            fallbackRelatedSearch(currentVideo, null, callback);
        }
    }

    private void fallbackRelatedSearch(final VideoItem currentVideo, final NextVideoResult partialNext,
            final ApiCallback<NextVideoResult> callback) {
        String cleanTitle = currentVideo.getTitle()
                .replaceAll("(?i)\\[.*?\\]|\\(.*?\\)|official|video|mv|hd|full|4k|remaster", " ")
                .replaceAll("[^\\p{L}\\p{Nd}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        String channel = currentVideo.getChannelTitle() != null ? currentVideo.getChannelTitle().trim() : "";
        String q = !channel.isEmpty() && !cleanTitle.isEmpty()
                ? channel + " " + cleanTitle
                : (!cleanTitle.isEmpty() ? cleanTitle : "video thịnh hành việt nam");
        searchVideosWithTag(q, TAG_RELATED_CALL, new ApiCallback<List<VideoItem>>() {
            @Override
            public void onSuccess(List<VideoItem> result) {
                List<VideoItem> filtered = new ArrayList<>();
                Set<String> seen = new HashSet<>();
                seen.add(currentVideo.getVideoId());
                appendUnique(result, filtered, seen);
                if (partialNext != null) {
                    postSuccess(callback, new NextVideoResult(
                            filtered, partialNext.chapters, partialNext.topComments,
                            partialNext.channelId, partialNext.channelTitle, partialNext.channelAvatarUrl,
                            partialNext.subscriberCountText, partialNext.likeCountText, partialNext.description));
                } else {
                    postSuccess(callback, new NextVideoResult(filtered, null, null, "", "", "", "", "", ""));
                }
            }

            @Override
            public void onError(String error) {
                if (partialNext != null) {
                    postSuccess(callback, partialNext);
                } else {
                    postError(callback, error);
                }
            }
        });
    }

    /**
     * Loads a YouTube Channel page (Videos / Shorts / Live) or next pagination batch via InnerTube {@code /browse}.
     */
    public void browseChannel(final String channelId, final String tabParams, final String continuation,
            final ApiCallback<ChannelPageResult> callback) {
        if ((channelId == null || channelId.trim().isEmpty())
                && (continuation == null || continuation.trim().isEmpty())) {
            postError(callback, "Thiếu mã kênh YouTube");
            return;
        }
        try {
            JsonObject client = new JsonObject();
            client.addProperty("clientName", "WEB");
            client.addProperty("clientVersion", RemoteClientConfig.getInstance().get().webVersion);
            client.addProperty("hl", preferredHl);
            client.addProperty("gl", preferredGl);
            JsonObject context = new JsonObject();
            context.add("client", client);
            JsonObject root = new JsonObject();
            root.add("context", context);
            if (continuation != null && !continuation.trim().isEmpty()) {
                root.addProperty("continuation", continuation.trim());
            } else {
                root.addProperty("browseId", channelId.trim());
                if (tabParams != null && !tabParams.trim().isEmpty()) {
                    root.addProperty("params", tabParams.trim());
                }
            }

            Request request = new Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false")
                    .post(RequestBody.create(JSON_MEDIA, root.toString()))
                    .tag(TAG_CHANNEL_CALL)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .build();

            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    if (call.isCanceled()) return;
                    postError(callback, "Không tải được trang kênh: " + e.getMessage());
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            postError(callback, "YouTube /browse trả HTTP " + response.code());
                            return;
                        }
                        ChannelPageResult res = InnerTubeContentParser.parseChannelBrowseResponse(
                                response.body().string(), channelId);
                        postSuccess(callback, res);
                    } catch (Throwable t) {
                        postError(callback, "Lỗi đọc dữ liệu kênh: " + t.getMessage());
                    } finally {
                        response.close();
                    }
                }
            });
        } catch (Throwable t) {
            postError(callback, "Lỗi tạo yêu cầu /browse: " + t.getMessage());
        }
    }

    /**
     * Fetches live YouTube Search Autocomplete suggestions.
     */
    public void getSearchSuggestions(final String query, final ApiCallback<List<String>> callback) {
        if (query == null || query.trim().length() < 2) {
            postSuccess(callback, new ArrayList<String>());
            return;
        }
        cancelCallsByTag(TAG_SUGGEST_CALL);
        try {
            String url = "https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt"
                    + "&hl=" + URLEncoder.encode(preferredHl, "UTF-8")
                    + "&gl=" + URLEncoder.encode(preferredGl, "UTF-8")
                    + "&q=" + URLEncoder.encode(query.trim(), "UTF-8");
            Request request = new Request.Builder()
                    .url(url)
                    .tag(TAG_SUGGEST_CALL)
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .build();
            okHttpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    if (call.isCanceled()) return;
                    postError(callback, e.getMessage());
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    try {
                        if (!response.isSuccessful() || response.body() == null) {
                            return;
                        }
                        List<String> suggestions = InnerTubeContentParser.parseAutocompleteResponse(response.body().string());
                        postSuccess(callback, suggestions);
                    } catch (Throwable ignored) {
                    } finally {
                        response.close();
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /**
     * Legacy related videos entrypoint now backed by fast single-call InnerTube {@code /next}.
     */
    public void getRelatedVideos(final VideoItem currentVideo, final ApiCallback<List<VideoItem>> callback) {
        getNextVideoDetails(currentVideo, new ApiCallback<NextVideoResult>() {
            @Override
            public void onSuccess(NextVideoResult result) {
                postSuccess(callback, result != null ? result.relatedVideos : new ArrayList<VideoItem>());
            }

            @Override
            public void onError(String error) {
                postError(callback, error);
            }
        });
    }

    private void appendUnique(List<VideoItem> src, List<VideoItem> dest, Set<String> seenIds) {
        if (src == null)
            return;
        for (VideoItem v : src) {
            if (v == null || v.getVideoId() == null)
                continue;
            String vid = v.getVideoId().trim();
            if (!vid.isEmpty() && seenIds.add(vid)) {
                dest.add(v);
            }
        }
    }

    private <T> void postSuccess(final ApiCallback<T> callback, final T data) {
        if (callback == null)
            return;
        mainHandler.post(() -> callback.onSuccess(data));
    }

    private <T> void postError(final ApiCallback<T> callback, final String err) {
        if (callback == null)
            return;
        mainHandler.post(() -> callback.onError(err));
    }
}
