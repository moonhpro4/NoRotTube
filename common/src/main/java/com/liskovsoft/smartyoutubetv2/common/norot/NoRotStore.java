package com.liskovsoft.smartyoutubetv2.common.norot;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Persistent settings of NoRot Tube: PIN hash, lockout, whitelist/blocklist, volume cap.
 * Lists are cached in memory because the content filter calls them for every video.
 */
public final class NoRotStore {
    private static NoRotStore sInstance;
    private final SharedPreferences mPrefs;

    private static final int SEED_VERSION = 5;

    // {aliases separated by '|' (first = display name), channelId or ""}
    private static final String[][] SEED_CHANNELS = {
            // Arabic / MENA
            {"Spacetoon|\u0633\u0628\u064a\u0633\u062a\u0648\u0646", "UCuQKih3Ac3NABADQKQdeV6A"},
            {"MBC3|MBC 3|\u0625\u0645 \u0628\u064a \u0633\u064a 3", "UC12YWO1LML5RFbf7dPvfJWA"},
            {"\u0645\u063a\u0627\u0645\u0631\u0627\u062a \u0645\u0646\u0635\u0648\u0631|Mansour Cartoon|mansourcartoon|@mansourcartoon", ""},
            {"Cartoon Network Arabic|Cartoon Network MENA|\u0643\u0631\u062a\u0648\u0646 \u0646\u062a\u0648\u0631\u0643 \u0628\u0627\u0644\u0639\u0631\u0628\u064a\u0629", "UCV_UnXMvco4uaqeMMBMWcxA"},
            {"Majid Kids|\u0642\u0646\u0627\u0629 \u0645\u0627\u062c\u062f|Majid Kids TV|@MajidKids", ""},
            {"The Fixies Arabic|\u0627\u0644\u0641\u064a\u0643\u0633\u064a\u0632|\u0641\u064a\u0643\u0633\u064a\u0632", "UCAfwGn6Xq-TscvdChnPrktQ"},
            // English
            {"The Adventures of Mansour|Mansour English|mansourcartoon english", "UCZdwpMSKYFHqdSdalJFr71Q"},
            {"Super Wings", "UCLvjR-bH8y_XUqjavoPGgYw"},
            {"The Fixies", "UCnRuuiSVqDF2EmoYS7yE6ZA"},
            {"WB Kids|Tom and Jerry|Tom & Jerry", "UC9trsD1jCTXXtN3xIOIU8gg"},
            {"Numberblocks|Number Blocks|@Numberblocks", ""}, // id is resolved from the handle
            {"Alphablocks|@officialalphablocks", ""},
            // Bluey (English + Arabic). Ids are pinned automatically on first launch (needs internet).
            {"Bluey|Bluey - Official Channel|@Bluey", ""},
            {"Bluey Arabic|Bluey - Arabic|Bluey \u0639\u0631\u0628\u064a|\u0628\u0644\u0648\u064a|@BlueyArabic", ""}
    };

    /** name = aliases separated by '|' (first alias is the display name); id = optional channel id; parent = added by parent */
    public static final class Channel {
        public final String name;
        public final String id;
        public final boolean parent;
        Channel(String name, String id, boolean parent) { this.name = name; this.id = id == null ? "" : id; this.parent = parent; }
        public String displayName() { int i = name.indexOf('|'); return i > 0 ? name.substring(0, i) : name; }
    }

    public static final class Blocked {
        public final String id;
        public final String title;
        Blocked(String id, String title) { this.id = id; this.title = title == null ? "" : title; }
    }

    private volatile List<Channel> mAllowed;
    private volatile List<Blocked> mBlockedVideos;
    private volatile List<Blocked> mBlockedChannels;

    public static synchronized NoRotStore instance(Context context) {
        if (sInstance == null) {
            sInstance = new NoRotStore(context.getApplicationContext());
        }
        return sInstance;
    }

    private NoRotStore(Context context) {
        mPrefs = context.getSharedPreferences("norot_store", Context.MODE_PRIVATE);
    }

    // ---- PIN / lockout ----
    public String getPinHash() { return mPrefs.getString("pin_hash", null); }
    public void setPinHash(String hash) { mPrefs.edit().putString("pin_hash", hash).apply(); }
    public int getFails() { return mPrefs.getInt("fails", 0); }
    public int incFails() { int f = getFails() + 1; mPrefs.edit().putInt("fails", f).apply(); return f; }
    public void resetFails() { mPrefs.edit().putInt("fails", 0).putLong("lock_until", 0).apply(); }
    public long getLockUntil() { return mPrefs.getLong("lock_until", 0); }
    public void setLockUntil(long t) { mPrefs.edit().putLong("lock_until", t).apply(); }

    // ---- hard app lock (set from the parent dashboard) ----
    public boolean isAppLocked() { return mPrefs.getBoolean("app_locked", false); }
    public void setAppLocked(boolean v) { mPrefs.edit().putBoolean("app_locked", v).apply(); }

    // ---- settings ----
    public int getVolumeCap() { return mPrefs.getInt("volume_cap", 100); }
    public void setVolumeCap(int percent) { mPrefs.edit().putInt("volume_cap", Math.max(0, Math.min(100, percent))).apply(); }
    public boolean isStrictWhitelist() { return mPrefs.getBoolean("strict_whitelist", true); }
    public void setStrictWhitelist(boolean v) { mPrefs.edit().putBoolean("strict_whitelist", v).apply(); }

    // ---- allowed channels ----
    public synchronized List<Channel> getAllowed() {
        if (mAllowed == null) {
            List<Channel> list = new ArrayList<>();
            List<Channel> parentAdded = new ArrayList<>();
            String json = mPrefs.getString("allowed", null);
            if (json != null) {
                try {
                    JSONArray a = new JSONArray(json);
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject o = a.getJSONObject(i);
                        Channel c = new Channel(o.getString("name"), o.optString("id", ""), o.optBoolean("p", false));
                        list.add(c);
                        if (c.parent) parentAdded.add(c);
                    }
                } catch (Exception e) { /* ignore */ }
            }
            if (json == null || mPrefs.getInt("seed_ver", 0) != SEED_VERSION) {
                // (re)seed default channels, keep what the parent added
                list = new ArrayList<>();
                for (String[] s : SEED_CHANNELS) list.add(new Channel(s[0], s[1], false));
                list.addAll(parentAdded);
                mAllowed = list;
                saveAllowed();
                mPrefs.edit().putInt("seed_ver", SEED_VERSION).apply();
            } else {
                mAllowed = list;
            }
        }
        return Collections.unmodifiableList(mAllowed);
    }

    private void saveAllowed() {
        try {
            JSONArray a = new JSONArray();
            for (Channel c : mAllowed) {
                a.put(new JSONObject().put("name", c.name).put("id", c.id).put("p", c.parent));
            }
            mPrefs.edit().putString("allowed", a.toString()).apply();
        } catch (Exception e) { /* ignore */ }
    }

    public synchronized void addAllowed(String name, String id) {
        getAllowed();
        List<Channel> n = new ArrayList<>(mAllowed);
        n.add(new Channel(name, id, true));
        mAllowed = n;
        saveAllowed();
    }

    /** Pins an approved channel (found by name) to its real channel id so lookalike names can't match it. */
    public synchronized void updateChannelId(String name, String id) {
        getAllowed();
        List<Channel> n = new ArrayList<>();
        for (Channel c : mAllowed) {
            n.add(c.name.equals(name) && c.id.isEmpty() ? new Channel(c.name, id, c.parent) : c);
        }
        mAllowed = n;
        saveAllowed();
    }

    public synchronized void removeAllowed(String name, String id) {
        getAllowed();
        List<Channel> n = new ArrayList<>();
        for (Channel c : mAllowed) {
            boolean same = c.name.equals(name) && c.id.equals(id == null ? "" : id);
            if (!same) n.add(c);
        }
        mAllowed = n;
        saveAllowed();
    }

    // ---- blocked videos / channels ----
    private List<Blocked> load(String key) {
        List<Blocked> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(mPrefs.getString(key, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                list.add(new Blocked(o.getString("id"), o.optString("t", "")));
            }
        } catch (Exception e) { /* ignore */ }
        return list;
    }

    private void save(String key, List<Blocked> list) {
        try {
            JSONArray a = new JSONArray();
            for (Blocked b : list) a.put(new JSONObject().put("id", b.id).put("t", b.title));
            mPrefs.edit().putString(key, a.toString()).apply();
        } catch (Exception e) { /* ignore */ }
    }

    public synchronized List<Blocked> getBlockedVideos() {
        if (mBlockedVideos == null) mBlockedVideos = load("blocked_videos");
        return Collections.unmodifiableList(mBlockedVideos);
    }

    public synchronized List<Blocked> getBlockedChannels() {
        if (mBlockedChannels == null) mBlockedChannels = load("blocked_channels");
        return Collections.unmodifiableList(mBlockedChannels);
    }

    public synchronized void blockVideo(String videoId, String title) {
        if (videoId == null || videoId.isEmpty() || isVideoBlocked(videoId)) return;
        List<Blocked> n = new ArrayList<>(getBlockedVideos());
        n.add(new Blocked(videoId, title));
        mBlockedVideos = n;
        save("blocked_videos", n);
    }

    public synchronized void unblockVideo(String videoId) {
        List<Blocked> n = new ArrayList<>();
        for (Blocked b : getBlockedVideos()) if (!b.id.equals(videoId)) n.add(b);
        mBlockedVideos = n;
        save("blocked_videos", n);
    }

    public synchronized void blockChannel(String idOrName, String title) {
        if (idOrName == null || idOrName.isEmpty()) return;
        List<Blocked> n = new ArrayList<>(getBlockedChannels());
        for (Blocked b : n) if (b.id.equals(idOrName)) return;
        n.add(new Blocked(idOrName, title));
        mBlockedChannels = n;
        save("blocked_channels", n);
    }

    public synchronized void unblockChannel(String idOrName) {
        List<Blocked> n = new ArrayList<>();
        for (Blocked b : getBlockedChannels()) if (!b.id.equals(idOrName)) n.add(b);
        mBlockedChannels = n;
        save("blocked_channels", n);
    }

    public boolean isVideoBlocked(String videoId) {
        if (videoId == null) return false;
        for (Blocked b : getBlockedVideos()) if (b.id.equals(videoId)) return true;
        return false;
    }

    public boolean isChannelBlocked(String channelId, String author) {
        for (Blocked b : getBlockedChannels()) {
            if ((channelId != null && b.id.equals(channelId)) || (author != null && b.id.equalsIgnoreCase(author))) return true;
        }
        return false;
    }
}
