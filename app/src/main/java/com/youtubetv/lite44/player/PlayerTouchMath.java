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
}

