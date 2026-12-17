package com.youtubetv.lite44.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;

import com.youtubetv.lite44.model.ChannelItem;
import com.youtubetv.lite44.model.VideoItem;

import java.util.ArrayList;
import java.util.List;

public class HistoryDbHelper extends SQLiteOpenHelper {
    private static final String TAG = "HistoryDbHelper";
    private static final String DATABASE_NAME = "youtubetv_lite.db";
    private static final int DATABASE_VERSION = 6;
    private static final int MAX_HISTORY_ROWS = 500;

    public static final String TABLE_HISTORY = "watch_history";
    public static final String COL_ID = "id";
    public static final String COL_VIDEO_ID = "video_id";
    public static final String COL_TITLE = "title";
    public static final String COL_CHANNEL_TITLE = "channel_title";
    public static final String COL_CHANNEL_ID = "channel_id";
    public static final String COL_THUMBNAIL_URL = "thumbnail_url";
    public static final String COL_DURATION = "duration";
    public static final String COL_VIEW_COUNT = "view_count";
    public static final String COL_CHANNEL_AVATAR = "channel_avatar_url";
    public static final String COL_PUBLISHED_TIME = "published_time";
    public static final String COL_WATCH_COUNT = "watch_count";
    public static final String COL_LAST_WATCHED_AT = "last_watched_at";
    public static final String COL_POSITION_MS = "position_ms";
    public static final String COL_DURATION_MS = "duration_ms";

    public static final String TABLE_FAVORITES = "favorites";
    public static final String TABLE_WATCH_LATER = "watch_later";
    public static final String TABLE_SUBSCRIPTIONS = "subscriptions";
    public static final String COL_FAV_ADDED_AT = "added_at";
    public static final String COL_SUBSCRIBER_COUNT = "subscriber_count";
    public static final String COL_SUBSCRIBED_AT = "subscribed_at";

    private static HistoryDbHelper instance;

    public static synchronized HistoryDbHelper getInstance(Context context) {
        if (instance == null) {
            instance = new HistoryDbHelper(context.getApplicationContext());
        }
        return instance;
    }

    private HistoryDbHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
        try {
            setWriteAheadLoggingEnabled(true);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createHistoryTable = "CREATE TABLE IF NOT EXISTS " + TABLE_HISTORY + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_VIDEO_ID + " TEXT UNIQUE, "
                + COL_TITLE + " TEXT, "
                + COL_CHANNEL_TITLE + " TEXT, "
                + COL_CHANNEL_ID + " TEXT DEFAULT '', "
                + COL_THUMBNAIL_URL + " TEXT, "
                + COL_DURATION + " TEXT, "
                + COL_VIEW_COUNT + " TEXT, "
                + COL_CHANNEL_AVATAR + " TEXT DEFAULT '', "
                + COL_PUBLISHED_TIME + " TEXT DEFAULT '', "
                + COL_WATCH_COUNT + " INTEGER DEFAULT 1, "
                + COL_LAST_WATCHED_AT + " INTEGER, "
                + COL_POSITION_MS + " INTEGER DEFAULT 0, "
                + COL_DURATION_MS + " INTEGER DEFAULT 0);";
        db.execSQL(createHistoryTable);

        String createFavTable = "CREATE TABLE IF NOT EXISTS " + TABLE_FAVORITES + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_VIDEO_ID + " TEXT UNIQUE, "
                + COL_TITLE + " TEXT, "
                + COL_CHANNEL_TITLE + " TEXT, "
                + COL_CHANNEL_ID + " TEXT DEFAULT '', "
                + COL_THUMBNAIL_URL + " TEXT, "
                + COL_DURATION + " TEXT, "
                + COL_VIEW_COUNT + " TEXT, "
                + COL_CHANNEL_AVATAR + " TEXT DEFAULT '', "
                + COL_PUBLISHED_TIME + " TEXT DEFAULT '', "
                + COL_FAV_ADDED_AT + " INTEGER);";
        db.execSQL(createFavTable);
        createWatchLaterTable(db);
        createSubscriptionsTable(db);
        createIndexes(db);
    }

    private void createWatchLaterTable(SQLiteDatabase db) {
        String createWatchLater = "CREATE TABLE IF NOT EXISTS " + TABLE_WATCH_LATER + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_VIDEO_ID + " TEXT UNIQUE, "
                + COL_TITLE + " TEXT, "
                + COL_CHANNEL_TITLE + " TEXT, "
                + COL_CHANNEL_ID + " TEXT DEFAULT '', "
                + COL_THUMBNAIL_URL + " TEXT, "
                + COL_DURATION + " TEXT, "
                + COL_VIEW_COUNT + " TEXT, "
                + COL_CHANNEL_AVATAR + " TEXT DEFAULT '', "
                + COL_PUBLISHED_TIME + " TEXT DEFAULT '', "
                + COL_FAV_ADDED_AT + " INTEGER);";
        db.execSQL(createWatchLater);
    }

    private void createSubscriptionsTable(SQLiteDatabase db) {
        String createSubs = "CREATE TABLE IF NOT EXISTS " + TABLE_SUBSCRIPTIONS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_CHANNEL_ID + " TEXT UNIQUE, "
                + COL_CHANNEL_TITLE + " TEXT, "
                + COL_CHANNEL_AVATAR + " TEXT DEFAULT '', "
                + COL_SUBSCRIBER_COUNT + " TEXT DEFAULT '', "
                + COL_SUBSCRIBED_AT + " INTEGER);";
        db.execSQL(createSubs);
    }

    private void createIndexes(SQLiteDatabase db) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_last_watched ON "
                + TABLE_HISTORY + " (" + COL_LAST_WATCHED_AT + " DESC)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_channel ON "
                + TABLE_HISTORY + " (" + COL_CHANNEL_TITLE + ")");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_favorites_added ON "
                + TABLE_FAVORITES + " (" + COL_FAV_ADDED_AT + " DESC)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_watch_later_added ON "
                + TABLE_WATCH_LATER + " (" + COL_FAV_ADDED_AT + " DESC)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_subscriptions_added ON "
                + TABLE_SUBSCRIPTIONS + " (" + COL_SUBSCRIBED_AT + " DESC)");
    }

    private boolean hasColumn(SQLiteDatabase db, String table, String column) {
        Cursor c = null;
        try {
            c = db.rawQuery("PRAGMA table_info(" + table + ")", null);
            if (c != null) {
                int nameIdx = c.getColumnIndex("name");
                while (c.moveToNext()) {
                    if (nameIdx >= 0 && column.equalsIgnoreCase(c.getString(nameIdx))) {
                        return true;
                    }
                }
            }
        } finally {
            if (c != null) c.close();
        }
        return false;
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            String createFavTable = "CREATE TABLE IF NOT EXISTS " + TABLE_FAVORITES + " ("
                    + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + COL_VIDEO_ID + " TEXT UNIQUE, "
                    + COL_TITLE + " TEXT, "
                    + COL_CHANNEL_TITLE + " TEXT, "
                    + COL_THUMBNAIL_URL + " TEXT, "
                    + COL_DURATION + " TEXT, "
                    + COL_VIEW_COUNT + " TEXT, "
                    + COL_FAV_ADDED_AT + " INTEGER);";
            db.execSQL(createFavTable);
        }
        if (oldVersion < 3) {
            if (!hasColumn(db, TABLE_HISTORY, COL_POSITION_MS)) {
                db.execSQL("ALTER TABLE " + TABLE_HISTORY + " ADD COLUMN " + COL_POSITION_MS + " INTEGER DEFAULT 0");
            }
            if (!hasColumn(db, TABLE_HISTORY, COL_DURATION_MS)) {
                db.execSQL("ALTER TABLE " + TABLE_HISTORY + " ADD COLUMN " + COL_DURATION_MS + " INTEGER DEFAULT 0");
            }
        }
        if (oldVersion < 4) {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_last_watched ON "
                    + TABLE_HISTORY + " (" + COL_LAST_WATCHED_AT + " DESC)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_channel ON "
                    + TABLE_HISTORY + " (" + COL_CHANNEL_TITLE + ")");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_favorites_added ON "
                    + TABLE_FAVORITES + " (" + COL_FAV_ADDED_AT + " DESC)");
        }
        if (oldVersion < 5) {
            if (!hasColumn(db, TABLE_HISTORY, COL_CHANNEL_AVATAR)) {
                db.execSQL("ALTER TABLE " + TABLE_HISTORY + " ADD COLUMN " + COL_CHANNEL_AVATAR + " TEXT DEFAULT ''");
            }
            if (!hasColumn(db, TABLE_HISTORY, COL_PUBLISHED_TIME)) {
                db.execSQL("ALTER TABLE " + TABLE_HISTORY + " ADD COLUMN " + COL_PUBLISHED_TIME + " TEXT DEFAULT ''");
            }
            if (!hasColumn(db, TABLE_FAVORITES, COL_CHANNEL_AVATAR)) {
                db.execSQL("ALTER TABLE " + TABLE_FAVORITES + " ADD COLUMN " + COL_CHANNEL_AVATAR + " TEXT DEFAULT ''");
            }
            if (!hasColumn(db, TABLE_FAVORITES, COL_PUBLISHED_TIME)) {
                db.execSQL("ALTER TABLE " + TABLE_FAVORITES + " ADD COLUMN " + COL_PUBLISHED_TIME + " TEXT DEFAULT ''");
            }
            createWatchLaterTable(db);
        }
        if (oldVersion < 6) {
            if (!hasColumn(db, TABLE_HISTORY, COL_CHANNEL_ID)) {
                db.execSQL("ALTER TABLE " + TABLE_HISTORY + " ADD COLUMN " + COL_CHANNEL_ID + " TEXT DEFAULT ''");
            }
            if (!hasColumn(db, TABLE_FAVORITES, COL_CHANNEL_ID)) {
                db.execSQL("ALTER TABLE " + TABLE_FAVORITES + " ADD COLUMN " + COL_CHANNEL_ID + " TEXT DEFAULT ''");
            }
            if (!hasColumn(db, TABLE_WATCH_LATER, COL_CHANNEL_ID)) {
                db.execSQL("ALTER TABLE " + TABLE_WATCH_LATER + " ADD COLUMN " + COL_CHANNEL_ID + " TEXT DEFAULT ''");
            }
            createSubscriptionsTable(db);
            createIndexes(db);
        }
    }

    /**
     * Record a watched video into database.
     * Updates watch count and timestamp if already watched.
     */
    public synchronized void recordWatch(VideoItem item) {
        if (item == null || item.getVideoId().isEmpty()) return;

        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getWritableDatabase();
            cursor = db.query(TABLE_HISTORY,
                    new String[]{COL_WATCH_COUNT},
                    COL_VIDEO_ID + "=?",
                    new String[]{item.getVideoId()},
                    null, null, null);

            long currentTime = System.currentTimeMillis();
            ContentValues values = new ContentValues();
            values.put(COL_TITLE, item.getTitle());
            values.put(COL_CHANNEL_TITLE, item.getChannelTitle());
            values.put(COL_CHANNEL_ID, item.getChannelId());
            values.put(COL_THUMBNAIL_URL, item.getThumbnailUrl());
            values.put(COL_DURATION, item.getDuration());
            values.put(COL_VIEW_COUNT, item.getViewCount());
            values.put(COL_CHANNEL_AVATAR, item.getChannelAvatarUrl());
            values.put(COL_PUBLISHED_TIME, item.getPublishedTime());
            values.put(COL_LAST_WATCHED_AT, currentTime);

            if (cursor != null && cursor.moveToFirst()) {
                int currentWatchCount = cursor.getInt(0);
                values.put(COL_WATCH_COUNT, currentWatchCount + 1);
                db.update(TABLE_HISTORY, values, COL_VIDEO_ID + "=?", new String[]{item.getVideoId()});
                Log.d(TAG, "Updated watch history: " + item.getTitle() + " (Watches: " + (currentWatchCount + 1) + ")");
            } else {
                values.put(COL_VIDEO_ID, item.getVideoId());
                values.put(COL_WATCH_COUNT, 1);
                db.insertWithOnConflict(TABLE_HISTORY, null, values, SQLiteDatabase.CONFLICT_REPLACE);
                Log.d(TAG, "Inserted new watch history: " + item.getTitle());
                db.execSQL("DELETE FROM " + TABLE_HISTORY + " WHERE " + COL_ID + " NOT IN ("
                        + "SELECT " + COL_ID + " FROM " + TABLE_HISTORY
                        + " ORDER BY " + COL_LAST_WATCHED_AT + " DESC LIMIT " + MAX_HISTORY_ROWS + ")");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error recording watch history", e);
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    /**
     * Get list of recently watched videos.
     */
    public synchronized List<VideoItem> getWatchHistory(int limit) {
        List<VideoItem> list = new ArrayList<>();
        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getReadableDatabase();
            cursor = db.query(TABLE_HISTORY,
                    new String[]{COL_VIDEO_ID, COL_TITLE, COL_CHANNEL_TITLE, COL_THUMBNAIL_URL, COL_DURATION, COL_VIEW_COUNT, COL_CHANNEL_AVATAR, COL_PUBLISHED_TIME, COL_CHANNEL_ID},
                    null, null, null, null,
                    COL_LAST_WATCHED_AT + " DESC",
                    String.valueOf(limit));

            if (cursor != null && cursor.moveToFirst()) {
                do {
                    list.add(new VideoItem(
                            cursor.getString(0), cursor.getString(1), cursor.getString(3),
                            cursor.getString(2), cursor.getString(4), cursor.getString(5),
                            cursor.getString(6), cursor.getString(7), cursor.getString(8)));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying watch history", e);
        } finally {
            if (cursor != null) cursor.close();
        }
        return list;
    }

    /**
     * Get top channels most watched by user.
     */
    public synchronized List<String> getTopChannels(int limit) {
        List<String> channels = new ArrayList<>();
        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getReadableDatabase();
            String query = "SELECT " + COL_CHANNEL_TITLE + ", SUM(" + COL_WATCH_COUNT + ") as total_watches "
                    + "FROM " + TABLE_HISTORY + " "
                    + "WHERE " + COL_CHANNEL_TITLE + " IS NOT NULL AND " + COL_CHANNEL_TITLE + " != '' "
                    + "GROUP BY " + COL_CHANNEL_TITLE + " "
                    + "ORDER BY total_watches DESC, MAX(" + COL_LAST_WATCHED_AT + ") DESC "
                    + "LIMIT " + limit;

            cursor = db.rawQuery(query, null);
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    String channel = cursor.getString(0);
                    if (channel != null && !channel.trim().isEmpty()) {
                        channels.add(channel.trim());
                    }
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            Log.e(TAG, "Error getting top channels", e);
        } finally {
            if (cursor != null) cursor.close();
        }
        return channels;
    }

    /**
     * Get recent video titles to extract topics and keywords.
     */
    public synchronized List<String> getRecentTitles(int limit) {
        List<String> titles = new ArrayList<>();
        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getReadableDatabase();
            cursor = db.query(TABLE_HISTORY,
                    new String[]{COL_TITLE},
                    null, null, null, null,
                    COL_LAST_WATCHED_AT + " DESC",
                    String.valueOf(limit));

            if (cursor != null && cursor.moveToFirst()) {
                do {
                    String title = cursor.getString(0);
                    if (title != null && !title.trim().isEmpty()) {
                        titles.add(title.trim());
                    }
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            Log.e(TAG, "Error getting recent titles", e);
        } finally {
            if (cursor != null) cursor.close();
        }
        return titles;
    }

    /**
     * Total number of watched items in database.
     */
    public synchronized int getTotalWatchedCount() {
        int count = 0;
        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getReadableDatabase();
            cursor = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_HISTORY, null);
            if (cursor != null && cursor.moveToFirst()) {
                count = cursor.getInt(0);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error counting watch history", e);
        } finally {
            if (cursor != null) cursor.close();
        }
        return count;
    }

    /**
     * Clear all watch history.
     */
    public synchronized void clearHistory() {
        try {
            SQLiteDatabase db = this.getWritableDatabase();
            db.delete(TABLE_HISTORY, null, null);
            Log.d(TAG, "Watch history cleared");
        } catch (Exception e) {
            Log.e(TAG, "Error clearing watch history", e);
        }
    }

    public synchronized void removeFromHistory(String videoId) {
        if (videoId == null || videoId.isEmpty()) return;
        try {
            SQLiteDatabase db = this.getWritableDatabase();
            db.delete(TABLE_HISTORY, COL_VIDEO_ID + "=?", new String[]{videoId});
        } catch (Exception e) {
            Log.e(TAG, "Error removing history entry", e);
        }
    }

    /**
     * Check if a video is bookmarked as Favorite.
     */
    public synchronized boolean isFavorite(String videoId) {
        if (videoId == null || videoId.isEmpty()) return false;
        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getReadableDatabase();
            cursor = db.query(TABLE_FAVORITES,
                    new String[]{COL_VIDEO_ID},
                    COL_VIDEO_ID + "=?",
                    new String[]{videoId},
                    null, null, null);
            return cursor != null && cursor.moveToFirst();
        } catch (Exception e) {
            Log.e(TAG, "Error checking favorite", e);
            return false;
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    /**
     * Toggle favorite status. Returns true if added, false if removed.
     */
    public synchronized boolean toggleFavorite(VideoItem item) {
        if (item == null || item.getVideoId().isEmpty()) return false;
        if (isFavorite(item.getVideoId())) {
            removeFavorite(item.getVideoId());
            return false;
        } else {
            addFavorite(item);
            return true;
        }
    }

    /**
     * Add a video to Favorites.
     */
    public synchronized void addFavorite(VideoItem item) {
        if (item == null || item.getVideoId().isEmpty()) return;
        try {
            SQLiteDatabase db = this.getWritableDatabase();
            ContentValues values = new ContentValues();
            values.put(COL_VIDEO_ID, item.getVideoId());
            values.put(COL_TITLE, item.getTitle());
            values.put(COL_CHANNEL_TITLE, item.getChannelTitle());
            values.put(COL_CHANNEL_ID, item.getChannelId());
            values.put(COL_THUMBNAIL_URL, item.getThumbnailUrl());
            values.put(COL_DURATION, item.getDuration());
            values.put(COL_VIEW_COUNT, item.getViewCount());
            values.put(COL_CHANNEL_AVATAR, item.getChannelAvatarUrl());
            values.put(COL_PUBLISHED_TIME, item.getPublishedTime());
            values.put(COL_FAV_ADDED_AT, System.currentTimeMillis());
            db.insertWithOnConflict(TABLE_FAVORITES, null, values, SQLiteDatabase.CONFLICT_REPLACE);
            Log.d(TAG, "Added favorite: " + item.getTitle());
        } catch (Exception e) {
            Log.e(TAG, "Error adding favorite", e);
        }
    }

    /**
     * Remove a video from Favorites.
     */
    public synchronized void removeFavorite(String videoId) {
        if (videoId == null || videoId.isEmpty()) return;
        try {
            SQLiteDatabase db = this.getWritableDatabase();
            db.delete(TABLE_FAVORITES, COL_VIDEO_ID + "=?", new String[]{videoId});
            Log.d(TAG, "Removed favorite: " + videoId);
        } catch (Exception e) {
            Log.e(TAG, "Error removing favorite", e);
        }
    }

    /**
     * Get list of favorite videos.
     */
    public synchronized List<VideoItem> getFavorites(int limit) {
        List<VideoItem> list = new ArrayList<>();
        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getReadableDatabase();
            cursor = db.query(TABLE_FAVORITES,
                    new String[]{COL_VIDEO_ID, COL_TITLE, COL_CHANNEL_TITLE, COL_THUMBNAIL_URL, COL_DURATION, COL_VIEW_COUNT, COL_CHANNEL_AVATAR, COL_PUBLISHED_TIME, COL_CHANNEL_ID},
                    null, null, null, null,
                    COL_FAV_ADDED_AT + " DESC",
                    String.valueOf(limit));

            if (cursor != null && cursor.moveToFirst()) {
                do {
                    list.add(new VideoItem(
                            cursor.getString(0), cursor.getString(1), cursor.getString(3),
                            cursor.getString(2), cursor.getString(4), cursor.getString(5),
                            cursor.getString(6), cursor.getString(7), cursor.getString(8)));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying favorites", e);
        } finally {
            if (cursor != null) cursor.close();
        }
        return list;
    }

    /**
     * Clear all favorites.
     */
    public synchronized void clearFavorites() {
        try {
            SQLiteDatabase db = this.getWritableDatabase();
            db.delete(TABLE_FAVORITES, null, null);
            Log.d(TAG, "Favorites cleared");
        } catch (Exception e) {
            Log.e(TAG, "Error clearing favorites", e);
        }
    }

    public synchronized boolean isWatchLater(String videoId) {
        if (videoId == null || videoId.isEmpty()) return false;
        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getReadableDatabase();
            cursor = db.query(TABLE_WATCH_LATER,
                    new String[]{COL_VIDEO_ID},
                    COL_VIDEO_ID + "=?",
                    new String[]{videoId},
                    null, null, null);
            return cursor != null && cursor.moveToFirst();
        } catch (Exception e) {
            Log.e(TAG, "Error checking watch later", e);
            return false;
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    public synchronized boolean toggleWatchLater(VideoItem item) {
        if (item == null || item.getVideoId().isEmpty()) return false;
        if (isWatchLater(item.getVideoId())) {
            removeWatchLater(item.getVideoId());
            return false;
        } else {
            addWatchLater(item);
            return true;
        }
    }

    public synchronized void addWatchLater(VideoItem item) {
        if (item == null || item.getVideoId().isEmpty()) return;
        try {
            SQLiteDatabase db = this.getWritableDatabase();
            ContentValues values = new ContentValues();
            values.put(COL_VIDEO_ID, item.getVideoId());
            values.put(COL_TITLE, item.getTitle());
            values.put(COL_CHANNEL_TITLE, item.getChannelTitle());
            values.put(COL_CHANNEL_ID, item.getChannelId());
            values.put(COL_THUMBNAIL_URL, item.getThumbnailUrl());
            values.put(COL_DURATION, item.getDuration());
            values.put(COL_VIEW_COUNT, item.getViewCount());
            values.put(COL_CHANNEL_AVATAR, item.getChannelAvatarUrl());
            values.put(COL_PUBLISHED_TIME, item.getPublishedTime());
            values.put(COL_FAV_ADDED_AT, System.currentTimeMillis());
            db.insertWithOnConflict(TABLE_WATCH_LATER, null, values, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Exception e) {
            Log.e(TAG, "Error adding watch later", e);
        }
    }

    public synchronized void removeWatchLater(String videoId) {
        if (videoId == null || videoId.isEmpty()) return;
        try {
            SQLiteDatabase db = this.getWritableDatabase();
            db.delete(TABLE_WATCH_LATER, COL_VIDEO_ID + "=?", new String[]{videoId});
        } catch (Exception e) {
            Log.e(TAG, "Error removing watch later", e);
        }
    }

    public synchronized List<VideoItem> getWatchLater(int limit) {
        List<VideoItem> list = new ArrayList<>();
        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getReadableDatabase();
            cursor = db.query(TABLE_WATCH_LATER,
                    new String[]{COL_VIDEO_ID, COL_TITLE, COL_CHANNEL_TITLE, COL_THUMBNAIL_URL, COL_DURATION, COL_VIEW_COUNT, COL_CHANNEL_AVATAR, COL_PUBLISHED_TIME, COL_CHANNEL_ID},
                    null, null, null, null,
                    COL_FAV_ADDED_AT + " DESC",
                    String.valueOf(limit));

            if (cursor != null && cursor.moveToFirst()) {
                do {
                    list.add(new VideoItem(
                            cursor.getString(0),
                            cursor.getString(1),
                            cursor.getString(3),
                            cursor.getString(2),
                            cursor.getString(4),
                            cursor.getString(5),
                            cursor.getString(6),
                            cursor.getString(7),
                            cursor.getString(8)
                    ));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying watch later", e);
        } finally {
            if (cursor != null) cursor.close();
        }
        return list;
    }

    public synchronized void clearWatchLater() {
        try {
            SQLiteDatabase db = this.getWritableDatabase();
            db.delete(TABLE_WATCH_LATER, null, null);
        } catch (Exception e) {
            Log.e(TAG, "Error clearing watch later", e);
        }
    }

    public synchronized boolean isSubscribed(String channelId) {
        if (channelId == null || channelId.trim().isEmpty()) return false;
        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getReadableDatabase();
            cursor = db.query(TABLE_SUBSCRIPTIONS,
                    new String[]{COL_CHANNEL_ID},
                    COL_CHANNEL_ID + "=?",
                    new String[]{channelId.trim()},
                    null, null, null);
            return cursor != null && cursor.moveToFirst();
        } catch (Exception e) {
            Log.e(TAG, "Error checking subscription", e);
            return false;
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    public synchronized boolean toggleSubscription(String channelId, String channelTitle, String avatarUrl, String subscriberCount) {
        if (channelId == null || channelId.trim().isEmpty()) return false;
        String cleanId = channelId.trim();
        if (isSubscribed(cleanId)) {
            removeSubscription(cleanId);
            return false;
        } else {
            addSubscription(cleanId, channelTitle, avatarUrl, subscriberCount);
            return true;
        }
    }

    public synchronized void addSubscription(String channelId, String channelTitle, String avatarUrl, String subscriberCount) {
        if (channelId == null || channelId.trim().isEmpty()) return;
        try {
            SQLiteDatabase db = this.getWritableDatabase();
            ContentValues values = new ContentValues();
            values.put(COL_CHANNEL_ID, channelId.trim());
            values.put(COL_CHANNEL_TITLE, channelTitle != null ? channelTitle.trim() : "");
            values.put(COL_CHANNEL_AVATAR, avatarUrl != null ? avatarUrl.trim() : "");
            values.put(COL_SUBSCRIBER_COUNT, subscriberCount != null ? subscriberCount.trim() : "");
            values.put(COL_SUBSCRIBED_AT, System.currentTimeMillis());
            db.insertWithOnConflict(TABLE_SUBSCRIPTIONS, null, values, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Exception e) {
            Log.e(TAG, "Error adding subscription", e);
        }
    }

    public synchronized void removeSubscription(String channelId) {
        if (channelId == null || channelId.trim().isEmpty()) return;
        try {
            SQLiteDatabase db = this.getWritableDatabase();
            db.delete(TABLE_SUBSCRIPTIONS, COL_CHANNEL_ID + "=?", new String[]{channelId.trim()});
        } catch (Exception e) {
            Log.e(TAG, "Error removing subscription", e);
        }
    }

    public synchronized List<ChannelItem> getSubscriptions(int limit) {
        List<ChannelItem> list = new ArrayList<>();
        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getReadableDatabase();
            cursor = db.query(TABLE_SUBSCRIPTIONS,
                    new String[]{COL_CHANNEL_ID, COL_CHANNEL_TITLE, COL_CHANNEL_AVATAR, COL_SUBSCRIBER_COUNT},
                    null, null, null, null,
                    COL_SUBSCRIBED_AT + " DESC",
                    String.valueOf(limit));
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    list.add(new ChannelItem(
                            cursor.getString(0),
                            cursor.getString(1),
                            cursor.getString(2),
                            cursor.getString(3)));
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying subscriptions", e);
        } finally {
            if (cursor != null) cursor.close();
        }
        return list;
    }

    public static int calculateWatchProgressPercent(long positionMs, long durationMs) {
        if (positionMs <= 2000L || durationMs <= 0L) {
            return 0;
        }
        int pct = (int) Math.round((positionMs * 100.0) / durationMs);
        if (pct < 2) {
            return 0;
        }
        return Math.min(100, pct);
    }

    public synchronized void savePlaybackPosition(String videoId, long positionMs, long durationMs) {
        if (videoId == null || videoId.isEmpty() || positionMs < 0L) {
            return;
        }
        try {
            SQLiteDatabase db = this.getWritableDatabase();
            ContentValues values = new ContentValues();
            values.put(COL_POSITION_MS, positionMs);
            if (durationMs > 0L) {
                values.put(COL_DURATION_MS, durationMs);
            }
            values.put(COL_LAST_WATCHED_AT, System.currentTimeMillis());
            db.update(TABLE_HISTORY, values, COL_VIDEO_ID + "=?", new String[]{videoId});
        } catch (Exception e) {
            Log.e(TAG, "Error saving playback position", e);
        }
    }

    public synchronized long getSavedPlaybackPosition(String videoId) {
        if (videoId == null || videoId.isEmpty()) {
            return 0L;
        }
        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getReadableDatabase();
            cursor = db.query(TABLE_HISTORY,
                    new String[]{COL_POSITION_MS, COL_DURATION_MS},
                    COL_VIDEO_ID + "=?",
                    new String[]{videoId},
                    null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                long pos = cursor.getLong(0);
                long dur = cursor.getLong(1);
                if (pos > 8000L && (dur <= 0L || pos < dur - 12000L)) {
                    return pos;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Error getting saved playback position: " + e.getMessage());
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return 0L;
    }

    public synchronized java.util.Map<String, Integer> getRecentWatchProgressMap() {
        java.util.Map<String, Integer> progressMap = new java.util.HashMap<>();
        Cursor cursor = null;
        try {
            SQLiteDatabase db = this.getReadableDatabase();
            cursor = db.query(TABLE_HISTORY,
                    new String[]{COL_VIDEO_ID, COL_POSITION_MS, COL_DURATION_MS},
                    COL_POSITION_MS + " > 0",
                    null, null, null,
                    COL_LAST_WATCHED_AT + " DESC",
                    "100");
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    String vid = cursor.getString(0);
                    int pct = calculateWatchProgressPercent(cursor.getLong(1), cursor.getLong(2));
                    if (vid != null && !vid.isEmpty() && pct > 0) {
                        progressMap.put(vid, pct);
                    }
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            Log.w(TAG, "Error getting recent watch progress map: " + e.getMessage());
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return progressMap;
    }
}
