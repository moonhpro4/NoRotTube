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

    private static final String[] SEED_CHANNELS = {
            // Arabic / MENA
            "\u0645\u063a\u0627\u0645\u0631\u0627\u062a \u0645\u0646\u0635\u0648\u0631|Mansour Adventures|Mansour's Adventures|Mansour Cartoon",
            "Spacetoon|\u0633\u0628\u064a\u0633\u062a\u0648\u0646",
            "MBC3|MBC 3|\u0625\u0645 \u0628\u064a \u0633\u064a 3|\u0627\u0645 \u0628\u064a \u0633\u064a 3",
            "Cartoon Network Arabic|\u0643\u0631\u062a\u0648\u0646 \u0646\u062a\u0648\u0631\u0643 \u0628\u0627\u0644\u0639\u0631\u0628\u064a\u0629",
            "Majid Kids TV|\u0642\u0646\u0627\u0629 \u0645\u0627\u062c\u062f|Majid Kids",
            "Bareem|\u0628\u0631\u064a\u0645",
            "Jeem TV|\u0642\u0646\u0627\u0629 \u062c\u064a\u0645",
            "The Fixies Arabic|\u0641\u064a\u0643\u0633\u064a\u0632|\u0627\u0644\u0641\u064a\u0643\u0633\u064a\u0632",
            // English
            "Super Wings|\u0633\u0648\u0628\u0631 \u0648\u064a\u0646\u062c\u0632",
            "The Fixies|Fixies",
            "Tom and Jerry|Tom & Jerry|\u062a\u0648\u0645 \u0648\u062c\u064a\u0631\u064a",
            "Jimmy Neutron|\u062c\u064a\u0645\u064a \u0646\u064a\u0648\u062a\u0631\u0648\u0646",
            "Cartoon Network",
            "Nickelodeon",
            "PBS Kids",
            "Boomerang"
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

    // ---- settings ----
    public int getVolumeCap() { return mPrefs.getInt("volume_cap", 100); }
    public void setVolumeCap(int percent) { mPrefs.edit().putInt("volume_cap", Math.max(0, Math.min(100, percent))).apply(); }
    public boolean isStrictWhitelist() { return mPrefs.getBoolean("strict_whitelist", true); }
    public void setStrictWhitelist(boolean v) { mPrefs.edit().putBoolean("strict_whitelist", v).apply(); }

    // ---- allowed channels ----
    public synchronized List<Channel> getAllowed() {
        if (mAllowed == null) {
            List<Channel> list = new ArrayList<>();
            String json = mPrefs.getString("allowed", null);
            if (json == null) {
                for (String s : SEED_CHANNELS) list.add(new Channel(s, "", false));
                mAllowed = list;
                saveAllowed();
            } else {
                try {
                    JSONArray a = new JSONArray(json);
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject o = a.getJSONObject(i);
                        list.add(new Channel(o.getString("name"), o.optString("id", ""), o.optBoolean("p", false)));
                    }
                } catch (Exception e) { /* ignore */ }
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
