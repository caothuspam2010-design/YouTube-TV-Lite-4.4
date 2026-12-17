package com.youtubetv.lite44.model;

import java.io.Serializable;

public class SponsorSegment implements Serializable {
    private static final long serialVersionUID = 1L;

    public final long startMs;
    public final long endMs;
    public final String category;
    public final String uuid;

    public SponsorSegment(long startMs, long endMs, String category, String uuid) {
        this.startMs = Math.max(0L, startMs);
        this.endMs = Math.max(this.startMs, endMs);
        this.category = category != null ? category : "sponsor";
        this.uuid = uuid != null ? uuid : "";
    }

    public String getVietnameseCategoryLabel() {
        if ("sponsor".equals(category)) return "Quảng cáo tài trợ";
        if ("selfpromo".equals(category)) return "Tự quảng bá";
        if ("intro".equals(category)) return "Đoạn mở đầu (Intro)";
        if ("outro".equals(category)) return "Đoạn kết (Outro)";
        if ("interaction".equals(category)) return "Nhắc Like/Đăng ký";
        return "Đoạn bỏ qua";
    }
}
