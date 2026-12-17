package com.youtubetv.lite44.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.youtubetv.lite44.player.PlayerTouchMath.TapZone;
import org.junit.Test;

public class PlayerTouchMathTest {

    @Test
    public void classifyTapZone_splitsLeftCenterRightAndHandlesZeroWidth() {
        assertEquals(TapZone.CENTER, PlayerTouchMath.classifyTapZone(100f, 0));
        assertEquals(TapZone.LEFT, PlayerTouchMath.classifyTapZone(0f, 1000));
        assertEquals(TapZone.LEFT, PlayerTouchMath.classifyTapZone(349f, 1000));
        assertEquals(TapZone.CENTER, PlayerTouchMath.classifyTapZone(350f, 1000));
        assertEquals(TapZone.CENTER, PlayerTouchMath.classifyTapZone(650f, 1000));
        assertEquals(TapZone.RIGHT, PlayerTouchMath.classifyTapZone(651f, 1000));
        assertEquals(TapZone.RIGHT, PlayerTouchMath.classifyTapZone(1000f, 1000));
    }

    @Test
    public void timelineSeekPositionAndProgress_roundTripAndClampBounds() {
        long duration = 180_000L; // 3 minutes
        assertEquals(0L, PlayerTouchMath.calculateTimelineSeekPositionMs(0, 1000, duration));
        assertEquals(90_000L, PlayerTouchMath.calculateTimelineSeekPositionMs(500, 1000, duration));
        assertEquals(180_000L, PlayerTouchMath.calculateTimelineSeekPositionMs(1000, 1000, duration));
        assertEquals(0L, PlayerTouchMath.calculateTimelineSeekPositionMs(-50, 1000, duration));
        assertEquals(180_000L, PlayerTouchMath.calculateTimelineSeekPositionMs(1500, 1000, duration));
        assertEquals(0L, PlayerTouchMath.calculateTimelineSeekPositionMs(500, 1000, 0L));

        assertEquals(250, PlayerTouchMath.calculateProgressForPositionMs(45_000L, 1000, duration));
        assertEquals(1000, PlayerTouchMath.calculateProgressForPositionMs(220_000L, 1000, duration));
        assertEquals(0, PlayerTouchMath.calculateProgressForPositionMs(-1000L, 1000, duration));
    }

    @Test
    public void swipeSeekTarget_scalesByDurationAndClamps() {
        // Long video uses 90s full-width window
        assertEquals(60_000L,
                PlayerTouchMath.calculateSwipeSeekTargetMs(15_000L, 600_000L, 500f, 1000));
        // Backward drag clamps at 0
        assertEquals(0L,
                PlayerTouchMath.calculateSwipeSeekTargetMs(10_000L, 600_000L, -800f, 1000));
        // Forward drag clamps at duration
        assertEquals(600_000L,
                PlayerTouchMath.calculateSwipeSeekTargetMs(580_000L, 600_000L, 500f, 1000));
        // Short clip (30s) spans cleanly without overshooting wildly
        assertEquals(15_000L,
                PlayerTouchMath.calculateSwipeSeekTargetMs(0L, 30_000L, 500f, 1000));
    }

    @Test
    public void volumeAndBrightnessAdjustments_clampWithinSafeBounds() {
        // Swiping up (negative deltaY) increases volume and brightness
        assertEquals(15, PlayerTouchMath.calculateAdjustedVolume(7, 15, -700f, 1000));
        assertEquals(0, PlayerTouchMath.calculateAdjustedVolume(5, 15, 700f, 1000));

        float brighter = PlayerTouchMath.calculateAdjustedBrightness(-1.0f, -350f, 1000);
        assertEquals(1.0f, brighter, 0.01f);

        float darkerClamp = PlayerTouchMath.calculateAdjustedBrightness(0.2f, 900f, 1000);
        assertEquals(PlayerTouchMath.MIN_BRIGHTNESS, darkerClamp, 0.0001f);
    }

    @Test
    public void formatSignedDelta_formatsSecondsMinutesAndHours() {
        assertEquals("+15s", PlayerTouchMath.formatSignedDelta(15_000L));
        assertEquals("-10s", PlayerTouchMath.formatSignedDelta(-10_000L));
        assertEquals("+01:25", PlayerTouchMath.formatSignedDelta(85_000L));
        assertEquals("-1:01:05", PlayerTouchMath.formatSignedDelta(-3_665_000L));
    }

    @Test
    public void progressiveDpadSeek_scales10sTo30sTo60sForwardAndBackward() {
        assertEquals(10_000L, PlayerTouchMath.calculateProgressiveSeekDeltaMs(1, 1));
        assertEquals(10_000L, PlayerTouchMath.calculateProgressiveSeekDeltaMs(3, 1));
        assertEquals(30_000L, PlayerTouchMath.calculateProgressiveSeekDeltaMs(4, 1));
        assertEquals(30_000L, PlayerTouchMath.calculateProgressiveSeekDeltaMs(7, 1));
        assertEquals(60_000L, PlayerTouchMath.calculateProgressiveSeekDeltaMs(8, 1));
        assertEquals(60_000L, PlayerTouchMath.calculateProgressiveSeekDeltaMs(15, 1));

        assertEquals(-10_000L, PlayerTouchMath.calculateProgressiveSeekDeltaMs(2, -1));
        assertEquals(-30_000L, PlayerTouchMath.calculateProgressiveSeekDeltaMs(5, -1));
        assertEquals(-60_000L, PlayerTouchMath.calculateProgressiveSeekDeltaMs(9, -1));
    }

    @Test
    public void extractYouTubeVideoId_handlesAllStandardFormatsAndRejectsInvalid() {
        assertEquals("dQw4w9WgXcQ", PlayerTouchMath.extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertEquals("y65xgjIZIOc", PlayerTouchMath.extractYouTubeVideoId("https://m.youtube.com/watch?feature=share&v=y65xgjIZIOc&t=42s"));
        assertEquals("dQw4w9WgXcQ", PlayerTouchMath.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ?si=abcdef"));
        assertEquals("AbCdEf_12-3", PlayerTouchMath.extractYouTubeVideoId("https://www.youtube.com/shorts/AbCdEf_12-3?feature=share"));
        assertEquals("AbCdEf_12-3", PlayerTouchMath.extractYouTubeVideoId("https://youtube.com/live/AbCdEf_12-3"));
        assertEquals("AbCdEf_12-3", PlayerTouchMath.extractYouTubeVideoId("https://www.youtube.com/embed/AbCdEf_12-3"));
        assertEquals("dQw4w9WgXcQ", PlayerTouchMath.extractYouTubeVideoId("dQw4w9WgXcQ"));

        assertNull(PlayerTouchMath.extractYouTubeVideoId(null));
        assertNull(PlayerTouchMath.extractYouTubeVideoId(""));
        assertNull(PlayerTouchMath.extractYouTubeVideoId("https://example.com/watch?v=dQw4w9WgXcQ"));
        assertNull(PlayerTouchMath.extractYouTubeVideoId("https://www.youtube.com/watch?v=short"));
        assertFalse(PlayerTouchMath.isValidYouTubeVideoId("invalid!id!"));
        assertTrue(PlayerTouchMath.isValidYouTubeVideoId("aB12_cD-345"));
    }

    @Test
    public void buildAutoTranslatedCaptionUrl_appendsAndReplacesTlangCleanly() {
        assertEquals("https://www.youtube.com/api/timedtext?v=abc&fmt=vtt&tlang=vi",
                PlayerTouchMath.buildAutoTranslatedCaptionUrl("https://www.youtube.com/api/timedtext?v=abc&fmt=vtt", "vi"));
        assertEquals("https://www.youtube.com/api/timedtext?v=abc&tlang=vi&fmt=vtt",
                PlayerTouchMath.buildAutoTranslatedCaptionUrl("https://www.youtube.com/api/timedtext?v=abc&tlang=en&fmt=vtt", "vi"));
        assertEquals("https://www.youtube.com/api/timedtext?tlang=vi",
                PlayerTouchMath.buildAutoTranslatedCaptionUrl("https://www.youtube.com/api/timedtext", "vi"));
        assertEquals("", PlayerTouchMath.buildAutoTranslatedCaptionUrl("", "vi"));
    }

    @Test
    public void pickAutoQualityIndex_prefers1080pOnModernPhoneAnd720pInUltraLite() {
        int[] heights = new int[]{360, 480, 720, 1080};
        assertEquals(3, PlayerTouchMath.pickAutoQualityIndex(false, heights));
        assertEquals(2, PlayerTouchMath.pickAutoQualityIndex(true, heights));
        assertEquals(1, PlayerTouchMath.pickAutoQualityIndex(false, new int[]{360, 480}));
        assertEquals(-1, PlayerTouchMath.pickAutoQualityIndex(false, new int[0]));
    }
}

