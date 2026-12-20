package app.tvbrowser;

import android.content.Context;
import android.net.Uri;

import java.util.List;

/** Builds the built-in start page (served with a base URL so tvb:// links can be intercepted). */
final class HomePage {
    private static final String[][] QUICK = {
            {"小禾细语", "https://learn.xiaohexiyu.com/"},
            {"百度", "https://www.baidu.com/"},
            {"哔哩哔哩", "https://www.bilibili.com/"},
            {"央视直播", "https://tv.cctv.com/live/"},
            {"必应", "https://www.bing.com/"},
            {"GitHub", "https://github.com/"}
    };

    private HomePage() {}

    static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    static String hostOf(String url) {
        try {
            String h = Uri.parse(url).getHost();
            if (h == null) return url;
            if (h.startsWith("www.")) h = h.substring(4);
            return h;
        } catch (Exception e) {
            return url;
        }
    }

    private static void tile(StringBuilder b, String title, String url) {
        b.append("<a class='tile' href='").append(esc(url)).append("'>")
         .append("<span class='t'>").append(esc(title)).append("</span>")
         .append("<span class='u'>").append(esc(hostOf(url))).append("</span></a>");
    }

    private static void action(StringBuilder b, String title, String cmd) {
        b.append("<a class='tile act' href='").append(esc(cmd)).append("'>")
         .append("<span class='t'>").append(esc(title)).append("</span></a>");
    }

    static String build(Context c) {
        List<Prefs.Entry> bookmarks = Prefs.bookmarks(c);
        List<Prefs.Entry> history = Prefs.history(c);
        StringBuilder b = new StringBuilder(8192);
        b.append("<!doctype html><html><head><meta charset='utf-8'>")
         .append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
         .append("<title>TVBrowser</title><style>")
         .append("html,body{margin:0;padding:0;background:#0b1420;color:#e8eef5;font-family:sans-serif;}")
         .append("body{padding:22px 26px 40px;}")
         .append(".hero{display:flex;align-items:baseline;gap:16px;margin-bottom:6px;}")
         .append(".hero h1{font-size:34px;margin:0;letter-spacing:1px;color:#4fc3f7;}")
         .append(".hero .ver{font-size:14px;color:#9fb0c2;}")
         .append(".tip{font-size:14px;color:#7d90a5;margin-bottom:4px;}")
         .append("h2{font-size:20px;margin:22px 0 10px;color:#ffd633;}")
         .append(".grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(200px,1fr));gap:12px;}")
         .append("a.tile{display:block;background:#17283b;border:3px solid #24384d;border-radius:14px;padding:14px 16px;text-decoration:none;color:#fff;outline:none;}")
         .append("a.tile:focus{border-color:#ffd633;background:#22405c;box-shadow:0 0 0 4px rgba(255,214,51,.35);}")
         .append("a.tile .t{display:block;font-size:19px;font-weight:700;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}")
         .append("a.tile .u{display:block;font-size:13px;color:#9fb0c2;margin-top:5px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}")
         .append("a.act{background:#1d3248;}")
         .append(".empty{color:#7d90a5;font-size:15px;}")
         .append("</style></head><body>");
        b.append("<div class='hero'><h1>TVBrowser</h1><span class='ver'>v").append(esc(BuildConfig.VERSION_NAME)).append("</span></div>");
        b.append("<div class='tip'>遥控器：方向键移动焦点 · 确定键打开 · 长按确定键切换鼠标模式 · 菜单键打开菜单</div>");

        b.append("<h2>快捷入口</h2><div class='grid'>");
        for (String[] q : QUICK) tile(b, q[0], q[1]);
        b.append("</div>");

        b.append("<h2>我的书签</h2>");
        if (bookmarks.isEmpty()) {
            b.append("<div class='empty'>还没有书签。在网页中按「菜单」→「收藏」即可添加。</div>");
        } else {
            b.append("<div class='grid'>");
            for (Prefs.Entry e : bookmarks) tile(b, e.title, e.url);
            b.append("</div>");
        }

        if (!history.isEmpty()) {
            b.append("<h2>最近浏览</h2><div class='grid'>");
            int n = Math.min(history.size(), 6);
            for (int i = 0; i < n; i++) {
                Prefs.Entry e = history.get(i);
                tile(b, e.title, e.url);
            }
            b.append("</div>");
        }

        b.append("<h2>工具</h2><div class='grid'>");
        action(b, "地址栏 / 搜索", "tvb://panel/address");
        action(b, "书签管理", "tvb://panel/bookmarks");
        action(b, "历史记录", "tvb://panel/history");
        action(b, "设置", "tvb://panel/settings");
        b.append("</div>");

        b.append("<script>window.addEventListener('load', function () {")
         .append("var f = document.querySelector('a.tile'); if (f) { try { f.focus(); } catch (e) {} }")
         .append("});</script>");
        b.append("</body></html>");
        return b.toString();
    }
}
