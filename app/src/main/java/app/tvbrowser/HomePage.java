package app.tvbrowser;

import android.content.Context;
import android.net.Uri;

import java.util.List;

/**
 * Built-in start page (Aurora glass style, 16:9 TV first) — served with a base URL so
 * tvb:// links can be intercepted by the host activity.
 */
final class HomePage {

    /** name, url, icon glyph, gradient class */
    private static final String[][] QUICK = {
            {"百度", "https://www.baidu.com/", "百", "g1"},
            {"哔哩哔哩", "https://www.bilibili.com/", "哔", "g2"},
            {"小禾细语", "https://learn.xiaohexiyu.com/", "禾", "g4"},
            {"必应", "https://www.bing.com/", "必", "g3"},
            {"GitHub", "https://github.com/", "G", "g6"}
    };

    private static final String[] GRADS = {"g1", "g2", "g3", "g4", "g5", "g6"};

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

    private static String glyph(String title, String url) {
        if (title != null && !title.trim().isEmpty()) return title.trim().substring(0, 1);
        String h = hostOf(url);
        return h.isEmpty() ? "?" : h.substring(0, 1).toUpperCase();
    }

    private static void tile(StringBuilder b, String title, String url, String glyph, String grad) {
        b.append("<a class='tile ").append(grad).append("' href='").append(esc(url)).append("'>")
         .append("<span class='ico'>").append(esc(glyph)).append("</span>")
         .append("<span class='ttl'>").append(esc(title)).append("</span>")
         .append("<span class='host'>").append(esc(hostOf(url))).append("</span></a>");
    }

    private static void action(StringBuilder b, String title, String cmd) {
        b.append("<a class='pill' href='").append(esc(cmd)).append("'>")
         .append(esc(title)).append("</a>");
    }

    static String build(Context c) {
        List<Prefs.Entry> bookmarks = Prefs.bookmarks(c);
        List<Prefs.Entry> history = Prefs.history(c);
        StringBuilder b = new StringBuilder(16384);
        b.append("<!doctype html><html><head><meta charset='utf-8'>")
         .append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
         .append("<title>TVBrowser</title><style>")
         .append("*{box-sizing:border-box;}")
         .append("html,body{margin:0;padding:0;min-height:100%;}")
         .append("body{background:#07070A;color:#f5f5f7;")
         .append("font-family:-apple-system,'SF Pro Display','PingFang SC','MiSans','HarmonyOS Sans SC','Helvetica Neue','Microsoft YaHei',sans-serif;")
         .append("-webkit-font-smoothing:antialiased;padding:32px 52px 48px;overflow-x:hidden;}")
         .append(".glow{position:fixed;pointer-events:none;z-index:0;}")
         .append(".g-a{width:1100px;height:820px;left:-260px;top:-320px;background:radial-gradient(closest-side,rgba(96,110,255,0.30),rgba(96,110,255,0) 72%);}")
         .append(".g-b{width:980px;height:760px;right:-220px;top:-60px;background:radial-gradient(closest-side,rgba(0,170,255,0.16),rgba(0,170,255,0) 72%);}")
         .append(".page{position:relative;z-index:1;}")
         .append("header{display:flex;align-items:center;gap:14px;margin-bottom:20px;}")
         .append(".logo{width:46px;height:46px;border-radius:14px;display:flex;align-items:center;justify-content:center;")
         .append("font-weight:800;font-size:24px;color:#fff;background:linear-gradient(135deg,#6C7BFF,#9B5CFF);")
         .append("box-shadow:0 10px 30px rgba(108,123,255,0.35);}")
         .append(".word{font-size:30px;font-weight:700;letter-spacing:-0.4px;}")
         .append(".ver{font-size:13px;color:#98989f;background:rgba(255,255,255,0.07);border:1px solid rgba(255,255,255,0.09);")
         .append("padding:3px 10px;border-radius:999px;font-weight:500;}")
         .append(".hint{margin-left:auto;font-size:14px;color:#8e8e96;letter-spacing:0.2px;text-align:right;}")
         .append(SEARCH_CSS)
         .append("h2{font-size:14px;font-weight:600;letter-spacing:0.12em;margin:26px 2px 12px;color:#8e8e96;}")
         .append(".grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(240px,1fr));gap:18px;}")
         .append(TILE_CSS)
         .append(GRAD_CSS)
         .append(".pills{display:flex;flex-wrap:wrap;gap:12px;}")
         .append("a.pill{height:52px;padding:0 26px;display:inline-flex;align-items:center;border-radius:999px;")
         .append("background:rgba(255,255,255,0.07);border:1px solid rgba(255,255,255,0.09);text-decoration:none;")
         .append("color:#f5f5f7;font-size:17px;font-weight:500;outline:none;")
         .append("transition:transform .16s cubic-bezier(.2,.8,.2,1),background .16s,color .16s,box-shadow .16s;}")
         .append("a.pill:focus{transform:scale(1.06);background:#ffffff;color:#0b0b0d;border-color:transparent;")
         .append("box-shadow:0 16px 40px rgba(0,0,0,0.55);}")
         .append(".empty{color:#98989f;font-size:15px;background:rgba(255,255,255,0.05);border:1px solid rgba(255,255,255,0.08);")
         .append("border-radius:18px;padding:16px 22px;}")
         .append("@media (max-width:720px){.hint{display:none;}a.search .sk{display:none;}")
         .append("body{padding:26px 26px 40px;}h2{margin-top:22px;}}")
         .append("</style></head><body>")
         .append("<div class='glow g-a'></div><div class='glow g-b'></div><div class='page'>");

        b.append("<header><span class='logo'>T</span><span class='word'>TVBrowser</span>")
         .append("<span class='ver'>v").append(esc(BuildConfig.VERSION_NAME)).append("</span>")
         .append("<span class='hint'>方向键移动焦点 · 确定打开 · 长按确定切换鼠标模式 · 菜单键打开菜单</span></header>");

        b.append("<a class='search' href='tvb://panel/address'>")
         .append("<svg viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='2.2' stroke-linecap='round'>")
         .append("<circle cx='11' cy='11' r='7'/><path d='M20 20l-3.5-3.5'/></svg>")
         .append("<span class='st'>搜索或输入网址</span><span class='sk'>按确定键</span></a>");

        b.append("<h2>快捷访问</h2><div class='grid'>");
        for (String[] q : QUICK) tile(b, q[0], q[1], q[2], q[3]);
        b.append("</div>");

        b.append("<h2>我的书签</h2>");
        if (bookmarks.isEmpty()) {
            b.append("<div class='empty'>还没有书签。在网页中按「菜单」→「收藏」即可添加。</div>");
        } else {
            b.append("<div class='grid'>");
            int i = 0;
            for (Prefs.Entry e : bookmarks) {
                tile(b, e.title, e.url, glyph(e.title, e.url), GRADS[i++ % GRADS.length]);
            }
            b.append("</div>");
        }

        if (!history.isEmpty()) {
            b.append("<h2>最近浏览</h2><div class='grid'>");
            int n = Math.min(history.size(), 6);
            for (int i = 0; i < n; i++) {
                Prefs.Entry e = history.get(i);
                tile(b, e.title, e.url, glyph(e.title, e.url), GRADS[i % GRADS.length]);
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

        b.append("</div><script>window.addEventListener('load', function () {")
         .append("var f = document.querySelector('a.search'); if (!f) f = document.querySelector('a.tile');")
         .append("if (f) { try { f.focus(); } catch (e) {} }")
         .append("});</script></body></html>");
        return b.toString();
    }

    private static final String SEARCH_CSS =
            "a.search{display:flex;align-items:center;gap:16px;height:70px;padding:0 28px;border-radius:999px;" +
            "background:rgba(255,255,255,0.07);border:1px solid rgba(255,255,255,0.09);text-decoration:none;" +
            "color:#c7c7cf;outline:none;margin-bottom:6px;" +
            "transition:transform .16s cubic-bezier(.2,.8,.2,1),background .16s,color .16s,box-shadow .16s;}" +
            "a.search svg{width:26px;height:26px;flex:none;}" +
            "a.search .st{font-size:22px;font-weight:500;flex:1;min-width:0;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}" +
            "a.search .sk{margin-left:auto;font-size:14px;opacity:0.55;flex:none;white-space:nowrap;}" +
            "a.search:focus{background:#ffffff;color:#0b0b0d;border-color:transparent;transform:scale(1.02);" +
            "box-shadow:0 24px 60px rgba(0,0,0,0.55);}";

    private static final String TILE_CSS =
            "a.tile{display:block;border-radius:24px;padding:18px 22px;text-decoration:none;color:#ffffff;outline:none;" +
            "transition:transform .16s cubic-bezier(.2,.8,.2,1),box-shadow .16s;}" +
            "a.tile:focus{transform:scale(1.055);box-shadow:0 0 0 3px #ffffff,0 28px 60px rgba(0,0,0,0.6);}" +
            "a.tile .ico{width:42px;height:42px;border-radius:12px;background:rgba(255,255,255,0.22);" +
            "display:flex;align-items:center;justify-content:center;font-size:20px;font-weight:700;}" +
            "a.tile .ttl{display:block;font-size:22px;font-weight:650;letter-spacing:-0.2px;margin-top:11px;" +
            "white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}" +
            "a.tile .host{display:block;font-size:13px;opacity:0.72;margin-top:2px;" +
            "white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}";

    private static final String GRAD_CSS =
            "a.tile.g1{background:linear-gradient(135deg,#3E63FF,#6C4DFF);}" +
            "a.tile.g2{background:linear-gradient(135deg,#FF5E8A,#FF8A5C);}" +
            "a.tile.g3{background:linear-gradient(135deg,#00A8B5,#00CFE6);}" +
            "a.tile.g4{background:linear-gradient(135deg,#7C5CFF,#B06CFF);}" +
            "a.tile.g5{background:linear-gradient(135deg,#FF8A00,#FF5E3A);}" +
            "a.tile.g6{background:linear-gradient(135deg,#3A4150,#5B6478);}";
}
