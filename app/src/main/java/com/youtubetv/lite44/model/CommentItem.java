package com.youtubetv.lite44.model;

import java.io.Serializable;

public class CommentItem implements Serializable {
    private static final long serialVersionUID = 1L;

    public final String author;
    public final String publishedTime;
    public final String text;
    public final String likeCount;

    public CommentItem(String author, String publishedTime, String text, String likeCount) {
        this.author = author != null ? author.trim() : "";
        this.publishedTime = publishedTime != null ? publishedTime.trim() : "";
        this.text = text != null ? text.trim() : "";
        this.likeCount = likeCount != null ? likeCount.trim() : "";
    }
}
