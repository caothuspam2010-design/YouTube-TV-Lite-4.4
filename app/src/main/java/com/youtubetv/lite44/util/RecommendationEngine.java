package com.youtubetv.lite44.util;

import android.content.Context;
import android.util.Log;

import com.youtubetv.lite44.db.HistoryDbHelper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class RecommendationEngine {
    private static final String TAG = "RecommendationEngine";

    // Set of common stop words to ignore when extracting keywords
    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "của", "cho", "và", "các", "những", "trong", "một", "với", "tại", "khi",
            "được", "người", "làm", "video", "tập", "full", "hd", "official", "lyrics",
            "mv", "tap", "part", "mới", "nhất", "hôm", "nay", "này", "đang", "live",
            "trực", "tiếp", "the", "and", "with", "from", "for", "teaser", "trailer",
            "clip", "shorts", "short", "bản", "chuẩn", "chính", "thức", "vietsub", "thuyết", "minh"
    ));

    private static final String[] GENRE_KEYWORDS = {
            "remix", "nhạc trẻ", "bolero", "karaoke", "lofi", "chill", "rap việt",
            "hài kịch", "review phim", "ẩm thực", "vlog", "khám phá", "thời sự",
            "tin tức", "bóng đá", "highlight", "hoạt hình", "thiếu nhi", "liên quân",
            "công nghệ", "đập hộp", "khoa học", "xe cộ", "du lịch"
    };

    public static class RecommendationInfo {
        public final String query;
        public final String explanation;

        public RecommendationInfo(String query, String explanation) {
            this.query = query;
            this.explanation = explanation;
        }
    }

    /**
     * Generate dynamic query based on user watch history and preferences.
     */
    public static RecommendationInfo getRecommendation(Context context) {
        if (context == null) {
            return new RecommendationInfo(
                    "video xu hướng việt nam hôm nay hot nhất",
                    "Gợi ý video hot hôm nay"
            );
        }
        HistoryDbHelper dbHelper = HistoryDbHelper.getInstance(context);
        int totalWatched = dbHelper.getTotalWatchedCount();

        // 1. If history is empty, return popular trending query
        if (totalWatched == 0) {
            return new RecommendationInfo(
                    "video xu hướng việt nam hôm nay hot nhất",
                    "Gợi ý video hot hôm nay (Xem video để nhận gợi ý riêng)"
            );
        }

        List<String> topChannels = dbHelper.getTopChannels(5);
        List<String> recentTitles = dbHelper.getRecentTitles(15);

        // 2. Identify top genre keywords from recent titles
        String detectedGenre = detectTopGenre(recentTitles);

        // 3. Extract top non-genre keyword with high frequency
        String topKeyword = extractTopKeyword(recentTitles);

        Random random = new Random();
        List<RecommendationInfo> candidatePool = new ArrayList<>();

        // Add channel-based recommendations
        if (!topChannels.isEmpty()) {
            String favChannel = topChannels.get(0);
            candidatePool.add(new RecommendationInfo(
                    favChannel + " mới nhất",
                    "Dựa trên kênh bạn thường xem: " + favChannel
            ));

            if (topChannels.size() > 1) {
                String secondChannel = topChannels.get(1);
                candidatePool.add(new RecommendationInfo(
                        secondChannel + " hot",
                        "Dựa trên kênh yêu thích: " + secondChannel
                ));
            }
        }

        // Add genre-based recommendations
        if (detectedGenre != null && !detectedGenre.isEmpty()) {
            candidatePool.add(new RecommendationInfo(
                    detectedGenre + " hot nhất việt nam",
                    "Dựa trên thể loại yêu thích: " + capitalize(detectedGenre)
            ));

            if (!topChannels.isEmpty()) {
                candidatePool.add(new RecommendationInfo(
                        topChannels.get(0) + " " + detectedGenre,
                        "Gợi ý " + detectedGenre + " từ " + topChannels.get(0)
                ));
            }
        }

        // Add keyword-based recommendations
        if (topKeyword != null && !topKeyword.isEmpty()) {
            candidatePool.add(new RecommendationInfo(
                    topKeyword + " mới nhất hôm nay",
                    "Dựa trên chủ đề gần đây: " + capitalize(topKeyword)
            ));
        }

        // Return a fresh recommendation from candidates or fallback
        if (!candidatePool.isEmpty()) {
            int selectedIndex = random.nextInt(candidatePool.size());
            RecommendationInfo picked = candidatePool.get(selectedIndex);
            Log.d(TAG, "Selected recommendation: " + picked.query + " (" + picked.explanation + ")");
            return picked;
        }

        // Fallback if no specific pattern found
        if (!topChannels.isEmpty()) {
            String primaryChannel = topChannels.get(0);
            return new RecommendationInfo(
                    primaryChannel + " hot",
                    "Gợi ý cho bạn theo kênh " + primaryChannel
            );
        }
        return new RecommendationInfo(
                "video thịnh hành việt nam hot",
                "Gợi ý video thịnh hành hôm nay"
        );
    }

    private static String detectTopGenre(List<String> titles) {
        if (titles == null || titles.isEmpty()) return null;

        Map<String, Integer> genreFrequency = new HashMap<>();
        for (String title : titles) {
            String lower = title.toLowerCase(Locale.getDefault());
            for (String genre : GENRE_KEYWORDS) {
                if (lower.contains(genre)) {
                    int count = genreFrequency.containsKey(genre) ? genreFrequency.get(genre) : 0;
                    genreFrequency.put(genre, count + 1);
                }
            }
        }

        String bestGenre = null;
        int maxCount = 0;
        for (Map.Entry<String, Integer> entry : genreFrequency.entrySet()) {
            if (entry.getValue() > maxCount) {
                maxCount = entry.getValue();
                bestGenre = entry.getKey();
            }
        }
        return bestGenre;
    }

    private static String extractTopKeyword(List<String> titles) {
        if (titles == null || titles.isEmpty()) return null;

        Map<String, Integer> wordFrequency = new HashMap<>();
        for (String title : titles) {
            // Remove punctuation and split words
            String clean = title.replaceAll("[^\\p{L}\\p{Nd}\\s]", " ");
            String[] tokens = clean.toLowerCase(Locale.getDefault()).split("\\s+");
            for (String token : tokens) {
                if (token.length() >= 3
                        && !STOP_WORDS.contains(token)
                        && !token.matches("^\\d+p?$")) {
                    int count = wordFrequency.containsKey(token) ? wordFrequency.get(token) : 0;
                    wordFrequency.put(token, count + 1);
                }
            }
        }

        String bestWord = null;
        int maxCount = 1; // Require at least 2 occurrences
        for (Map.Entry<String, Integer> entry : wordFrequency.entrySet()) {
            if (entry.getValue() > maxCount) {
                maxCount = entry.getValue();
                bestWord = entry.getKey();
            }
        }
        return bestWord;
    }

    private static String capitalize(String text) {
        if (text == null || text.isEmpty()) return "";
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
