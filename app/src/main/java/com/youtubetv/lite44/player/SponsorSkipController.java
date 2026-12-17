package com.youtubetv.lite44.player;

import com.youtubetv.lite44.model.SponsorSegment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure JVM-testable SponsorBlock playback segment coordinator.
 * Ensures each segment is auto-skipped at most once per video session so users who manually
 * rewind back into a segment are never trapped in an infinite skip loop.
 */
public final class SponsorSkipController {
    private final List<SponsorSegment> segments = new ArrayList<>();
    private final Set<String> skippedUuids = new HashSet<>();
    private boolean enabled = true;

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void reset() {
        segments.clear();
        skippedUuids.clear();
    }

    public void setSegments(List<SponsorSegment> newSegments) {
        segments.clear();
        skippedUuids.clear();
        if (newSegments != null) {
            segments.addAll(newSegments);
        }
    }

    public List<SponsorSegment> getSegments() {
        return Collections.unmodifiableList(segments);
    }

    /**
     * Checks if {@code positionMs} falls inside an unskipped SponsorBlock segment.
     * Marks the matched segment as skipped and returns it, or returns {@code null}.
     */
    public SponsorSegment checkAndConsumeSkip(long positionMs) {
        if (!enabled || segments.isEmpty() || positionMs < 0L) {
            return null;
        }
        for (SponsorSegment seg : segments) {
            if (positionMs >= seg.startMs && positionMs < seg.endMs - 500L) {
                String key = !seg.uuid.isEmpty() ? seg.uuid : (seg.category + "_" + seg.startMs);
                if (skippedUuids.add(key)) {
                    return seg;
                }
            }
        }
        return null;
    }
}
