package app.tvbrowser;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** Persistent settings, bookmarks and history (SharedPreferences + JSON, no extra deps). */
final class Prefs {
    static final int UA_ANDROID = 0;
    static final int UA_DESKTOP = 1;
    static final int UA_DEVICE = 2;
    static final String[] UA_NAMES = {"Android 手机", "桌面电脑", "设备默认"};
    static final String[] SEARCH_NAMES = {"必应", "百度", "谷歌"};
    static final int[] ZOOMS = {100, 115, 130, 150, 85};

    static final String HOME_BASE = "https://tvbrowser.home/";
    static final String UA_ANDROID_STRING =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";
    static final String UA_DESKTOP_STRING =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

    static final class Entry {
        public final String title;
        public final String url;
        public long ts;
        Entry(String t, String u, long s) { title = t == null ? "" : t; url = u == null ? "" : u; ts = s; }
    }

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("tvbrowser", Context.MODE_PRIVATE);
    }

    static int uaMode(Context c) { return sp(c).getInt("ua", UA_ANDROID); }
    static void setUaMode(Context c, int v) { sp(c).edit().putInt("ua", v).apply(); }

    /** null means "keep the device default user agent". */
    static String userAgent(Context c) {
        switch (uaMode(c)) {
            case UA_DESKTOP: return UA_DESKTOP_STRING;
            case UA_DEVICE: return null;
            default: return UA_ANDROID_STRING;
        }
    }

    static int searchEngine(Context c) { return sp(c).getInt("search", 0); }
    static void setSearchEngine(Context c, int v) { sp(c).edit().putInt("search", v).apply(); }

    static String searchUrl(Context c, String q) {
        String enc;
        try { enc = URLEncoder.encode(q, "UTF-8"); } catch (Exception e) { enc = q; }
        switch (searchEngine(c)) {
            case 1: return "https://www.baidu.com/s?wd=" + enc;
            case 2: return "https://www.google.com/search?q=" + enc;
            default: return "https://www.bing.com/search?q=" + enc;
        }
    }

    static int zoom(Context c) { return sp(c).getInt("zoom", 100); }
    static void setZoom(Context c, int v) { sp(c).edit().putInt("zoom", v).apply(); }

    // ---------- pinyin input ----------

    static boolean pinyinOn(Context c) { return sp(c).getBoolean("pinyin", true); }
    static void setPinyinOn(Context c, boolean v) { sp(c).edit().putBoolean("pinyin", v).apply(); }

    // ---------- virtual mouse speed ----------

    static final String[] MOUSE_SPEED_NAMES = {"慢", "标准", "快"};
    static final float[] MOUSE_SPEED_VALUES = {0.6f, 1.0f, 1.5f};

    static int mouseSpeed(Context c) {
        int v = sp(c).getInt("mouse_speed", 1);
        return (v < 0 || v >= MOUSE_SPEED_VALUES.length) ? 1 : v;
    }
    static void setMouseSpeed(Context c, int v) { sp(c).edit().putInt("mouse_speed", v).apply(); }
    static float mouseSpeedValue(Context c) { return MOUSE_SPEED_VALUES[mouseSpeed(c)]; }

    // ---------- recent pinyin words ----------

    static List<String> recentWords(Context c) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString("recent_words", "[]"));
            for (int i = 0; i < arr.length(); i++) out.add(arr.optString(i));
        } catch (Exception ignored) {}
        return out;
    }

    static void addRecentWord(Context c, String w) {
        if (w == null) return;
        w = w.trim();
        if (w.length() < 2) return;
        List<String> out = new ArrayList<>();
        out.add(w);
        for (String s : recentWords(c)) {
            if (!s.equals(w) && out.size() < 100) out.add(s);
        }
        JSONArray arr = new JSONArray();
        for (String s : out) arr.put(s);
        sp(c).edit().putString("recent_words", arr.toString()).apply();
    }

    // ---------- downloads ----------

    static final class Download {
        public final long id;
        public final String name;
        public final String url;
        public final long ts;
        Download(long id, String name, String url, long ts) {
            this.id = id;
            this.name = name == null ? "" : name;
            this.url = url == null ? "" : url;
            this.ts = ts;
        }
    }

    static List<Download> downloads(Context c) {
        List<Download> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString("downloads", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new Download(o.optLong("id"), o.optString("n"), o.optString("u"), o.optLong("ts")));
            }
        } catch (Exception ignored) {}
        return out;
    }

    static void addDownload(Context c, long id, String name, String url) {
        List<Download> out = new ArrayList<>();
        out.add(new Download(id, name, url, System.currentTimeMillis()));
        for (Download d : downloads(c)) {
            if (d.id == id) continue;
            if (out.size() >= 50) break;
            out.add(d);
        }
        saveDownloads(c, out);
    }

    static void removeDownload(Context c, long id) {
        List<Download> out = new ArrayList<>();
        for (Download d : downloads(c)) if (d.id != id) out.add(d);
        saveDownloads(c, out);
    }

    private static void saveDownloads(Context c, List<Download> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Download d : list) {
                JSONObject o = new JSONObject();
                o.put("id", d.id);
                o.put("n", d.name);
                o.put("u", d.url);
                o.put("ts", d.ts);
                arr.put(o);
            }
        } catch (Exception ignored) {}
        sp(c).edit().putString("downloads", arr.toString()).apply();
    }

    /** Turn typed text into a URL: explicit schemes pass through, host-like text gets https://, anything else searches. */
    static String toUrlOrSearch(Context c, String raw) {
        String s = raw == null ? "" : raw.trim();
        if (s.isEmpty()) return "";
        String lower = s.toLowerCase();
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("tvb://") || lower.startsWith("about:")) {
            return s;
        }
        boolean hasSpace = s.indexOf(' ') >= 0 || s.indexOf('\t') >= 0;
        boolean looksHost = !hasSpace && s.indexOf('.') >= 0 && s.indexOf('\u3002') < 0;
        boolean local = !hasSpace && lower.startsWith("localhost");
        if (looksHost || local) return "https://" + s;
        return searchUrl(c, s);
    }

    // ---------- bookmarks ----------

    static List<Entry> bookmarks(Context c) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString("bookmarks", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new Entry(o.optString("t"), o.optString("u"), 0));
            }
        } catch (Exception ignored) {}
        return out;
    }

    static boolean isBookmarked(Context c, String url) {
        if (url == null) return false;
        for (Entry e : bookmarks(c)) if (e.url.equals(url)) return true;
        return false;
    }

    static void addBookmark(Context c, String title, String url) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) return;
        String t = (title == null || title.trim().isEmpty()) ? url : title.trim();
        List<Entry> out = new ArrayList<>();
        out.add(new Entry(t, url, 0));
        for (Entry e : bookmarks(c)) if (!e.url.equals(url)) out.add(e);
        saveBookmarks(c, out);
    }

    static void removeBookmark(Context c, String url) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : bookmarks(c)) if (!e.url.equals(url)) out.add(e);
        saveBookmarks(c, out);
    }

    private static void saveBookmarks(Context c, List<Entry> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Entry e : list) {
                JSONObject o = new JSONObject();
                o.put("t", e.title);
                o.put("u", e.url);
                arr.put(o);
            }
        } catch (Exception ignored) {}
        sp(c).edit().putString("bookmarks", arr.toString()).apply();
    }

    // ---------- history ----------

    static List<Entry> history(Context c) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString("history", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new Entry(o.optString("t"), o.optString("u"), o.optLong("ts", 0)));
            }
        } catch (Exception ignored) {}
        return out;
    }

    static void addHistory(Context c, String title, String url) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) return;
        if (url.startsWith(HOME_BASE)) return;
        String t = (title == null || title.trim().isEmpty()) ? url : title.trim();
        List<Entry> out = new ArrayList<>();
        out.add(new Entry(t, url, System.currentTimeMillis()));
        for (Entry e : history(c)) {
            if (e.url.equals(url)) continue;
            if (out.size() >= 200) break;
            out.add(e);
        }
        saveHistory(c, out);
    }

    static void clearHistory(Context c) {
        sp(c).edit().remove("history").apply();
    }

    private static void saveHistory(Context c, List<Entry> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Entry e : list) {
                JSONObject o = new JSONObject();
                o.put("t", e.title);
                o.put("u", e.url);
                o.put("ts", e.ts);
                arr.put(o);
            }
        } catch (Exception ignored) {}
        sp(c).edit().putString("history", arr.toString()).apply();
    }
}
