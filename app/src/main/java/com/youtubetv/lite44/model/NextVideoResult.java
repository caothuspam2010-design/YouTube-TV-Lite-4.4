package com.youtubetv.lite44.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class NextVideoResult implements Serializable {
    private static final long serialVersionUID = 1L;

    public final List<VideoItem> relatedVideos;
    public final List<VideoChapter> chapters;
    public final List<CommentItem> topComments;
    public final String channelId;
    public final String channelTitle;
    public final String channelAvatarUrl;
    public final String subscriberCountText;
    public final String likeCountText;
    public final String description;

    public NextVideoResult(
            List<VideoItem> relatedVideos,
            List<VideoChapter> chapters,
            List<CommentItem> topComments,
            String channelId,
            String channelTitle,
            String channelAvatarUrl,
            String subscriberCountText,
            String likeCountText,
            String description) {
        this.relatedVideos = relatedVideos != null ? relatedVideos : new ArrayList<VideoItem>();
        this.chapters = chapters != null ? chapters : new ArrayList<VideoChapter>();
        this.topComments = topComments != null ? topComments : new ArrayList<CommentItem>();
        this.channelId = channelId != null ? channelId : "";
        this.channelTitle = channelTitle != null ? channelTitle : "";
        this.channelAvatarUrl = channelAvatarUrl != null ? channelAvatarUrl : "";
        this.subscriberCountText = subscriberCountText != null ? subscriberCountText : "";
        this.likeCountText = likeCountText != null ? likeCountText : "";
        this.description = description != null ? description : "";
    }
}
