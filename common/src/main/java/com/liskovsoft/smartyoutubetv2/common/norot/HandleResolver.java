package com.liskovsoft.smartyoutubetv2.common.norot;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns a YouTube @handle into the real channel id by reading the public channel page. */
public final class HandleResolver {
    public static final class Result {
        public final String id;
        public final String name;
        public final String thumb;
        Result(String id, String name, String thumb) { this.id = id; this.name = name == null ? "" : name; this.thumb = thumb == null ? "" : thumb; }
    }

    private static final Pattern ID1 = Pattern.compile("\"externalId\":\"(UC[0-9A-Za-z_-]{22})\"");
    private static final Pattern ID2 = Pattern.compile("rel=\"canonical\" href=\"https://www\\.youtube\\.com/channel/(UC[0-9A-Za-z_-]{22})\"");
    private static final Pattern ID3 = Pattern.compile("\"channelId\":\"(UC[0-9A-Za-z_-]{22})\"");
    private static final Pattern ID4 = Pattern.compile("\"browseId\":\"(UC[0-9A-Za-z_-]{22})\"");
    private static final Pattern TITLE = Pattern.compile("<meta property=\"og:title\" content=\"([^\"]*)\"");
    private static final Pattern IMAGE = Pattern.compile("<meta property=\"og:image\" content=\"([^\"]*)\"");
    private static final Pattern HANDLE_IN_TEXT = Pattern.compile("(?:youtube\\.com/)?@([A-Za-z0-9_.%\\-]{2,})");

    private HandleResolver() {}

    /** "@Numberblocks", "https://www.youtube.com/@Numberblocks" or "Numberblocks" -> "Numberblocks"; null if it is not a handle form. */
    public static String extractHandle(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (!(t.startsWith("@") || t.contains("youtube.com/@"))) return null;
        Matcher m = HANDLE_IN_TEXT.matcher(t);
        return m.find() ? m.group(1) : null;
    }

    private static String unescape(String s) {
        return s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">");
    }

    private static String first(Pattern p, String body) {
        Matcher m = p.matcher(body);
        return m.find() ? m.group(1) : null;
    }

    /** Blocking network call: run it off the main thread. Returns null when the handle can't be resolved. */
    public static Result resolve(String handle) {
        if (handle == null) return null;
        String h = handle.startsWith("@") ? handle.substring(1) : handle;
        if (h.length() < 2) return null;
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("https://www.youtube.com/@" + URLEncoder.encode(h, "UTF-8")).openConnection();
            c.setConnectTimeout(10_000);
            c.setReadTimeout(15_000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36");
            c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            c.setRequestProperty("Cookie", "CONSENT=YES+cb; SOCS=CAI");
            if (c.getResponseCode() != 200) return null;

            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0 && out.size() < 3_000_000) out.write(buf, 0, n);
            String body = out.toString("UTF-8");

            String id = first(ID1, body);
            if (id == null) id = first(ID2, body);
            if (id == null) id = first(ID3, body);
            if (id == null) id = first(ID4, body);
            if (id == null) return null;

            String title = first(TITLE, body);
            String image = first(IMAGE, body);
            return new Result(id, title == null ? h : unescape(title), image == null ? "" : unescape(image));
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
