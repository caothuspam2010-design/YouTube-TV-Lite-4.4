package com.youtubetv.lite44.player;

import com.youtubetv.lite44.model.VideoChapter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure JVM-testable Video Chapters helper: parses description timestamps as fallback when
 * macroMarkers are omitted, resolves the currently active chapter, and navigates prev/next chapters.
 */
public final class ChapterController {
    private static final Pattern TIMESTAMP_LINE_PATTERN = Pattern.compile(
            "(?:^|\\s|\\()((?:\\d{1,2}:)?\\d{1,2}:\\d{2})(?:\\)|\\s*[-–—:|]?\\s+)(.+)");

    private final List<VideoChapter> chapters = new ArrayList<>();

    public void setChapters(List<VideoChapter> list) {
        chapters.clear();
        if (list != null) {
            chapters.addAll(list);
            Collections.sort(chapters, new Comparator<VideoChapter>() {
                @Override
                public int compare(VideoChapter a, VideoChapter b) {
                    return Long.compare(a.startMs, b.startMs);
                }
            });
        }
    }

    public void clear() {
        chapters.clear();
    }

    public List<VideoChapter> getChapters() {
        return Collections.unmodifiableList(chapters);
    }

    public boolean hasChapters() {
        return chapters.size() >= 2;
    }

    public int findActiveChapterIndex(long positionMs) {
        if (chapters.isEmpty() || positionMs < 0L) {
            return -1;
        }
        int active = -1;
        for (int i = 0; i < chapters.size(); i++) {
            if (positionMs >= chapters.get(i).startMs) {
                active = i;
            } else {
                break;
            }
        }
        return active;
    }

    public VideoChapter getActiveChapter(long positionMs) {
        int idx = findActiveChapterIndex(positionMs);
        return (idx >= 0 && idx < chapters.size()) ? chapters.get(idx) : null;
    }

    public long getNextChapterStartMs(long positionMs) {
        int idx = findActiveChapterIndex(positionMs);
        if (idx >= 0 && idx + 1 < chapters.size()) {
            return chapters.get(idx + 1).startMs;
        }
        return -1L;
    }

    public long getPreviousChapterStartMs(long positionMs) {
        int idx = findActiveChapterIndex(positionMs);
        if (idx < 0) return -1L;
        VideoChapter cur = chapters.get(idx);
        if (positionMs - cur.startMs > 3000L || idx == 0) {
            return cur.startMs;
        }
        return chapters.get(idx - 1).startMs;
    }

    public static long parseTimestampToMs(String ts) {
        if (ts == null || ts.trim().isEmpty()) {
            return -1L;
        }
        String[] parts = ts.trim().split(":");
        try {
            if (parts.length == 2) {
                long m = Long.parseLong(parts[0]);
                long s = Long.parseLong(parts[1]);
                if (s >= 60) return -1L;
                return (m * 60L + s) * 1000L;
            } else if (parts.length == 3) {
                long h = Long.parseLong(parts[0]);
                long m = Long.parseLong(parts[1]);
                long s = Long.parseLong(parts[2]);
                if (m >= 60 || s >= 60) return -1L;
                return (h * 3600L + m * 60L + s) * 1000L;
            }
        } catch (NumberFormatException ignored) {
        }
        return -1L;
    }

    /**
     * Parses YouTube description chapter lines (e.g. "0:00 Intro", "02:15 Chorus", "1:04:00 Finale").
     * Requires at least 2 valid monotonically increasing timestamps to qualify as chapters.
     */
    public static List<VideoChapter> parseChaptersFromDescription(String description) {
        List<VideoChapter> parsed = new ArrayList<>();
        if (description == null || description.trim().isEmpty()) {
            return parsed;
        }
        String[] lines = description.split("\\r?\\n");
        long lastStart = -1L;
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.length() > 160) continue;
            Matcher m = TIMESTAMP_LINE_PATTERN.matcher(line);
            if (m.find()) {
                long ms = parseTimestampToMs(m.group(1));
                String title = m.group(2) != null ? m.group(2).replaceFirst("^[-–—:|\\s]+", "").trim() : "";
                if (ms >= 0L && !title.isEmpty() && ms > lastStart) {
                    parsed.add(new VideoChapter(title, ms, ""));
                    lastStart = ms;
                }
            }
        }
        return parsed.size() >= 2 ? parsed : Collections.<VideoChapter>emptyList();
    }
}
