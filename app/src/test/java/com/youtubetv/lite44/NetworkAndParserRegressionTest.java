package com.youtubetv.lite44;

import android.net.Uri;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.upstream.DataSpec;
import com.google.android.exoplayer2.upstream.HttpDataSource;
import com.google.android.exoplayer2.upstream.TransferListener;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.youtubetv.lite44.db.HistoryDbHelper;
import com.youtubetv.lite44.model.StreamOption;
import com.youtubetv.lite44.network.OkHttpMediaDataSource;
import com.youtubetv.lite44.network.OkHttpTestBridge;
import com.youtubetv.lite44.network.TvPlayerJsDecryptor;
import com.youtubetv.lite44.network.YouTubeApi;
import com.youtubetv.lite44.network.YouTubeChunkedDataSource;
import com.youtubetv.lite44.ui.MainActivity;
import com.youtubetv.lite44.ui.PlayerActivity;

import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.OkHttpClient;

public class NetworkAndParserRegressionTest {

    @After
    public void tearDownStaticState() {
        YouTubeApi.getInstance().clearCachedHlsUrl("test_video_123");
        YouTubeApi.getInstance().resetPrimaryClientProfile();
    }

    @Test
    public void testOkHttpMediaDataSource_Http403And500PreserveStatusAndSendMatchingUa() throws Exception {
        final AtomicReference<String> observedUa = new AtomicReference<>("");
        final AtomicReference<Integer> statusToServe = new AtomicReference<>(403);
        final AtomicReference<String> reasonToServe = new AtomicReference<>("Forbidden");

        try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
            Thread serverThread = new Thread(() -> {
                while (!server.isClosed()) {
                    try (Socket client = server.accept()) {
                        BufferedReader reader = new BufferedReader(
                                new InputStreamReader(client.getInputStream(), StandardCharsets.US_ASCII));
                        String line;
                        while ((line = reader.readLine()) != null && !line.isEmpty()) {
                            if (line.regionMatches(true, 0, "User-Agent:", 0, 11)) {
                                observedUa.set(line.substring(11).trim());
                            }
                        }
                        String body = statusToServe.get() == 403 ? "Forbidden" : "Error";
                        String httpResp = "HTTP/1.1 " + statusToServe.get() + " " + reasonToServe.get() + "\r\n"
                                + "Content-Length: " + body.length() + "\r\n"
                                + "Connection: close\r\n\r\n"
                                + body;
                        OutputStream out = client.getOutputStream();
                        out.write(httpResp.getBytes(StandardCharsets.US_ASCII));
                        out.flush();
                    } catch (IOException ignored) {
                    }
                }
            });
            serverThread.setDaemon(true);
            serverThread.start();

            OkHttpClient client = new OkHttpClient.Builder()
                    .connectTimeout(5, TimeUnit.SECONDS)
                    .readTimeout(5, TimeUnit.SECONDS)
                    .build();
            OkHttpMediaDataSource ds = new OkHttpMediaDataSource(client, "FallbackUA", null);
            int port = server.getLocalPort();

            // 1. 403 Forbidden with c=VISIONOS must throw InvalidResponseCodeException (not NPE / 2001)
            String visionUrl = "http://127.0.0.1:" + port + "/videoplayback?itag=135&c=VISIONOS&ip=127.0.0.1";
            try {
                OkHttpTestBridge.openWithUrl(ds, visionUrl, new DataSpec((Uri) null, 0, 1024));
                Assert.fail("Expected InvalidResponseCodeException for HTTP 403");
            } catch (HttpDataSource.InvalidResponseCodeException ex) {
                Assert.assertEquals(403, ex.responseCode);
                Assert.assertEquals("Forbidden", ex.responseMessage);
                Assert.assertEquals(YouTubeApi.VISIONOS_USER_AGENT, observedUa.get());
            }

            // 2. 500 Internal Server Error with c=ANDROID
            statusToServe.set(500);
            reasonToServe.set("Internal Server Error");
            String androidUrl = "http://127.0.0.1:" + port + "/videoplayback?itag=18&c=ANDROID";
            try {
                OkHttpTestBridge.openWithUrl(ds, androidUrl, new DataSpec((Uri) null, 0, 1024));
                Assert.fail("Expected InvalidResponseCodeException for HTTP 500");
            } catch (HttpDataSource.InvalidResponseCodeException ex) {
                Assert.assertEquals(500, ex.responseCode);
                Assert.assertEquals(YouTubeApi.ANDROID_USER_AGENT, observedUa.get());
            }

            // 3. read() when stream is not open must throw HttpDataSourceException (never NPE)
            try {
                ds.read(new byte[16], 0, 16);
                Assert.fail("Expected HttpDataSourceException when reading unopened/closed source");
            } catch (HttpDataSource.HttpDataSourceException ex) {
                Assert.assertEquals(HttpDataSource.HttpDataSourceException.TYPE_READ, ex.type);
            }
        }
    }

    @Test
    public void testYouTubeChunkedDataSource_BoundedReopen403FailsFastWithoutReadingClosedStream() throws Exception {
        FakeReopenHttpDataSource fakeBase = new FakeReopenHttpDataSource(true, 99);
        YouTubeChunkedDataSource chunked = new YouTubeChunkedDataSource(fakeBase, 1024, 1024);

        long opened = chunked.open(new DataSpec((Uri) null, 0, 100));
        Assert.assertEquals(100L, opened);

        byte[] buf = new byte[10];
        int firstRead = chunked.read(buf, 0, 10);
        Assert.assertEquals(10, firstRead);

        long startMs = System.currentTimeMillis();
        try {
            chunked.read(buf, 0, 10);
            Assert.fail("Expected InvalidResponseCodeException on 403 reopen");
        } catch (HttpDataSource.InvalidResponseCodeException ex) {
            long elapsedMs = System.currentTimeMillis() - startMs;
            Assert.assertEquals(403, ex.responseCode);
            Assert.assertEquals(2, fakeBase.openCount);
            Assert.assertEquals(0, fakeBase.readWhileClosedCount);
            Assert.assertTrue("403 should fail fast without backoff sleeps, took " + elapsedMs + "ms",
                    elapsedMs < 900L);
        }
    }

    @Test
    public void testYouTubeChunkedDataSource_BoundedReopenTransientResetRecoversWithoutClosedRead() throws Exception {
        // Fails first reopen (openCount == 2) with transient IOException, succeeds on openCount == 3
        FakeReopenHttpDataSource fakeBase = new FakeReopenHttpDataSource(false, 3);
        YouTubeChunkedDataSource chunked = new YouTubeChunkedDataSource(fakeBase, 1024, 1024);

        chunked.open(new DataSpec((Uri) null, 0, 50));
        byte[] buf = new byte[10];
        Assert.assertEquals(10, chunked.read(buf, 0, 10));

        // Second read triggers TCP reset -> reopen attempt 1 fails -> reopen attempt 2 succeeds & reads
        int recoveredRead = chunked.read(buf, 0, 10);
        Assert.assertEquals(10, recoveredRead);
        Assert.assertEquals(3, fakeBase.openCount);
        Assert.assertEquals(0, fakeBase.readWhileClosedCount);

        // Exhausted transient reopen failures must propagate exception and never call read() on closed source
        FakeReopenHttpDataSource alwaysFailReopen = new FakeReopenHttpDataSource(false, 99);
        YouTubeChunkedDataSource failingChunked = new YouTubeChunkedDataSource(alwaysFailReopen, 1024, 1024);
        failingChunked.open(new DataSpec((Uri) null, 0, 50));
        Assert.assertEquals(10, failingChunked.read(buf, 0, 10));
        try {
            failingChunked.read(buf, 0, 10);
            Assert.fail("Expected IOException when all reopen attempts fail");
        } catch (IOException expected) {
            Assert.assertEquals(0, alwaysFailReopen.readWhileClosedCount);
            Assert.assertTrue(alwaysFailReopen.openCount >= 5);
        }
    }

    @Test
    public void testParsePlayerResponses_VisionOsVodWithHlsNotLiveAndMergesAndroidProgressive() {
        JsonObject visionJson = buildVisionOsVodFixture();
        JsonObject androidJson = buildAndroidCompanionFixture();

        YouTubeApi.StreamListResult result = YouTubeApi.parsePlayerResponses(visionJson, androidJson);
        Assert.assertNotNull(result);
        Assert.assertFalse("VISIONOS VOD with hlsManifestUrl must NOT be marked live", result.isLive);
        Assert.assertEquals("Long Remix", result.title);
        Assert.assertEquals("Orinn Mix", result.channel);

        StreamOption opt1080 = findByLabel(result.options, "1080p");
        StreamOption opt720 = findByLabel(result.options, "720p");
        StreamOption opt480 = findByLabel(result.options, "480p");
        StreamOption opt360 = findByLabel(result.options, "360p");
        StreamOption optLive = findByLabel(result.options, "LIVE");

        Assert.assertNull(optLive);
        Assert.assertNotNull(opt1080);
        Assert.assertNotNull(opt720);
        Assert.assertNotNull(opt480);
        Assert.assertNotNull(opt360);

        // Must prefer 30fps (136) over 60fps (298) at 720p
        Assert.assertEquals(136, opt720.getItag());
        Assert.assertTrue(opt720.getVideoUrl().contains("c=VISIONOS"));

        // Must keep VISIONOS adaptive 480p (not ANDROID 480p) and pick audioIsDefault=true 140
        Assert.assertTrue(opt480.getVideoUrl().contains("c=VISIONOS"));
        Assert.assertEquals("https://rr1.googlevideo.com/videoplayback?itag=140&c=VISIONOS&default=1",
                opt480.getAudioUrl());

        // Must prefer progressive itag 18 from companion ANDROID at 360p
        Assert.assertTrue(opt360.isProgressive());
        Assert.assertEquals(18, opt360.getItag());
        Assert.assertTrue(opt360.getVideoUrl().contains("c=ANDROID"));

        // Default index should point to 720p
        Assert.assertEquals("720p", result.options.get(result.defaultIndex).getQualityLabel());
    }

    @Test
    public void testParsePlayerResponses_LiveAndMadeForKidsFallback() {
        // 1. Active live stream keeps isLive = true and picks LIVE option
        JsonObject liveJson = new JsonObject();
        JsonObject psLive = new JsonObject();
        psLive.addProperty("status", "OK");
        liveJson.add("playabilityStatus", psLive);
        JsonObject vdLive = new JsonObject();
        vdLive.addProperty("title", "Lofi Live");
        vdLive.addProperty("author", "Lofi Girl");
        vdLive.addProperty("isLive", true);
        liveJson.add("videoDetails", vdLive);
        JsonObject sdLive = new JsonObject();
        sdLive.addProperty("hlsManifestUrl", "https://manifest.googlevideo.com/live.m3u8");
        liveJson.add("streamingData", sdLive);

        YouTubeApi.StreamListResult liveRes = YouTubeApi.parsePlayerResponses(liveJson, null);
        Assert.assertNotNull(liveRes);
        Assert.assertTrue(liveRes.isLive);
        Assert.assertTrue(liveRes.options.get(liveRes.defaultIndex).isLive());

        // 2. Made-for-Kids: VISIONOS UNPLAYABLE falls back seamlessly to ANDROID
        JsonObject visionUnplayable = new JsonObject();
        JsonObject psKids = new JsonObject();
        psKids.addProperty("status", "UNPLAYABLE");
        psKids.addProperty("reason", "Playback on other applications has been disabled");
        visionUnplayable.add("playabilityStatus", psKids);

        JsonObject androidKids = buildAndroidCompanionFixture();
        YouTubeApi.StreamListResult kidsRes = YouTubeApi.parsePlayerResponses(visionUnplayable, androidKids);
        Assert.assertNotNull(kidsRes);
        Assert.assertNotNull(findByLabel(kidsRes.options, "480p"));
        Assert.assertNotNull(findByLabel(kidsRes.options, "360p"));
    }

    @Test
    public void testResolvePlaybackUserAgent() {
        Assert.assertEquals(YouTubeApi.VISIONOS_USER_AGENT,
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://rr1.googlevideo.com/videoplayback?itag=135&c=VISIONOS&ip=1.2.3.4",
                        "CustomUA"));
        Assert.assertEquals(YouTubeApi.ANDROID_USER_AGENT,
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://rr1.googlevideo.com/videoplayback?c=ANDROID&itag=18",
                        "CustomUA"));
        Assert.assertEquals(YouTubeApi.VISIONOS_USER_AGENT,
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://manifest.googlevideo.com/api/manifest/hls_variant/expire/123/file/index.m3u8",
                        "CustomUA"));
        Assert.assertEquals(YouTubeApi.VISIONOS_USER_AGENT,
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://rr1---sn-abc.googlevideo.com/videoplayback/expire/123/itag/137/file/seg.ts",
                        "CustomUA"));
        Assert.assertEquals(YouTubeApi.IOS_PRODUCER_USER_AGENT,
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://rr1.googlevideo.com/videoplayback?c=IOS_PRODUCER&itag=136",
                        "CustomUA"));
        Assert.assertEquals(YouTubeApi.IOS_PRODUCER_USER_AGENT,
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://manifest.googlevideo.com/api/manifest/hls_variant/expire/123/file/index.m3u8",
                        YouTubeApi.IOS_PRODUCER_USER_AGENT));
        Assert.assertEquals(YouTubeApi.IOS_USER_AGENT,
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://rr1.googlevideo.com/videoplayback?c=IOS&itag=136",
                        "CustomUA"));
        Assert.assertEquals(YouTubeApi.ANDROID_VR_USER_AGENT,
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://example.com/videoplayback?c=ANDROID_VR&itag=18",
                        "CustomUA"));
        Assert.assertEquals(YouTubeApi.TVHTML5_USER_AGENT,
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://example.com/videoplayback?c=TVHTML5&itag=136",
                        "CustomUA"));
        Assert.assertEquals("CustomUA",
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://example.com/videoplayback?c=UNKNOWN&itag=18",
                        "CustomUA"));
    }

    @Test
    public void testShouldReplaceStreamCandidate_ProtectsHlsFromRawProgressive720p() {
        String hlsUrl = "https://manifest.googlevideo.com/api/manifest/hls_variant/test/file/index.m3u8";
        StreamOption hlsAdaptive720 = new StreamOption(
                "720p", "https://rr1.googlevideo.com/videoplayback?itag=136",
                "https://rr1.googlevideo.com/videoplayback?itag=140", false, 136, "720p HD",
                "video/mp4", 1500000, 1280, 720, null, null, null, 128000, null, null, 140,
                300.0, "H.264", false, hlsUrl);

        // Raw progressive 720p (itag 22) must NOT replace HLS-backed stream
        boolean shouldReplace720 = YouTubeApi.shouldReplaceStreamCandidate(
                hlsAdaptive720, 30, 22, "720p", 30, 2000000, true);
        Assert.assertFalse("Raw progressive 720p must not overwrite HLS-backed stream", shouldReplace720);

        // But raw progressive 360p (itag 18) CAN replace adaptive 360p as it is safe & lightweight
        StreamOption hlsAdaptive360 = new StreamOption(
                "360p", "https://rr1.googlevideo.com/videoplayback?itag=134",
                "https://rr1.googlevideo.com/videoplayback?itag=140", false, 134, "360p SD",
                "video/mp4", 400000, 640, 360, null, null, null, 128000, null, null, 140,
                300.0, "H.264", false, hlsUrl);
        boolean shouldReplace360 = YouTubeApi.shouldReplaceStreamCandidate(
                hlsAdaptive360, 30, 18, "360p", 30, 500000, true);
        Assert.assertTrue("Progressive 360p itag 18 should replace adaptive 360p", shouldReplace360);
    }

    @Test
    public void testPlayerErrorClassificationAndDiagnosticFormatting() {
        HttpDataSource.InvalidResponseCodeException http403 = new HttpDataSource.InvalidResponseCodeException(
                403, "Forbidden", null, Collections.<String, List<String>>emptyMap(),
                new DataSpec((Uri) null, 0, 100), new byte[0]);
        PlaybackException err2004 = new PlaybackException(
                "Response code: 403", http403, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS);

        Assert.assertTrue(PlayerActivity.hasHttpResponseStatusError(err2004));
        Assert.assertEquals(403, PlayerActivity.findHttpResponseStatusCode(err2004));
        Assert.assertFalse("Stale codec flag must NOT misclassify HTTP 2004 as codec error",
                PlayerActivity.isPlaybackCodecError(err2004, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, true));
        Assert.assertEquals("720p60:HTTP403/2004",
                PlayerActivity.formatDiagnosticReason(
                        "720p60", PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                        false, "OMX.qcom.video.decoder.avc", err2004));
        Assert.assertEquals("720p60:HTTP403/2004[VR]",
                PlayerActivity.formatDiagnosticReason(
                        "720p60", PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                        false, "OMX.qcom.video.decoder.avc", err2004,
                        "https://rr1.googlevideo.com/videoplayback?c=ANDROID_VR&itag=136"));
        Assert.assertEquals("1080p:HTTP403/2004[TV]",
                PlayerActivity.formatDiagnosticReason(
                        "1080p", PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                        false, "OMX.qcom.video.decoder.avc", err2004,
                        "https://rr1.googlevideo.com/videoplayback?c=TVHTML5&itag=137"));
        Assert.assertEquals("720p60:HTTP403/2004[PROXY]",
                PlayerActivity.formatDiagnosticReason(
                        "720p60", PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                        false, "OMX.qcom.video.decoder.avc", err2004,
                        "https://pipedproxy.example.com/videoplayback?itag=136"));

        PlaybackException err2000 = new PlaybackException(
                "Source error", new IOException("unexpected EOF"), PlaybackException.ERROR_CODE_IO_UNSPECIFIED);
        Assert.assertFalse(PlayerActivity.isPlaybackCodecError(err2000, PlaybackException.ERROR_CODE_IO_UNSPECIFIED, true));
        Assert.assertEquals("480p:io/2000",
                PlayerActivity.formatDiagnosticReason(
                        "480p", PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                        false, "OMX.qcom.video.decoder.avc", err2000));

        PlaybackException err2002 = new PlaybackException(
                "Timeout", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT);
        Assert.assertEquals("480p:timeout/2002",
                PlayerActivity.formatDiagnosticReason(
                        "480p", PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                        false, "OMX.qcom.video.decoder.avc", err2002));

        PlaybackException err2001 = new PlaybackException(
                "Connect failed", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED);
        Assert.assertEquals("480p:net/2001",
                PlayerActivity.formatDiagnosticReason(
                        "480p", PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                        false, null, err2001));

        PlaybackException err4003 = new PlaybackException(
                "MediaCodecVideoRenderer error",
                new IllegalStateException("OMX.rk.video_decoder.avc failed"),
                PlaybackException.ERROR_CODE_DECODING_FAILED);
        Assert.assertTrue(PlayerActivity.isPlaybackCodecError(err4003, PlaybackException.ERROR_CODE_DECODING_FAILED, false));
        Assert.assertEquals("720p:OMX.rk.video_decoder.avc/4003",
                PlayerActivity.formatDiagnosticReason(
                        "720p", PlaybackException.ERROR_CODE_DECODING_FAILED,
                        true, "OMX.rk.video_decoder.avc", err4003));
    }

    @Test
    public void testHlsCacheAndPrewarmedVisitorData() {
        // 1. Prewarmed visitorData constant is populated and valid base64
        Assert.assertNotNull(YouTubeApi.DEFAULT_VISIONOS_VISITOR_DATA);
        Assert.assertTrue(YouTubeApi.DEFAULT_VISIONOS_VISITOR_DATA.length() > 50);

        // 2. HLS cache preserves manifest across video refreshes
        JsonObject firstCall = buildVisionOsVodFixture();
        YouTubeApi.StreamListResult res1 = YouTubeApi.parsePlayerResponses(firstCall, null);
        Assert.assertNotNull(res1);
        StreamOption opt1 = findByLabel(res1.options, "720p");
        Assert.assertNotNull(opt1);
        Assert.assertNotNull(opt1.getHlsUrl());
        Assert.assertTrue(opt1.getHlsUrl().contains("manifest"));

        // Second call simulating refresh where streamingData had no hlsManifestUrl
        JsonObject refreshCall = buildVisionOsVodFixture();
        refreshCall.getAsJsonObject("streamingData").remove("hlsManifestUrl");
        YouTubeApi.StreamListResult res2 = YouTubeApi.parsePlayerResponses(refreshCall, null);
        Assert.assertNotNull(res2);
        StreamOption opt2 = findByLabel(res2.options, "720p");
        Assert.assertNotNull(opt2);
        Assert.assertEquals("Cached HLS manifest must be retained on refresh to prevent 403 cutoff",
                opt1.getHlsUrl(), opt2.getHlsUrl());
    }

    private static StreamOption findByLabel(List<StreamOption> options, String label) {
        for (StreamOption opt : options) {
            if (label.equals(opt.getQualityLabel())) {
                return opt;
            }
        }
        return null;
    }

    private static JsonObject buildVisionOsVodFixture() {
        JsonObject root = new JsonObject();
        JsonObject ps = new JsonObject();
        ps.addProperty("status", "OK");
        root.add("playabilityStatus", ps);

        JsonObject vd = new JsonObject();
        vd.addProperty("videoId", "test_video_123");
        vd.addProperty("title", "Long Remix");
        vd.addProperty("author", "Orinn Mix");
        vd.addProperty("lengthSeconds", "3930");
        vd.addProperty("isLive", false);
        root.add("videoDetails", vd);

        JsonObject sd = new JsonObject();
        sd.addProperty("hlsManifestUrl", "https://manifest.googlevideo.com/vod_manifest.m3u8");

        JsonArray adaptive = new JsonArray();
        // Dubbed non-default 140 comes first
        JsonObject dubbed140 = new JsonObject();
        dubbed140.addProperty("itag", 140);
        dubbed140.addProperty("mimeType", "audio/mp4; codecs=\"mp4a.40.2\"");
        dubbed140.addProperty("url", "https://rr1.googlevideo.com/videoplayback?itag=140&c=VISIONOS&dub=1");
        JsonObject nonDefTrack = new JsonObject();
        nonDefTrack.addProperty("audioIsDefault", false);
        dubbed140.add("audioTrack", nonDefTrack);
        adaptive.add(dubbed140);

        // Default 140 comes second
        JsonObject default140 = new JsonObject();
        default140.addProperty("itag", 140);
        default140.addProperty("mimeType", "audio/mp4; codecs=\"mp4a.40.2\"");
        default140.addProperty("url", "https://rr1.googlevideo.com/videoplayback?itag=140&c=VISIONOS&default=1");
        JsonObject defTrack = new JsonObject();
        defTrack.addProperty("audioIsDefault", true);
        default140.add("audioTrack", defTrack);
        adaptive.add(default140);

        adaptive.add(videoFormat(137, "1080p", 1920, 1080, 30, 3500000, "VISIONOS"));
        adaptive.add(videoFormat(298, "720p60", 1280, 720, 60, 3000000, "VISIONOS"));
        adaptive.add(videoFormat(136, "720p", 1280, 720, 30, 1500000, "VISIONOS"));
        adaptive.add(videoFormat(135, "480p", 854, 480, 30, 800000, "VISIONOS"));
        adaptive.add(videoFormat(134, "360p", 640, 360, 30, 400000, "VISIONOS"));

        sd.add("adaptiveFormats", adaptive);
        root.add("streamingData", sd);
        return root;
    }

    private static JsonObject buildAndroidCompanionFixture() {
        JsonObject root = new JsonObject();
        JsonObject ps = new JsonObject();
        ps.addProperty("status", "OK");
        root.add("playabilityStatus", ps);

        JsonObject sd = new JsonObject();
        JsonArray adaptive = new JsonArray();
        JsonObject aud140 = new JsonObject();
        aud140.addProperty("itag", 140);
        aud140.addProperty("mimeType", "audio/mp4; codecs=\"mp4a.40.2\"");
        aud140.addProperty("url", "https://rr1.googlevideo.com/videoplayback?itag=140&c=ANDROID");
        adaptive.add(aud140);
        adaptive.add(videoFormat(135, "480p", 854, 480, 30, 950000, "ANDROID"));
        sd.add("adaptiveFormats", adaptive);

        JsonArray formats = new JsonArray();
        JsonObject prog18 = new JsonObject();
        prog18.addProperty("itag", 18);
        prog18.addProperty("qualityLabel", "360p");
        prog18.addProperty("mimeType", "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"");
        prog18.addProperty("url", "https://rr1.googlevideo.com/videoplayback?itag=18&c=ANDROID");
        formats.add(prog18);
        sd.add("formats", formats);

        root.add("streamingData", sd);
        return root;
    }

    private static JsonObject videoFormat(
            int itag, String qLabel, int w, int h, int fps, int bitrate, String clientTag) {
        JsonObject vf = new JsonObject();
        vf.addProperty("itag", itag);
        vf.addProperty("qualityLabel", qLabel);
        vf.addProperty("mimeType", "video/mp4; codecs=\"avc1.4d401f\"");
        vf.addProperty("width", w);
        vf.addProperty("height", h);
        vf.addProperty("fps", fps);
        vf.addProperty("bitrate", bitrate);
        vf.addProperty("url", "https://rr1.googlevideo.com/videoplayback?itag=" + itag + "&c=" + clientTag);
        return vf;
    }

    private static final class FakeReopenHttpDataSource implements HttpDataSource {
        private final boolean throw403OnReopen;
        private final int succeedAtOpenCount;
        int openCount = 0;
        int readCallsAfterOpen = 0;
        int readWhileClosedCount = 0;
        private boolean openState = false;

        FakeReopenHttpDataSource(boolean throw403OnReopen, int succeedAtOpenCount) {
            this.throw403OnReopen = throw403OnReopen;
            this.succeedAtOpenCount = succeedAtOpenCount;
        }

        @Override
        public void addTransferListener(TransferListener transferListener) {
        }

        @Override
        public long open(DataSpec dataSpec) throws HttpDataSourceException {
            openCount++;
            if (openCount >= 2 && throw403OnReopen) {
                openState = false;
                throw new InvalidResponseCodeException(
                        403, "Forbidden", null, Collections.<String, List<String>>emptyMap(),
                        dataSpec, new byte[0]);
            }
            if (openCount >= 2 && openCount < succeedAtOpenCount) {
                openState = false;
                throw new HttpDataSourceException(
                        new IOException("Transient reset"), dataSpec,
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                        HttpDataSourceException.TYPE_OPEN);
            }
            openState = true;
            readCallsAfterOpen = 0;
            return dataSpec.length != C.LENGTH_UNSET ? dataSpec.length : 100L;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws HttpDataSourceException {
            if (!openState) {
                readWhileClosedCount++;
                throw new AssertionError("read() invoked while baseDataSource was closed");
            }
            readCallsAfterOpen++;
            if (openCount == 1 && readCallsAfterOpen == 2) {
                openState = false;
                throw new HttpDataSourceException(
                        new IOException("Simulated stream drop"),
                        new DataSpec((Uri) null, 0, 100),
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                        HttpDataSourceException.TYPE_READ);
            }
            int n = Math.min(length, 10);
            for (int i = 0; i < n; i++) {
                buffer[offset + i] = (byte) ('A' + i);
            }
            return n;
        }

        @Override
        public Uri getUri() {
            return null;
        }

        @Override
        public Map<String, List<String>> getResponseHeaders() {
            return Collections.emptyMap();
        }

        @Override
        public void close() {
            openState = false;
        }

        @Override
        public void setRequestProperty(String name, String value) {
        }

        @Override
        public void clearRequestProperty(String name) {
        }

        @Override
        public void clearAllRequestProperties() {
        }

        @Override
        public int getResponseCode() {
            return openState ? 206 : -1;
        }
    }

    @Test
    public void testIsPlaybackCodecError_IoAndBadHttpErrorsAreNeverCodecErrors() {
        PlaybackException ioErr = new PlaybackException("IO error", new IOException("connection reset"), PlaybackException.ERROR_CODE_IO_UNSPECIFIED);
        Assert.assertFalse(PlayerActivity.isPlaybackCodecError(ioErr, PlaybackException.ERROR_CODE_IO_UNSPECIFIED, true));

        PlaybackException http403 = new PlaybackException("HTTP 403", new IOException("Forbidden"), PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS);
        Assert.assertFalse(PlayerActivity.isPlaybackCodecError(http403, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, true));

        PlaybackException decoderInitErr = new PlaybackException("Decoder init failed", new Exception(), PlaybackException.ERROR_CODE_DECODER_INIT_FAILED);
        Assert.assertTrue(PlayerActivity.isPlaybackCodecError(decoderInitErr, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, false));
    }

    @Test
    public void testStreamOption_StoresHlsManifestUrl() {
        String hlsUrl = "https://manifest.googlevideo.com/api/manifest/hls_variant/test/file/index.m3u8";
        StreamOption opt = new StreamOption(
                "720p", "https://video", "https://audio", false, 136, "720p HD",
                "video/mp4", 1500000, 1280, 720, "0-100", "101-200",
                "audio/mp4", 128000, "0-50", "51-100", 140, 120.0, "H.264", false, hlsUrl);

        Assert.assertEquals(hlsUrl, opt.getHlsUrl());
        Assert.assertEquals(720, opt.getHeight());
        Assert.assertEquals(1280, opt.getWidth());
        Assert.assertFalse(opt.isLive());
    }

    @Test
    public void testYouTubeApi_ClientProfilePriorityAndWebUserAgent() {
        YouTubeApi api = YouTubeApi.getInstance();
        api.resetPrimaryClientProfile();
        Assert.assertEquals("IOS_PRODUCER", api.getActiveClientProfileName());
        Assert.assertEquals("VISIONOS", api.rotateClientProfileOn403());
        Assert.assertEquals("ANDROID_VR", api.rotateClientProfileOn403());
        Assert.assertEquals("IOS", api.rotateClientProfileOn403());
        Assert.assertEquals("IOS_PRODUCER", api.rotateClientProfileOn403());

        // A recovery attempt must be one explicit client, not a hidden fallback chain.
        Assert.assertEquals("VISIONOS", YouTubeApi.getRecoveryClientForStage("IOSP", 0));
        Assert.assertEquals("ANDROID_VR", YouTubeApi.getRecoveryClientForStage("IOSP", 1));
        Assert.assertEquals("IOS", YouTubeApi.getRecoveryClientForStage("IOSP", 2));
        Assert.assertEquals("ANDROID_VR", YouTubeApi.getRecoveryClientForStage("VIS", 0));
        Assert.assertEquals("IOS", YouTubeApi.getRecoveryClientForStage("VIS", 1));
        Assert.assertEquals("IOS_PRODUCER", YouTubeApi.getRecoveryClientForStage("IOS", 0));
        Assert.assertEquals("VISIONOS", YouTubeApi.getRecoveryClientForStage("IOS", 1));
        Assert.assertEquals("IOS_PRODUCER", YouTubeApi.getRecoveryClientForStage("UNK", 0));
        Assert.assertEquals("VISIONOS", YouTubeApi.getRecoveryClientForStage("UNK", 1));
        Assert.assertNull(YouTubeApi.getRecoveryClientForStage("IOS", 3));

        Assert.assertEquals(YouTubeApi.VISIONOS_USER_AGENT,
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://rr1.googlevideo.com/videoplayback?c=WEB&itag=136",
                        "CustomUA"));
        Assert.assertEquals(YouTubeApi.IOS_PRODUCER_USER_AGENT,
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://rr1.googlevideo.com/videoplayback?c=IOS_PRODUCER&itag=136",
                        "CustomUA"));
        Assert.assertEquals(YouTubeApi.ANDROID_VR_USER_AGENT,
                YouTubeApi.resolvePlaybackUserAgent(
                        "https://rr1.googlevideo.com/videoplayback?c=ANDROID_VR&itag=136",
                        "CustomUA"));
        Assert.assertEquals(YouTubeApi.IOS_PRODUCER_USER_AGENT,
                YouTubeApi.resolveUserAgentForClient("IOSP"));
        Assert.assertEquals(YouTubeApi.VISIONOS_USER_AGENT,
                YouTubeApi.resolveUserAgentForClient("VISIONOS"));
    }

    @Test
    public void testTvPlayerJsDecryptor_ClassicAndModernXorVmDecryption() {
        TvPlayerJsDecryptor decryptor = TvPlayerJsDecryptor.getInstance();

        // 1. Classic Closure base.js structure
        String classicJs = "var cfg={signatureTimestamp:20787};"
                + "var Hx={rv:function(a){a.reverse();},sp:function(a,b){a.splice(0,b);}};"
                + "function sigDec(a){a=a.split('');Hx.rv(a);Hx.sp(a,1);return a.join('');}"
                + "var fn=function(a){var c=a;c&&d.set('sig',encodeURIComponent(sigDec(decodeURIComponent(c))));};"
                + "nDec=function(a){return 'n_'+a.split('').reverse().join('');};"
                + "if(a.get(\"n\"))&&(b=nDec(b));";
        Assert.assertTrue(decryptor.loadFromPlayerJs(classicJs));
        Assert.assertEquals(20787, decryptor.getSignatureTimestamp());
        String classicResolved = decryptor.resolveStreamUrl(
                null,
                "s=abcd1&sp=sig&url=https%3A%2F%2Frr1.googlevideo.com%2Fvideoplayback%3Fn%3Dxyz%26itag%3D137");
        Assert.assertNotNull(classicResolved);
        Assert.assertTrue("Expected reversed+spliced sig=dcba in " + classicResolved,
                classicResolved.contains("sig=dcba"));
        Assert.assertTrue("Expected transformed n=n_zyx in " + classicResolved,
                classicResolved.contains("n=n_zyx"));

        // 2. Modern XOR VM tv-player-ias.js structure
        // h[0]=split, h[1]=join, h[2]="", h[3]=reverse, h[4]=n, h[5]=set, h[6]=undefined, h[7]=length
        StringBuilder paddedH = new StringBuilder();
        paddedH.append("split;join;;reverse;n;set;undefined;length");
        while (paddedH.length() < 220) {
            paddedH.append(";pad");
        }
        // e = 10 -> split: 10^10=0; join: 10^11=1; reverse: 10^9=3; guard: 10^12=6; set: 10^15=5; n: 10^14=4
        // fVal = 10 -> xN=10^4=14, xSet=10^5=15; target arg1=26 (26&7==2), arg2=16 -> x1=10^26=16, x2=10^16=26
        String modernVmJs = "(function(){'use strict';var h=\"" + paddedH + "\".split(\";\"),"
                + "ba=function(a,b,c){var e=b^a;if((a&1)==0){var f=c[h[e^10]](h[2]);Ra.rv(f);return f[h[e^11]](h[2]);}},"
                + "aa=function(a,b,c){var e=b^a;if((a&7)==0){var g=aa(f^16,f^26,c);d[h[f^15]](h[f^14],g);}"
                + "if((a&7)==2){f=c[h[e^10]](h[2]);if(typeof qaa===h[e^12]){return c;}return 'vm_'+f[h[e^9]]()[h[e^11]](h[2]);}},"
                + "Ta=typeof Object.create==\"function\"?Object.create:function(){};"
                + "var signatureTimestamp=20799;"
                + "var qaa=-12345;"
                + "var Ra={rv:function(a){a[h[3]]()},sp:function(a,b){a[h[0]](b)},sw:function(a,b){var c=a[0];a[0]=a[b%a[h[7]]];a[b%a[h[7]]]=c;}};"
                + "function OQ(a,b,c){b=b===void 0?\"\":b;c=c===void 0?\"\":c;a=new Object(a,!0);a.set(\"alr\",\"yes\");"
                + "c&&(c=ba(4,14,decodeURIComponent(c)),a[h[5]](b,encodeURIComponent(c)));return a}"
                + "})();";
        Assert.assertTrue(decryptor.loadFromPlayerJs(modernVmJs));
        Assert.assertEquals(20799, decryptor.getSignatureTimestamp());
        String vmResolved = decryptor.resolveStreamUrl(
                null,
                "s=hello%2Bworld&sp=sig&url=https%3A%2F%2Frr1.googlevideo.com%2Fvideoplayback%3Fn%3Dabcd%26itag%3D136");
        Assert.assertNotNull(vmResolved);
        Assert.assertTrue("Expected reversed sig=dlrow%2Bolleh or dlrow+olleh in " + vmResolved,
                vmResolved.contains("sig=dlrow%2Bolleh") || vmResolved.contains("sig=dlrow+olleh"));
        Assert.assertTrue("Expected VM transformed n=vm_dcba in " + vmResolved,
                vmResolved.contains("n=vm_dcba"));
    }

    @Test
    public void testOkHttpMediaDataSource_DashRangeQueryAndHeadersPerClient() throws Exception {
        final AtomicReference<String> lastRequestLine = new AtomicReference<>("");
        final AtomicReference<String> lastOrigin = new AtomicReference<>("");
        final AtomicReference<String> lastReferer = new AtomicReference<>("");
        final AtomicReference<String> lastRangeHdr = new AtomicReference<>("");
        final AtomicReference<String> lastUa = new AtomicReference<>("");

        try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
            Thread serverThread = new Thread(() -> {
                while (!server.isClosed()) {
                    try (Socket client = server.accept()) {
                        BufferedReader reader = new BufferedReader(
                                new InputStreamReader(client.getInputStream(), StandardCharsets.US_ASCII));
                        String reqLine = reader.readLine();
                        lastRequestLine.set(reqLine != null ? reqLine : "");
                        lastOrigin.set("");
                        lastReferer.set("");
                        lastRangeHdr.set("");
                        lastUa.set("");
                        String line;
                        while ((line = reader.readLine()) != null && !line.isEmpty()) {
                            if (line.regionMatches(true, 0, "Origin:", 0, 7)) {
                                lastOrigin.set(line.substring(7).trim());
                            } else if (line.regionMatches(true, 0, "Referer:", 0, 8)) {
                                lastReferer.set(line.substring(8).trim());
                            } else if (line.regionMatches(true, 0, "Range:", 0, 6)) {
                                lastRangeHdr.set(line.substring(6).trim());
                            } else if (line.regionMatches(true, 0, "User-Agent:", 0, 11)) {
                                lastUa.set(line.substring(11).trim());
                            }
                        }
                        OutputStream out = client.getOutputStream();
                        byte[] payload = "0123456789".getBytes(StandardCharsets.US_ASCII);
                        String resp = "HTTP/1.1 200 OK\r\n"
                                + "Content-Length: " + payload.length + "\r\n"
                                + "Connection: close\r\n\r\n";
                        out.write(resp.getBytes(StandardCharsets.US_ASCII));
                        out.write(payload);
                        out.flush();
                    } catch (IOException ignored) {
                    }
                }
            });
            serverThread.setDaemon(true);
            serverThread.start();

            OkHttpMediaDataSource ds = new OkHttpMediaDataSource(
                    YouTubeApi.getInstance().getOkHttpClient(),
                    YouTubeApi.VISIONOS_USER_AGENT,
                    null);
            int port = server.getLocalPort();

            // 1. VISIONOS DASH range request uses &range=...&rn=... query without Range or Origin headers
            String visionDashUrl = "http://127.0.0.1:" + port
                    + "/videoplayback?host=googlevideo.com&itag=137&c=VISIONOS";
            OkHttpTestBridge.openWithUrl(ds, visionDashUrl, new DataSpec((Uri) null, 1000, 500));
            ds.close();
            Assert.assertTrue(lastRequestLine.get().contains("range=1000-1499"));
            Assert.assertTrue(lastRequestLine.get().contains("&rn="));
            Assert.assertEquals("", lastRangeHdr.get());
            Assert.assertEquals("", lastOrigin.get());
            Assert.assertEquals(YouTubeApi.VISIONOS_USER_AGENT, lastUa.get());

            // 2. TVHTML5 DASH range request sends TVHTML5 UA + Origin/Referer
            String tvDashUrl = "http://127.0.0.1:" + port
                    + "/videoplayback?host=googlevideo.com&itag=136&c=TVHTML5";
            OkHttpTestBridge.openWithUrl(ds, tvDashUrl, new DataSpec((Uri) null, 2048, 1024));
            ds.close();
            Assert.assertTrue(lastRequestLine.get().contains("range=2048-3071"));
            Assert.assertEquals("https://www.youtube.com", lastOrigin.get());
            Assert.assertEquals("https://www.youtube.com/tv", lastReferer.get());
            Assert.assertEquals(YouTubeApi.TVHTML5_USER_AGENT, lastUa.get());

            // 3. IOS_PRODUCER DASH range request sends IOS_PRODUCER UA and NO Origin/Referer
            String iosProdDashUrl = "http://127.0.0.1:" + port
                    + "/videoplayback?host=googlevideo.com&itag=136&c=IOS_PRODUCER";
            OkHttpTestBridge.openWithUrl(ds, iosProdDashUrl, new DataSpec((Uri) null, 4096, 512));
            ds.close();
            Assert.assertTrue(lastRequestLine.get().contains("range=4096-4607"));
            Assert.assertEquals("", lastOrigin.get());
            Assert.assertEquals("", lastReferer.get());
            Assert.assertEquals(YouTubeApi.IOS_PRODUCER_USER_AGENT, lastUa.get());

            // 4. Factory.setUserAgent updates HLS segment UA dynamically
            OkHttpMediaDataSource.Factory factory = new OkHttpMediaDataSource.Factory(
                    YouTubeApi.getInstance().getOkHttpClient(),
                    YouTubeApi.VISIONOS_USER_AGENT);
            factory.setUserAgent(YouTubeApi.IOS_PRODUCER_USER_AGENT);
            OkHttpMediaDataSource hlsDs = factory.createDataSource();
            String hlsSegUrl = "http://127.0.0.1:" + port + "/api/manifest/hls_variant/file/seg.ts";
            OkHttpTestBridge.openWithUrl(hlsDs, hlsSegUrl, new DataSpec((Uri) null, 0, C.LENGTH_UNSET));
            hlsDs.close();
            Assert.assertEquals(YouTubeApi.IOS_PRODUCER_USER_AGENT, lastUa.get());
        }
    }

    @Test
    public void testHistoryDbHelper_CalculateWatchProgressPercentBounds() {
        Assert.assertEquals(0, HistoryDbHelper.calculateWatchProgressPercent(0L, 120000L));
        Assert.assertEquals(0, HistoryDbHelper.calculateWatchProgressPercent(2000L, 120000L));
        Assert.assertEquals(0, HistoryDbHelper.calculateWatchProgressPercent(50000L, 0L));
        Assert.assertEquals(0, HistoryDbHelper.calculateWatchProgressPercent(2500L, 200000L)); // 1.25% -> <2% suppressed
        Assert.assertEquals(53, HistoryDbHelper.calculateWatchProgressPercent(156000L, 293000L));
        Assert.assertEquals(100, HistoryDbHelper.calculateWatchProgressPercent(350000L, 293000L));
    }

    @Test
    public void testYouTubeApi_FormatVietnameseViewCountAndPublishDate() {
        Assert.assertEquals("", YouTubeApi.formatVietnameseViewCount(null));
        Assert.assertEquals("", YouTubeApi.formatVietnameseViewCount("   "));
        Assert.assertEquals("500 lượt xem", YouTubeApi.formatVietnameseViewCount("500"));
        Assert.assertEquals("16 N lượt xem", YouTubeApi.formatVietnameseViewCount("15800"));
        Assert.assertEquals("2,6 Tr lượt xem", YouTubeApi.formatVietnameseViewCount("2600000"));
        Assert.assertEquals("2 Tr lượt xem", YouTubeApi.formatVietnameseViewCount("2000000"));
        Assert.assertEquals("4 thg 10, 2026", YouTubeApi.formatPublishDateText("2026-10-04"));
        Assert.assertEquals("4 thg 10, 2026", YouTubeApi.formatPublishDateText("2026-10-04T12:00:00Z"));
        Assert.assertEquals("", YouTubeApi.formatPublishDateText(""));
    }

    @Test
    public void testMainActivity_FormatVietnameseDateHeader() {
        Assert.assertEquals("", MainActivity.formatVietnameseDateHeader(null));
        Calendar thu = Calendar.getInstance();
        thu.set(2026, Calendar.DECEMBER, 3, 23, 40, 0);
        Assert.assertEquals("Th 5 3 thg 12", MainActivity.formatVietnameseDateHeader(thu.getTime()));

        Calendar sun = Calendar.getInstance();
        sun.set(2026, Calendar.DECEMBER, 6, 8, 15, 0);
        Assert.assertEquals("CN 6 thg 12", MainActivity.formatVietnameseDateHeader(sun.getTime()));
    }

    @Test
    public void testPlayerActivity_FormatStreamTechBadgeAndMetaLine() {
        Assert.assertEquals("AUTO/AVC", PlayerActivity.formatStreamTechBadge(null));
        StreamOption hdAvc = new StreamOption("720p HD", "http://example/v.mp4", null, false,
                136, "720p HD", "video/mp4", 0, 1280, 720, "", "", "", 0, "", "", 0, 120.0, "H.264");
        Assert.assertEquals("720/30/AVC", PlayerActivity.formatStreamTechBadge(hdAvc));

        StreamOption fhd60Vp9 = new StreamOption("1080p60", "http://example/v.webm", null, false,
                303, "1080p60", "video/webm", 0, 1920, 1080, "", "", "", 0, "", "", 0, 120.0, "VP9");
        Assert.assertEquals("1080/60/VP9", PlayerActivity.formatStreamTechBadge(fhd60Vp9));

        Assert.assertEquals("AI • 2,6 Tr lượt xem • 4 thg 10, 2026",
                PlayerActivity.formatPlayerMetaLine("AI", "2,6 Tr lượt xem", "4 thg 10, 2026"));
        Assert.assertEquals("2,6 Tr lượt xem • 4 thg 10, 2026",
                PlayerActivity.formatPlayerMetaLine("", "2,6 Tr lượt xem", "4 thg 10, 2026"));
        Assert.assertEquals("NDMT", PlayerActivity.formatPlayerMetaLine(" NDMT ", null, ""));
    }

    @Test
    public void testYouTubeApi_NormalizeClientAndSingleClientNoCrossHlsLeak() {
        Assert.assertEquals("IOS_PRODUCER", YouTubeApi.normalizeClientName("IOSP"));
        Assert.assertEquals("IOS_PRODUCER", YouTubeApi.normalizeClientName("ios_producer"));
        Assert.assertEquals("ANDROID_VR", YouTubeApi.normalizeClientName("VR"));
        Assert.assertEquals("ANDROID_VR", YouTubeApi.normalizeClientName("android_vr"));
        Assert.assertEquals("VISIONOS", YouTubeApi.normalizeClientName("VIS"));
        Assert.assertEquals("IOS", YouTubeApi.normalizeClientName("ios"));
        Assert.assertEquals("TVHTML5", YouTubeApi.normalizeClientName("TV"));
        Assert.assertEquals("PIPED", YouTubeApi.normalizeClientName("PROXY"));

        Assert.assertEquals("IOSP", PlayerActivity.detectClientTagFromUrl(
                "https://rr1.googlevideo.com/videoplayback?itag=136&c=IOS_PRODUCER"));
        Assert.assertEquals("IOS", PlayerActivity.detectClientTagFromUrl(
                "https://rr1.googlevideo.com/videoplayback?itag=136&c=IOS"));

        // Populate HLS cache via VISIONOS fixture
        JsonObject visionWithHls = buildVisionOsVodFixture();
        YouTubeApi.StreamListResult first = YouTubeApi.parsePlayerResponses(visionWithHls, null);
        Assert.assertNotNull(first);
        Assert.assertNotNull(findByLabel(first.options, "720p").getHlsUrl());

        // Single-client parse (allowCachedHls=false) must NOT reuse cached HLS from another client
        JsonObject cleanVod = buildVisionOsVodFixture();
        cleanVod.getAsJsonObject("streamingData").remove("hlsManifestUrl");
        YouTubeApi.StreamListResult isolated = YouTubeApi.parsePlayerResponses(
                cleanVod, null, "ANDROID_VR", "ANDROID_VR(only)", false,
                Arrays.asList("VISIONOS"));
        Assert.assertNotNull(isolated);
        Assert.assertEquals("ANDROID_VR", isolated.sourceClient);
        Assert.assertEquals("ANDROID_VR(only)", isolated.clientTrace);
        Assert.assertEquals(Collections.singletonList("VISIONOS"), isolated.permanentlyFailedClients);
        StreamOption opt720 = findByLabel(isolated.options, "720p");
        Assert.assertNotNull(opt720);
        Assert.assertNull("Isolated client parse must not inherit HLS manifest from S_HLS_URL_CACHE",
                opt720.getHlsUrl());
    }

    @Test
    public void testPlayerActivity_BuildRemaining403RecoveryClientsAndResolutionMatch() {
        // IOS_PRODUCER failed -> tries VISIONOS, ANDROID_VR, IOS, PIPED
        Assert.assertEquals(
                Arrays.asList("VISIONOS", "ANDROID_VR", "IOS", "PIPED"),
                PlayerActivity.buildRemaining403RecoveryClients("IOSP", Collections.<String>emptySet()));

        // IOS failed -> tries IOS_PRODUCER, VISIONOS, ANDROID_VR, PIPED (never repeats IOS)
        Assert.assertEquals(
                Arrays.asList("IOS_PRODUCER", "VISIONOS", "ANDROID_VR", "PIPED"),
                PlayerActivity.buildRemaining403RecoveryClients("IOS", Collections.<String>emptySet()));

        // Made-for-Kids scenario: VISIONOS & ANDROID_VR already failed during initial load, IOS hit 403 -> tries IOS_PRODUCER then PIPED (skips VISIONOS & ANDROID_VR)
        Set<String> kidsInitialFailed = new HashSet<>(Arrays.asList("VISIONOS", "ANDROID_VR"));
        Assert.assertEquals(
                Arrays.asList("IOS_PRODUCER", "PIPED"),
                PlayerActivity.buildRemaining403RecoveryClients("IOS", kidsInitialFailed));

        // Short client tag VR failed -> tries IOS_PRODUCER, VISIONOS, IOS, PIPED
        Assert.assertEquals(
                Arrays.asList("IOS_PRODUCER", "VISIONOS", "IOS", "PIPED"),
                PlayerActivity.buildRemaining403RecoveryClients("VR", Collections.<String>emptySet()));

        // TVHTML5 failed -> tries all four unauthenticated YouTube clients before PIPED
        Assert.assertEquals(
                Arrays.asList("IOS_PRODUCER", "VISIONOS", "ANDROID_VR", "IOS", "PIPED"),
                PlayerActivity.buildRemaining403RecoveryClients("TV", null));

        // Exact resolution check before accepting recovered client streams
        StreamOption opt360 = new StreamOption("360p", "http://x/360", null, true, 18, "360p", "H.264");
        StreamOption opt480 = new StreamOption("480p", "http://x/480", "http://x/a", false, 135, "480p", "H.264");
        StreamOption opt720Vp9 = new StreamOption("720p", "http://x/720v", "http://x/a", false, 247, "720p", "VP9");
        StreamOption opt720Avc = new StreamOption("720p HD", "http://x/720h", "http://x/a", false, 136, "720p HD", "H.264");

        List<StreamOption> lowOnly = Arrays.asList(opt360, opt480, opt720Vp9);
        Assert.assertFalse(PlayerActivity.hasMatchingResolutionOption(lowOnly, "720p", true));
        Assert.assertFalse(PlayerActivity.hasMatchingResolutionOption(lowOnly, "1080p", true));
        Assert.assertTrue(PlayerActivity.hasMatchingResolutionOption(lowOnly, "480p", true));
        Assert.assertTrue(PlayerActivity.hasMatchingResolutionOption(lowOnly, "720p", false));

        List<StreamOption> with720Avc = Arrays.asList(opt360, opt480, opt720Avc);
        Assert.assertTrue(PlayerActivity.hasMatchingResolutionOption(with720Avc, "720p", true));
    }

    @Test
    public void testExtractResolutionHeight_Distinguishes1440pFrom144pAndHandlesHighFps() {
        Assert.assertEquals(1440, YouTubeApi.extractResolutionHeight("1440p"));
        Assert.assertEquals(1440, YouTubeApi.extractResolutionHeight("1440p60"));
        Assert.assertEquals(2160, YouTubeApi.extractResolutionHeight("2160p60"));
        Assert.assertEquals(1080, YouTubeApi.extractResolutionHeight("1080p60"));
        Assert.assertEquals(720, YouTubeApi.extractResolutionHeight("720p60"));
        Assert.assertEquals(144, YouTubeApi.extractResolutionHeight("144p"));

        String vp9Desc = YouTubeApi.formatQualityDescription("1080p", "VP9");
        Assert.assertEquals("1080p FHD • VP9 (Nén cao)", vp9Desc);
        Assert.assertFalse("VP9 description must not duplicate (Nén cao)",
                vp9Desc.contains("(Nén cao) (Nén cao)"));
    }

    @Test
    public void testParsePlayerResponses_HandlesJsonNullAndPreservesPrimaryProgressiveHls() {
        JsonObject primary = buildVisionOsVodFixture();
        // Add primary progressive itag 18 with high bitrate
        JsonArray primaryFormats = new JsonArray();
        JsonObject primaryProg18 = new JsonObject();
        primaryProg18.addProperty("itag", 18);
        primaryProg18.addProperty("qualityLabel", "360p");
        primaryProg18.addProperty("mimeType", "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"");
        primaryProg18.addProperty("bitrate", 550000);
        primaryProg18.addProperty("url", "https://rr1.googlevideo.com/videoplayback?itag=18&c=VISIONOS");
        primaryFormats.add(primaryProg18);
        primary.getAsJsonObject("streamingData").add("formats", primaryFormats);
        // Inject JsonNull into videoDetails to verify null-safe Gson extraction
        primary.getAsJsonObject("videoDetails").add("viewCount", com.google.gson.JsonNull.INSTANCE);

        JsonObject companion = buildAndroidCompanionFixture();
        YouTubeApi.StreamListResult res = YouTubeApi.parsePlayerResponses(primary, companion);
        Assert.assertNotNull(res);
        StreamOption opt360 = findByLabel(res.options, "360p");
        Assert.assertNotNull(opt360);
        Assert.assertTrue("Companion must NOT overwrite primary progressive itag 18",
                opt360.getVideoUrl().contains("c=VISIONOS"));
        Assert.assertNotNull("Primary progressive stream must preserve HLS URL", opt360.getHlsUrl());
    }

    @Test
    public void testTvPlayerJsDecryptor_SkipsParamCollisionAndHandlesBracesInStrings() {
        TvPlayerJsDecryptor decryptor = TvPlayerJsDecryptor.getInstance();
        String js = "var cfg={signatureTimestamp:20900};"
                + "var a={bogus:function(){}};"
                + "var Hx={rv:function(x){var t=\"}\";x.reverse();},sp:function(x,b){x.splice(0,b);}};"
                + "function sig_dec(a){a=a.split('');Hx.rv(a);Hx.sp(a,1);return a.join('');}"
                + "var fn=function(a){var c=a;c&&d.set('sig',encodeURIComponent(sig_dec(decodeURIComponent(c))));};";
        Assert.assertTrue(decryptor.loadFromPlayerJs(js));
        String resolved = decryptor.resolveStreamUrl(
                null,
                "s=abcd1&sp=sig&url=https%3A%2F%2Frr1.googlevideo.com%2Fvideoplayback%3Fitag%3D137");
        Assert.assertNotNull("Decryptor must skip var a={...} collision and find Hx={...}", resolved);
        Assert.assertTrue("Expected reversed+spliced sig=dcba in " + resolved, resolved.contains("sig=dcba"));
    }

    @Test
    public void testYouTubeChunkedDataSource_PrematureEofRecoveryReturnsDataInsteadOfEof() throws Exception {
        // Fake chunked source with known totalContentLength = 30 via Content-Range header:
        // Open 1 returns 10 bytes then EOF; Open 2 returns immediate EOF (triggering premature-EOF retry);
        // Open 3 recovers and returns 10 real bytes!
        final int[] openCount = {0};
        final int[] readInOpen = {0};
        HttpDataSource prematureEofBase = new HttpDataSource() {
            private boolean isOpen = false;

            @Override
            public void addTransferListener(TransferListener transferListener) {}

            @Override
            public long open(DataSpec dataSpec) {
                openCount[0]++;
                readInOpen[0] = 0;
                isOpen = true;
                return 10L;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) {
                if (!isOpen) throw new AssertionError("read while closed");
                readInOpen[0]++;
                if (openCount[0] == 1) {
                    if (readInOpen[0] == 1) {
                        for (int i = 0; i < Math.min(length, 10); i++) buffer[offset + i] = '1';
                        return Math.min(length, 10);
                    }
                    return C.RESULT_END_OF_INPUT;
                }
                if (openCount[0] == 2 || openCount[0] == 3) {
                    // Immediate premature EOF on chunk 2 and retry chunk 3, exercising deep EOF recovery path
                    return C.RESULT_END_OF_INPUT;
                }
                // Fourth open recovers and yields actual data
                int n = Math.min(length, 10);
                for (int i = 0; i < n; i++) buffer[offset + i] = 'R';
                return n;
            }

            @Override
            public Uri getUri() { return null; }

            @Override
            public Map<String, List<String>> getResponseHeaders() {
                return Collections.singletonMap("Content-Range", Collections.singletonList("bytes 0-9/30"));
            }

            @Override
            public void close() { isOpen = false; }

            @Override
            public void setRequestProperty(String name, String value) {}

            @Override
            public void clearRequestProperty(String name) {}

            @Override
            public void clearAllRequestProperties() {}

            @Override
            public int getResponseCode() { return 206; }
        };

        YouTubeChunkedDataSource chunked = new YouTubeChunkedDataSource(prematureEofBase, 10, 10);
        // Open unbounded chunked stream via JVM bridge
        Assert.assertEquals(30L, OkHttpTestBridge.openChunkedForTest(chunked, new DataSpec((Uri) null, 0, C.LENGTH_UNSET)));

        byte[] buf = new byte[10];
        Assert.assertEquals(10, chunked.read(buf, 0, 10));
        // Second read opens chunk 2 (EOF) -> chunk 3 (EOF) -> deep premature-EOF retry chunk 4 (returns 'R' x 10)
        int recovered = chunked.read(buf, 0, 10);
        Assert.assertEquals("Premature EOF retry must return recovered bytes, not RESULT_END_OF_INPUT", 10, recovered);
        Assert.assertEquals((byte) 'R', buf[0]);
        Assert.assertEquals(4, openCount[0]);
    }

    @Test
    public void testPlayerActivity_Explicit1080pConstraintsAndHlsMismatchBypass() {
        // 1. Stale isAutoAbrEnabled=true with explicit requestedQuality="1080p" (e.g. from MainActivity Settings)
        //    must still lock resolution and force highest supported bitrate.
        Assert.assertTrue(PlayerActivity.isExplicitResolutionLocked("1080p", true));
        Assert.assertTrue(PlayerActivity.isExplicitResolutionLocked("AUTO", false));
        Assert.assertFalse(PlayerActivity.isExplicitResolutionLocked("AUTO", true));

        StreamOption fhd1080 = new StreamOption(
                "1080p", "https://rr1.googlevideo.com/videoplayback?itag=137&c=IOS_PRODUCER",
                "https://rr1.googlevideo.com/videoplayback?itag=140&c=IOS_PRODUCER", false, 137, "1080p FHD",
                "video/mp4", 4700000, 1920, 1080, "0-739", "740-1500",
                "audio/mp4", 128000, "0-600", "601-1200", 140, 300.0, "H.264", false,
                "https://manifest.googlevideo.com/api/manifest/hls_variant/test/file/index.m3u8");

        PlayerActivity.VideoTrackConstraints c1080KitKat =
                PlayerActivity.computeVideoTrackConstraints(fhd1080, "1080p", true, true);
        Assert.assertEquals(0, c1080KitKat.minWidth);
        Assert.assertEquals(1040, c1080KitKat.minHeight);
        Assert.assertEquals(1952, c1080KitKat.maxWidth);
        Assert.assertEquals(1112, c1080KitKat.maxHeight);
        Assert.assertEquals(30, c1080KitKat.maxFrameRate);
        Assert.assertTrue(c1080KitKat.forceHighestSupportedBitrate);

        // 2. Explicit 1080p60 on KitKat must not artificially clamp maxFrameRate to 30fps
        StreamOption fhd1080p60 = new StreamOption(
                "1080p60", "https://rr1.googlevideo.com/videoplayback?itag=299&c=IOS_PRODUCER",
                "https://rr1.googlevideo.com/videoplayback?itag=140&c=IOS_PRODUCER", false, 299, "1080p60 FHD",
                "video/mp4", 6000000, 1920, 1080, "0-739", "740-1500",
                "audio/mp4", 128000, "0-600", "601-1200", 140, 300.0, "H.264", false,
                "https://manifest.googlevideo.com/api/manifest/hls_variant/test/file/index.m3u8");
        PlayerActivity.VideoTrackConstraints c1080p60 =
                PlayerActivity.computeVideoTrackConstraints(fhd1080p60, "1080p", false, true);
        Assert.assertEquals(Integer.MAX_VALUE, c1080p60.maxFrameRate);
        Assert.assertEquals(1040, c1080p60.minHeight);

        // 3. AUTO mode keeps minHeight=0 and forceHighestSupportedBitrate=false so ABR stays smooth
        PlayerActivity.VideoTrackConstraints cAuto =
                PlayerActivity.computeVideoTrackConstraints(fhd1080, "AUTO", true, true);
        Assert.assertEquals(0, cAuto.minHeight);
        Assert.assertFalse(cAuto.forceHighestSupportedBitrate);

        // 4. 21:9 cinemascope 1080p (1920x800) uses actual height 800 so it is not falsely rejected/flagged
        StreamOption cinema1080 = new StreamOption(
                "1080p", "https://rr1.googlevideo.com/videoplayback?itag=137&c=IOS_PRODUCER",
                "https://rr1.googlevideo.com/videoplayback?itag=140&c=IOS_PRODUCER", false, 137, "1080p FHD",
                "video/mp4", 3500000, 1920, 800, "0-739", "740-1500",
                "audio/mp4", 128000, "0-600", "601-1200", 140, 300.0, "H.264", false,
                "https://manifest.googlevideo.com/api/manifest/hls_variant/test/file/index.m3u8");
        PlayerActivity.VideoTrackConstraints cCinema =
                PlayerActivity.computeVideoTrackConstraints(cinema1080, "1080p", false, true);
        Assert.assertEquals(760, cCinema.minHeight);
        Assert.assertEquals(832, cCinema.maxHeight);
        Assert.assertEquals(800, PlayerActivity.computeExpectedRenderedShortSide("1080p", cinema1080));
        Assert.assertFalse(PlayerActivity.shouldBypassHlsForLowResolution(cinema1080, null, "1080p", false, 1920, 800));

        // 5. HLS->DASH bypass triggers ONLY when HLS is active and selects a smaller track (e.g. 1280x720 for 1080p),
        //    and stops once forceBypassHls=true or when stream has no HLS URL (already DASH).
        Assert.assertTrue(PlayerActivity.shouldBypassHlsForLowResolution(fhd1080, null, "1080p", false, 1280, 720));
        Assert.assertFalse(PlayerActivity.shouldBypassHlsForLowResolution(fhd1080, null, "1080p", true, 1280, 720));
        Assert.assertFalse(PlayerActivity.shouldBypassHlsForLowResolution(fhd1080, null, "1080p", false, 1920, 1080));
        Assert.assertFalse(PlayerActivity.shouldBypassHlsForLowResolution(fhd1080, null, "AUTO", false, 1280, 720));

        StreamOption dashOnly1080 = new StreamOption(
                "1080p", "https://rr1.googlevideo.com/videoplayback?itag=137&c=IOS_PRODUCER",
                "https://rr1.googlevideo.com/videoplayback?itag=140&c=IOS_PRODUCER", false, 137, "1080p FHD",
                "video/mp4", 4700000, 1920, 1080, "0-739", "740-1500",
                "audio/mp4", 128000, "0-600", "601-1200", 140, 300.0, "H.264", false, null);
        Assert.assertFalse(PlayerActivity.shouldBypassHlsForLowResolution(dashOnly1080, null, "1080p", false, 1280, 720));
        Assert.assertTrue(PlayerActivity.shouldBypassHlsForLowResolution(
                dashOnly1080, "https://manifest.googlevideo.com/vod.m3u8", "1080p", false, 1280, 720));

        // 6. Vertical 9:16 1080p Short (1080x1920) checks short side = 1080 correctly
        StreamOption short1080 = new StreamOption(
                "1080p", "https://rr1.googlevideo.com/videoplayback?itag=137&c=IOS_PRODUCER",
                "https://rr1.googlevideo.com/videoplayback?itag=140&c=IOS_PRODUCER", false, 137, "1080p FHD",
                "video/mp4", 4000000, 1080, 1920, "0-739", "740-1500",
                "audio/mp4", 128000, "0-600", "601-1200", 140, 45.0, "H.264", false,
                "https://manifest.googlevideo.com/api/manifest/hls_variant/test/file/index.m3u8");
        Assert.assertEquals(1080, PlayerActivity.computeExpectedRenderedShortSide("1080p", short1080));
        Assert.assertTrue(PlayerActivity.shouldBypassHlsForLowResolution(short1080, null, "1080p", false, 720, 1280));
        Assert.assertFalse(PlayerActivity.shouldBypassHlsForLowResolution(short1080, null, "1080p", false, 1080, 1920));
    }

    @Test
    public void testSabrOnlyPrimaryRejectedAndFallsBackToAndroidAndPreservesPipedTrace() {
        // 1. SABR-only response (status=OK, adaptiveFormats present with NO url / cipher / hlsManifestUrl)
        //    must NOT be considered playable!
        JsonObject sabrOnlyIos = new JsonObject();
        JsonObject ps = new JsonObject();
        ps.addProperty("status", "OK");
        sabrOnlyIos.add("playabilityStatus", ps);
        JsonObject sd = new JsonObject();
        sd.addProperty("serverAbrStreamingUrl", "https://rr1.googlevideo.com/videoplayback?sabr=1");
        JsonArray sabrFormats = new JsonArray();
        JsonObject sabrFmt = new JsonObject();
        sabrFmt.addProperty("itag", 299);
        sabrFmt.addProperty("mimeType", "video/mp4; codecs=\"avc1.64002a\"");
        sabrFmt.addProperty("qualityLabel", "1080p60");
        sabrFormats.add(sabrFmt);
        sd.add("adaptiveFormats", sabrFormats);
        sabrOnlyIos.add("streamingData", sd);

        Assert.assertFalse("SABR-only JSON with zero direct/cipher/HLS URLs must not be playable",
                YouTubeApi.isPlayablePlayerJson(sabrOnlyIos));
        Assert.assertTrue("SABR-only reason should clearly identify missing URLs",
                YouTubeApi.extractPlayabilityReason(sabrOnlyIos, "fallback").contains("SABR"));

        // 2. When primary is SABR-only, parsePlayerResponses must fall back cleanly to ANDROID companion
        JsonObject androidCompanion = buildAndroidCompanionFixture();
        YouTubeApi.StreamListResult resFromSabr = YouTubeApi.parsePlayerResponses(
                sabrOnlyIos, androidCompanion, "IOS", "IOS(sabr)", false);
        Assert.assertNotNull("Must fall back to playable ANDROID companion when primary is SABR-only", resFromSabr);
        Assert.assertNotNull(findByLabel(resFromSabr.options, "480p"));
        Assert.assertNotNull(findByLabel(resFromSabr.options, "360p"));

        // 3. When primary has only incompatible VP9 URLs (passes isPlayablePlayerJson but yields 0 H.264 options),
        //    parsePlayerResponses must still fall back to ANDROID companion instead of returning null.
        JsonObject vp9OnlyPrimary = new JsonObject();
        vp9OnlyPrimary.add("playabilityStatus", ps);
        JsonObject vp9Sd = new JsonObject();
        JsonArray vp9Af = new JsonArray();
        JsonObject vp9Fmt = new JsonObject();
        vp9Fmt.addProperty("itag", 248);
        vp9Fmt.addProperty("mimeType", "video/webm; codecs=\"vp9\"");
        vp9Fmt.addProperty("qualityLabel", "1080p");
        vp9Fmt.addProperty("url", "https://rr1.googlevideo.com/videoplayback?itag=248&c=IOS");
        vp9Af.add(vp9Fmt);
        vp9Sd.add("adaptiveFormats", vp9Af);
        vp9OnlyPrimary.add("streamingData", vp9Sd);

        Assert.assertTrue(YouTubeApi.isPlayablePlayerJson(vp9OnlyPrimary));
        YouTubeApi.StreamListResult resFromVp9 = YouTubeApi.parsePlayerResponses(
                vp9OnlyPrimary, androidCompanion, "IOS", "IOS(ok)", false);
        Assert.assertNotNull("Must fall back to ANDROID companion when primary parses to 0 H.264 streams", resFromVp9);
        Assert.assertEquals("ANDROID", resFromVp9.sourceClient);
        Assert.assertNotNull(findByLabel(resFromVp9.options, "480p"));

        // 4. Piped fallback error formatting preserves original YouTube client trace
        Assert.assertEquals("IOS_PRODUCER(err:timeout) -> VISIONOS(UNPLAYABLE) | Piped HTTP 500",
                YouTubeApi.formatPipedFallbackError(
                        "IOS_PRODUCER(err:timeout) -> VISIONOS(UNPLAYABLE)",
                        "Piped HTTP 500"));
        Assert.assertEquals("Piped HTTP 500",
                YouTubeApi.formatPipedFallbackError("", "Piped HTTP 500"));
        Assert.assertEquals("IOS_PRODUCER(err:timeout)",
                YouTubeApi.formatPipedFallbackError("IOS_PRODUCER(err:timeout)", ""));
    }
}
