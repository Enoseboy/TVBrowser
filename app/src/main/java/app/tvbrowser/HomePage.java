package app.tvbrowser;

import android.content.Context;
import android.net.Uri;

import java.util.List;

/** Builds the built-in start page (Apple TV style) — served with a base URL so tvb:// links can be intercepted. */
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
        b.append("<a class='pill' href='").append(esc(cmd)).append("'>")
         .append(esc(title)).append("</a>");
    }

    static String build(Context c) {
        List<Prefs.Entry> bookmarks = Prefs.bookmarks(c);
        List<Prefs.Entry> history = Prefs.history(c);
        StringBuilder b = new StringBuilder(8192);
        b.append("<!doctype html><html><head><meta charset='utf-8'>")
         .append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
         .append("<title>TVBrowser</title><style>")
         .append("html,body{margin:0;padding:0;min-height:100%;}")
         .append("body{background:radial-gradient(1200px 620px at 50% -12%, #1d1d24 0%, #0b0b0d 58%, #060607 100%);")
         .append("color:#f5f5f7;font-family:-apple-system,'SF Pro Display','SF Pro Text','Helvetica Neue','PingFang SC','Hiragino Sans GB','Microsoft YaHei',sans-serif;")
         .append("-webkit-font-smoothing:antialiased;padding:30px 36px 56px;}")
         .append(".hero{display:flex;align-items:baseline;gap:16px;margin-bottom:8px;}")
         .append(".hero h1{font-size:44px;font-weight:700;letter-spacing:-0.5px;margin:0;color:#f5f5f7;}")
         .append(".hero .ver{font-size:15px;color:#98989f;font-weight:500;}")
         .append(".tip{font-size:15px;color:#98989f;margin-bottom:6px;letter-spacing:0.2px;}")
         .append("h2{font-size:15px;font-weight:600;letter-spacing:0.08em;margin:34px 0 14px;color:#98989f;text-transform:uppercase;}")
         .append(".grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(230px,1fr));gap:18px;}")
         .append("a.tile{display:block;background:rgba(255,255,255,0.08);border-radius:20px;padding:20px 22px;text-decoration:none;color:#f5f5f7;outline:none;")
         .append("transition:transform .18s cubic-bezier(.2,.8,.2,1), background .18s, box-shadow .18s;}")
         .append("a.tile .t{display:block;font-size:22px;font-weight:600;letter-spacing:-0.2px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}")
         .append("a.tile .u{display:block;font-size:13px;color:#98989f;margin-top:6px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;transition:color .18s;}")
         .append("a.tile:focus{transform:scale(1.07);background:#ffffff;color:#0b0b0d;box-shadow:0 18px 44px rgba(0,0,0,.6);}")
         .append("a.tile:focus .u{color:rgba(11,11,13,.55);}")
         .append(".pills{display:flex;flex-wrap:wrap;gap:14px;}")
         .append("a.pill{display:inline-block;background:rgba(255,255,255,0.08);border-radius:999px;padding:12px 24px;text-decoration:none;color:#f5f5f7;font-size:17px;font-weight:500;outline:none;")
         .append("transition:transform .18s cubic-bezier(.2,.8,.2,1), background .18s, color .18s, box-shadow .18s;}")
         .append("a.pill:focus{transform:scale(1.07);background:#ffffff;color:#0b0b0d;box-shadow:0 14px 34px rgba(0,0,0,.55);}")
         .append(".empty{color:#98989f;font-size:16px;background:rgba(255,255,255,0.05);border-radius:16px;padding:16px 20px;}")
         .append("</style></head><body>");
        b.append("<div class='hero'><h1>TVBrowser</h1><span class='ver'>v").append(esc(BuildConfig.VERSION_NAME)).append("</span></div>");
        b.append("<div class='tip'>方向键移动焦点 · 确定键打开 · 长按确定键切换鼠标模式 · 菜单键打开菜单</div>");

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

        b.append("<h2>工具</h2><div class='pills'>");
        action(b, "地址栏 / 搜索", "tvb://panel/address");
        action(b, "书签管理", "tvb://panel/bookmarks");
        action(b, "历史记录", "tvb://panel/history");
        action(b, "下载管理", "tvb://panel/downloads");
        action(b, "设置", "tvb://panel/settings");
        b.append("</div>");

        b.append("<script>window.addEventListener('load', function () {")
         .append("var f = document.querySelector('a.tile'); if (f) { try { f.focus(); } catch (e) {} }")
         .append("});</script>");
        b.append("</body></html>");
        return b.toString();
    }
}
