package com.youtubetv.lite44.model;

import java.io.Serializable;

public class VideoItem implements Serializable {
    private static final long serialVersionUID = 1L;

    private String videoId;
    private String title;
    private String thumbnailUrl;
    private String channelTitle;
    private String duration;
    private String viewCount;
    private String channelAvatarUrl;
    private String publishedTime;
    private String channelId;

    public VideoItem() {
    }

    public VideoItem(String videoId, String title, String thumbnailUrl, String channelTitle, String duration, String viewCount) {
        this(videoId, title, thumbnailUrl, channelTitle, duration, viewCount, "", "", "");
    }

    public VideoItem(String videoId, String title, String thumbnailUrl, String channelTitle, String duration, String viewCount, String channelAvatarUrl, String publishedTime) {
        this(videoId, title, thumbnailUrl, channelTitle, duration, viewCount, channelAvatarUrl, publishedTime, "");
    }

    public VideoItem(String videoId, String title, String thumbnailUrl, String channelTitle, String duration, String viewCount, String channelAvatarUrl, String publishedTime, String channelId) {
        this.videoId = videoId;
        this.title = title;
        this.thumbnailUrl = thumbnailUrl;
        this.channelTitle = channelTitle;
        this.duration = duration;
        this.viewCount = viewCount;
        this.channelAvatarUrl = channelAvatarUrl;
        this.publishedTime = publishedTime;
        this.channelId = channelId;
    }

    public String getVideoId() {
        return videoId != null ? videoId : "";
    }

    public void setVideoId(String videoId) {
        this.videoId = videoId;
    }

    public String getTitle() {
        return title != null ? title : "";
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getThumbnailUrl() {
        return thumbnailUrl != null ? thumbnailUrl : "";
    }

    public void setThumbnailUrl(String thumbnailUrl) {
        this.thumbnailUrl = thumbnailUrl;
    }

    public String getChannelTitle() {
        return channelTitle != null ? channelTitle : "";
    }

    public void setChannelTitle(String channelTitle) {
        this.channelTitle = channelTitle;
    }

    public String getDuration() {
        return duration != null ? duration : "";
    }

    public void setDuration(String duration) {
        this.duration = duration;
    }

    public String getViewCount() {
        return viewCount != null ? viewCount : "";
    }

    public void setViewCount(String viewCount) {
        this.viewCount = viewCount;
    }

    public String getChannelAvatarUrl() {
        return channelAvatarUrl != null ? channelAvatarUrl : "";
    }

    public void setChannelAvatarUrl(String channelAvatarUrl) {
        this.channelAvatarUrl = channelAvatarUrl;
    }

    public String getPublishedTime() {
        return publishedTime != null ? publishedTime : "";
    }

    public void setPublishedTime(String publishedTime) {
        this.publishedTime = publishedTime;
    }

    public String getChannelId() {
        return channelId != null ? channelId : "";
    }

    public void setChannelId(String channelId) {
        this.channelId = channelId;
    }
}
