package com.youtubetv.lite44.update;

import org.junit.Assert;
import org.junit.Test;

public class AppUpdaterTest {

    @Test
    public void testIsValidHttpUrl() {
        Assert.assertTrue(AppUpdater.isValidHttpUrl(AppUpdatePrefs.DEFAULT_UPDATE_URL));
        Assert.assertTrue(AppUpdater.isValidHttpUrl("https://github.com/caothuspam2010-design/YouTube-TV-Lite-4.4/releases/download/v2.1.9/YouTube_TV_Lite_v2.1.9.apk"));
        Assert.assertTrue(AppUpdater.isValidHttpUrl("http://example.com/version.json"));

        Assert.assertFalse(AppUpdater.isValidHttpUrl(null));
        Assert.assertFalse(AppUpdater.isValidHttpUrl(""));
        Assert.assertFalse(AppUpdater.isValidHttpUrl("   "));
        Assert.assertFalse(AppUpdater.isValidHttpUrl("file:///sdcard/app.apk"));
        Assert.assertFalse(AppUpdater.isValidHttpUrl("javascript:alert(1)"));
        Assert.assertFalse(AppUpdater.isValidHttpUrl("https://localhost"));
    }

    @Test
    public void testParseUpdateJson_ValidAndComparison() {
        String json = "{"
                + "\"versionCode\": 61,"
                + "\"versionName\": \"2.2.0\","
                + "\"apkUrl\": \"https://github.com/caothuspam2010-design/YouTube-TV-Lite-4.4/releases/download/v2.2.0/YouTube_TV_Lite_v2.2.0.apk\","
                + "\"changelog\": \"- Sửa lỗi phát 1080p\\n- Tối ưu TV Box\""
                + "}";
        AppUpdater.UpdateInfo info = AppUpdater.parseUpdateJson(json);
        Assert.assertNotNull(info);
        Assert.assertEquals(61, info.versionCode);
        Assert.assertEquals("2.2.0", info.versionName);
        Assert.assertTrue(info.apkUrl.endsWith(".apk"));
        Assert.assertTrue(info.changelog.contains("1080p"));
        Assert.assertTrue(info.isNewerThan(60));
        Assert.assertFalse(info.isNewerThan(61));
        Assert.assertFalse(info.isNewerThan(62));
    }

    @Test
    public void testParseUpdateJson_RejectsInvalidOrMalformedPayloads() {
        Assert.assertNull(AppUpdater.parseUpdateJson(null));
        Assert.assertNull(AppUpdater.parseUpdateJson(""));
        Assert.assertNull(AppUpdater.parseUpdateJson("not json"));
        Assert.assertNull(AppUpdater.parseUpdateJson("[]"));
        Assert.assertNull(AppUpdater.parseUpdateJson("{\"versionCode\":0,\"versionName\":\"2.1.9\",\"apkUrl\":\"https://a.b/c.apk\"}"));
        Assert.assertNull(AppUpdater.parseUpdateJson("{\"versionCode\":60,\"versionName\":\"\",\"apkUrl\":\"https://a.b/c.apk\"}"));
        Assert.assertNull(AppUpdater.parseUpdateJson("{\"versionCode\":60,\"versionName\":\"2.1.9\",\"apkUrl\":\"ftp://a.b/c.apk\"}"));
        Assert.assertNull(AppUpdater.parseUpdateJson("{\"versionCode\":null,\"versionName\":null,\"apkUrl\":null}"));
    }

    @Test
    public void testHasZipApkMagic() {
        Assert.assertTrue(AppUpdater.hasZipApkMagic(new byte[]{0x50, 0x4B, 0x03, 0x04, 0x00}, 5));
        Assert.assertFalse(AppUpdater.hasZipApkMagic(new byte[]{'<', 'h', 't', 'm'}, 4));
        Assert.assertFalse(AppUpdater.hasZipApkMagic(new byte[]{0x50, 0x4B, 0x03}, 3));
        Assert.assertFalse(AppUpdater.hasZipApkMagic(null, 4));
    }

    @Test
    public void testFormatBytes() {
        Assert.assertEquals("0 B", AppUpdater.formatBytes(-1));
        Assert.assertEquals("512 B", AppUpdater.formatBytes(512));
        Assert.assertEquals("2.0 KB", AppUpdater.formatBytes(2048));
        Assert.assertEquals("10.50 MB", AppUpdater.formatBytes((long) (10.5 * 1024 * 1024)));
    }

    @Test
    public void testDefaultUpdateUrl() {
        Assert.assertEquals(
                "https://raw.githubusercontent.com/caothuspam2010-design/YouTube-TV-Lite-4.4/main/version.json",
                AppUpdatePrefs.DEFAULT_UPDATE_URL);
    }
}
