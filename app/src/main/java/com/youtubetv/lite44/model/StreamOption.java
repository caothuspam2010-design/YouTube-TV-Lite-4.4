package com.youtubetv.lite44.model;

import java.io.Serializable;

public class StreamOption implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String qualityLabel;
    private final String videoUrl;
    private final String audioUrl;
    private final boolean isProgressive;
    private final int itag;
    private final String formatDesc;

    // DASH Metadata
    private final String videoMimeType;
    private final int videoBitrate;
    private final int width;
    private final int height;
    private final String videoInitRange;
    private final String videoIndexRange;

    private final String audioMimeType;
    private final int audioBitrate;
    private final String audioInitRange;
    private final String audioIndexRange;
    private final int audioItag;

    private final double durationSeconds;
    private final String codec;
    private final boolean isLive;
    private final String hlsUrl;

    // Full constructor for DASH adaptive streams
    public StreamOption(String qualityLabel,
                        String videoUrl,
                        String audioUrl,
                        boolean isProgressive,
                        int itag,
                        String formatDesc,
                        String videoMimeType,
                        int videoBitrate,
                        int width,
                        int height,
                        String videoInitRange,
                        String videoIndexRange,
                        String audioMimeType,
                        int audioBitrate,
                        String audioInitRange,
                        String audioIndexRange,
                        int audioItag,
                        double durationSeconds,
                        String codec,
                        boolean isLive,
                        String hlsUrl) {
        this.qualityLabel = qualityLabel != null ? qualityLabel : "";
        this.videoUrl = videoUrl;
        this.audioUrl = audioUrl;
        this.isProgressive = isProgressive;
        this.itag = itag;
        this.formatDesc = formatDesc != null ? formatDesc : "";
        this.videoMimeType = videoMimeType;
        this.videoBitrate = videoBitrate;
        this.width = width;
        this.height = height;
        this.videoInitRange = videoInitRange;
        this.videoIndexRange = videoIndexRange;
        this.audioMimeType = audioMimeType;
        this.audioBitrate = audioBitrate;
        this.audioInitRange = audioInitRange;
        this.audioIndexRange = audioIndexRange;
        this.audioItag = audioItag;
        this.durationSeconds = durationSeconds;
        this.codec = (codec != null && !codec.trim().isEmpty()) ? codec : "H.264";
        this.isLive = isLive;
        this.hlsUrl = hlsUrl;
    }

    public StreamOption(String qualityLabel,
                        String videoUrl,
                        String audioUrl,
                        boolean isProgressive,
                        int itag,
                        String formatDesc,
                        String videoMimeType,
                        int videoBitrate,
                        int width,
                        int height,
                        String videoInitRange,
                        String videoIndexRange,
                        String audioMimeType,
                        int audioBitrate,
                        String audioInitRange,
                        String audioIndexRange,
                        int audioItag,
                        double durationSeconds,
                        String codec) {
        this(qualityLabel, videoUrl, audioUrl, isProgressive, itag, formatDesc,
                videoMimeType, videoBitrate, width, height, videoInitRange, videoIndexRange,
                audioMimeType, audioBitrate, audioInitRange, audioIndexRange, audioItag, durationSeconds,
                codec, false, null);
    }

    public StreamOption(String qualityLabel,
                        String videoUrl,
                        String audioUrl,
                        boolean isProgressive,
                        int itag,
                        String formatDesc,
                        String videoMimeType,
                        int videoBitrate,
                        int width,
                        int height,
                        String videoInitRange,
                        String videoIndexRange,
                        String audioMimeType,
                        int audioBitrate,
                        String audioInitRange,
                        String audioIndexRange,
                        int audioItag,
                        double durationSeconds) {
        this(qualityLabel, videoUrl, audioUrl, isProgressive, itag, formatDesc,
                videoMimeType, videoBitrate, width, height, videoInitRange, videoIndexRange,
                audioMimeType, audioBitrate, audioInitRange, audioIndexRange, audioItag, durationSeconds,
                (videoMimeType != null && (videoMimeType.toLowerCase(java.util.Locale.US).contains("vp9")
                        || videoMimeType.toLowerCase(java.util.Locale.US).contains("vp09"))) ? "VP9" : "H.264");
    }

    // Simplified constructor for Progressive streams with explicit codec
    public StreamOption(String qualityLabel, String videoUrl, String audioUrl, boolean isProgressive, int itag, String formatDesc, String codec) {
        this(qualityLabel, videoUrl, audioUrl, isProgressive, itag, formatDesc,
                "video/mp4", 0, 0, 0, null, null,
                "audio/mp4", 0, null, null, 0, 0.0, codec);
    }

    // Simplified constructor for Progressive streams (defaults to H.264)
    public StreamOption(String qualityLabel, String videoUrl, String audioUrl, boolean isProgressive, int itag, String formatDesc) {
        this(qualityLabel, videoUrl, audioUrl, isProgressive, itag, formatDesc, "H.264");
    }

    public StreamOption(String qualityLabel, String videoUrl, String audioUrl, boolean isProgressive, int itag, String formatDesc, String codec, boolean isLive, String hlsUrl) {
        this(qualityLabel, videoUrl, audioUrl, isProgressive, itag, formatDesc,
                "video/mp4", 0, 0, 0, null, null,
                "audio/mp4", 0, null, null, 0, 0.0, codec, isLive, hlsUrl);
    }

    // Constructor for Live Streams
    public StreamOption(String qualityLabel, String hlsUrl, String formatDesc, boolean isLive) {
        this(qualityLabel, hlsUrl, null, true, 0, formatDesc,
                "application/x-mpegURL", 0, 0, 0, null, null,
                null, 0, null, null, 0, 0.0, "H.264", isLive, hlsUrl);
    }

    public boolean isLive() {
        return isLive;
    }

    public String getHlsUrl() {
        return hlsUrl;
    }

    public String getQualityLabel() {
        return qualityLabel;
    }

    public String getVideoUrl() {
        return videoUrl;
    }

    public String getAudioUrl() {
        return audioUrl;
    }

    public boolean isProgressive() {
        return isProgressive;
    }

    public int getItag() {
        return itag;
    }

    public String getFormatDesc() {
        return formatDesc;
    }

    public String getVideoMimeType() {
        return videoMimeType;
    }

    public int getVideoBitrate() {
        return videoBitrate;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public String getVideoInitRange() {
        return videoInitRange;
    }

    public String getVideoIndexRange() {
        return videoIndexRange;
    }

    public String getAudioMimeType() {
        return audioMimeType;
    }

    public int getAudioBitrate() {
        return audioBitrate;
    }

    public String getAudioInitRange() {
        return audioInitRange;
    }

    public String getAudioIndexRange() {
        return audioIndexRange;
    }

    public int getAudioItag() {
        return audioItag;
    }

    public double getDurationSeconds() {
        return durationSeconds;
    }

    public String getCodec() {
        return codec != null ? codec : "H.264";
    }

    public boolean isVp9() {
        return "VP9".equalsIgnoreCase(getCodec());
    }

    public boolean isH264() {
        return "H.264".equalsIgnoreCase(getCodec());
    }

    public boolean hasDashRanges() {
        return videoInitRange != null && !videoInitRange.trim().isEmpty()
                && videoIndexRange != null && !videoIndexRange.trim().isEmpty()
                && audioInitRange != null && !audioInitRange.trim().isEmpty()
                && audioIndexRange != null && !audioIndexRange.trim().isEmpty()
                && videoUrl != null && !videoUrl.trim().isEmpty()
                && audioUrl != null && !audioUrl.trim().isEmpty();
    }

    @Override
    public String toString() {
        return formatDesc;
    }
}
