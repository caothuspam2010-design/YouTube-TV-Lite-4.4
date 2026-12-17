package com.youtubetv.lite44.model;

import java.io.Serializable;

public class ChannelItem implements Serializable {
    private static final long serialVersionUID = 1L;

    public final String channelId;
    public final String title;
    public final String avatarUrl;
    public final String subscriberCount;

    public ChannelItem(String channelId, String title, String avatarUrl, String subscriberCount) {
        this.channelId = channelId != null ? channelId : "";
        this.title = title != null ? title : "";
        this.avatarUrl = avatarUrl != null ? avatarUrl : "";
        this.subscriberCount = subscriberCount != null ? subscriberCount : "";
    }
}
