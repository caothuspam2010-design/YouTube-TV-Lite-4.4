package com.youtubetv.lite44.model;

import java.io.Serializable;

public class CaptionTrack implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String languageCode;
    private final String name;
    private final String baseUrl;

    public CaptionTrack(String languageCode, String name, String baseUrl) {
        this.languageCode = languageCode != null ? languageCode : "";
        this.name = name != null ? name : "";
        this.baseUrl = baseUrl != null ? baseUrl : "";
    }

    public String getLanguageCode() {
        return languageCode;
    }

    public String getName() {
        return name;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    @Override
    public String toString() {
        return name;
    }
}

