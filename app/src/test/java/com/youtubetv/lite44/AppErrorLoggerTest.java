package com.youtubetv.lite44;

import com.youtubetv.lite44.ui.PlayerActivity;
import com.youtubetv.lite44.util.AppErrorLogger;

import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

public class AppErrorLoggerTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void testRecordCrashQualityAndPlayback_PersistReloadAndFilter() throws Exception {
        File store = new File(tempFolder.getRoot(), "error_logs.json");
        AppErrorLogger logger = new AppErrorLogger(store, 5);

        Exception rootCause = new IllegalStateException("Decoder died");
        RuntimeException crash = new RuntimeException("Fatal render failure", rootCause);
        logger.recordCrash("Văng ứng dụng (Thread: main)", "main", crash, "App v1.9.4 | TestBox | Android 4.4");

        logger.recordQualityIssue(
                "Không chạy được 1080p -> chuyển 720p",
                "Long Remix",
                "zlN-f7Ka_zo",
                "1080p",
                "720p",
                "1080p:OMX.rk.video_decoder.avc/4003");

        logger.recordPlaybackError(
                "Lỗi tải luồng video",
                "Test Video",
                "abc123",
                "720p",
                "HTTP 403",
                null);

        Assert.assertEquals(3, logger.getEntryCount());
        Assert.assertEquals(1, logger.getCountByCategory(AppErrorLogger.CATEGORY_CRASH));
        Assert.assertEquals(1, logger.getCountByCategory(AppErrorLogger.CATEGORY_QUALITY));
        Assert.assertEquals(1, logger.getCountByCategory(AppErrorLogger.CATEGORY_PLAYBACK));

        // Reload from disk with a new logger instance
        AppErrorLogger reloaded = new AppErrorLogger(store, 5);
        Assert.assertEquals(3, reloaded.getEntryCount());

        // Newest-first ordering
        List<AppErrorLogger.ErrorEntry> all = reloaded.getEntries();
        Assert.assertEquals(AppErrorLogger.CATEGORY_PLAYBACK, all.get(0).category);
        Assert.assertEquals(AppErrorLogger.CATEGORY_QUALITY, all.get(1).category);
        Assert.assertEquals(AppErrorLogger.CATEGORY_CRASH, all.get(2).category);

        Assert.assertTrue(all.get(2).detail.contains("IllegalStateException: Decoder died"));
        Assert.assertTrue(all.get(1).detail.contains("zlN-f7Ka_zo"));
        Assert.assertTrue(all.get(1).detail.contains("1080p"));

        List<AppErrorLogger.ErrorEntry> crashes = reloaded.getEntriesByCategory(AppErrorLogger.CATEGORY_CRASH);
        Assert.assertEquals(1, crashes.size());
        Assert.assertTrue(AppErrorLogger.formatEntryForClipboard(crashes.get(0)).contains("Văng app"));
    }

    @Test
    public void testMaxEntriesCapDeduplicationAndClear() throws Exception {
        File store = new File(tempFolder.getRoot(), "capped_logs.json");
        AppErrorLogger logger = new AppErrorLogger(store, 3);

        // Identical rapid consecutive quality events should deduplicate
        logger.recordQualityIssue("Không chạy được 720p", "V1", "id1", "720p", "480p", "timeout/2002");
        logger.recordQualityIssue("Không chạy được 720p", "V1", "id1", "720p", "480p", "timeout/2002");
        Assert.assertEquals(1, logger.getEntryCount());

        // Distinct entries enforce max cap of 3
        logger.recordQualityIssue("Không chạy được 1080p", "V2", "id2", "1080p", "720p", "4003");
        logger.recordPlaybackError("Err 3", "V3", "id3", "480p", "net/2001", null);
        logger.recordCrash("Crash 4", "main", new NullPointerException("boom"), "Device");

        Assert.assertEquals(3, logger.getEntryCount());
        Assert.assertEquals("Crash 4", logger.getEntries().get(0).title);

        logger.clear();
        Assert.assertEquals(0, logger.getEntryCount());
        Assert.assertEquals(0, new AppErrorLogger(store, 3).getEntryCount());
    }

    @Test
    public void testIsQualitySelectionSatisfied() {
        Assert.assertTrue(PlayerActivity.isQualitySelectionSatisfied("AUTO", "720p"));
        Assert.assertTrue(PlayerActivity.isQualitySelectionSatisfied(null, "360p"));
        Assert.assertTrue(PlayerActivity.isQualitySelectionSatisfied("720p", "720p"));
        Assert.assertTrue(PlayerActivity.isQualitySelectionSatisfied("720p", "720p60"));
        Assert.assertTrue(PlayerActivity.isQualitySelectionSatisfied("1080p", "1080p H.264"));

        Assert.assertFalse(PlayerActivity.isQualitySelectionSatisfied("1080p", "720p"));
        Assert.assertFalse(PlayerActivity.isQualitySelectionSatisfied("720p", "360p"));
        Assert.assertFalse(PlayerActivity.isQualitySelectionSatisfied("480p", ""));
    }

    @Test
    public void testCorruptJsonNullFieldsDoNotWipeValidEntriesAndEmptyCategoryMatchesAll() throws Exception {
        File store = new File(tempFolder.getRoot(), "corrupt_nulls.json");
        String payload = "["
                + "{\"timestampMs\":null,\"category\":\"CRASH\",\"title\":null,\"summary\":\"s1\",\"detail\":\"d1\"},"
                + "{\"timestampMs\":1700000000000,\"category\":\"PLAYBACK\",\"title\":\"Valid\",\"summary\":\"ok\",\"detail\":\"info\"}"
                + "]";
        try (FileOutputStream fos = new FileOutputStream(store)) {
            fos.write(payload.getBytes("UTF-8"));
        }

        AppErrorLogger logger = new AppErrorLogger(store, 10);
        Assert.assertEquals(2, logger.getEntryCount());
        Assert.assertEquals(2, logger.getCountByCategory(""));
        Assert.assertEquals(2, logger.getEntriesByCategory("").size());
        Assert.assertEquals("Valid", logger.getEntries().get(1).title);
    }

    @Test
    public void testRecordQualityIssue_KeepsSummaryConciseWhilePreservingFullDetail() {
        File store = new File(tempFolder.getRoot(), "concise_summary.json");
        AppErrorLogger logger = new AppErrorLogger(store, 5);
        String longTrace = "Initial: IOS_PRODUCER(ok)\nHTTP 403 sourceClient=IOS_PRODUCER (720p @ 01:00)\n"
                + "Trying ONLY VISIONOS\nVISIONOS supplied 720p\nPlayback READY: 720p [VISIONOS]";
        logger.recordQualityIssue(
                "Phục hồi HTTP 403 -> 720p [VISIONOS]",
                "Demo Video",
                "abc123",
                "720p",
                "720p (VISIONOS)",
                longTrace);

        AppErrorLogger.ErrorEntry entry = logger.getEntries().get(0);
        Assert.assertFalse("Summary must be single-line concise", entry.summary.contains("\n"));
        Assert.assertTrue("Full trace must remain intact in detail", entry.detail.contains("Playback READY: 720p [VISIONOS]"));
    }

    @Test
    public void testAsyncPersistMode_persistsNonCrashEntriesWithoutBlocking() throws Exception {
        File store = new File(tempFolder.getRoot(), "async_logs.json");
        AppErrorLogger logger = new AppErrorLogger(store, 5, true);
        logger.recordPlaybackError("Async Err", "Test", "vid1", "720p", "timeout", null);
        Assert.assertEquals(1, logger.getEntryCount());

        // Wait up to 2 seconds for daemon persistExecutor to flush snapshot
        long deadline = System.currentTimeMillis() + 2000L;
        while ((!store.exists() || store.length() == 0L) && System.currentTimeMillis() < deadline) {
            Thread.sleep(25L);
        }
        Assert.assertTrue("Async log file should be persisted", store.exists() && store.length() > 0L);

        AppErrorLogger reloaded = new AppErrorLogger(store, 5);
        Assert.assertEquals(1, reloaded.getEntryCount());
        Assert.assertEquals("Async Err", reloaded.getEntries().get(0).title);
    }
}

