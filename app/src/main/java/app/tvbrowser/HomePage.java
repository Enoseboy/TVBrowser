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
         .append("body{background:#101923;color:#f5f7fa;")
         .append("font-family:-apple-system,'SF Pro Display','PingFang SC','MiSans','HarmonyOS Sans SC','Helvetica Neue','Microsoft YaHei',sans-serif;")
         .append("-webkit-font-smoothing:antialiased;padding:26px 44px 42px;overflow-x:hidden;}")
         .append(".glow{position:fixed;pointer-events:none;z-index:0;}")
         .append(".g-a{width:1100px;height:820px;left:-260px;top:-320px;background:radial-gradient(closest-side,rgba(63,126,169,0.55),rgba(63,126,169,0) 72%);}")
         .append(".g-b{width:980px;height:760px;right:-220px;top:-60px;background:radial-gradient(closest-side,rgba(116,97,167,0.42),rgba(116,97,167,0) 72%);}")
         .append(".page{position:relative;z-index:1;max-width:1360px;margin:0 auto;}")
         .append("header{display:flex;align-items:center;gap:12px;margin-bottom:18px;padding:12px 15px;border-radius:18px;background:linear-gradient(125deg,rgba(205,232,255,.14),rgba(255,255,255,.04));border:1px solid rgba(218,237,255,.22);}")
         .append(".logo{width:46px;height:46px;border-radius:14px;display:flex;align-items:center;justify-content:center;")
         .append("font-weight:800;font-size:24px;color:#fff;background:linear-gradient(135deg,#527EAB,#7171A9);")
         .append("box-shadow:0 5px 16px rgba(0,0,0,.25);}")
         .append(".word{font-size:26px;font-weight:700;letter-spacing:-0.4px;}")
         .append("header .control{margin-left:auto;height:38px;padding:0 14px;border-radius:12px;display:flex;align-items:center;color:#dfeeff;text-decoration:none;background:rgba(255,255,255,.08);border:1px solid rgba(255,255,255,.18);")
         .append("font-weight:500;flex:none;}header .control:focus{background:#dff2ff;color:#101923;}")
         .append(".hint{margin-left:auto;font-size:13px;color:#b1c0d3;letter-spacing:0.2px;text-align:right;}")
         .append(SEARCH_CSS)
         .append("h2{font-size:14px;font-weight:600;letter-spacing:0.12em;margin:26px 2px 12px;color:#8e8e96;}")
         .append(".grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(145px,1fr));gap:14px;}")
         .append(TILE_CSS)
         .append(GRAD_CSS)
         .append(".pills{display:flex;flex-wrap:wrap;gap:12px;}")
         .append("a.pill{height:52px;padding:0 26px;display:inline-flex;align-items:center;border-radius:999px;")
         .append("background:linear-gradient(135deg,rgba(198,226,252,.16),rgba(255,255,255,.06));border:1px solid rgba(218,237,255,.22);text-decoration:none;")
         .append("color:#f5f5f7;font-size:17px;font-weight:500;outline:none;")
         .append("transition:transform .16s cubic-bezier(.2,.8,.2,1),background .16s,color .16s,box-shadow .16s;}")
         .append("a.pill:focus{transform:scale(1.06);background:#ffffff;color:#0b0b0d;border-color:transparent;")
         .append("box-shadow:0 16px 40px rgba(0,0,0,0.55);}")
         .append(".empty{color:#98989f;font-size:15px;background:rgba(255,255,255,0.05);border:1px solid rgba(255,255,255,0.08);")
         .append("border-radius:18px;padding:16px 22px;}")
         .append("@supports (backdrop-filter:blur(10px)){header,a.search{backdrop-filter:blur(10px);}}")
         .append("@media (prefers-reduced-motion:reduce){a{transition:none!important;}}")
         .append("@media (max-width:720px){.hint{display:none;}a.search .sk{display:none;}")
         .append("body{padding:20px 20px 36px;}h2{margin-top:20px;}.grid{grid-template-columns:repeat(auto-fill,minmax(125px,1fr));}}")
         .append("</style></head><body>")
         .append("<div class='glow g-a'></div><div class='glow g-b'></div><div class='page'>");

        b.append("<header><span class='logo'>T</span><span class='word'>TVBrowser</span>")
         .append("<span class='hint'>方向键移动焦点 · 确定打开 · 长按确定：鼠标 · 长按返回：菜单</span><a class='control' href='tvb://panel/menu'>菜单</a></header>");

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
            "a.search{display:flex;align-items:center;gap:16px;height:62px;padding:0 24px;border-radius:20px;" +
            "background:linear-gradient(135deg,rgba(198,226,252,.16),rgba(255,255,255,.06));border:1px solid rgba(218,237,255,.22);text-decoration:none;" +
            "color:#c7c7cf;outline:none;margin-bottom:6px;" +
            "transition:transform .16s cubic-bezier(.2,.8,.2,1),background .16s,color .16s,box-shadow .16s;}" +
            "a.search svg{width:26px;height:26px;flex:none;}" +
            "a.search .st{font-size:22px;font-weight:500;flex:1;min-width:0;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}" +
            "a.search .sk{margin-left:auto;font-size:14px;opacity:0.55;flex:none;white-space:nowrap;}" +
            "a.search:focus{background:#ffffff;color:#0b0b0d;border-color:transparent;transform:scale(1.02);" +
            "box-shadow:0 24px 60px rgba(0,0,0,0.55);}";

    private static final String TILE_CSS =
            "a.tile{display:block;min-width:0;border-radius:18px;padding:16px 18px;text-decoration:none;color:#ffffff;outline:none;border:1px solid rgba(218,237,255,.24);" +
            "transition:transform .16s cubic-bezier(.2,.8,.2,1),box-shadow .16s;}" +
            "a.tile:focus{transform:scale(1.035);box-shadow:0 0 0 2px #dff2ff,0 10px 28px rgba(0,0,0,.38);}" +
            "a.tile .ico{width:42px;height:42px;border-radius:12px;background:rgba(255,255,255,0.22);" +
            "display:flex;align-items:center;justify-content:center;font-size:20px;font-weight:700;}" +
            "a.tile .ttl{display:block;font-size:18px;font-weight:650;letter-spacing:-0.2px;margin-top:11px;" +
            "white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}" +
            "a.tile .host{display:block;font-size:13px;opacity:0.72;margin-top:2px;" +
            "white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}";

    private static final String GRAD_CSS =
            "a.tile.g1{background:linear-gradient(135deg,rgba(68,106,153,.65),rgba(40,56,85,.7));}" +
            "a.tile.g2{background:linear-gradient(135deg,rgba(145,73,101,.65),rgba(61,47,76,.72));}" +
            "a.tile.g3{background:linear-gradient(135deg,rgba(42,127,139,.62),rgba(33,63,78,.72));}" +
            "a.tile.g4{background:linear-gradient(135deg,rgba(122,112,162,.62),rgba(48,62,96,.72));}" +
            "a.tile.g5{background:linear-gradient(135deg,rgba(146,104,65,.6),rgba(76,56,53,.72));}" +
            "a.tile.g6{background:linear-gradient(135deg,rgba(103,122,148,.55),rgba(42,53,73,.72));}";
}
