package com.liskovsoft.smartyoutubetv2.common.norot;

import android.content.Context;

import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Kids Mode content rules. Everything returns "allowed" when Parent / Normal Mode is active.
 */
public final class ContentFilterEngine {
    public static final long MAX_SHORT_MS = 180_000;

    // Short terms are matched as whole words, long terms as substrings (on normalized text).
    private static final String[] BAD_TERMS = {
            // profanity (English)
            "fuck", "fucking", "shit", "bitch", "asshole", "bastard", "cunt", "dick", "pussy", "slut", "whore",
            "porn", "sex", "sexy", "nude", "naked", "nsfw", "damn", "wtf", "stfu", "motherfucker", "dumbass",
            // violence / horror
            "blood", "bloody", "gore", "kill", "killing", "murder", "violence", "violent", "weapon", "gun",
            "knife", "shooting", "shoot", "horror", "scary", "creepy", "creepypasta", "zombie", "torture",
            "suicide", "stabbing", "massacre", "mortal kombat", "gta", "five nights", "fnaf", "poppy playtime",
            "backrooms", "slenderman", "scp", "momo challenge", "blue whale",
            // brainrot / elsagate
            "skibidi", "tung tung", "sahur", "brainrot", "brain rot", "huggy wuggy", "siren head", "sirenhead",
            "elsa gate", "elsagate", "italian brainrot", "tralalero", "bombardiro", "ballerina cappuccina",
            "lirili larila", "grimace shake", "gyatt", "rizz", "fanum tax", "sigma", "ohio", "sus", "amogus",
            "shorts", "among us", "spiderman pregnant", "pregnant", "gross out", "prank", "challenge",
            // Arabic profanity
            "\u0646\u064a\u0643", "\u0645\u0646\u064a\u0648\u0643", "\u0634\u0631\u0645\u0648\u0637", "\u0634\u0631\u0645\u0648\u0637\u0647",
            "\u0639\u0627\u0647\u0631\u0647", "\u0642\u062d\u0628\u0647", "\u0643\u0633 \u0627\u0645\u0643", "\u0643\u0633\u0645\u0643",
            "\u0627\u0628\u0646 \u0627\u0644\u0643\u0644\u0628", "\u0627\u0628\u0646 \u0627\u0644\u062d\u0631\u0627\u0645", "\u0637\u064a\u0632",
            "\u0644\u0639\u0646\u0647", "\u062e\u0631\u0627", "\u062d\u0642\u064a\u0631", "\u0627\u0628\u0627\u062d\u064a", "\u0627\u0628\u0627\u062d\u064a\u0647",
            // Arabic violence / horror
            "\u0642\u062a\u0644", "\u062f\u0645\u0627\u0621", "\u062f\u0645", "\u0639\u0646\u0641", "\u0633\u0644\u0627\u062d", "\u0631\u0639\u0628",
            "\u0645\u0631\u0639\u0628", "\u0645\u0633\u062f\u0633", "\u0633\u0643\u064a\u0646", "\u062c\u0631\u064a\u0645\u0647", "\u0630\u0628\u062d",
            "\u0627\u0634\u0644\u0627\u0621", "\u062c\u062b\u0647", "\u0647\u0644\u0639", "\u0627\u0646\u062a\u062d\u0627\u0631", "\u062a\u0639\u0630\u064a\u0628"
    };

    private static final Set<String> SHORT_TOKENS = new HashSet<>();
    private static final List<String> LONG_TERMS = new ArrayList<>();

    static {
        for (String t : BAD_TERMS) {
            String n = norm(t);
            if (n.isEmpty()) continue;
            if (n.length() <= 4 && n.indexOf(' ') < 0) SHORT_TOKENS.add(n); else LONG_TERMS.add(n);
        }
    }

    private ContentFilterEngine() {}

    private static NoRotStore store() {
        Context c = GlobalPreferences.context();
        return c != null ? NoRotStore.instance(c) : null;
    }

    /** Lowercase, strip Arabic diacritics/tatweel, unify Arabic letter forms, keep letters+digits only. */
    public static String norm(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        String lower = s.toLowerCase(Locale.ROOT);
        boolean lastSpace = true;
        for (int i = 0; i < lower.length(); i++) {
            char ch = lower.charAt(i);
            if ((ch >= 0x064B && ch <= 0x065F) || ch == 0x0670 || ch == 0x0640) continue;
            if (ch == 0x0623 || ch == 0x0625 || ch == 0x0622 || ch == 0x0671) ch = 0x0627;
            else if (ch == 0x0649) ch = 0x064A;
            else if (ch == 0x0629) ch = 0x0647;
            if (Character.isLetterOrDigit(ch)) {
                sb.append(ch);
                lastSpace = false;
            } else if (!lastSpace) {
                sb.append(' ');
                lastSpace = true;
            }
        }
        return sb.toString().trim();
    }

    private static final int CACHE_MAX = 3000;
    private static final java.util.Map<String, Boolean> BAD_CACHE = new java.util.LinkedHashMap<String, Boolean>(512, 0.75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, Boolean> e) { return size() > CACHE_MAX; }
    };

    /** True if the text contains profanity, violence or brainrot terms. Cached: channel pages call this for hundreds of items. */
    public static boolean containsBadTerm(String text) {
        if (text == null || text.isEmpty()) return false;
        // descriptions can be thousands of chars; the start is enough for a kids filter and keeps scrolling smooth
        String t = text.length() > 600 ? text.substring(0, 600) : text;
        synchronized (BAD_CACHE) {
            Boolean hit = BAD_CACHE.get(t);
            if (hit != null) return hit;
        }
        boolean bad = scanBadTerm(t);
        synchronized (BAD_CACHE) { BAD_CACHE.put(t, bad); }
        return bad;
    }

    private static boolean scanBadTerm(String text) {
        String n = norm(text);
        if (n.isEmpty()) return false;
        for (String tok : n.split(" ")) {
            if (SHORT_TOKENS.contains(tok)) return true;
        }
        String padded = " " + n + " ";
        for (String t : LONG_TERMS) {
            if (padded.contains(t)) return true;
        }
        return false;
    }

    public static boolean isQueryAllowed(String query) {
        KidsModeManager km = KidsModeManager.get();
        if (km == null || !km.isKidsMode()) return true;
        return !containsBadTerm(query);
    }

    public static List<String> filterTags(List<String> tags) {
        KidsModeManager km = KidsModeManager.get();
        if (tags == null || km == null || !km.isKidsMode()) return tags;
        List<String> out = new ArrayList<>();
        for (String t : tags) if (!containsBadTerm(t)) out.add(t);
        return out;
    }

    private static boolean isLatinOrArabic(int c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= 0xC0 && c <= 0x24F)
                || (c >= 0x0600 && c <= 0x06FF) || (c >= 0x0750 && c <= 0x077F)
                || (c >= 0xFB50 && c <= 0xFDFF) || (c >= 0xFE70 && c <= 0xFEFF);
    }

    private static boolean isForeignScript(int c) {
        return (c >= 0x0400 && c <= 0x04FF) || (c >= 0x0900 && c <= 0x097F) || (c >= 0x0E00 && c <= 0x0E7F)
                || (c >= 0x3040 && c <= 0x9FFF) || (c >= 0xAC00 && c <= 0xD7AF);
    }

    private static boolean passesScriptRule(String text) {
        if (text == null) return false;
        boolean ok = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isForeignScript(c)) return false;
            if (isLatinOrArabic(c)) ok = true;
        }
        return ok;
    }

    private static boolean matchesChannel(NoRotStore.Channel c, String channelId, String author, String title) {
        boolean haveIds = !c.id.isEmpty() && channelId != null && !channelId.isEmpty();
        if (haveIds) {
            return c.id.equals(channelId); // exact id match, no name tricks possible
        }
        if (!c.id.isEmpty() && channelId != null && channelId.isEmpty()) {
            // item has no channel id (rare): fall back to the exact channel name
        }
        String subject = norm(author != null && !author.isEmpty() ? author : title);
        if (subject.isEmpty()) return false;
        for (String alias : c.name.split("\\|")) {
            String a = norm(alias);
            if (a.length() >= 3 && (" " + subject + " ").contains(" " + a + " ")) return true;
        }
        return false;
    }

    private static NoRotStore.Channel findChannel(NoRotStore s, String channelId, String author, String title) {
        for (NoRotStore.Channel c : s.getAllowed()) {
            if (matchesChannel(c, channelId, author, title)) return c;
        }
        return null;
    }

    public static boolean isChannelWhitelisted(String channelId, String author) {
        NoRotStore s = store();
        return s != null && findChannel(s, channelId, author, null) != null;
    }

    /** Main entry point: may this item be shown / played in the current mode? */
    public static boolean isAllowed(Video v) {
        KidsModeManager km = KidsModeManager.get();
        if (km == null || !km.isKidsMode() || v == null) return true;
        if (v.isChapter) return true;

        NoRotStore s = store();
        if (s == null) return true;

        String author = v.getAuthor();
        if (s.isVideoBlocked(v.videoId) || s.isChannelBlocked(v.channelId, author)) return false;

        if (containsBadTerm(v.title) || containsBadTerm(author) || containsBadTerm(v.description)) return false;

        NoRotStore.Channel channel = findChannel(s, v.channelId, author, v.title);
        boolean whitelisted = channel != null;

        // Shorts: URL form, flag, vertical ratio unknown here -> flag + duration
        if (v.isShorts) return false;
        if (!v.isLive && v.getDurationMs() > 0 && v.getDurationMs() <= MAX_SHORT_MS) return false;

        // Script rule: Latin or Arabic only, unless a channel added by the parent
        boolean parentAdded = channel != null && channel.parent;
        if (!parentAdded && !passesScriptRule((v.title == null ? "" : v.title) + " " + (author == null ? "" : author))) return false;

        if (s.isStrictWhitelist() && !whitelisted) return false;

        return true;
    }

    /** Rows for the Kids home screen: {title, searchQuery, channelId or ""}. */
    public static List<String[]> getKidsHomeSeeds() {
        List<String[]> rows = new ArrayList<>();
        NoRotStore s = store();
        if (s == null) return rows;
        for (NoRotStore.Channel c : s.getAllowed()) {
            String name = c.displayName();
            rows.add(new String[]{name, name, c.id});
        }
        return rows;
    }

    public static List<String> badTermsForDebug() {
        return Arrays.asList(BAD_TERMS);
    }
}
