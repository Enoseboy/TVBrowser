package app.tvbrowser;

import android.webkit.WebView;

final class BrowserTab {
    WebView web;
    String url = "";
    String title = "";
    boolean home = true;
    boolean dark = false;      // injected invert filter (夜间模式)
    boolean readerOn = false;  // reader overlay currently shown
    boolean nativeMode = false; // leave page DOM and input handlers untouched
    boolean desktop = false;   // per-tab "桌面版网站" UA override
    int zoomIdx = 2;           // index into MainActivity.PAGE_ZOOMS (2 = 100%)
}
