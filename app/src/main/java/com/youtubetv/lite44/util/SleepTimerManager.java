package com.youtubetv.lite44.util;

import android.os.Handler;
import android.os.Looper;

import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Application-scoped sleep timer shared seamlessly across MainActivity and PlayerActivity.
 * Keeps a single source of truth so starting a timer on Home continues counting inside Player
 * (and vice versa) without duplicate handlers or drift.
 */
public final class SleepTimerManager {

    public interface Listener {
        void onSleepTimerUpdated(boolean active, long remainingMs);
        void onSleepTimerExpired();
    }

    private static volatile SleepTimerManager instance;

    private final Handler mainHandler;
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private volatile long endTimeMs = 0L;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            long end = endTimeMs;
            if (end <= 0L) {
                return;
            }
            long remaining = end - System.currentTimeMillis();
            if (remaining <= 0L) {
                endTimeMs = 0L;
                for (Listener l : listeners) {
                    l.onSleepTimerUpdated(false, 0L);
                    l.onSleepTimerExpired();
                }
                return;
            }
            for (Listener l : listeners) {
                l.onSleepTimerUpdated(true, remaining);
            }
            long nextDelay = remaining <= 60_000L ? 1_000L : 10_000L;
            mainHandler.postDelayed(this, nextDelay);
        }
    };

    private SleepTimerManager() {
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public static SleepTimerManager getInstance() {
        if (instance == null) {
            synchronized (SleepTimerManager.class) {
                if (instance == null) {
                    instance = new SleepTimerManager();
                }
            }
        }
        return instance;
    }

    public void startMinutes(int minutes) {
        if (minutes <= 0) {
            cancel();
            return;
        }
        endTimeMs = System.currentTimeMillis() + (minutes * 60_000L);
        mainHandler.removeCallbacks(tickRunnable);
        long remaining = getRemainingMs();
        for (Listener l : listeners) {
            l.onSleepTimerUpdated(true, remaining);
        }
        mainHandler.postDelayed(tickRunnable, remaining <= 60_000L ? 1_000L : 10_000L);
    }

    public void cancel() {
        endTimeMs = 0L;
        mainHandler.removeCallbacks(tickRunnable);
        for (Listener l : listeners) {
            l.onSleepTimerUpdated(false, 0L);
        }
    }

    public boolean isActive() {
        return getRemainingMs() > 0L;
    }

    public long getRemainingMs() {
        long end = endTimeMs;
        if (end <= 0L) {
            return 0L;
        }
        long diff = end - System.currentTimeMillis();
        return diff > 0L ? diff : 0L;
    }

    public String formatRemainingShort() {
        return formatRemainingShort(getRemainingMs());
    }

    public void addListener(Listener listener) {
        if (listener == null) {
            return;
        }
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
        long rem = getRemainingMs();
        listener.onSleepTimerUpdated(rem > 0L, rem);
    }

    public void removeListener(Listener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    /**
     * Pure JVM-testable short badge formatting (e.g. "45s", "15p", "1h30p").
     */
    public static String formatRemainingShort(long remainingMs) {
        if (remainingMs <= 0L) {
            return "";
        }
        long totalSeconds = (remainingMs + 999L) / 1000L;
        if (totalSeconds < 60L) {
            return totalSeconds + "s";
        }
        long totalMinutes = (remainingMs + 59_999L) / 60_000L;
        if (totalMinutes < 60L) {
            return totalMinutes + "p";
        }
        long hours = totalMinutes / 60L;
        long mins = totalMinutes % 60L;
        if (mins == 0L) {
            return hours + "h";
        }
        return String.format(Locale.US, "%dh%02dp", hours, mins);
    }
}
