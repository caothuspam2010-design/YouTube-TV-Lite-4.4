package com.youtubetv.lite44.util;

import android.content.Context;
import android.os.Build;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.youtubetv.lite44.BuildConfig;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Thread-safe persistent ring-buffer logger for app crashes, resolution mismatches/fallbacks,
 * hardware decoder fallbacks, and fatal playback errors.
 */
public class AppErrorLogger {
    public static final String CATEGORY_CRASH = "CRASH";
    public static final String CATEGORY_QUALITY = "QUALITY";
    public static final String CATEGORY_PLAYBACK = "PLAYBACK";

    private static final String LOG_FILE_NAME = "error_logs.json";
    private static final String LEGACY_CRASH_FILE_NAME = "crash.log";
    private static final int DEFAULT_MAX_ENTRIES = 80;
    private static final int MAX_DETAIL_CHARS = 3500;
    private static final long DEDUPE_WINDOW_MS = 3000L;

    private static AppErrorLogger instance;

    private final File logFile;
    private final int maxEntries;
    private final boolean asyncPersist;
    private final List<ErrorEntry> entries = new ArrayList<>();
    private final ExecutorService persistExecutor;
    private final Object fileWriteLock = new Object();
    private boolean loaded = false;

    public static final class ErrorEntry {
        public final long timestampMs;
        public final String category;
        public final String title;
        public final String summary;
        public final String detail;

        public ErrorEntry(long timestampMs, String category, String title, String summary, String detail) {
            this.timestampMs = timestampMs;
            this.category = category != null && !category.isEmpty() ? category : CATEGORY_PLAYBACK;
            this.title = title != null ? title : "";
            this.summary = summary != null ? summary : "";
            this.detail = detail != null ? detail : "";
        }

        public String getCategoryDisplayName() {
            if (CATEGORY_CRASH.equals(category)) {
                return "💥 Văng app";
            }
            if (CATEGORY_QUALITY.equals(category)) {
                return "📺 Độ phân giải";
            }
            return "⚠️ Lỗi phát";
        }

        public String getFormattedTime() {
            return new SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault())
                    .format(new Date(timestampMs));
        }

        public JsonObject toJson() {
            JsonObject obj = new JsonObject();
            obj.addProperty("timestampMs", timestampMs);
            obj.addProperty("category", category);
            obj.addProperty("title", title);
            obj.addProperty("summary", summary);
            obj.addProperty("detail", detail);
            return obj;
        }

        public static ErrorEntry fromJson(JsonObject obj) {
            if (obj == null) {
                return null;
            }
            long ts = optLong(obj, "timestampMs", System.currentTimeMillis());
            String cat = optString(obj, "category", CATEGORY_PLAYBACK);
            String title = optString(obj, "title", "");
            String summary = optString(obj, "summary", "");
            String detail = optString(obj, "detail", "");
            return new ErrorEntry(ts, cat, title, summary, detail);
        }

        private static long optLong(JsonObject obj, String key, long fallback) {
            JsonElement el = obj.get(key);
            if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
                return fallback;
            }
            try {
                return el.getAsLong();
            } catch (Exception ignored) {
                return fallback;
            }
        }

        private static String optString(JsonObject obj, String key, String fallback) {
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
    }

    public AppErrorLogger(File logFile, int maxEntries) {
        this(logFile, maxEntries, false);
    }

    public AppErrorLogger(File logFile, int maxEntries, boolean asyncPersist) {
        this.logFile = logFile;
        this.maxEntries = Math.max(1, maxEntries);
        this.asyncPersist = asyncPersist;
        this.persistExecutor = asyncPersist
                ? Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r, "yt-errlog-io");
                    t.setDaemon(true);
                    return t;
                })
                : null;
    }

    public static synchronized AppErrorLogger getInstance(Context context) {
        if (instance == null) {
            if (context == null) {
                return new AppErrorLogger(null, DEFAULT_MAX_ENTRIES, false);
            }
            Context appCtx = context.getApplicationContext();
            File filesDir = appCtx.getFilesDir();
            File storeFile = new File(filesDir, LOG_FILE_NAME);
            instance = new AppErrorLogger(storeFile, DEFAULT_MAX_ENTRIES, true);
            instance.importLegacyCrashIfNeeded(new File(filesDir, LEGACY_CRASH_FILE_NAME));
        }
        return instance;
    }

    public synchronized void recordCrash(String sourceTitle, Thread thread, Throwable throwable) {
        recordCrash(sourceTitle, thread != null ? thread.getName() : "unknown", throwable,
                buildAndroidDeviceSummary());
    }

    public synchronized void recordCrash(
            String sourceTitle,
            String threadName,
            Throwable throwable,
            String deviceSummary) {
        String excTitle = (sourceTitle != null && !sourceTitle.isEmpty())
                ? sourceTitle
                : "Văng ứng dụng (Thread: " + (threadName != null ? threadName : "unknown") + ")";
        String summary = formatThrowableShort(throwable);

        StringBuilder detail = new StringBuilder();
        appendDeviceContext(detail, deviceSummary);
        if (threadName != null && !threadName.isEmpty()) {
            detail.append("Thread: ").append(threadName).append('\n');
        }
        if (throwable != null) {
            detail.append('\n').append(formatStackTraceBounded(throwable));
        }
        addEntryLocked(new ErrorEntry(
                System.currentTimeMillis(),
                CATEGORY_CRASH,
                excTitle,
                summary,
                truncate(detail.toString(), MAX_DETAIL_CHARS)), true);
    }

    public synchronized void recordQualityIssue(
            String title,
            String videoTitle,
            String videoId,
            String requestedQuality,
            String actualQuality,
            String reason) {
        StringBuilder summary = new StringBuilder();
        if (requestedQuality != null && !requestedQuality.isEmpty()) {
            summary.append("Chọn: ").append(requestedQuality);
        }
        if (actualQuality != null && !actualQuality.isEmpty()) {
            if (summary.length() > 0) {
                summary.append(" -> ");
            }
            summary.append("Thực tế: ").append(actualQuality);
        }
        if (reason != null && !reason.isEmpty()) {
            String shortReason = reason.split("\\r?\\n", 2)[0].trim();
            if (shortReason.length() > 110) {
                shortReason = shortReason.substring(0, 107) + "...";
            }
            if (!shortReason.isEmpty()) {
                if (summary.length() > 0) {
                    summary.append(" | ");
                }
                summary.append(shortReason);
            }
        }

        StringBuilder detail = new StringBuilder();
        appendDeviceContext(detail, buildAndroidDeviceSummary());
        appendVideoContext(detail, videoTitle, videoId);
        if (requestedQuality != null && !requestedQuality.isEmpty()) {
            detail.append("Độ phân giải mong muốn: ").append(requestedQuality).append('\n');
        }
        if (actualQuality != null && !actualQuality.isEmpty()) {
            detail.append("Độ phân giải thực tế: ").append(actualQuality).append('\n');
        }
        if (reason != null && !reason.isEmpty()) {
            detail.append("Nguyên nhân / Chẩn đoán: ").append(reason).append('\n');
        }

        addEntryLocked(new ErrorEntry(
                System.currentTimeMillis(),
                CATEGORY_QUALITY,
                title,
                summary.toString(),
                truncate(detail.toString(), MAX_DETAIL_CHARS)), false);
    }

    public synchronized void recordPlaybackError(
            String title,
            String videoTitle,
            String videoId,
            String qualityLabel,
            String reason,
            Throwable cause) {
        String summary = reason != null && !reason.isEmpty() ? reason : formatThrowableShort(cause);
        StringBuilder detail = new StringBuilder();
        appendDeviceContext(detail, buildAndroidDeviceSummary());
        appendVideoContext(detail, videoTitle, videoId);
        if (qualityLabel != null && !qualityLabel.isEmpty()) {
            detail.append("Độ phân giải: ").append(qualityLabel).append('\n');
        }
        if (reason != null && !reason.isEmpty()) {
            detail.append("Chi tiết: ").append(reason).append('\n');
        }
        if (cause != null) {
            detail.append('\n').append(formatStackTraceBounded(cause));
        }

        addEntryLocked(new ErrorEntry(
                System.currentTimeMillis(),
                CATEGORY_PLAYBACK,
                title,
                summary,
                truncate(detail.toString(), MAX_DETAIL_CHARS)), false);
    }

    public synchronized List<ErrorEntry> getEntries() {
        ensureLoadedLocked();
        return new ArrayList<>(entries);
    }

    public synchronized List<ErrorEntry> getEntriesByCategory(String category) {
        ensureLoadedLocked();
        if (category == null || category.isEmpty() || "ALL".equalsIgnoreCase(category)) {
            return new ArrayList<>(entries);
        }
        List<ErrorEntry> filtered = new ArrayList<>();
        for (ErrorEntry entry : entries) {
            if (category.equalsIgnoreCase(entry.category)) {
                filtered.add(entry);
            }
        }
        return filtered;
    }

    public synchronized int getEntryCount() {
        ensureLoadedLocked();
        return entries.size();
    }

    public synchronized int getCountByCategory(String category) {
        ensureLoadedLocked();
        if (category == null || category.isEmpty() || "ALL".equalsIgnoreCase(category)) {
            return entries.size();
        }
        int count = 0;
        for (ErrorEntry entry : entries) {
            if (category.equalsIgnoreCase(entry.category)) {
                count++;
            }
        }
        return count;
    }

    public synchronized void clear() {
        entries.clear();
        loaded = true;
        persistLocked(false);
        if (logFile != null && logFile.getParentFile() != null) {
            File legacy = new File(logFile.getParentFile(), LEGACY_CRASH_FILE_NAME);
            if (legacy.exists()) {
                legacy.delete();
            }
        }
    }

    public static String formatEntryForClipboard(ErrorEntry entry) {
        if (entry == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append('[').append(entry.getFormattedTime()).append("] ")
                .append(entry.getCategoryDisplayName()).append('\n');
        sb.append(entry.title).append('\n');
        if (!entry.summary.isEmpty()) {
            sb.append("Tóm tắt: ").append(entry.summary).append('\n');
        }
        if (!entry.detail.isEmpty()) {
            sb.append('\n').append(entry.detail);
        }
        return sb.toString();
    }

    public static String buildAndroidDeviceSummary() {
        try {
            String model = Build.MODEL != null ? Build.MODEL : "unknown";
            String manufacturer = Build.MANUFACTURER != null ? Build.MANUFACTURER : "";
            String release = Build.VERSION.RELEASE != null ? Build.VERSION.RELEASE : "";
            return "App v" + BuildConfig.VERSION_NAME
                    + " (code " + BuildConfig.VERSION_CODE + ") | "
                    + (manufacturer.isEmpty() ? model : manufacturer + " " + model)
                    + " | Android " + release + " (API " + Build.VERSION.SDK_INT + ")";
        } catch (Throwable ignored) {
            return "Android SDK";
        }
    }

    private void addEntryLocked(ErrorEntry entry, boolean forceSync) {
        ensureLoadedLocked();
        if (!entries.isEmpty()) {
            ErrorEntry head = entries.get(0);
            if (head.category.equals(entry.category)
                    && head.title.equals(entry.title)
                    && head.summary.equals(entry.summary)
                    && Math.abs(entry.timestampMs - head.timestampMs) <= DEDUPE_WINDOW_MS) {
                return;
            }
        }
        entries.add(0, entry);
        while (entries.size() > maxEntries) {
            entries.remove(entries.size() - 1);
        }
        persistLocked(forceSync);
    }

    private void ensureLoadedLocked() {
        if (loaded) {
            return;
        }
        loaded = true;
        entries.clear();
        if (logFile == null || !logFile.exists()) {
            return;
        }
        try {
            String jsonStr = readUtf8File(logFile);
            if (jsonStr.trim().isEmpty()) {
                return;
            }
            JsonElement parsed = new JsonParser().parse(jsonStr);
            if (parsed != null && parsed.isJsonArray()) {
                JsonArray arr = parsed.getAsJsonArray();
                for (JsonElement el : arr) {
                    if (el != null && el.isJsonObject()) {
                        try {
                            ErrorEntry entry = ErrorEntry.fromJson(el.getAsJsonObject());
                            if (entry != null) {
                                entries.add(entry);
                            }
                        } catch (Throwable ignoredEntry) {
                        }
                    }
                    if (entries.size() >= maxEntries) {
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {
            entries.clear();
        }
    }

    private void importLegacyCrashIfNeeded(File legacyCrashFile) {
        synchronized (this) {
            ensureLoadedLocked();
            if (!entries.isEmpty() || legacyCrashFile == null || !legacyCrashFile.exists()) {
                return;
            }
            try {
                String raw = readUtf8File(legacyCrashFile).trim();
                if (!raw.isEmpty()) {
                    String firstLine = raw.split("\\r?\\n", 2)[0];
                    entries.add(new ErrorEntry(
                            legacyCrashFile.lastModified() > 0
                                    ? legacyCrashFile.lastModified()
                                    : System.currentTimeMillis(),
                            CATEGORY_CRASH,
                            "Văng ứng dụng (Bản ghi gần nhất)",
                            truncate(firstLine, 140),
                            truncate(raw, MAX_DETAIL_CHARS)));
                    persistLocked(false);
                }
                legacyCrashFile.delete();
            } catch (Throwable ignored) {
            }
        }
    }

    private void persistLocked(boolean forceSync) {
        if (logFile == null) {
            return;
        }
        final List<ErrorEntry> snapshot = new ArrayList<>(entries);
        if (!forceSync && asyncPersist && persistExecutor != null && !persistExecutor.isShutdown()) {
            persistExecutor.execute(() -> writeSnapshotToDisk(snapshot, false));
            return;
        }
        writeSnapshotToDisk(snapshot, forceSync);
    }

    private void writeSnapshotToDisk(List<ErrorEntry> snapshot, boolean syncFd) {
        synchronized (fileWriteLock) {
            File parent = logFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            JsonArray arr = new JsonArray();
            for (ErrorEntry entry : snapshot) {
                arr.add(entry.toJson());
            }
            File tmpFile = new File(logFile.getAbsolutePath() + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmpFile)) {
                byte[] data = arr.toString().getBytes("UTF-8");
                fos.write(data);
                if (syncFd) {
                    fos.getFD().sync();
                }
            } catch (Throwable ignored) {
                if (tmpFile.exists()) {
                    tmpFile.delete();
                }
                return;
            }
            if (!tmpFile.renameTo(logFile)) {
                if (logFile.exists()) {
                    logFile.delete();
                }
                if (!tmpFile.renameTo(logFile) && tmpFile.exists()) {
                    tmpFile.delete();
                }
            }
        }
    }

    private static String readUtf8File(File file) throws IOException {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), "UTF-8");
        }
    }

    private static void appendDeviceContext(StringBuilder sb, String deviceSummary) {
        if (deviceSummary != null && !deviceSummary.isEmpty()) {
            sb.append("Thiết bị: ").append(deviceSummary).append('\n');
        }
    }

    private static void appendVideoContext(StringBuilder sb, String videoTitle, String videoId) {
        if ((videoTitle != null && !videoTitle.isEmpty()) || (videoId != null && !videoId.isEmpty())) {
            sb.append("Video: ");
            if (videoTitle != null && !videoTitle.isEmpty()) {
                sb.append(videoTitle);
            }
            if (videoId != null && !videoId.isEmpty()) {
                sb.append(" [").append(videoId).append(']');
            }
            sb.append('\n');
        }
    }

    private static String formatThrowableShort(Throwable t) {
        if (t == null) {
            return "";
        }
        String msg = t.getMessage();
        String name = t.getClass().getSimpleName();
        return (msg != null && !msg.isEmpty()) ? (name + ": " + msg) : name;
    }

    private static String formatStackTraceBounded(Throwable t) {
        StringBuilder out = new StringBuilder();
        Throwable cur = t;
        int depth = 0;
        while (cur != null && depth < 6) {
            if (depth > 0) {
                out.append("Caused by: ");
            }
            out.append(cur.toString()).append('\n');
            StackTraceElement[] frames = cur.getStackTrace();
            int maxFrames = depth == 0 ? 10 : 8;
            int limit = Math.min(frames.length, maxFrames);
            for (int i = 0; i < limit; i++) {
                out.append("  at ").append(frames[i].toString()).append('\n');
            }
            if (frames.length > limit) {
                out.append("  ... (còn ").append(frames.length - limit).append(" dòng)\n");
            }
            cur = cur.getCause();
            depth++;
        }
        return out.toString();
    }

    private static String truncate(String s, int maxLen) {
        if (s == null || s.length() <= maxLen) {
            return s != null ? s : "";
        }
        return s.substring(0, maxLen) + "...";
    }
}

