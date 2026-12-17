package com.youtubetv.lite44.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class ChannelPageResult implements Serializable {
    private static final long serialVersionUID = 1L;

    public final String channelId;
    public final String title;
    public final String subscriberCountText;
    public final String description;
    public final String avatarUrl;
    public final String bannerUrl;
    public final List<VideoItem> videos;
    public final String continuationToken;
    public final String videosTabParams;
    public final String shortsTabParams;
    public final String liveTabParams;

    public ChannelPageResult(
            String channelId,
            String title,
            String subscriberCountText,
            String description,
            String avatarUrl,
            String bannerUrl,
            List<VideoItem> videos,
            String continuationToken,
            String videosTabParams,
            String shortsTabParams,
            String liveTabParams) {
        this.channelId = channelId != null ? channelId : "";
        this.title = title != null ? title : "";
        this.subscriberCountText = subscriberCountText != null ? subscriberCountText : "";
        this.description = description != null ? description : "";
        this.avatarUrl = avatarUrl != null ? avatarUrl : "";
        this.bannerUrl = bannerUrl != null ? bannerUrl : "";
        this.videos = videos != null ? videos : new ArrayList<VideoItem>();
        this.continuationToken = continuationToken != null ? continuationToken : "";
        this.videosTabParams = videosTabParams != null ? videosTabParams : "";
        this.shortsTabParams = shortsTabParams != null ? shortsTabParams : "";
        this.liveTabParams = liveTabParams != null ? liveTabParams : "";
    }
}
