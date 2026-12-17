package com.youtubetv.lite44.player;

/**
 * Pure math & zone-classification helpers for PlayerActivity touch controls
 * and direct timeline seekbar interactions. Kept Android-free so every edge
 * case is verified under JVM unit tests.
 */
public final class PlayerTouchMath {

    public enum TapZone {
        LEFT,
        CENTER,
        RIGHT
    }

    public static final float LEFT_ZONE_RATIO = 0.35f;
    public static final float RIGHT_ZONE_RATIO = 0.65f;
    public static final long MIN_SWIPE_SPAN_MS = 15_000L;
    public static final long MAX_SWIPE_SPAN_MS = 90_000L;
    public static final float MIN_BRIGHTNESS = 0.05f;
    public static final float MAX_BRIGHTNESS = 1.0f;
    public static final float DEFAULT_START_BRIGHTNESS = 0.5f;

    private PlayerTouchMath() {
    }

    /**
     * Classifies horizontal tap position into left/center/right double-tap zones.
     */
    public static TapZone classifyTapZone(float x, int containerWidth) {
        if (containerWidth <= 0) {
            return TapZone.CENTER;
        }
        float ratio = x / (float) containerWidth;
        if (ratio < LEFT_ZONE_RATIO) {
            return TapZone.LEFT;
        }
        if (ratio > RIGHT_ZONE_RATIO) {
            return TapZone.RIGHT;
        }
        return TapZone.CENTER;
    }

    /**
     * Converts a SeekBar progress value in [0, max] to an exact target timestamp in ms.
     */
    public static long calculateTimelineSeekPositionMs(int progress, int max, long durationMs) {
        if (durationMs <= 0L || max <= 0) {
            return 0L;
        }
        int clampedProgress = Math.max(0, Math.min(max, progress));
        long target = Math.round(((double) clampedProgress / (double) max) * (double) durationMs);
        return Math.max(0L, Math.min(durationMs, target));
    }

    /**
     * Converts a playback timestamp in ms to a SeekBar progress value in [0, max].
     */
    public static int calculateProgressForPositionMs(long positionMs, int max, long durationMs) {
        if (durationMs <= 0L || max <= 0) {
            return 0;
        }
        long clampedPos = Math.max(0L, Math.min(durationMs, positionMs));
        int progress = (int) Math.round(((double) clampedPos / (double) durationMs) * (double) max);
        return Math.max(0, Math.min(max, progress));
    }

    /**
     * Computes target seek timestamp from horizontal finger drag across the video surface.
     */
    public static long calculateSwipeSeekTargetMs(long startPosMs, long durationMs, float deltaX, int containerWidth) {
        long safeStart = Math.max(0L, startPosMs);
        int safeWidth = Math.max(1, containerWidth);
        long effectiveSpanMs = durationMs > 0L
                ? Math.min(MAX_SWIPE_SPAN_MS, Math.max(MIN_SWIPE_SPAN_MS, durationMs))
                : 60_000L;
        long deltaMs = Math.round(((double) deltaX / (double) safeWidth) * (double) effectiveSpanMs);
        long target = safeStart + deltaMs;
        if (durationMs > 0L) {
            return Math.max(0L, Math.min(durationMs, target));
        }
        return Math.max(0L, target);
    }

    /**
     * Computes new media stream volume index from a vertical drag delta (up = louder).
     */
    public static int calculateAdjustedVolume(int startVolume, int maxVolume, float deltaY, int containerHeight) {
        if (maxVolume <= 0) {
            return 0;
        }
        int safeStart = Math.max(0, Math.min(maxVolume, startVolume));
        float activeHeight = Math.max(1.0f, containerHeight * 0.7f);
        int deltaSteps = Math.round((-deltaY / activeHeight) * maxVolume);
        return Math.max(0, Math.min(maxVolume, safeStart + deltaSteps));
    }

    /**
     * Computes new window brightness in [0.05, 1.0] from a vertical drag delta (up = brighter).
     */
    public static float calculateAdjustedBrightness(float startBrightness, float deltaY, int containerHeight) {
        float base = startBrightness < 0f
                ? DEFAULT_START_BRIGHTNESS
                : Math.max(MIN_BRIGHTNESS, Math.min(MAX_BRIGHTNESS, startBrightness));
        float activeHeight = Math.max(1.0f, containerHeight * 0.7f);
        float delta = -deltaY / activeHeight;
        return Math.max(MIN_BRIGHTNESS, Math.min(MAX_BRIGHTNESS, base + delta));
    }

    /**
     * Formats signed second offsets (e.g. "+15s", "-10s", "+01:20") for swipe badges.
     */
    public static String formatSignedDelta(long deltaMs) {
        long totalSeconds = Math.round(Math.abs((double) deltaMs) / 1000.0);
        String sign = deltaMs >= 0 ? "+" : "-";
        if (totalSeconds < 60) {
            return sign + totalSeconds + "s";
        }
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        long hours = minutes / 60;
        minutes = minutes % 60;
        if (hours > 0) {
            return String.format(java.util.Locale.US, "%s%d:%02d:%02d", sign, hours, minutes, seconds);
        }
        return String.format(java.util.Locale.US, "%s%02d:%02d", sign, minutes, seconds);
    }

    /**
     * Progressive D-Pad seek step:
     * - Presses 1..3: 10s
     * - Presses 4..7: 30s
     * - Presses 8+:   60s
     * @param consecutivePresses 1-based press count in the current burst
     * @param direction >= 0 for forward (+), < 0 for rewind (-)
     */
    public static long calculateProgressiveSeekDeltaMs(int consecutivePresses, int direction) {
        int safeCount = Math.max(1, consecutivePresses);
        long magnitudeMs;
        if (safeCount <= 3) {
            magnitudeMs = 10_000L;
        } else if (safeCount <= 7) {
            magnitudeMs = 30_000L;
        } else {
            magnitudeMs = 60_000L;
        }
        return direction >= 0 ? magnitudeMs : -magnitudeMs;
    }

    /**
     * Extracts an 11-character YouTube video ID from standard watch, youtu.be,
     * shorts, live, embed, or mobile links. Returns null if invalid/unrecognized.
     */
    public static String extractYouTubeVideoId(String url) {
        if (url == null) {
            return null;
        }
        String trimmed = url.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (isValidYouTubeVideoId(trimmed)) {
            return trimmed;
        }
        try {
            java.net.URI uri = java.net.URI.create(trimmed);
            String host = uri.getHost();
            if (host == null) {
                return null;
            }
            String lowerHost = host.toLowerCase(java.util.Locale.US);
            boolean isShortHost = "youtu.be".equals(lowerHost) || lowerHost.endsWith(".youtu.be");
            boolean isYtHost = "youtube.com".equals(lowerHost)
                    || lowerHost.endsWith(".youtube.com")
                    || "youtube-nocookie.com".equals(lowerHost)
                    || lowerHost.endsWith(".youtube-nocookie.com");
            if (!isShortHost && !isYtHost) {
                return null;
            }
            if (isShortHost) {
                String path = uri.getPath();
                if (path != null) {
                    String[] parts = path.split("/");
                    for (String part : parts) {
                        if (isValidYouTubeVideoId(part)) {
                            return part;
                        }
                    }
                }
            }
            String query = uri.getRawQuery();
            if (query != null && !query.isEmpty()) {
                String[] pairs = query.split("&");
                for (String pair : pairs) {
                    int eq = pair.indexOf('=');
                    if (eq > 0 && "v".equals(pair.substring(0, eq))) {
                        String val = pair.substring(eq + 1);
                        if (isValidYouTubeVideoId(val)) {
                            return val;
                        }
                    }
                }
            }
            String path = uri.getPath();
            if (path != null && !path.isEmpty()) {
                String[] segments = path.split("/");
                for (int i = 0; i < segments.length - 1; i++) {
                    String seg = segments[i];
                    if ("shorts".equals(seg) || "live".equals(seg) || "embed".equals(seg) || "v".equals(seg)) {
                        String candidate = segments[i + 1];
                        if (isValidYouTubeVideoId(candidate)) {
                            return candidate;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public static boolean isValidYouTubeVideoId(String candidate) {
        if (candidate == null || candidate.length() != 11) {
            return false;
        }
        for (int i = 0; i < 11; i++) {
            char c = candidate.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '_' || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    /**
     * Appends or replaces the YouTube timedtext tlang query parameter for auto-translation.
     */
    public static String buildAutoTranslatedCaptionUrl(String baseUrl, String targetLang) {
        if (baseUrl == null || baseUrl.trim().isEmpty()) {
            return "";
        }
        String trimmed = baseUrl.trim();
        if (targetLang == null || targetLang.trim().isEmpty()) {
            return trimmed;
        }
        String cleanLang = targetLang.trim();
        if (trimmed.matches(".*[?&]tlang=[^&]*.*")) {
            return trimmed.replaceAll("([?&]tlang=)[^&]*", "$1" + cleanLang);
        }
        return trimmed + (trimmed.contains("?") ? "&" : "?") + "tlang=" + cleanLang;
    }

    /**
     * Picks the best AUTO quality tier based on Ultra-Lite mode:
     * - Modern phones (!isUltraLiteMode): prefers 1080p -> 720p -> 480p -> 360p.
     * - KitKat / TV Ultra-Lite (isUltraLiteMode): prefers 720p -> 480p -> 360p.
     * Returns the index into availableHeights, or -1 if none match.
     */
    public static int pickAutoQualityIndex(boolean isUltraLiteMode, int[] availableHeights) {
        if (availableHeights == null || availableHeights.length == 0) {
            return -1;
        }
        int[] order = isUltraLiteMode
                ? new int[]{720, 480, 360}
                : new int[]{1080, 720, 480, 360};
        for (int target : order) {
            for (int i = 0; i < availableHeights.length; i++) {
                if (availableHeights[i] == target) {
                    return i;
                }
            }
        }
        return 0;
    }
}

