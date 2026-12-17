package com.youtubetv.lite44;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.youtubetv.lite44.ui.SearchActivity;
import com.youtubetv.lite44.util.KidsLockManager;
import com.youtubetv.lite44.util.SleepTimerManager;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class V220FeaturesTest {

    @Test
    public void kidsLockPinValidationAndSaltedSha256Hash() {
        assertTrue(KidsLockManager.isValidPinFormat("0000"));
        assertTrue(KidsLockManager.isValidPinFormat("2589"));
        assertFalse(KidsLockManager.isValidPinFormat(null));
        assertFalse(KidsLockManager.isValidPinFormat("123"));
        assertFalse(KidsLockManager.isValidPinFormat("12345"));
        assertFalse(KidsLockManager.isValidPinFormat("12a4"));

        String salt1 = "abc123def456";
        String salt2 = "zzz999yyy888";
        String hash1 = KidsLockManager.hashPin("2468", salt1);
        String hash2 = KidsLockManager.hashPin("2468", salt2);

        assertEquals(64, hash1.length());
        assertNotEquals("Salted hashes must differ across salts", hash1, hash2);
        assertTrue(KidsLockManager.verifyPinHash("2468", salt1, hash1));
        assertFalse(KidsLockManager.verifyPinHash("2469", salt1, hash1));
        assertFalse(KidsLockManager.verifyPinHash("2468", salt2, hash1));
    }

    @Test
    public void sleepTimerShortFormattingCoversSecondsMinutesHours() {
        assertEquals("", SleepTimerManager.formatRemainingShort(0L));
        assertEquals("", SleepTimerManager.formatRemainingShort(-5000L));
        assertEquals("1s", SleepTimerManager.formatRemainingShort(500L));
        assertEquals("45s", SleepTimerManager.formatRemainingShort(45_000L));
        assertEquals("1p", SleepTimerManager.formatRemainingShort(60_000L));
        assertEquals("15p", SleepTimerManager.formatRemainingShort(14 * 60_000L + 10_000L));
        assertEquals("1h", SleepTimerManager.formatRemainingShort(60 * 60_000L));
        assertEquals("1h30p", SleepTimerManager.formatRemainingShort(90 * 60_000L));
        assertEquals("2h", SleepTimerManager.formatRemainingShort(120 * 60_000L));
    }

    @Test
    public void searchHistoryOrderedInsertsNewestFirstDeduplicatesAndCaps() {
        List<String> existing = Arrays.asList("bolero", "doremon", "tin tuc", "bong da");
        List<String> updated = SearchActivity.addRecentSearchOrdered(existing, "  Doremon  ", 4);

        assertEquals(4, updated.size());
        assertEquals("Doremon", updated.get(0));
        assertEquals("bolero", updated.get(1));
        assertEquals("tin tuc", updated.get(2));
        assertEquals("bong da", updated.get(3));

        List<String> capped = SearchActivity.addRecentSearchOrdered(updated, "karaoke", 3);
        assertEquals(3, capped.size());
        assertEquals("karaoke", capped.get(0));
        assertEquals("Doremon", capped.get(1));
        assertEquals("bolero", capped.get(2));

        // Short 1-char query ignored
        List<String> ignored = SearchActivity.addRecentSearchOrdered(Collections.singletonList("nhac tre"), "a", 5);
        assertEquals(1, ignored.size());
        assertEquals("nhac tre", ignored.get(0));
    }
}
