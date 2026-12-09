package com.youtubetv.lite44.player;

import static org.junit.Assert.assertEquals;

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
}

