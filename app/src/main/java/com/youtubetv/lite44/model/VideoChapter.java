package com.youtubetv.lite44.model;

import java.io.Serializable;

public class VideoChapter implements Serializable {
    private static final long serialVersionUID = 1L;

    public final String title;
    public final long startMs;
    public final String thumbnailUrl;

    public VideoChapter(String title, long startMs, String thumbnailUrl) {
        this.title = title != null ? title.trim() : "";
        this.startMs = Math.max(0L, startMs);
        this.thumbnailUrl = thumbnailUrl != null ? thumbnailUrl : "";
    }
}
