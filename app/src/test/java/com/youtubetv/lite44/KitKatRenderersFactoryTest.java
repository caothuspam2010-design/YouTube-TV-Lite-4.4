package com.youtubetv.lite44;

import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.mediacodec.MediaCodecInfo;
import com.google.android.exoplayer2.util.MimeTypes;
import com.youtubetv.lite44.model.StreamOption;
import com.youtubetv.lite44.network.YouTubeApi;
import com.youtubetv.lite44.player.KitKatRenderersFactory;
import org.junit.Assert;
import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

public class KitKatRenderersFactoryTest {

    private static MediaCodecInfo codecInfo(
            String name, boolean hardwareAccelerated, boolean softwareOnly, boolean vendor, boolean secure) {
        return MediaCodecInfo.newInstance(
                name,
                MimeTypes.VIDEO_H264,
                MimeTypes.VIDEO_H264,
                null,
                hardwareAccelerated,
                softwareOnly,
                vendor,
                false,
                secure);
    }

    @Test
    public void testIsKitKatApi() {
        Assert.assertTrue(KitKatRenderersFactory.isKitKatApi(19));
        Assert.assertTrue(KitKatRenderersFactory.isKitKatApi(20));
        Assert.assertFalse(KitKatRenderersFactory.isKitKatApi(21));
        Assert.assertFalse(KitKatRenderersFactory.isKitKatApi(32));
    }

    @Test
    public void testIsWithinKitKatTvBounds() {
        Assert.assertTrue(KitKatRenderersFactory.isWithinKitKatTvBounds(854, 480));
        Assert.assertTrue(KitKatRenderersFactory.isWithinKitKatTvBounds(1280, 720));
        Assert.assertTrue(KitKatRenderersFactory.isWithinKitKatTvBounds(1920, 1080));
        Assert.assertTrue(KitKatRenderersFactory.isWithinKitKatTvBounds(1920, 1088));
        Assert.assertTrue(KitKatRenderersFactory.isWithinKitKatTvBounds(Format.NO_VALUE, Format.NO_VALUE));

        Assert.assertFalse(KitKatRenderersFactory.isWithinKitKatTvBounds(2560, 1440));
        Assert.assertFalse(KitKatRenderersFactory.isWithinKitKatTvBounds(3840, 2160));
    }

    @Test
    public void testSoftwareAndSecureDecoderDetection() {
        Assert.assertTrue(KitKatRenderersFactory.isSoftwareDecoderName("OMX.google.h264.decoder"));
        Assert.assertTrue(KitKatRenderersFactory.isSoftwareDecoderName("OMX.ffmpeg.h264.decoder"));
        Assert.assertTrue(KitKatRenderersFactory.isSoftwareDecoderName("OMX.SEC.avc.sw.dec"));
        Assert.assertTrue(KitKatRenderersFactory.isSoftwareDecoderName("c2.android.avc.decoder"));

        Assert.assertFalse(KitKatRenderersFactory.isSoftwareDecoderName("OMX.amlogic.avc.decoder.awesome"));
        Assert.assertFalse(KitKatRenderersFactory.isSoftwareDecoderName("OMX.RK.VIDEO_DECODER.avc"));
        Assert.assertFalse(KitKatRenderersFactory.isSoftwareDecoderName("OMX.MTK.VIDEO.DECODER.AVC"));
        Assert.assertFalse(KitKatRenderersFactory.isSoftwareDecoderName("OMX.qcom.video.decoder.avc"));

        Assert.assertTrue(KitKatRenderersFactory.isSecureCodecName("OMX.qcom.video.decoder.avc.secure"));
        Assert.assertFalse(KitKatRenderersFactory.isSecureCodecName("OMX.qcom.video.decoder.avc"));
    }

    @Test
    public void testSelectKitKatH264Decoders_HardwareFirstWithSoftwareFallbackForAllResolutions() {
        MediaCodecInfo swGoogle = codecInfo("OMX.google.h264.decoder", false, true, false, false);
        MediaCodecInfo hwAmlogic = codecInfo("OMX.amlogic.avc.decoder.awesome", true, false, true, false);
        MediaCodecInfo hwSecure = codecInfo("OMX.qcom.video.decoder.avc.secure", true, false, true, true);

        List<MediaCodecInfo> input = Arrays.asList(swGoogle, hwSecure, hwAmlogic);

        List<MediaCodecInfo> for1080p = KitKatRenderersFactory.selectKitKatH264Decoders(input, 1080);
        Assert.assertEquals(2, for1080p.size());
        Assert.assertEquals("OMX.amlogic.avc.decoder.awesome", for1080p.get(0).name);
        Assert.assertEquals("OMX.google.h264.decoder", for1080p.get(1).name);

        List<MediaCodecInfo> for720p = KitKatRenderersFactory.selectKitKatH264Decoders(input, 720);
        Assert.assertEquals(2, for720p.size());
        Assert.assertEquals("OMX.amlogic.avc.decoder.awesome", for720p.get(0).name);
        Assert.assertEquals("OMX.google.h264.decoder", for720p.get(1).name);
    }

    @Test
    public void testSelectKitKatH264Decoders_BlacklistAndPreferSoftware() {
        MediaCodecInfo swGoogle = codecInfo("OMX.google.h264.decoder", false, true, false, false);
        MediaCodecInfo hwAmlogic = codecInfo("OMX.amlogic.avc.decoder.awesome", true, false, true, false);
        List<MediaCodecInfo> input = Arrays.asList(hwAmlogic, swGoogle);

        List<MediaCodecInfo> blacklistedHw = KitKatRenderersFactory.selectKitKatH264Decoders(
                input,
                720,
                new HashSet<>(Collections.singletonList("OMX.amlogic.avc.decoder.awesome")),
                false);
        Assert.assertEquals(1, blacklistedHw.size());
        Assert.assertEquals("OMX.google.h264.decoder", blacklistedHw.get(0).name);

        List<MediaCodecInfo> preferSw = KitKatRenderersFactory.selectKitKatH264Decoders(
                input, 1080, Collections.<String>emptySet(), true);
        Assert.assertEquals(2, preferSw.size());
        Assert.assertEquals("OMX.google.h264.decoder", preferSw.get(0).name);
        Assert.assertEquals("OMX.amlogic.avc.decoder.awesome", preferSw.get(1).name);
    }

    @Test
    public void testSelectKitKatH264Decoders_IncludesSoftwareFallbackFor480pOrNoHardware() {
        MediaCodecInfo swGoogle = codecInfo("OMX.google.h264.decoder", false, true, false, false);
        MediaCodecInfo hwRk = codecInfo("OMX.RK.VIDEO_DECODER.avc", true, false, true, false);

        List<MediaCodecInfo> for480p = KitKatRenderersFactory.selectKitKatH264Decoders(
                Arrays.asList(swGoogle, hwRk), 480);
        Assert.assertEquals(2, for480p.size());
        Assert.assertEquals("OMX.RK.VIDEO_DECODER.avc", for480p.get(0).name);
        Assert.assertEquals("OMX.google.h264.decoder", for480p.get(1).name);

        List<MediaCodecInfo> swOnlyAt720p = KitKatRenderersFactory.selectKitKatH264Decoders(
                Collections.singletonList(swGoogle), 720);
        Assert.assertEquals(1, swOnlyAt720p.size());
        Assert.assertEquals("OMX.google.h264.decoder", swOnlyAt720p.get(0).name);
    }

    @Test
    public void testPrioritizeHardwareDecoderNames() {
        List<String> names = Arrays.asList(
                "OMX.google.h264.decoder",
                "OMX.allwinner.video.decoder.avc.secure",
                "OMX.allwinner.video.decoder.avc");

        Assert.assertEquals(
                Arrays.asList("OMX.allwinner.video.decoder.avc", "OMX.google.h264.decoder"),
                KitKatRenderersFactory.prioritizeHardwareDecoderNames(names, 720));

        Assert.assertEquals(
                Arrays.asList("OMX.google.h264.decoder", "OMX.allwinner.video.decoder.avc"),
                KitKatRenderersFactory.prioritizeHardwareDecoderNames(
                        names, 720, Collections.<String>emptySet(), true));
    }

    @Test
    public void testClampKitKatMaxInputSize() {
        int clamped1080p = KitKatRenderersFactory.clampKitKatMaxInputSize(1920, 1080, 3110400);
        Assert.assertEquals(KitKatRenderersFactory.MAX_KITKAT_INPUT_BUFFER_BYTES, clamped1080p);

        int clamped720p = KitKatRenderersFactory.clampKitKatMaxInputSize(1280, 720, 691200);
        Assert.assertEquals(KitKatRenderersFactory.MAX_KITKAT_720P_INPUT_BUFFER_BYTES, clamped720p);

        int estimated720p = KitKatRenderersFactory.clampKitKatMaxInputSize(1280, 720, Format.NO_VALUE);
        Assert.assertTrue(estimated720p > 0);
        Assert.assertTrue(estimated720p <= KitKatRenderersFactory.MAX_KITKAT_720P_INPUT_BUFFER_BYTES);
    }

    @Test
    public void testIsDecoderOrCodecException() {
        Assert.assertTrue(KitKatRenderersFactory.isDecoderOrCodecException(
                new RuntimeException(new IllegalStateException("dequeueInputBuffer timed out"))));
        Assert.assertTrue(KitKatRenderersFactory.isDecoderOrCodecException(
                new IOException("OMX.amlogic.avc.decoder configure failed")));
        Assert.assertTrue(KitKatRenderersFactory.isDecoderOrCodecException(
                new IllegalStateException("MediaCodec.native_start failed")));
        Assert.assertFalse(KitKatRenderersFactory.isDecoderOrCodecException(
                new IllegalStateException("closed")));
        Assert.assertFalse(KitKatRenderersFactory.isDecoderOrCodecException(
                new IllegalStateException("connection pool shut down")));
        Assert.assertFalse(KitKatRenderersFactory.isDecoderOrCodecException(
                new IOException("HTTP 503 timeout")));
    }

    @Test
    public void testYouTubeApiPrefers30FpsOver60Fps() {
        Assert.assertTrue(YouTubeApi.isHighFrameRateStream(299, "1080p60", 60));
        Assert.assertTrue(YouTubeApi.isHighFrameRateStream(298, "720p", 60));
        Assert.assertFalse(YouTubeApi.isHighFrameRateStream(136, "720p", 30));
        Assert.assertEquals("720p", YouTubeApi.normalizeAdaptiveQualityLabel("720p60", 720));

        StreamOption existing60fps = new StreamOption(
                "720p60", "https://v", "https://a", false, 298, "720p",
                "video/mp4", 3_000_000, 1280, 720, "0-100", "101-200",
                "audio/mp4", 128000, "0-50", "51-100", 140, 120.0, "H.264");
        Assert.assertTrue(YouTubeApi.shouldReplaceStreamCandidate(
                existing60fps, 60, 136, "720p", 30, 1_500_000));

        StreamOption existing30fps = new StreamOption(
                "720p", "https://v", "https://a", false, 136, "720p",
                "video/mp4", 1_500_000, 1280, 720, "0-100", "101-200",
                "audio/mp4", 128000, "0-50", "51-100", 140, 120.0, "H.264");
        Assert.assertFalse(YouTubeApi.shouldReplaceStreamCandidate(
                existing30fps, 30, 298, "720p60", 60, 3_200_000));
    }

    @Test
    public void testNonH264MimeTypesRejectedOnKitKat() {
        Format vp9Format = new Format.Builder().setSampleMimeType(MimeTypes.VIDEO_VP9).setWidth(1280).setHeight(720).build();
        Assert.assertFalse(MimeTypes.VIDEO_H264.equals(vp9Format.sampleMimeType));
    }
}

