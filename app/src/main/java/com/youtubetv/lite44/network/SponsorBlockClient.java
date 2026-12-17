package com.youtubetv.lite44.network;

import android.util.Log;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.youtubetv.lite44.model.SponsorSegment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Lightweight OkHttp client for SponsorBlock (privacy-preserving SHA-256 prefix API)
 * and Return YouTube Dislike (RYD) vote counts. Fails silently with short 5s timeouts.
 */
public final class SponsorBlockClient {
    private static final String TAG = "SponsorBlockClient";
    private static final String TAG_SB_CALL = "yt_sb_ryd_call";

    public static final class DislikeVotes {
        public final long likes;
        public final long dislikes;
        public final double rating;

        public DislikeVotes(long likes, long dislikes, double rating) {
            this.likes = Math.max(0L, likes);
            this.dislikes = Math.max(0L, dislikes);
            this.rating = rating;
        }
    }

    public interface SegmentsCallback {
        void onSegmentsLoaded(List<SponsorSegment> segments);
    }

    public interface VotesCallback {
        void onVotesLoaded(DislikeVotes votes);
    }

    private SponsorBlockClient() {
    }

    private static OkHttpClient createFastClient() {
        return YouTubeApi.getInstance().getOkHttpClient().newBuilder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .writeTimeout(5, TimeUnit.SECONDS)
                .build();
    }

    public static String sha256Prefix4(String videoId) {
        if (videoId == null || videoId.trim().isEmpty()) {
            return "";
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(videoId.trim().getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(4);
            for (int i = 0; i < 2 && i < digest.length; i++) {
                sb.append(Character.forDigit((digest[i] >> 4) & 0xF, 16));
                sb.append(Character.forDigit(digest[i] & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public static void fetchSegments(final String videoId, final SegmentsCallback callback) {
        if (videoId == null || videoId.trim().isEmpty() || callback == null) {
            return;
        }
        String prefix = sha256Prefix4(videoId);
        if (prefix.length() != 4) {
            return;
        }
        String url = "https://sponsor.ajay.app/api/skipSegments/" + prefix
                + "?categories=%5B%22sponsor%22,%22selfpromo%22,%22intro%22,%22outro%22,%22interaction%22%5D";
        Request req = new Request.Builder()
                .url(url)
                .tag(TAG_SB_CALL)
                .header("User-Agent", "YouTubeTVLite/SponsorBlock")
                .header("Accept", "application/json")
                .build();
        createFastClient().newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.d(TAG, "SponsorBlock skipped: " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        return;
                    }
                    String body = response.body().string();
                    List<SponsorSegment> segments = parseHashPrefixResponse(body, videoId);
                    if (!segments.isEmpty()) {
                        callback.onSegmentsLoaded(segments);
                    }
                } catch (Throwable ignored) {
                } finally {
                    response.close();
                }
            }
        });
    }

    public static void fetchDislikeVotes(final String videoId, final VotesCallback callback) {
        if (videoId == null || videoId.trim().isEmpty() || callback == null) {
            return;
        }
        String url = "https://returnyoutubedislikeapi.com/votes?videoId=" + videoId.trim();
        Request req = new Request.Builder()
                .url(url)
                .tag(TAG_SB_CALL)
                .header("User-Agent", "YouTubeTVLite/RYD")
                .header("Accept", "application/json")
                .build();
        createFastClient().newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.d(TAG, "RYD skipped: " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try {
                    if (!response.isSuccessful() || response.body() == null) {
                        return;
                    }
                    DislikeVotes votes = parseDislikeVotesJson(response.body().string());
                    if (votes != null) {
                        callback.onVotesLoaded(votes);
                    }
                } catch (Throwable ignored) {
                } finally {
                    response.close();
                }
            }
        });
    }

    /**
     * Pure JVM-testable parser for SponsorBlock hash-prefix API response.
     */
    public static List<SponsorSegment> parseHashPrefixResponse(String json, String targetVideoId) {
        List<SponsorSegment> result = new ArrayList<>();
        if (json == null || json.trim().isEmpty() || targetVideoId == null || targetVideoId.trim().isEmpty()) {
            return result;
        }
        try {
            JsonElement parsed = new JsonParser().parse(json.trim());
            if (parsed == null || !parsed.isJsonArray()) {
                return result;
            }
            JsonArray videos = parsed.getAsJsonArray();
            for (int i = 0; i < videos.size(); i++) {
                JsonElement el = videos.get(i);
                if (el == null || !el.isJsonObject()) continue;
                JsonObject vObj = el.getAsJsonObject();
                String vid = vObj.has("videoID") && !vObj.get("videoID").isJsonNull()
                        ? vObj.get("videoID").getAsString() : "";
                if (!targetVideoId.equals(vid)) continue;
                if (!vObj.has("segments") || !vObj.get("segments").isJsonArray()) continue;
                JsonArray segArr = vObj.getAsJsonArray("segments");
                for (int j = 0; j < segArr.size(); j++) {
                    JsonElement sEl = segArr.get(j);
                    if (sEl == null || !sEl.isJsonObject()) continue;
                    JsonObject sObj = sEl.getAsJsonObject();
                    if (!sObj.has("segment") || !sObj.get("segment").isJsonArray()) continue;
                    JsonArray bounds = sObj.getAsJsonArray("segment");
                    if (bounds.size() < 2) continue;
                    long startMs = Math.round(bounds.get(0).getAsDouble() * 1000.0);
                    long endMs = Math.round(bounds.get(1).getAsDouble() * 1000.0);
                    if (endMs - startMs < 1000L) continue;
                    String cat = sObj.has("category") && !sObj.get("category").isJsonNull()
                            ? sObj.get("category").getAsString() : "sponsor";
                    String uuid = sObj.has("UUID") && !sObj.get("UUID").isJsonNull()
                            ? sObj.get("UUID").getAsString() : (cat + "_" + startMs);
                    result.add(new SponsorSegment(startMs, endMs, cat, uuid));
                }
            }
            Collections.sort(result, new Comparator<SponsorSegment>() {
                @Override
                public int compare(SponsorSegment a, SponsorSegment b) {
                    return Long.compare(a.startMs, b.startMs);
                }
            });
        } catch (Throwable ignored) {
        }
        return result;
    }

    public static DislikeVotes parseDislikeVotesJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement parsed = new JsonParser().parse(json.trim());
            if (parsed == null || !parsed.isJsonObject()) return null;
            JsonObject obj = parsed.getAsJsonObject();
            long likes = obj.has("likes") && obj.get("likes").isJsonPrimitive() ? obj.get("likes").getAsLong() : 0L;
            long dislikes = obj.has("dislikes") && obj.get("dislikes").isJsonPrimitive() ? obj.get("dislikes").getAsLong() : 0L;
            double rating = obj.has("rating") && obj.get("rating").isJsonPrimitive() ? obj.get("rating").getAsDouble() : 0.0;
            return new DislikeVotes(likes, dislikes, rating);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static String formatCompactCount(long count) {
        if (count < 0L) return "0";
        if (count < 1000L) return String.valueOf(count);
        if (count < 1_000_000L) {
            double k = count / 1000.0;
            return k >= 100.0 ? String.format(Locale.US, "%.0fK", k) : String.format(Locale.US, "%.1fK", k);
        }
        double m = count / 1_000_000.0;
        return m >= 100.0 ? String.format(Locale.US, "%.0fM", m) : String.format(Locale.US, "%.1fM", m);
    }
}
