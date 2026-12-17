package com.youtubetv.lite44.update;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.youtubetv.lite44.BuildConfig;
import com.youtubetv.lite44.network.YouTubeApi;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.CacheControl;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * GitHub / HTTP OTA Auto-Updater for YouTube TV Lite (Android 4.4 KitKat API 19 through Android 12+).
 * Reuses YouTubeApi's Conscrypt BoringSSL TLS 1.3/1.2 + SNI + HTTP/1.1 OkHttpClient on KitKat so
 * raw.githubusercontent.com and GitHub Releases CDN redirects work reliably.
 */
public final class AppUpdater {
    private static final int MAX_JSON_BYTES = 128 * 1024;
    private static final long PROGRESS_THROTTLE_MS = 150L;
    private static final String USER_AGENT = "YouTubeTVLite/" + BuildConfig.VERSION_NAME + " (Android)";

    public enum InstallResult {
        LAUNCHED,
        NEEDS_UNKNOWN_SOURCES_PERMISSION,
        FAILED
    }

    public static final class UpdateInfo {
        public final int versionCode;
        @NonNull
        public final String versionName;
        @NonNull
        public final String apkUrl;
        @NonNull
        public final String changelog;
        @NonNull
        public final String sha256;

        public UpdateInfo(
                int versionCode,
                @NonNull String versionName,
                @NonNull String apkUrl,
                @NonNull String changelog) {
            this(versionCode, versionName, apkUrl, changelog, "");
        }

        public UpdateInfo(
                int versionCode,
                @NonNull String versionName,
                @NonNull String apkUrl,
                @NonNull String changelog,
                @NonNull String sha256) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.apkUrl = apkUrl;
            this.changelog = changelog;
            this.sha256 = sha256 != null ? sha256.trim().toLowerCase(Locale.US) : "";
        }

        public boolean isNewerThan(int currentVersionCode) {
            return versionCode > currentVersionCode;
        }
    }

    public interface CheckCallback {
        void onResult(@NonNull UpdateInfo info);

        void onError(@NonNull String message);
    }

    public interface DownloadCallback {
        void onProgress(long downloadedBytes, long totalBytes);

        void onSuccess(@NonNull File apkFile);

        void onError(@NonNull String message);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "yt-ota-updater");
        t.setDaemon(true);
        return t;
    });
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile AtomicBoolean downloadCancelFlag;
    private volatile Future<?> downloadFuture;
    private volatile Call activeCheckCall;
    private volatile Call activeDownloadCall;

    public static boolean isValidHttpUrl(@Nullable String url) {
        return isValidHttpsUrl(url);
    }

    public static boolean isValidHttpsUrl(@Nullable String url) {
        if (url == null) return false;
        String trimmed = url.trim();
        String lower = trimmed.toLowerCase(Locale.US);
        if (!lower.startsWith("https://")) {
            return false;
        }
        int schemeEnd = 8;
        return trimmed.length() > schemeEnd + 3 && trimmed.indexOf('.', schemeEnd) > schemeEnd;
    }

    public static boolean isValidSha256Hex(@Nullable String hex) {
        if (hex == null) return false;
        String t = hex.trim();
        if (t.length() != 64) return false;
        for (int i = 0; i < 64; i++) {
            char c = t.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!ok) return false;
        }
        return true;
    }

    public static String computeFileSha256(@NonNull File file) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (FileInputStream fis = new FileInputStream(file)) {
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = fis.read(buf)) != -1) {
                    md.update(buf, 0, n);
                }
            }
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("SHA-256 computation failed: " + e.getMessage(), e);
        }
    }

    public static boolean verifySha256(@Nullable String expectedHex, @Nullable String actualHex) {
        if (expectedHex == null || expectedHex.trim().isEmpty()) {
            return true; // Optional when server omits sha256
        }
        if (!isValidSha256Hex(expectedHex) || !isValidSha256Hex(actualHex)) {
            return false;
        }
        String a = expectedHex.trim().toLowerCase(Locale.US);
        String b = actualHex.trim().toLowerCase(Locale.US);
        int diff = 0;
        for (int i = 0; i < 64; i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }

    @Nullable
    public static UpdateInfo parseUpdateJson(@Nullable String jsonText) {
        if (jsonText == null || jsonText.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement parsed = new JsonParser().parse(jsonText.trim());
            if (parsed == null || !parsed.isJsonObject()) {
                return null;
            }
            JsonObject obj = parsed.getAsJsonObject();
            int versionCode = getJsonInt(obj, "versionCode", -1);
            String versionName = getJsonString(obj, "versionName").trim();
            String apkUrl = getJsonString(obj, "apkUrl").trim();
            String changelog = getJsonString(obj, "changelog").trim();
            String sha256 = getJsonString(obj, "sha256").trim();
            if (versionCode <= 0 || versionName.isEmpty() || !isValidHttpsUrl(apkUrl)) {
                return null;
            }
            if (!sha256.isEmpty() && !isValidSha256Hex(sha256)) {
                return null;
            }
            return new UpdateInfo(versionCode, versionName, apkUrl, changelog, sha256);
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean hasZipApkMagic(@Nullable byte[] bytes, int length) {
        return bytes != null
                && length >= 4
                && bytes[0] == 0x50
                && bytes[1] == 0x4B
                && bytes[2] == 0x03
                && bytes[3] == 0x04;
    }

    public static String formatBytes(long bytes) {
        if (bytes < 0) return "0 B";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) {
            return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        }
        return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
    }

    private static OkHttpClient createUpdaterClient() {
        return YouTubeApi.getInstance().getOkHttpClient().newBuilder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .build();
    }

    public void checkForUpdate(@NonNull final String updateUrl, @NonNull final CheckCallback callback) {
        if (!isValidHttpUrl(updateUrl)) {
            postCheckError(callback, "Link kiểm tra cập nhật không hợp lệ");
            return;
        }
        if (executor.isShutdown()) {
            return;
        }
        executor.execute(() -> {
            Response response = null;
            try {
                OkHttpClient client = createUpdaterClient();
                Request request = new Request.Builder()
                        .url(updateUrl.trim())
                        .cacheControl(CacheControl.FORCE_NETWORK)
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/json, text/plain, */*")
                        .build();

                Call call = client.newCall(request);
                activeCheckCall = call;
                response = call.execute();
                if (!response.isSuccessful()) {
                    postCheckError(callback, "Máy chủ cập nhật phản hồi lỗi HTTP " + response.code());
                    return;
                }
                ResponseBody body = response.body();
                if (body == null) {
                    postCheckError(callback, "Phản hồi version.json rỗng");
                    return;
                }

                String json = readLimitedUtf8(body.byteStream(), MAX_JSON_BYTES);
                final UpdateInfo info = parseUpdateJson(json);
                if (info == null) {
                    postCheckError(callback, "Tệp version.json không đúng định dạng");
                    return;
                }
                mainHandler.post(() -> callback.onResult(info));
            } catch (Exception e) {
                String msg = (e.getMessage() != null && !e.getMessage().trim().isEmpty())
                        ? e.getMessage().trim()
                        : "Không kết nối được máy chủ cập nhật";
                postCheckError(callback, msg);
            } finally {
                activeCheckCall = null;
                if (response != null) {
                    try {
                        response.close();
                    } catch (Exception ignored) {
                    }
                }
            }
        });
    }

    public void downloadApk(
            @NonNull Context context,
            @NonNull final UpdateInfo info,
            @NonNull final DownloadCallback callback) {
        cancelDownload();
        if (!isValidHttpUrl(info.apkUrl)) {
            callback.onError("Đường dẫn tải APK không hợp lệ");
            return;
        }
        if (executor.isShutdown()) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        this.downloadCancelFlag = cancelFlag;

        this.downloadFuture = executor.submit(() -> {
            Response response = null;
            File partFile = null;
            try {
                File updatesDir = resolveUpdatesDir(appContext);
                if (!updatesDir.exists() && !updatesDir.mkdirs()) {
                    throw new IOException("Không tạo được thư mục lưu bản cập nhật");
                }
                ensureWorldAccessibleIfNeeded(updatesDir, false);

                final File finalFile = new File(updatesDir, "YouTube_TV_Lite_v" + info.versionCode + ".apk");
                if (finalFile.exists() && isValidDownloadedApk(appContext, finalFile)
                        && (info.sha256.isEmpty() || verifySha256(info.sha256, computeFileSha256(finalFile)))) {
                    ensureWorldAccessibleIfNeeded(finalFile, true);
                    final long cachedLen = finalFile.length();
                    mainHandler.post(() -> {
                        if (!cancelFlag.get()) {
                            callback.onProgress(cachedLen, cachedLen);
                            callback.onSuccess(finalFile);
                        }
                    });
                    return;
                }

                cleanupStaleFiles(updatesDir, finalFile.getName());
                partFile = new File(updatesDir, finalFile.getName() + ".part");
                if (partFile.exists()) {
                    partFile.delete();
                }

                OkHttpClient client = createUpdaterClient();
                Request request = new Request.Builder()
                        .url(info.apkUrl.trim())
                        .cacheControl(CacheControl.FORCE_NETWORK)
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                        .build();

                Call call = client.newCall(request);
                activeDownloadCall = call;
                response = call.execute();
                if (!response.isSuccessful()) {
                    throw new IOException("Tải APK thất bại (HTTP " + response.code() + ")");
                }
                ResponseBody body = response.body();
                if (body == null) {
                    throw new IOException("Phản hồi tệp APK rỗng");
                }

                final long totalBytes = body.contentLength();
                long downloaded = 0L;
                long lastProgressPost = 0L;
                boolean checkedMagic = false;

                try (InputStream is = body.byteStream();
                     FileOutputStream fos = new FileOutputStream(partFile)) {
                    byte[] buffer = new byte[16 * 1024];
                    int read;
                    while ((read = is.read(buffer)) != -1) {
                        if (cancelFlag.get()) {
                            throw new IOException("Đã hủy tải xuống");
                        }
                        if (!checkedMagic) {
                            if (!hasZipApkMagic(buffer, read)) {
                                throw new IOException("Tệp tải về không phải APK hợp lệ");
                            }
                            checkedMagic = true;
                        }
                        fos.write(buffer, 0, read);
                        downloaded += read;

                        long now = System.currentTimeMillis();
                        if (now - lastProgressPost >= PROGRESS_THROTTLE_MS
                                || (totalBytes > 0 && downloaded >= totalBytes)) {
                            lastProgressPost = now;
                            final long dSnapshot = downloaded;
                            mainHandler.post(() -> {
                                if (!cancelFlag.get()) {
                                    callback.onProgress(dSnapshot, totalBytes);
                                }
                            });
                        }
                    }
                    fos.flush();
                }

                if (cancelFlag.get()) {
                    throw new IOException("Đã hủy tải xuống");
                }
                if (downloaded <= 0 || !isValidDownloadedApk(appContext, partFile)) {
                    throw new IOException("Tệp APK bị lỗi hoặc không khớp gói ứng dụng");
                }
                if (!info.sha256.isEmpty()) {
                    String actualSha256 = computeFileSha256(partFile);
                    if (!verifySha256(info.sha256, actualSha256)) {
                        throw new IOException("Kiểm tra toàn vẹn SHA-256 của tệp APK thất bại");
                    }
                }

                if (finalFile.exists() && !finalFile.delete()) {
                    throw new IOException("Không thay thế được tệp APK cũ");
                }
                if (!partFile.renameTo(finalFile)) {
                    throw new IOException("Không hoàn tất lưu tệp APK");
                }
                partFile = null;
                ensureWorldAccessibleIfNeeded(finalFile, true);

                final long finalLen = finalFile.length();
                mainHandler.post(() -> {
                    if (!cancelFlag.get()) {
                        callback.onProgress(finalLen, finalLen);
                        callback.onSuccess(finalFile);
                    }
                });
            } catch (Exception e) {
                if (partFile != null && partFile.exists()) {
                    partFile.delete();
                }
                if (!cancelFlag.get()) {
                    String msg = (e.getMessage() != null && !e.getMessage().trim().isEmpty())
                            ? e.getMessage().trim()
                            : "Lỗi tải bản cập nhật";
                    postDownloadError(callback, cancelFlag, msg);
                }
            } finally {
                activeDownloadCall = null;
                if (response != null) {
                    try {
                        response.close();
                    } catch (Exception ignored) {
                    }
                }
            }
        });
    }

    public static InstallResult installApk(@NonNull Activity activity, @NonNull File apkFile) {
        if (!apkFile.exists() || apkFile.length() <= 0) {
            return InstallResult.FAILED;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PackageManager pm = activity.getPackageManager();
                if (pm != null && !pm.canRequestPackageInstalls()) {
                    Intent settingsIntent = new Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + activity.getPackageName()));
                    settingsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try {
                        activity.startActivity(settingsIntent);
                    } catch (ActivityNotFoundException e) {
                        activity.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
                    }
                    return InstallResult.NEEDS_UNKNOWN_SOURCES_PERMISSION;
                }
            }

            Intent installIntent = new Intent(Intent.ACTION_VIEW);
            Uri apkUri;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                apkUri = FileProvider.getUriForFile(
                        activity,
                        activity.getPackageName() + ".fileprovider",
                        apkFile);
                installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                ensureWorldAccessibleIfNeeded(apkFile, true);
                apkUri = Uri.fromFile(apkFile);
            }
            installIntent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            installIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(installIntent);
            return InstallResult.LAUNCHED;
        } catch (Throwable t) {
            return InstallResult.FAILED;
        }
    }

    public void cancelDownload() {
        AtomicBoolean flag = this.downloadCancelFlag;
        if (flag != null) {
            flag.set(true);
        }
        Call call = this.activeDownloadCall;
        if (call != null) {
            try {
                call.cancel();
            } catch (Throwable ignored) {
            }
        }
        Future<?> future = this.downloadFuture;
        if (future != null) {
            future.cancel(true);
            this.downloadFuture = null;
        }
    }

    public void shutdown() {
        cancelDownload();
        Call checkCall = this.activeCheckCall;
        if (checkCall != null) {
            try {
                checkCall.cancel();
            } catch (Throwable ignored) {
            }
        }
        executor.shutdownNow();
    }

    private void postCheckError(@NonNull final CheckCallback callback, @NonNull final String message) {
        mainHandler.post(() -> callback.onError(message));
    }

    private void postDownloadError(
            @NonNull final DownloadCallback callback,
            @NonNull final AtomicBoolean cancelFlag,
            @NonNull final String message) {
        mainHandler.post(() -> {
            if (!cancelFlag.get()) {
                callback.onError(message);
            }
        });
    }

    private static File resolveUpdatesDir(@NonNull Context appContext) {
        File extDownloads = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (extDownloads != null) {
            return new File(extDownloads, "updates");
        }
        File extFiles = appContext.getExternalFilesDir(null);
        if (extFiles != null) {
            return new File(extFiles, "updates");
        }
        return new File(appContext.getCacheDir(), "updates");
    }

    private static void ensureWorldAccessibleIfNeeded(@NonNull File file, boolean isRegularFile) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            try {
                if (isRegularFile) {
                    file.setReadable(true, false);
                } else {
                    file.setReadable(true, false);
                    file.setExecutable(true, false);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void cleanupStaleFiles(@NonNull File dir, @NonNull String keepName) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f != null && f.isFile() && !keepName.equals(f.getName())) {
                f.delete();
            }
        }
    }

    private static boolean isValidDownloadedApk(@NonNull Context appContext, @NonNull File file) {
        if (!file.exists() || file.length() < 64 * 1024) {
            return false;
        }
        byte[] header = new byte[4];
        try (FileInputStream fis = new FileInputStream(file)) {
            int n = fis.read(header);
            if (!hasZipApkMagic(header, n)) {
                return false;
            }
        } catch (IOException e) {
            return false;
        }
        try {
            PackageManager pm = appContext.getPackageManager();
            if (pm != null) {
                PackageInfo info = pm.getPackageArchiveInfo(file.getAbsolutePath(), 0);
                if (info == null || info.packageName == null) {
                    return false;
                }
                return appContext.getPackageName().equals(info.packageName);
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    private static String readLimitedUtf8(@NonNull InputStream is, int maxBytes) throws IOException {
        try (InputStream stream = is;
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int total = 0;
            int n;
            while ((n = stream.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) {
                    throw new IOException("Tệp version.json quá lớn");
                }
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), "UTF-8");
        }
    }

    private static int getJsonInt(@NonNull JsonObject obj, @NonNull String key, int fallback) {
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

    @NonNull
    private static String getJsonString(@NonNull JsonObject obj, @NonNull String key) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return "";
        }
        try {
            String s = el.getAsString();
            return s != null ? s : "";
        } catch (Exception ignored) {
            return "";
        }
    }
}
