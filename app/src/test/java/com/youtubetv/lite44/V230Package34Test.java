package com.youtubetv.lite44;

import com.google.android.exoplayer2.PlaybackException;
import com.youtubetv.lite44.model.ChannelPageResult;
import com.youtubetv.lite44.model.NextVideoResult;
import com.youtubetv.lite44.model.SponsorSegment;
import com.youtubetv.lite44.model.StreamOption;
import com.youtubetv.lite44.model.VideoChapter;
import com.youtubetv.lite44.network.FallbackDns;
import com.youtubetv.lite44.network.InnerTubeContentParser;
import com.youtubetv.lite44.network.ModernTrustManager;
import com.youtubetv.lite44.network.RemoteClientConfig;
import com.youtubetv.lite44.network.SponsorBlockClient;
import com.youtubetv.lite44.player.ChapterController;
import com.youtubetv.lite44.player.SponsorSkipController;
import com.youtubetv.lite44.player.StreamRecoveryManager;

import org.junit.Assert;
import org.junit.Test;

import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Comprehensive JVM unit tests covering Package 3 + Package 4 (v2.3.0) modules.
 */
public class V230Package34Test {

    @Test
    public void testModernTrustManager_loadsAllModernBundledRootCas() throws Exception {
        List<X509Certificate> bundled = ModernTrustManager.loadBundledRootCertificates();
        Assert.assertEquals(18, bundled.size());

        StringBuilder subjects = new StringBuilder();
        for (X509Certificate cert : bundled) {
            subjects.append(cert.getSubjectX500Principal().getName()).append('\n');
        }
        String all = subjects.toString();
        Assert.assertTrue(all.contains("ISRG Root X1"));
        Assert.assertTrue(all.contains("GTS Root R1"));
        Assert.assertTrue(all.contains("GTS Root R4"));
        Assert.assertTrue(all.contains("DigiCert Global Root G2"));
        Assert.assertTrue(all.contains("DigiCert Global Root CA"));
        Assert.assertTrue(all.contains("Sectigo Public Server Authentication Root E46"));
        Assert.assertTrue(all.contains("USERTrust ECC Certification Authority"));
        Assert.assertTrue(all.contains("GlobalSign Root CA"));
        Assert.assertTrue(all.contains("SSL.com Root Certification Authority ECC"));

        ModernTrustManager tm = ModernTrustManager.createDefault();
        Assert.assertNotNull(tm);
        Assert.assertEquals(18, tm.getBundledRootCount());
        Assert.assertTrue(tm.getAcceptedIssuers().length >= 18);
    }

    @Test
    public void testFallbackDns_parsesDohJsonAndDetectsIpLiterals() {
        String cfJson = "{"
                + "\"Status\": 0,"
                + "\"Answer\": ["
                + "  {\"name\": \"www.youtube.com\", \"type\": 5, \"data\": \"youtube-ui.l.google.com.\"},"
                + "  {\"name\": \"youtube-ui.l.google.com\", \"type\": 1, \"data\": \"142.250.199.78\"},"
                + "  {\"name\": \"youtube-ui.l.google.com\", \"type\": 1, \"data\": \"142.250.199.78\"},"
                + "  {\"name\": \"youtube-ui.l.google.com\", \"type\": 1, \"data\": \"172.217.163.46\"}"
                + "]"
                + "}";
        List<String> ips = FallbackDns.parseDohJsonAddresses(cfJson);
        Assert.assertEquals(Arrays.asList("142.250.199.78", "172.217.163.46"), ips);

        // Non-zero DNS Status (e.g., NXDOMAIN = 3) must return empty
        Assert.assertTrue(FallbackDns.parseDohJsonAddresses("{\"Status\":3,\"Answer\":[{\"type\":1,\"data\":\"1.2.3.4\"}]}").isEmpty());
        Assert.assertTrue(FallbackDns.parseDohJsonAddresses("").isEmpty());

        Assert.assertTrue(FallbackDns.isIpLiteral("1.1.1.1"));
        Assert.assertTrue(FallbackDns.isIpLiteral("2606:4700:4700::1111"));
        Assert.assertFalse(FallbackDns.isIpLiteral("www.youtube.com"));
        Assert.assertFalse(FallbackDns.isIpLiteral("999.1.1.1"));
    }

    @Test
    public void testRemoteClientConfig_parsesAndFallsBackSafely() {
        RemoteClientConfig.ConfigSnapshot def = RemoteClientConfig.createDefaults();
        String json = "{"
                + "\"iosProducerVersion\": \"21.99.9\","
                + "\"visionOsVersion\": \"2.5.0\","
                + "\"androidVrVersion\": \"1.72.0\","
                + "\"pipedInstances\": [\"https://piped.example.org/streams\", \"http://insecure.example.com/streams\"]"
                + "}";
        RemoteClientConfig.ConfigSnapshot parsed = RemoteClientConfig.parseConfigJson(json);
        Assert.assertNotNull(parsed);
        Assert.assertEquals("21.99.9", parsed.iosProducerVersion);
        Assert.assertEquals("2.5.0", parsed.visionOsVersion);
        Assert.assertEquals("1.72.0", parsed.androidVrVersion);
        // Omitted field retains compiled default
        Assert.assertEquals(def.tvHtml5Version, parsed.tvHtml5Version);
        // Non-HTTPS piped instances are ignored; trailing slash normalized
        Assert.assertEquals(Collections.singletonList("https://piped.example.org/streams/"), parsed.pipedInstances);

        Assert.assertNull(RemoteClientConfig.parseConfigJson("not json"));
        Assert.assertNull(RemoteClientConfig.parseConfigJson(""));
    }

    @Test
    public void testSponsorBlockAndDislikeParsing() {
        String prefix = SponsorBlockClient.sha256Prefix4("dQw4w9WgXcQ");
        Assert.assertEquals(4, prefix.length());
        Assert.assertTrue(prefix.matches("[0-9a-f]{4}"));

        String sbJson = "["
                + "  {\"videoID\": \"otherVideo\", \"segments\": [{\"segment\": [5.0, 20.0], \"category\": \"sponsor\", \"UUID\": \"u0\"}]},"
                + "  {\"videoID\": \"dQw4w9WgXcQ\", \"segments\": ["
                + "    {\"segment\": [45.0, 62.5], \"category\": \"outro\", \"UUID\": \"u2\"},"
                + "    {\"segment\": [10.0, 25.0], \"category\": \"sponsor\", \"UUID\": \"u1\"},"
                + "    {\"segment\": [2.0, 2.5], \"category\": \"intro\", \"UUID\": \"uShort\"}"
                + "  ]}"
                + "]";
        List<SponsorSegment> segments = SponsorBlockClient.parseHashPrefixResponse(sbJson, "dQw4w9WgXcQ");
        Assert.assertEquals(2, segments.size());
        Assert.assertEquals("u1", segments.get(0).uuid);
        Assert.assertEquals(10_000L, segments.get(0).startMs);
        Assert.assertEquals(25_000L, segments.get(0).endMs);
        Assert.assertEquals("u2", segments.get(1).uuid);

        SponsorBlockClient.DislikeVotes votes = SponsorBlockClient.parseDislikeVotesJson(
                "{\"likes\": 15420, \"dislikes\": 320, \"rating\": 4.91}");
        Assert.assertNotNull(votes);
        Assert.assertEquals(15420L, votes.likes);
        Assert.assertEquals(320L, votes.dislikes);
        Assert.assertEquals("15.4K", SponsorBlockClient.formatCompactCount(votes.likes));
        Assert.assertEquals("2.5M", SponsorBlockClient.formatCompactCount(2_500_000L));
    }

    @Test
    public void testSponsorSkipController_skipsOncePerUuid() {
        SponsorSkipController ctrl = new SponsorSkipController();
        ctrl.setSegments(Collections.singletonList(new SponsorSegment(10_000L, 25_000L, "sponsor", "uuid-abc")));

        Assert.assertNull(ctrl.checkAndConsumeSkip(5_000L));
        SponsorSegment matched = ctrl.checkAndConsumeSkip(12_000L);
        Assert.assertNotNull(matched);
        Assert.assertEquals(25_000L, matched.endMs);

        // User rewinds back into segment -> must not skip again
        Assert.assertNull(ctrl.checkAndConsumeSkip(14_000L));

        ctrl.setEnabled(false);
        ctrl.setSegments(Collections.singletonList(new SponsorSegment(30_000L, 40_000L, "intro", "uuid-def")));
        Assert.assertNull(ctrl.checkAndConsumeSkip(32_000L));
    }

    @Test
    public void testChapterController_parsesAndNavigates() {
        String desc = "Giới thiệu bài hát\n"
                + "0:00 Mở đầu\n"
                + "01:30 Điệp khúc\n"
                + "1:02:05 Kết thúc";
        List<VideoChapter> chapters = ChapterController.parseChaptersFromDescription(desc);
        Assert.assertEquals(3, chapters.size());
        Assert.assertEquals("Mở đầu", chapters.get(0).title);
        Assert.assertEquals(0L, chapters.get(0).startMs);
        Assert.assertEquals(90_000L, chapters.get(1).startMs);
        Assert.assertEquals(3_725_000L, chapters.get(2).startMs);

        ChapterController ctrl = new ChapterController();
        ctrl.setChapters(chapters);
        Assert.assertTrue(ctrl.hasChapters());
        Assert.assertEquals(1, ctrl.findActiveChapterIndex(100_000L));
        Assert.assertEquals("Điệp khúc", ctrl.getActiveChapter(100_000L).title);
        Assert.assertEquals(3_725_000L, ctrl.getNextChapterStartMs(100_000L));
        Assert.assertEquals(90_000L, ctrl.getPreviousChapterStartMs(100_000L)); // >3s into chapter -> restart current
        Assert.assertEquals(0L, ctrl.getPreviousChapterStartMs(91_000L));      // <=3s into chapter -> prev chapter
    }

    @Test
    public void testInnerTubeContentParser_nextBrowseAndAutocomplete() {
        String nextJson = "{"
                + "\"contents\": {\"twoColumnWatchNextResults\": {"
                + "  \"results\": {\"results\": {\"contents\": ["
                + "    {\"videoPrimaryInfoRenderer\": {\"videoActions\": {\"menuRenderer\": {\"topLevelButtons\": [{\"segmentedLikeDislikeButtonViewModel\": {\"likeButtonViewModel\": {\"likeButtonViewModel\": {\"toggleButtonViewModel\": {\"toggleButtonViewModel\": {\"defaultButtonViewModel\": {\"buttonViewModel\": {\"title\": \"12N\"}}}}}}}}]}}}},"
                + "    {\"videoSecondaryInfoRenderer\": {"
                + "      \"owner\": {\"videoOwnerRenderer\": {"
                + "        \"title\": {\"runs\": [{\"text\": \"VTV24\", \"navigationEndpoint\": {\"browseEndpoint\": {\"browseId\": \"UC_VTV24\"}}}]},"
                + "        \"subscriberCountText\": {\"simpleText\": \"7,5 Tr người đăng ký\"}"
                + "      }},"
                + "      \"attributedDescription\": {\"content\": \"0:00 Tin chính\\n02:00 Thời tiết\"}"
                + "    }}"
                + "  ]}},"
                + "  \"secondaryResults\": {\"secondaryResults\": {\"results\": ["
                + "    {\"compactVideoRenderer\": {\"videoId\": \"vidNext001\", \"title\": {\"simpleText\": \"Video Liên Quan 1\"}, \"lengthText\": {\"simpleText\": \"04:20\"}, \"shortBylineText\": {\"runs\": [{\"text\": \"Kênh A\", \"navigationEndpoint\": {\"browseEndpoint\": {\"browseId\": \"UC_A\"}}}]}}}"
                + "  ]}}"
                + "}}"
                + "}";
        NextVideoResult next = InnerTubeContentParser.parseNextResponse(nextJson);
        Assert.assertEquals("UC_VTV24", next.channelId);
        Assert.assertEquals("VTV24", next.channelTitle);
        Assert.assertEquals("7,5 Tr người đăng ký", next.subscriberCountText);
        Assert.assertEquals("12N", next.likeCountText);
        Assert.assertEquals(2, next.chapters.size());
        Assert.assertEquals(1, next.relatedVideos.size());
        Assert.assertEquals("vidNext001", next.relatedVideos.get(0).getVideoId());
        Assert.assertEquals("UC_A", next.relatedVideos.get(0).getChannelId());

        String browseJson = "{"
                + "\"header\": {\"c4TabbedHeaderRenderer\": {\"channelId\": \"UC_DEMO\", \"title\": \"Demo Channel\", \"subscriberCountText\": {\"simpleText\": \"1M subs\"}}},"
                + "\"contents\": {\"twoColumnBrowseResultsRenderer\": {\"tabs\": ["
                + "  {\"tabRenderer\": {\"title\": \"Videos\", \"endpoint\": {\"browseEndpoint\": {\"params\": \"PARAM_V\"}}, \"content\": {\"richGridRenderer\": {\"contents\": ["
                + "    {\"richItemRenderer\": {\"content\": {\"videoRenderer\": {\"videoId\": \"chVid1\", \"title\": {\"runs\": [{\"text\": \"Upload 1\"}]}, \"lengthText\": {\"simpleText\": \"10:00\"}}}}},"
                + "    {\"continuationItemRenderer\": {\"continuationEndpoint\": {\"continuationCommand\": {\"token\": \"CONT_123\"}}}}"
                + "  ]}}}},"
                + "  {\"tabRenderer\": {\"title\": \"Shorts\", \"endpoint\": {\"browseEndpoint\": {\"params\": \"PARAM_S\"}}}},"
                + "  {\"tabRenderer\": {\"title\": \"Live\", \"endpoint\": {\"browseEndpoint\": {\"params\": \"PARAM_L\"}}}}"
                + "]}}"
                + "}";
        ChannelPageResult ch = InnerTubeContentParser.parseChannelBrowseResponse(browseJson, "");
        Assert.assertEquals("UC_DEMO", ch.channelId);
        Assert.assertEquals("Demo Channel", ch.title);
        Assert.assertEquals("PARAM_V", ch.videosTabParams);
        Assert.assertEquals("PARAM_S", ch.shortsTabParams);
        Assert.assertEquals("PARAM_L", ch.liveTabParams);
        Assert.assertEquals("CONT_123", ch.continuationToken);
        Assert.assertEquals(1, ch.videos.size());
        Assert.assertEquals("chVid1", ch.videos.get(0).getVideoId());

        List<String> sugg = InnerTubeContentParser.parseAutocompleteResponse(
                "window.google.ac.h([\"nhac\",[[\"nhac remix\",0],[\"nhac tre\",0],[\"nhac remix\",0]]])");
        Assert.assertEquals(Arrays.asList("nhac remix", "nhac tre"), sugg);
    }

    @Test
    public void testStreamRecoveryManager_clientDetectionAnd403Queue() {
        Assert.assertEquals("IOSP", StreamRecoveryManager.detectClientTagFromUrl("https://rr1.googlevideo.com/videoplayback?c=IOS_PRODUCER"));
        Assert.assertEquals("VIS", StreamRecoveryManager.detectClientTagFromUrl("https://rr1.googlevideo.com/videoplayback?c=VISIONOS"));
        Assert.assertEquals("PROXY", StreamRecoveryManager.detectClientTagFromUrl("https://pipedproxy.example/videoplayback"));

        List<String> queue = StreamRecoveryManager.buildRemaining403RecoveryClients(
                "IOS_PRODUCER", Collections.singletonList("VISIONOS"));
        Assert.assertEquals(Arrays.asList("ANDROID_VR", "IOS", "PIPED"), queue);

        Assert.assertTrue(StreamRecoveryManager.isPlaybackCodecError(null, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, false));
        Assert.assertFalse(StreamRecoveryManager.isPlaybackCodecError(null, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, true));

        StreamOption h264Opt = new StreamOption(
                "1080p", "https://example.com/v", "https://example.com/a",
                false, 137, "1080p H.264", "video/mp4", 2_500_000, 1920, 1080,
                null, null, "audio/mp4", 128_000, null, null, 140,
                120.0, "H.264", false, null);
        Assert.assertTrue(StreamRecoveryManager.hasMatchingResolutionOption(Collections.singletonList(h264Opt), "1080p", true));
        Assert.assertFalse(StreamRecoveryManager.hasMatchingResolutionOption(Collections.singletonList(h264Opt), "720p", true));
    }
}
