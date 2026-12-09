package com.youtubetv.lite44;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.source.dash.manifest.AdaptationSet;
import com.google.android.exoplayer2.source.dash.manifest.DashManifest;
import com.google.android.exoplayer2.source.dash.manifest.Descriptor;
import com.google.android.exoplayer2.source.dash.manifest.Period;
import com.google.android.exoplayer2.source.dash.manifest.Representation;
import com.google.android.exoplayer2.util.MimeTypes;
import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class DashParserTest {

    @Test
    public void testInMemoryDashManifestBuilder() {
        String vUrl = "https://rr1---sn-8qj-8jae.googlevideo.com/videoplayback?id=123&itag=136";
        String aUrl = "https://rr1---sn-8qj-8jae.googlevideo.com/videoplayback?id=456&itag=140";

        Format videoFormat = new Format.Builder()
                .setId("136")
                .setSampleMimeType(MimeTypes.VIDEO_H264)
                .setAverageBitrate(1500000)
                .setWidth(1280)
                .setHeight(720)
                .build();

        Format audioFormat = new Format.Builder()
                .setId("140")
                .setSampleMimeType(MimeTypes.AUDIO_AAC)
                .setAverageBitrate(128000)
                .setChannelCount(2)
                .setSampleRate(44100)
                .build();

        Representation.SingleSegmentRepresentation videoRep =
                Representation.SingleSegmentRepresentation.newInstance(
                        -1L,
                        videoFormat,
                        vUrl,
                        0, 739,
                        740, 1227,
                        Collections.<Descriptor>emptyList(),
                        null,
                        -1L
                );

        Representation.SingleSegmentRepresentation audioRep =
                Representation.SingleSegmentRepresentation.newInstance(
                        -1L,
                        audioFormat,
                        aUrl,
                        0, 722,
                        723, 1018,
                        Collections.<Descriptor>emptyList(),
                        null,
                        -1L
                );

        List<Representation> videoReps = Collections.singletonList((Representation) videoRep);
        List<Representation> audioReps = Collections.singletonList((Representation) audioRep);

        List<Descriptor> emptyDescriptors = Collections.emptyList();
        AdaptationSet videoSet = new AdaptationSet(0, C.TRACK_TYPE_VIDEO, videoReps,
                emptyDescriptors, emptyDescriptors, emptyDescriptors);
        AdaptationSet audioSet = new AdaptationSet(1, C.TRACK_TYPE_AUDIO, audioReps,
                emptyDescriptors, emptyDescriptors, emptyDescriptors);

        List<AdaptationSet> adaptationSets = new ArrayList<>(2);
        adaptationSets.add(videoSet);
        adaptationSets.add(audioSet);

        Period period = new Period("0", 0L, adaptationSets);
        List<Period> periods = Collections.singletonList(period);

        long durationMs = 212000L;
        DashManifest manifest = new DashManifest(
                C.TIME_UNSET,
                durationMs,
                1500L,
                false,
                C.TIME_UNSET,
                C.TIME_UNSET,
                C.TIME_UNSET,
                C.TIME_UNSET,
                null,
                null,
                null,
                null,
                periods
        );

        Assert.assertNotNull(manifest);
        Assert.assertEquals(1, manifest.getPeriodCount());
        Assert.assertEquals(212000L, manifest.getPeriodDurationMs(0));
        Assert.assertEquals(2, manifest.getPeriod(0).adaptationSets.size());

        AdaptationSet vSet = manifest.getPeriod(0).adaptationSets.get(0);
        Assert.assertEquals(C.TRACK_TYPE_VIDEO, vSet.type);
        Assert.assertEquals("136", vSet.representations.get(0).format.id);
        Assert.assertEquals(vUrl, vSet.representations.get(0).baseUrls.get(0).url);
        Assert.assertEquals(0, vSet.representations.get(0).getInitializationUri().start);
        Assert.assertEquals(740, vSet.representations.get(0).getInitializationUri().length);
        Assert.assertEquals(740, vSet.representations.get(0).getIndexUri().start);
        Assert.assertEquals(488, vSet.representations.get(0).getIndexUri().length);

        AdaptationSet aSet = manifest.getPeriod(0).adaptationSets.get(1);
        Assert.assertEquals(C.TRACK_TYPE_AUDIO, aSet.type);
        Assert.assertEquals("140", aSet.representations.get(0).format.id);
        Assert.assertEquals(aUrl, aSet.representations.get(0).baseUrls.get(0).url);
        Assert.assertEquals(0, aSet.representations.get(0).getInitializationUri().start);
        Assert.assertEquals(723, aSet.representations.get(0).getInitializationUri().length);
        Assert.assertEquals(723, aSet.representations.get(0).getIndexUri().start);
        Assert.assertEquals(296, aSet.representations.get(0).getIndexUri().length);
    }
}
