package com.liskovsoft.smartyoutubetv2.common.norot;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Local SQLite log of everything watched in Kids Mode. */
public final class WatchHistoryDb extends SQLiteOpenHelper {
    private static WatchHistoryDb sInstance;

    public static final class Row {
        public String videoId, title, channel, thumb;
        public long ts, durationMs;
    }

    public static synchronized WatchHistoryDb instance(Context c) {
        if (sInstance == null) sInstance = new WatchHistoryDb(c.getApplicationContext());
        return sInstance;
    }

    private WatchHistoryDb(Context c) {
        super(c, "norot_watch.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE watch (id INTEGER PRIMARY KEY AUTOINCREMENT, video_id TEXT, title TEXT, channel TEXT, thumb TEXT, ts INTEGER, dur INTEGER)");
        db.execSQL("CREATE INDEX idx_watch_ts ON watch(ts)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int o, int n) {}

    public long insert(String videoId, String title, String channel, String thumb, long ts) {
        ContentValues v = new ContentValues();
        v.put("video_id", videoId);
        v.put("title", title == null ? "" : title);
        v.put("channel", channel == null ? "" : channel);
        v.put("thumb", thumb == null ? "" : thumb);
        v.put("ts", ts);
        v.put("dur", 0);
        return getWritableDatabase().insert("watch", null, v);
    }

    public void updateDuration(long rowId, long durMs) {
        if (rowId < 0) return;
        ContentValues v = new ContentValues();
        v.put("dur", durMs);
        getWritableDatabase().update("watch", v, "id=?", new String[]{String.valueOf(rowId)});
    }

    public List<Row> since(long sinceMs) {
        List<Row> rows = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT video_id,title,channel,thumb,ts,dur FROM watch WHERE ts>=? ORDER BY ts DESC LIMIT 1000",
                new String[]{String.valueOf(sinceMs)});
        try {
            while (c.moveToNext()) {
                Row r = new Row();
                r.videoId = c.getString(0);
                r.title = c.getString(1);
                r.channel = c.getString(2);
                r.thumb = c.getString(3);
                r.ts = c.getLong(4);
                r.durationMs = c.getLong(5);
                rows.add(r);
            }
        } finally {
            c.close();
        }
        return rows;
    }
}
