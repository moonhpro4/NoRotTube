package com.liskovsoft.smartyoutubetv2.common.norot;

import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.SearchOptions;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.controller.ExoPlayerController;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import fi.iki.elonen.NanoHTTPD;

/**
 * Secret local parent dashboard on 0.0.0.0:6767 (open http://TV-IP:6767 from a phone on the same Wi-Fi).
 * Protected by the Parent PIN (default 0000) with the same wrong-guess cooldown as the TV.
 */
public final class ParentControlWebServer extends NanoHTTPD {
    private static ParentControlWebServer sInstance;

    private final Context mContext;
    private final Handler mMain = new Handler(Looper.getMainLooper());
    private final Map<String, Long> mTokens = new ConcurrentHashMap<>();
    private final SecureRandom mRandom = new SecureRandom();

    public static synchronized void startIfNeeded(Context context) {
        if (sInstance != null && sInstance.isAlive()) return;
        try {
            sInstance = new ParentControlWebServer(context.getApplicationContext());
            sInstance.start(10_000, true);
            sInstance.resolveMissingChannelIds();
            // keep the volume cap in sync when the mode flips (cap only applies in Kids Mode)
            KidsModeManager.instance(context).addListener(new KidsModeManager.Listener() {
                @Override public void onModeChanged(boolean parentMode) { ExoPlayerController.reapplyVolumeCap(); }
            });
        } catch (Exception e) {
            sInstance = null;
        }
    }

    private ParentControlWebServer(Context context) {
        super("0.0.0.0", NetUtils.PORT);
        mContext = context;
    }

    // ---------------------------------------------------------------- helpers

    private static Response json(Response.IStatus status, Object body) {
        Response r = newFixedLengthResponse(status, "application/json; charset=utf-8", String.valueOf(body));
        r.addHeader("Cache-Control", "no-store");
        return r;
    }

    private static Response ok(Object body) { return json(Response.Status.OK, body); }

    private static Response err(Response.IStatus s, String msg) {
        try { return json(s, new JSONObject().put("error", msg)); } catch (Exception e) { return json(s, "{}"); }
    }

    private JSONObject body(IHTTPSession s) throws Exception {
        Map<String, String> files = new HashMap<>();
        s.parseBody(files);
        String raw = files.get("postData");
        if (raw == null) {
            // a client that sent JSON with a form content-type: the JSON text ends up as a parameter name
            for (String key : s.getParms().keySet()) {
                if (key.trim().startsWith("{")) { raw = key; break; }
            }
        }
        return raw == null || raw.isEmpty() ? new JSONObject() : new JSONObject(raw);
    }

    private <T> T onMain(Callable<T> c) throws Exception {
        FutureTask<T> t = new FutureTask<>(c);
        mMain.post(t);
        return t.get(5, TimeUnit.SECONDS);
    }

    private void postMain(Runnable r) { mMain.post(r); }

    private boolean authed(IHTTPSession s) {
        String t = s.getHeaders().get("x-token");
        if (t == null) return false;
        Long exp = mTokens.get(t);
        if (exp == null) return false;
        if (exp < System.currentTimeMillis()) { mTokens.remove(t); return false; }
        return true;
    }

    private String newToken() {
        byte[] b = new byte[16];
        mRandom.nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        mTokens.put(sb.toString(), System.currentTimeMillis() + 12L * 3600_000L);
        return sb.toString();
    }

    private String readAsset(String name) throws Exception {
        InputStream in = mContext.getAssets().open(name);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    // ---------------------------------------------------------------- routing

    @Override
    public Response serve(IHTTPSession session) {
        String uri = session.getUri();
        try {
            if (!uri.startsWith("/api/")) {
                Response r = newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", readAsset("norot_dashboard.html"));
                r.addHeader("Cache-Control", "no-store");
                return r;
            }

            if ("/api/login".equals(uri)) return login(session);
            if (!authed(session)) return err(Response.Status.UNAUTHORIZED, "login required");

            switch (uri) {
                case "/api/status": return status();
                case "/api/volume": return volume(body(session));
                case "/api/tvvolume": return tvVolume(body(session));
                case "/api/transport": return transport(body(session));
                case "/api/mode": return mode(body(session));
                case "/api/pin": return changePin(body(session));
                case "/api/find": return find(session.getParms().get("q"));
                case "/api/crash": return crash(false);
                case "/api/crashclear": return crash(true);
                case "/api/applock": return appLock(body(session));
                case "/api/search": return search(session.getParms().get("q"), false);
                case "/api/channels": return search(session.getParms().get("q"), true);
                case "/api/play": return play(body(session));
                case "/api/history": return history();
                case "/api/lists": return lists();
                case "/api/block": return block(body(session), true);
                case "/api/unblock": return block(body(session), false);
                case "/api/allow": return allow(body(session), true);
                case "/api/disallow": return allow(body(session), false);
                case "/api/strict": return strict(body(session));
                default: return err(Response.Status.NOT_FOUND, "unknown endpoint");
            }
        } catch (Throwable e) {
            return err(Response.Status.INTERNAL_ERROR, String.valueOf(e.getMessage()));
        }
    }

    // ---------------------------------------------------------------- endpoints

    private Response login(IHTTPSession s) throws Exception {
        KidsModeManager km = KidsModeManager.instance(mContext);
        String pin = body(s).optString("pin", "");
        KidsModeManager.PinResult r = km.checkPin(pin);
        if (r == KidsModeManager.PinResult.OK) {
            return ok(new JSONObject().put("token", newToken()));
        }
        if (r == KidsModeManager.PinResult.LOCKED) {
            return json(Response.Status.FORBIDDEN, new JSONObject().put("error", "Too many tries").put("retryMs", km.getLockoutRemainingMs()));
        }
        return json(Response.Status.UNAUTHORIZED, new JSONObject().put("error", "Wrong PIN").put("attemptsLeft", km.getAttemptsLeftBeforeLock()));
    }

    private Response status() throws Exception {
        final NoRotStore store = NoRotStore.instance(mContext);
        JSONObject nowPlaying = onMain(new Callable<JSONObject>() {
            @Override
            public JSONObject call() throws Exception {
                PlaybackPresenter p = PlaybackPresenter.instance(mContext);
                PlaybackView view = p.getView();
                Video v = view != null ? view.getVideo() : null;
                if (v == null || v.videoId == null) return null;
                return new JSONObject()
                        .put("videoId", v.videoId)
                        .put("title", v.title == null ? "" : v.title)
                        .put("author", v.getAuthor() == null ? "" : v.getAuthor())
                        .put("thumb", "https://i.ytimg.com/vi/" + v.videoId + "/mqdefault.jpg")
                        .put("positionMs", view.getPositionMs())
                        .put("durationMs", view.getDurationMs())
                        .put("playing", view.isPlaying());
            }
        });
        KidsModeManager km = KidsModeManager.instance(mContext);
        JSONObject o = new JSONObject()
                .put("parentMode", km.isParentMode())
                .put("appLocked", km.isAppLocked())
                .put("volume", store.getVolumeCap())
                .put("tvVolume", getTvVolume())
                .put("strict", store.isStrictWhitelist())
                .put("url", NetUtils.getDashboardUrl());
        if (nowPlaying != null) o.put("nowPlaying", nowPlaying);
        return ok(o);
    }

    private int getTvVolume() {
        AudioManager am = (AudioManager) mContext.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return 0;
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        return max > 0 ? Math.round(am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max) : 0;
    }

    /** The TV / box's real media volume (what the remote's volume keys change). */
    private Response tvVolume(JSONObject b) throws Exception {
        int v = Math.max(0, Math.min(100, b.optInt("value", 50)));
        AudioManager am = (AudioManager) mContext.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return err(Response.Status.INTERNAL_ERROR, "no audio service");
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        try {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * max / 100f), 0);
        } catch (SecurityException e) {
            return err(Response.Status.FORBIDDEN, "This TV does not let apps change its volume");
        }
        return ok(new JSONObject().put("tvVolume", getTvVolume()));
    }

    private Response volume(JSONObject b) throws Exception {
        int v = Math.max(0, Math.min(100, b.optInt("value", 100)));
        NoRotStore.instance(mContext).setVolumeCap(v);
        postMain(new Runnable() { @Override public void run() { ExoPlayerController.reapplyVolumeCap(); } });
        return ok(new JSONObject().put("volume", v));
    }

    private Response transport(JSONObject b) throws Exception {
        final String action = b.optString("action", "toggle");
        postMain(new Runnable() {
            @Override
            public void run() {
                PlaybackView view = PlaybackPresenter.instance(mContext).getView();
                if (view == null) return;
                boolean play;
                if ("play".equals(action)) play = true;
                else if ("pause".equals(action)) play = false;
                else play = !view.getPlayWhenReady();
                view.setPlayWhenReady(play);
            }
        });
        return ok(new JSONObject().put("ok", true));
    }

    private Response appLock(JSONObject b) throws Exception {
        boolean lock = b.optBoolean("locked", true);
        KidsModeManager.instance(mContext).setAppLocked(lock);
        return ok(new JSONObject().put("appLocked", lock));
    }

    private Response mode(JSONObject b) throws Exception {
        KidsModeManager.instance(mContext).setParentMode(b.optBoolean("parent", false));
        return ok(new JSONObject().put("parentMode", KidsModeManager.instance(mContext).isParentMode()));
    }

    private Response changePin(JSONObject b) throws Exception {
        boolean done = KidsModeManager.instance(mContext).changePin(b.optString("old"), b.optString("new"));
        if (!done) return err(Response.Status.BAD_REQUEST, "Old PIN wrong or new PIN is not 4 digits");
        return ok(new JSONObject().put("ok", true));
    }

    private Response play(JSONObject b) throws Exception {
        final String id = b.optString("videoId", "");
        if (id.isEmpty()) return err(Response.Status.BAD_REQUEST, "videoId missing");
        if (KidsModeManager.instance(mContext).isAppLocked()) return err(Response.Status.FORBIDDEN, "The app is locked. Unlock it first.");
        postMain(new Runnable() {
            @Override public void run() { PlaybackPresenter.instance(mContext).openVideo(id); }
        });
        return ok(new JSONObject().put("ok", true));
    }

    private List<MediaGroup> runSearch(String q, int options) {
        try {
            ContentService cs = YouTubeServiceManager.instance().getContentService();
            return (options == 0 ? cs.getSearchObserve(q) : cs.getSearchObserve(q, options))
                    .timeout(25, TimeUnit.SECONDS).blockingFirst(Collections.<MediaGroup>emptyList());
        } catch (Throwable t) {
            return Collections.emptyList();
        }
    }

    private static String nz(String s) { return s == null ? "" : s; }

    private void addChannel(JSONArray out, Set<String> seen, NoRotStore store, String name, String id, String thumb) throws Exception {
        String key = id.isEmpty() ? name : id;
        if (key.isEmpty() || !seen.add(key)) return;
        out.put(new JSONObject().put("channelId", id).put("name", name).put("thumb", thumb)
                .put("allowed", ContentFilterEngine.isChannelWhitelisted(id, name))
                .put("blocked", store.isChannelBlocked(id, name)));
    }

    /** One plain search box: channels first (found by name, no @handle needed), then videos. */
    private Response find(String q) throws Exception {
        JSONObject result = new JSONObject().put("channels", new JSONArray()).put("videos", new JSONArray());
        if (q == null || q.trim().isEmpty()) return ok(result);
        q = q.trim();
        NoRotStore store = NoRotStore.instance(mContext);
        JSONArray channels = new JSONArray();
        JSONArray videos = new JSONArray();
        Set<String> seen = new HashSet<>();

        // @handle or youtube.com/@handle typed in the box -> exact channel
        String typedHandle = HandleResolver.extractHandle(q);
        if (typedHandle != null) {
            HandleResolver.Result r = HandleResolver.resolve(typedHandle);
            if (r != null) addChannel(channels, seen, store, r.name, r.id, r.thumb);
        }

        for (MediaGroup g : runSearch(q, SearchOptions.TYPE_CHANNEL)) {
            if (g == null || g.getMediaItems() == null) continue;
            for (MediaItem m : g.getMediaItems()) {
                String id = nz(m.getChannelId());
                if (m.getType() != MediaItem.TYPE_CHANNEL && id.isEmpty()) continue;
                String name = !nz(m.getAuthor()).isEmpty() ? m.getAuthor() : nz(m.getTitle());
                addChannel(channels, seen, store, name, id, nz(m.getCardImageUrl()));
            }
        }

        for (MediaGroup g : runSearch(q, 0)) {
            if (g == null || g.getMediaItems() == null) continue;
            for (MediaItem m : g.getMediaItems()) {
                String author = nz(m.getAuthor());
                String channelId = nz(m.getChannelId());
                String vid = nz(m.getVideoId());
                if (vid.isEmpty()) {
                    if (m.getType() == MediaItem.TYPE_CHANNEL) {
                        addChannel(channels, seen, store, !author.isEmpty() ? author : nz(m.getTitle()), channelId, nz(m.getCardImageUrl()));
                    }
                    continue;
                }
                if (channels.length() < 12) {
                    addChannel(channels, seen, store, author, channelId, "https://i.ytimg.com/vi/" + vid + "/mqdefault.jpg");
                }
                videos.put(new JSONObject().put("videoId", vid).put("title", nz(m.getTitle()))
                        .put("author", author).put("channelId", channelId)
                        .put("thumb", "https://i.ytimg.com/vi/" + vid + "/mqdefault.jpg")
                        .put("live", m.isLive()).put("shorts", m.isShorts())
                        .put("durationMs", m.getDurationMs())
                        .put("channelAllowed", ContentFilterEngine.isChannelWhitelisted(channelId, author))
                        .put("channelBlocked", store.isChannelBlocked(channelId, author))
                        .put("videoBlocked", store.isVideoBlocked(vid)));
            }
        }
        // nothing found by name: many channels are simply @TheName without spaces
        if (channels.length() == 0 && typedHandle == null) {
            String guess = q.replaceAll("[^A-Za-z0-9_.\\-]", "");
            if (guess.length() >= 3) {
                HandleResolver.Result r = HandleResolver.resolve(guess);
                if (r != null) addChannel(channels, seen, store, r.name, r.id, r.thumb);
            }
        }
        return ok(result.put("channels", channels).put("videos", videos));
    }

    private Response crash(boolean clear) throws Exception {
        if (clear) CrashLog.clear(mContext);
        return ok(new JSONObject().put("time", CrashLog.time(mContext)).put("text", CrashLog.text(mContext)));
    }

    /** Approved channels that have no channel id yet (e.g. Numberblocks, Bluey) are looked up once and pinned to the real id. */
    private void resolveMissingChannelIds() {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(15_000);
                } catch (InterruptedException e) {
                    return;
                }
                NoRotStore store = NoRotStore.instance(mContext);
                for (NoRotStore.Channel c : new ArrayList<>(store.getAllowed())) {
                    if (c.id.isEmpty()) resolveOne(store, c);
                }
            }
        }, "norot-resolve-ids");
        t.setDaemon(true);
        t.start();
    }

    /** Looks up the real channel id of one approved channel and pins it. Blocking: call off the main thread. */
    private void resolveOne(NoRotStore store, NoRotStore.Channel c) {
        try {
            // 1) exact: the channel's @handle
            if (!c.parent) {
                for (String alias : c.name.split("\\|")) {
                    if (alias.startsWith("@")) {
                        HandleResolver.Result r = HandleResolver.resolve(alias);
                        if (r != null) {
                            store.updateChannelId(c.name, r.id);
                            return;
                        }
                        break;
                    }
                }
            }

            // 2) fallback: channel search by name
            for (MediaGroup g : runSearch(c.displayName(), SearchOptions.TYPE_CHANNEL)) {
                if (g == null || g.getMediaItems() == null) continue;
                for (MediaItem m : g.getMediaItems()) {
                    String id = nz(m.getChannelId());
                    String name = ContentFilterEngine.norm(!nz(m.getAuthor()).isEmpty() ? m.getAuthor() : nz(m.getTitle()));
                    if (id.isEmpty() || m.getType() != MediaItem.TYPE_CHANNEL) continue;
                    for (String alias : c.name.split("\\|")) {
                        String a = ContentFilterEngine.norm(alias);
                        if (a.isEmpty() || alias.startsWith("@")) continue;
                        // parent-added channels: exact name only; built-in channels also accept "<name> ..." (e.g. "Bluey - Official")
                        boolean match = name.equals(a) || (!c.parent && a.length() >= 5 && name.startsWith(a + " "));
                        if (match) {
                            store.updateChannelId(c.name, id);
                            return;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private Response search(String q, boolean channelsOnly) throws Exception {
        if (q == null || q.trim().isEmpty()) return ok(new JSONArray());
        List<MediaGroup> groups = YouTubeServiceManager.instance().getContentService()
                .getSearchObserve(q.trim()).timeout(25, TimeUnit.SECONDS).blockingFirst();
        NoRotStore store = NoRotStore.instance(mContext);
        JSONArray out = new JSONArray();
        Set<String> seenChannels = new HashSet<>();
        if (groups != null) {
            for (MediaGroup g : groups) {
                if (g == null || g.getMediaItems() == null) continue;
                for (MediaItem m : g.getMediaItems()) {
                    String author = m.getAuthor() == null ? "" : m.getAuthor();
                    String channelId = m.getChannelId() == null ? "" : m.getChannelId();
                    boolean channelAllowed = ContentFilterEngine.isChannelWhitelisted(channelId, author);
                    boolean channelBlocked = store.isChannelBlocked(channelId, author);
                    if (channelsOnly) {
                        String key = channelId.isEmpty() ? author : channelId;
                        if (key.isEmpty() || !seenChannels.add(key)) continue;
                        out.put(new JSONObject().put("channelId", channelId).put("name", author)
                                .put("thumb", m.getVideoId() == null ? "" : "https://i.ytimg.com/vi/" + m.getVideoId() + "/mqdefault.jpg")
                                .put("allowed", channelAllowed).put("blocked", channelBlocked));
                    } else {
                        if (m.getVideoId() == null || m.getVideoId().isEmpty()) continue;
                        out.put(new JSONObject().put("videoId", m.getVideoId()).put("title", m.getTitle() == null ? "" : m.getTitle())
                                .put("author", author).put("channelId", channelId)
                                .put("thumb", "https://i.ytimg.com/vi/" + m.getVideoId() + "/mqdefault.jpg")
                                .put("live", m.isLive()).put("shorts", m.isShorts())
                                .put("durationMs", m.getDurationMs())
                                .put("channelAllowed", channelAllowed).put("channelBlocked", channelBlocked)
                                .put("videoBlocked", store.isVideoBlocked(m.getVideoId())));
                    }
                }
            }
        }
        return ok(out);
    }

    private Response history() throws Exception {
        long since = System.currentTimeMillis() - 30L * 24 * 3600_000L;
        List<WatchHistoryDb.Row> rows = WatchHistoryDb.instance(mContext).since(since);
        SimpleDateFormat key = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat pretty = new SimpleDateFormat("EEEE d MMM yyyy", Locale.ENGLISH);
        String today = key.format(new Date());
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -1);
        String yesterday = key.format(cal.getTime());

        JSONArray days = new JSONArray();
        JSONObject cur = null;
        String curKey = null;
        long total = 0;
        for (WatchHistoryDb.Row r : rows) {
            String k = key.format(new Date(r.ts));
            if (!k.equals(curKey)) {
                if (cur != null) cur.put("totalMs", total);
                curKey = k;
                total = 0;
                cur = new JSONObject().put("date", k)
                        .put("label", k.equals(today) ? "Today" : k.equals(yesterday) ? "Yesterday" : pretty.format(new Date(r.ts)))
                        .put("items", new JSONArray());
                days.put(cur);
            }
            total += r.durationMs;
            cur.getJSONArray("items").put(new JSONObject().put("videoId", r.videoId).put("title", r.title)
                    .put("channel", r.channel).put("thumb", r.thumb).put("ts", r.ts).put("durationMs", r.durationMs));
        }
        if (cur != null) cur.put("totalMs", total);
        return ok(days);
    }

    private Response lists() throws Exception {
        NoRotStore s = NoRotStore.instance(mContext);
        JSONArray allowed = new JSONArray();
        for (NoRotStore.Channel c : s.getAllowed()) {
            allowed.put(new JSONObject().put("name", c.name).put("display", c.displayName()).put("id", c.id).put("parent", c.parent));
        }
        JSONArray bv = new JSONArray();
        for (NoRotStore.Blocked b : s.getBlockedVideos()) bv.put(new JSONObject().put("id", b.id).put("title", b.title));
        JSONArray bc = new JSONArray();
        for (NoRotStore.Blocked b : s.getBlockedChannels()) bc.put(new JSONObject().put("id", b.id).put("title", b.title));
        return ok(new JSONObject().put("allowed", allowed).put("blockedVideos", bv).put("blockedChannels", bc).put("strict", s.isStrictWhitelist()));
    }

    private Response block(JSONObject b, boolean block) throws Exception {
        NoRotStore s = NoRotStore.instance(mContext);
        String type = b.optString("type"), id = b.optString("id"), title = b.optString("title");
        if ("video".equals(type)) { if (block) s.blockVideo(id, title); else s.unblockVideo(id); }
        else if ("channel".equals(type)) {
            String key = id.isEmpty() ? title : id;
            if (block) s.blockChannel(key, title); else s.unblockChannel(key);
        } else return err(Response.Status.BAD_REQUEST, "type must be video or channel");
        return ok(new JSONObject().put("ok", true));
    }

    private Response allow(JSONObject b, boolean allow) throws Exception {
        NoRotStore s = NoRotStore.instance(mContext);
        String id = b.optString("channelId", b.optString("id", ""));
        String name = b.optString("name", "");
        if (allow) {
            if (id.isEmpty() && name.isEmpty()) return err(Response.Status.BAD_REQUEST, "channel missing");
            s.unblockChannel(id.isEmpty() ? name : id);
            final String addName = name.isEmpty() ? id : name;
            s.addAllowed(addName, id);
            if (id.isEmpty()) {
                // No channel id from the dashboard: pin it in the background so Kids Mode shows the channel's videos (not a channel tile).
                final NoRotStore store = s;
                new Thread(new Runnable() {
                    @Override public void run() {
                        for (NoRotStore.Channel c : new ArrayList<>(store.getAllowed())) {
                            if (c.name.equals(addName) && c.id.isEmpty()) { resolveOne(store, c); break; }
                        }
                    }
                }, "norot-pin-id").start();
            }
        } else {
            s.removeAllowed(b.optString("rawName", name), id);
        }
        return ok(new JSONObject().put("ok", true));
    }

    private Response strict(JSONObject b) throws Exception {
        NoRotStore.instance(mContext).setStrictWhitelist(b.optBoolean("value", true));
        return ok(new JSONObject().put("ok", true));
    }
}
