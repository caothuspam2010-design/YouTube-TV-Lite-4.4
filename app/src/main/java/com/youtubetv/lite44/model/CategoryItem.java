package com.youtubetv.lite44.model;

public class CategoryItem {
    private final String id;
    private final String title;
    private final String query;
    private final String iconEmoji;

    public CategoryItem(String id, String title, String query, String iconEmoji) {
        this.id = id;
        this.title = title;
        this.query = query;
        this.iconEmoji = iconEmoji;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getQuery() {
        return query;
    }

    public String getIconEmoji() {
        return iconEmoji;
    }
}
