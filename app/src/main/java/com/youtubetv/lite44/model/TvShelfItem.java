package com.youtubetv.lite44.model;

import java.util.ArrayList;
import java.util.List;

public class TvShelfItem {
    public final String id;
    public final String title;
    public final String query;
    public final List<VideoItem> videos = new ArrayList<>();
    public boolean loading = true;

    public TvShelfItem(String id, String title, String query) {
        this.id = id != null ? id : "";
        this.title = title != null ? title : "";
        this.query = query != null ? query : "";
    }
}
