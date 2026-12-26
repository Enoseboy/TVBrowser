package app.tvbrowser;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient.CustomViewCallback;
import android.webkit.ValueCallback;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * TVBrowser — a remote-first WebView browser for Android TV.
 * Everything is programmatic UI (no XML layouts) so the APK stays tiny.
 */
public class MainActivity extends Activity {

    private static final int MODE_PAGE = 0;     // WebView has focus: D-pad moves DOM focus, OK clicks
    private static final int MODE_MOUSE = 1;    // Virtual mouse pointer injected in the page
    private static final int MODE_OVERLAY = 2;  // Menu / list panels / settings
    private static final int MODE_ADDRESS = 3;  // Address bar + on-screen keyboard

    private static final int REQ_FILE = 1001;
    private static final String ENGINE_CHECK = "file:///android_asset/engine-check.html";
    private static final String ERROR_BASE = "https://tvbrowser.home/error/";

    private static final float[] PAGE_ZOOMS = {0.8f, 0.9f, 1.0f, 1.15f, 1.3f, 1.5f, 1.75f};
    private static final int PAGE_ZOOM_DEFAULT = 2;

    private FrameLayout root;
    private FrameLayout webContainer;
    private ProgressBar progress;
    private TextView banner;
    private FrameLayout.LayoutParams bannerLp;
    private TextView mouseBadge;
    private TextView entryHint;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<BrowserTab> tabs = new ArrayList<>();
    private int currentIndex = -1;
    private int mode = MODE_PAGE;

    private View overlayView;
    private int nextPanelFocus = -1;
    private FrameLayout entryOverlay;
    private EditText addrEdit;
    private KeyPad keypad;
    private boolean entryForPage = false;
    private int modeBeforeEntry = MODE_PAGE;
    private long ignoreInputUntil = 0;

    private View fullscreenView;
    private CustomViewCallback fullscreenCallback;
    private ValueCallback<Uri[]> fileCallback;

    private boolean okHeld = false;
    private boolean okLong = false;
    private Runnable hideBannerTask;

    // pinyin input state for the text-entry panel
    private PinyinDict pinyinDict;
    private boolean pinyinOn = true;
    private String pinyinComp = "";
    private final List<String> pinyinCands = new ArrayList<>();

    // mouse drag state
    private boolean mouseDragging = false;
    private long mouseGestureUntil = 0;

    // downloads still in progress (polled for a completion banner)
    private final java.util.Set<Long> pendingDownloads = new java.util.HashSet<>();
    private final Runnable downloadWatch = new Runnable() {
        @Override public void run() {
            if (pendingDownloads.isEmpty()) return;
            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) { pendingDownloads.clear(); return; }
            java.util.Iterator<Long> it = pendingDownloads.iterator();
            while (it.hasNext()) {
                long id = it.next();
                String st = downloadStatus(dm, id);
                if (st.startsWith("已完成")) {
                    it.remove();
                    showBanner("下载完成：" + downloadName(id));
                } else if (st.startsWith("失败") || st.startsWith("已移除")) {
                    it.remove();
                    showBanner("下载失败：" + downloadName(id));
                }
            }
            if (!pendingDownloads.isEmpty()) ui.postDelayed(this, 1500);
        }
    };

    private String downloadName(long id) {
        for (Prefs.Download d : Prefs.downloads(this)) if (d.id == id) return d.name;
        return "文件";
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true);
        buildUi();
        immersive();
        preloadPinyin();
        String start = intentUrl(getIntent());
        if (start != null && !start.isEmpty()) {
            newTab(start);
        } else {
            newTab(null);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String url = intentUrl(intent);
        if (url == null || url.isEmpty()) return;
        if (mode == MODE_ADDRESS) closeTextEntry();
        else if (mode == MODE_OVERLAY) closeOverlay();
        else if (mode == MODE_MOUSE) exitMouseMode();
        openUrl(url);
    }

    private String intentUrl(Intent intent) {
        if (intent == null) return null;
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            return intent.getData().toString();
        }
        return intent.getStringExtra("url");
    }

    @Override
    protected void onPause() {
        super.onPause();
        WebView w = currentWeb();
        if (w != null) w.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        WebView w = currentWeb();
        if (w != null) w.onResume();
        immersive();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        for (BrowserTab t : tabs) {
            try {
                webContainer.removeView(t.web);
                t.web.destroy();
            } catch (Exception ignored) {}
        }
        tabs.clear();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) immersive();
    }

    private void immersive() {
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams attrs = getWindow().getAttributes();
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(attrs);
        }
        View d = getWindow().getDecorView();
        d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    // ------------------------------------------------------------------ pinyin dictionary

    private void preloadPinyin() {
        Thread t = new Thread(() -> {
            try {
                PinyinDict d = PinyinDict.load(getApplicationContext().getAssets().open("pinyin.txt"));
                d.setRecent(Prefs.recentWords(getApplicationContext()));
                synchronized (this) { pinyinDict = d; }
            } catch (Throwable ignored) {}
        }, "pinyin-dict");
        t.setDaemon(true);
        t.start();
    }

    private PinyinDict dict() {
        PinyinDict d = pinyinDict;
        if (d != null) return d;
        synchronized (this) {
            if (pinyinDict == null) {
                try {
                    pinyinDict = PinyinDict.load(getAssets().open("pinyin.txt"));
                    pinyinDict.setRecent(Prefs.recentWords(this));
                } catch (Throwable e) {
                    pinyinDict = null;
                }
            }
            return pinyinDict;
        }
    }

    // ------------------------------------------------------------------ UI skeleton

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        webContainer = new FrameLayout(this);
        root.addView(webContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setVisibility(View.GONE);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 4));
        plp.gravity = Gravity.TOP;
        root.addView(progress, plp);

        banner = Ui.text(this, "", 16, Ui.TEXT, false);
        banner.setBackground(Ui.round(0xCC2C2C2E, 0, Ui.dp(this, 22)));
        banner.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 10));
        banner.setVisibility(View.GONE);
        bannerLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bannerLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        bannerLp.bottomMargin = Ui.dp(this, 46);
        root.addView(banner, bannerLp);

        mouseBadge = Ui.text(this, "鼠标模式：方向键移动 · 确定键点击 · 长按确定键拖拽 · 返回键退出", 15, Ui.TEXT, false);
        mouseBadge.setBackground(Ui.round(0xCC2C2C2E, 0, Ui.dp(this, 18)));
        mouseBadge.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 8));
        mouseBadge.setVisibility(View.GONE);
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.gravity = Gravity.TOP | Gravity.END;
        mlp.topMargin = Ui.dp(this, 14);
        mlp.rightMargin = Ui.dp(this, 18);
        root.addView(mouseBadge, mlp);

        setContentView(root);
    }

    private void showBanner(String text) {
        if (banner == null) return;
        banner.setText(text);
        if (banner.getParent() != null) root.removeView(banner);
        root.addView(banner, bannerLp);
        banner.setVisibility(View.VISIBLE);
        if (hideBannerTask != null) ui.removeCallbacks(hideBannerTask);
        hideBannerTask = () -> { if (banner != null) banner.setVisibility(View.GONE); };
        ui.postDelayed(hideBannerTask, 1900);
    }

    private void raiseBanner() {
        if (banner != null && banner.getVisibility() == View.VISIBLE && banner.getParent() != null) {
            root.removeView(banner);
            root.addView(banner, bannerLp);
        }
    }

    // ------------------------------------------------------------------ tabs & webviews

    private BrowserTab current() {
        return (currentIndex >= 0 && currentIndex < tabs.size()) ? tabs.get(currentIndex) : null;
    }

    private WebView currentWeb() {
        BrowserTab t = current();
        return t == null ? null : t.web;
    }

    private BrowserTab findTab(WebView w) {
        for (BrowserTab t : tabs) if (t.web == w) return t;
        return null;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private WebView createWebView() {
        WebView w = new WebView(this);
        w.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        w.setBackgroundColor(Color.BLACK);
        w.setFocusable(true);
        w.setFocusableInTouchMode(true);
        w.setOverScrollMode(View.OVER_SCROLL_NEVER);
        w.setVerticalScrollBarEnabled(false);
        w.setHorizontalScrollBarEnabled(false);

        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setLoadsImagesAutomatically(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setDefaultTextEncodingName("utf-8");
        s.setTextZoom(Prefs.zoom(this));
        String ua = Prefs.userAgent(this, false);
        if (ua != null) s.setUserAgentString(ua);
        if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(false);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(w, true);

        w.setWebViewClient(new TvClient());
        w.setWebChromeClient(new TvChrome(w));
        w.setDownloadListener(this::onDownload);
        w.addJavascriptInterface(new TvBridge(w), "TVBHost");
        if (Build.VERSION.SDK_INT >= 26) w.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        return w;
    }

    private BrowserTab newTab(String url) {
        BrowserTab tab = new BrowserTab();
        tab.web = createWebView();
        tabs.add(tab);
        selectTab(tabs.size() - 1);
        if (url == null || url.isEmpty()) {
            loadHome(tab);
        } else {
            tab.home = false;
            tab.web.loadUrl(url);
        }
        return tab;
    }

    private void selectTab(int index) {
        if (index < 0 || index >= tabs.size()) return;
        BrowserTab t = tabs.get(index);
        WebView old = webContainer.getChildCount() == 0 ? null : (WebView) webContainer.getChildAt(0);
        if (old != t.web) {
            if (fullscreenView != null) hideFullscreen();
            if (old != null) {
                // onPause alone does not guarantee that a playing video becomes silent.
                old.evaluateJavascript("document.querySelectorAll('video,audio').forEach(function(m){m.pause()})", null);
                old.onPause();
            }
            webContainer.removeAllViews();
            webContainer.addView(t.web);
        }
        currentIndex = index;
        t.web.onResume();
        progress.setProgress(t.web.getProgress());
        progress.setVisibility(t.web.getProgress() < 100 ? View.VISIBLE : View.GONE);
        boolean page = mode == MODE_PAGE || mode == MODE_MOUSE;
        t.web.setFocusable(page);
        t.web.setFocusableInTouchMode(page);
        if (page) t.web.requestFocus();
    }

    private void closeTab(int index) {
        if (index < 0 || index >= tabs.size()) return;
        BrowserTab active = current();
        BrowserTab t = tabs.remove(index);
        try {
            webContainer.removeView(t.web);
            t.web.stopLoading();
            t.web.destroy();
        } catch (Exception ignored) {}
        if (tabs.isEmpty()) {
            currentIndex = -1;
            newTab(null);
            return;
        }
        int next = active == t ? Math.min(index, tabs.size() - 1) : tabs.indexOf(active);
        selectTab(Math.max(0, next));
    }

    private void loadHome(BrowserTab tab) {
        if (tab == null) return;
        tab.home = true;
        tab.url = "";
        tab.title = "TVBrowser";
        tab.web.loadDataWithBaseURL(Prefs.HOME_BASE, HomePage.build(this), "text/html", "utf-8", null);
    }

    private void loadHome() {
        loadHome(current());
    }

    private void openUrl(String url) {
        WebView w = currentWeb();
        if (w == null || url == null || url.isEmpty()) return;
        w.loadUrl(url);
        w.requestFocus();
    }

    // ------------------------------------------------------------------ WebViewClient

    private class TvClient extends WebViewClient {

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
            return handleUri(request.getUrl());
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return handleUri(Uri.parse(url));
        }

        @Override
        public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
            BrowserTab tab = findTab(view);
            if (tab == null) return;
            tab.readerOn = false;
            if (view == currentWeb() && mode == MODE_ADDRESS && entryForPage) {
                closeTextEntry();   // the page navigated away under an open input panel
            }
            if (url != null && !url.startsWith(Prefs.HOME_BASE)) {
                tab.home = false;
                tab.url = url;
            }
            if (view == currentWeb()) {
                progress.setVisibility(View.VISIBLE);
                progress.setProgress(5);
            }
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            BrowserTab tab = findTab(view);
            if (tab == null) return;
            if (url != null && !url.startsWith(Prefs.HOME_BASE)) {
                tab.home = false;
                tab.url = url;
            }
            if (!tab.home && url != null && !url.startsWith(Prefs.HOME_BASE)) Prefs.addHistory(MainActivity.this, tab.title, tab.url);
            if (!tab.nativeMode || tab.home || (url != null && url.startsWith(ERROR_BASE))) {
                view.evaluateJavascript(Inject.JS_FOCUS, null);
                view.evaluateJavascript(Inject.JS_INPUT_HOOK, null);
                view.evaluateJavascript(Inject.JS_EXTRAS, null);
                if (tab.dark) view.evaluateJavascript("window.__tvbDark && window.__tvbDark(true)", null);
                if (tab.zoomIdx != PAGE_ZOOM_DEFAULT) view.evaluateJavascript(Inject.jsZoom(PAGE_ZOOMS[tab.zoomIdx]), null);
            }
            if (view == currentWeb()) {
                progress.setVisibility(View.GONE);
                if (mode == MODE_MOUSE) {
                    view.evaluateJavascript(Inject.JS_MOUSE, null);
                    view.evaluateJavascript("window.__tvb && (window.__tvb.setSpeed("
                            + Prefs.mouseSpeedValue(MainActivity.this) + "), window.__tvb.show())", null);
                }
            }
        }

        @Override
        public void onReceivedError(WebView view, android.webkit.WebResourceRequest request,
                                    android.webkit.WebResourceError error) {
            if (request != null && request.isForMainFrame()) {
                showErrorPage(view, String.valueOf(request.getUrl()), String.valueOf(error.getDescription()));
            }
        }

        @Override
        public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
            BrowserTab tab = findTab(view);
            if (tab == null) return true;
            boolean active = view == currentWeb();
            if (active) {
                if (fullscreenView != null) {
                    root.removeView(fullscreenView);
                    fullscreenView = null;
                    fullscreenCallback = null;
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }
                // Do not send input or evaluate JS on the dead renderer during cleanup.
                if (entryOverlay != null) root.removeView(entryOverlay);
                entryOverlay = null;
                addrEdit = null;
                keypad = null;
                entryHint = null;
                if (overlayView != null) root.removeView(overlayView);
                overlayView = null;
                homeBackdrop(false);
                mode = MODE_PAGE;
                mouseBadge.setVisibility(View.GONE);
                okHeld = false;
                mouseDragging = false;
                touchDownTime = 0;
            }
            webContainer.removeView(view);
            view.destroy();
            tab.web = createWebView();
            tab.web.getSettings().setUserAgentString(Prefs.userAgent(MainActivity.this, tab.desktop));
            if (active) {
                selectTab(tabs.indexOf(tab));
                showBanner("网页内核已恢复，请选择重新加载");
            }
            if (tab.home || tab.url.isEmpty()) loadHome(tab);
            else showErrorPage(tab.web, tab.url, "网页进程已停止，请重新加载");
            return true;
        }

        @Override
        public void onReceivedSslError(WebView view, android.webkit.SslErrorHandler handler,
                                       android.net.http.SslError error) {
            handler.cancel();
            showBanner("证书错误，已取消打开该网页");
        }
    }

    private void showErrorPage(WebView view, String url, String desc) {
        BrowserTab tab = findTab(view);
        if (tab == null || tab.home) return;
        String html = "<!doctype html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{background:#0b0b0d;color:#f5f5f7;font-family:-apple-system,'SF Pro Display','Helvetica Neue','PingFang SC',sans-serif;padding:48px 40px;}"
                + "h1{color:#f5f5f7;font-size:34px;font-weight:700;letter-spacing:-0.4px;}"
                + "a{display:inline-block;margin-top:24px;background:rgba(255,255,255,0.1);"
                + "color:#f5f5f7;padding:16px 28px;border-radius:999px;text-decoration:none;font-size:20px;font-weight:500;outline:none;transition:transform .18s,background .18s;}"
                + "a:focus{transform:scale(1.07);background:#ffffff;color:#0b0b0d;}</style></head><body>"
                + "<h1>网页无法打开</h1>"
                + "<p style='font-size:18px;color:#98989f'>" + HomePage.esc(desc) + "</p>"
                + "<p style='font-size:15px;word-break:break-all;color:#6e6e73'>" + HomePage.esc(url) + "</p>"
                + "<a href='tvb://action/reload?u=" + Uri.encode(url) + "'>重新加载</a>"
                + "</body></html>";
        tab.url = url;
        view.loadDataWithBaseURL(ERROR_BASE, html, "text/html", "utf-8", null);
    }

    // ------------------------------------------------------------------ WebChromeClient

    private class TvChrome extends WebChromeClient {
        private final WebView owner;
        TvChrome(WebView owner) { this.owner = owner; }

        @Override
        public void onProgressChanged(WebView view, int newProgress) {
            if (view != currentWeb()) return;
            progress.setProgress(newProgress);
            progress.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
        }

        @Override
        public void onReceivedTitle(WebView view, String title) {
            BrowserTab tab = findTab(view);
            if (tab != null && title != null) tab.title = title;
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback callback) {
            if (fullscreenView != null || owner != currentWeb()) {
                callback.onCustomViewHidden();
                return;
            }
            if (mode == MODE_ADDRESS) closeTextEntry();
            if (mode == MODE_OVERLAY) closeOverlay();
            if (mode == MODE_MOUSE) exitMouseMode();
            fullscreenView = view;
            fullscreenCallback = callback;
            setWebFocusable(false);
            root.addView(view, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            view.requestFocus();
            immersive();
        }

        @Override
        public void onHideCustomView() {
            if (owner == currentWeb()) removeFullscreenView();
        }

        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
            if (view != currentWeb() || mode != MODE_PAGE && mode != MODE_MOUSE) return false;
            WebView popup = createWebView();
            BrowserTab tab = new BrowserTab();
            tab.web = popup;
            tab.home = false;
            tabs.add(tab);
            WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
            transport.setWebView(popup);
            resultMsg.sendToTarget();
            selectTab(tabs.size() - 1);
            return true;
        }

        @Override
        public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback,
                                         FileChooserParams params) {
            if (fileCallback != null) {
                fileCallback.onReceiveValue(null);
                fileCallback = null;
            }
            fileCallback = callback;
            try {
                startActivityForResult(params.createIntent(), REQ_FILE);
                return true;
            } catch (Exception e) {
                fileCallback = null;
                showBanner("无法打开文件选择器");
                return false;
            }
        }

        @Override
        public void onPermissionRequest(PermissionRequest request) {
            try { request.deny(); } catch (Exception ignored) {}
        }
    }

    private void hideFullscreen() {
        CustomViewCallback cb = fullscreenCallback;
        fullscreenCallback = null;
        if (cb != null) {
            try { cb.onCustomViewHidden(); } catch (Exception ignored) {}
        }
        removeFullscreenView();
    }

    private void removeFullscreenView() {
        if (fullscreenView != null) {
            try { root.removeView(fullscreenView); } catch (Exception ignored) {}
            fullscreenView = null;
        }
        fullscreenCallback = null;
        setWebFocusable(mode == MODE_PAGE || mode == MODE_MOUSE);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (mode == MODE_PAGE) {
            WebView w = currentWeb();
            if (w != null) w.requestFocus();
        }
    }

    // ------------------------------------------------------------------ downloads / file chooser

    private void onDownload(String url, String userAgent, String contentDisposition, String mimetype, long contentLength) {
        if (url == null || url.startsWith("blob:") || url.startsWith("data:")) {
            showBanner("暂不支持下载这种链接");
            return;
        }
        try {
            String name = URLUtil.guessFileName(url, contentDisposition, mimetype);
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            if (mimetype != null) req.setMimeType(mimetype);
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) req.addRequestHeader("Cookie", cookie);
            if (userAgent != null) req.addRequestHeader("User-Agent", userAgent);
            req.setTitle(name);
            req.setDescription("TVBrowser 下载");
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalFilesDir(MainActivity.this, Environment.DIRECTORY_DOWNLOADS, name);
            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm != null) {
                long id = dm.enqueue(req);
                Prefs.addDownload(this, id, name, url);
                pendingDownloads.add(id);
                ui.removeCallbacks(downloadWatch);
                ui.postDelayed(downloadWatch, 1500);
                showBanner("开始下载：" + name);
            }
        } catch (Exception e) {
            showBanner("下载失败：" + e.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            if (fileCallback == null) return;
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null) {
                if (data.getData() != null) {
                    result = new Uri[]{ data.getData() };
                } else if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    result = new Uri[n];
                    for (int i = 0; i < n; i++) result[i] = data.getClipData().getItemAt(i).getUri();
                }
            }
            fileCallback.onReceiveValue(result);
            fileCallback = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    // ------------------------------------------------------------------ URL handling

    /** @return true when we consumed the URI (shouldOverrideUrlLoading result). */
    private boolean handleUri(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme();
        if (scheme == null) return false;
        scheme = scheme.toLowerCase();
        if (scheme.equals("http") || scheme.equals("https") || scheme.equals("about")
                || scheme.equals("data") || scheme.equals("javascript") || scheme.equals("blob")) {
            return false;
        }
        if (scheme.equals("tvb")) {
            handleTvb(uri);
            return true;
        }
        if (scheme.equals("intent")) {
            try {
                Intent i = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME);
                i.addCategory(Intent.CATEGORY_BROWSABLE);
                i.setComponent(null);
                i.setSelector(null);
                startActivity(i);
            } catch (Exception e) {
                showBanner("没有能打开此链接的应用");
            }
            return true;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, uri);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            showBanner("无法打开此类链接：" + scheme);
        }
        return true;
    }

    private void handleTvb(Uri uri) {
        final String host = uri.getHost() == null ? "" : uri.getHost();
        final String path = uri.getPath() == null ? "" : uri.getPath();
        final String u = uri.getQueryParameter("u");
        ui.post(() -> {
            if (host.equals("panel")) {
                if (path.endsWith("menu")) openMenu();
                else if (path.endsWith("address")) openAddressBar();
                else if (path.endsWith("bookmarks")) showBookmarksPanel();
                else if (path.endsWith("history")) showHistoryPanel();
                else if (path.endsWith("settings")) showSettingsPanel();
                else if (path.endsWith("tabs")) showTabsPanel();
                else if (path.endsWith("downloads")) showDownloadsPanel();
            } else if (host.equals("action")) {
                if (path.endsWith("reload")) {
                    WebView w = currentWeb();
                    if (w != null) {
                        if (u != null && (u.startsWith("https://") || u.startsWith("http://") || u.equals(ENGINE_CHECK))) w.loadUrl(u);
                        else w.reload();
                    }
                } else if (path.endsWith("home")) {
                    loadHome();
                }
            } else if (host.equals("open")) {
                if (u != null && !u.isEmpty()) openUrl(u);
            }
        });
    }

    // ------------------------------------------------------------------ key handling

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        final int kc = e.getKeyCode();
        final boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        final boolean up = e.getAction() == KeyEvent.ACTION_UP;

        if (mode == MODE_ADDRESS) {
            if (up && kc == KeyEvent.KEYCODE_BACK) {
                closeTextEntry();
                return true;
            }
            return super.dispatchKeyEvent(e);
        }

        if (mode == MODE_OVERLAY) {
            if (up && kc == KeyEvent.KEYCODE_BACK) {
                closeOverlay();
                return true;
            }
            return super.dispatchKeyEvent(e);
        }

        if (fullscreenView != null) {
            if (up && kc == KeyEvent.KEYCODE_BACK) {
                hideFullscreen();
                return true;
            }
            return super.dispatchKeyEvent(e);
        }

        if (mode == MODE_MOUSE) {
            switch (kc) {
                case KeyEvent.KEYCODE_DPAD_LEFT:  mouseMove(-1, 0, e); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: mouseMove(1, 0, e); return true;
                case KeyEvent.KEYCODE_DPAD_UP:    mouseMove(0, -1, e); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:  mouseMove(0, 1, e); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if (down) {
                        if (e.getRepeatCount() == 0) {
                            okHeld = true;
                            mouseDragging = false;
                        } else if (okHeld && !mouseDragging) {
                            // holding OK: the key-repeat event starts the drag (mousedown held)
                            mouseDragging = true;
                            mouseGestureUntil = SystemClock.uptimeMillis() + 1500;
                            WebView mw = currentWeb();
                            if (mw != null) mw.evaluateJavascript("window.__tvb && window.__tvb.down()", null);
                            showBanner("拖拽中：方向键移动 · 松开确定键结束");
                        }
                    } else {
                        boolean wasDrag = mouseDragging;
                        boolean wasHeld = okHeld;
                        mouseDragging = false;
                        okHeld = false;
                        if (wasDrag) mouseDragEnd();
                        else if (wasHeld) mouseClick();
                    }
                    return true;
                case KeyEvent.KEYCODE_BACK:
                    if (up) exitMouseMode();
                    return true;
                case KeyEvent.KEYCODE_MENU:
                    if (up) { exitMouseMode(); openMenu(); }
                    return true;
                default:
                    return super.dispatchKeyEvent(e);
            }
        }

        // MODE_PAGE
        if (kc == KeyEvent.KEYCODE_MENU) {
            if (up) openMenu();
            return true;
        }
        if (kc == KeyEvent.KEYCODE_SEARCH) {
            if (down) openAddressBar();
            return true;
        }
        if (kc == KeyEvent.KEYCODE_BACK) {
            if (up && !e.isCanceled()) {
                if (e.getEventTime() - e.getDownTime() >= 550) openMenu();
                else handleBack();
            }
            return true;
        }
        if (kc == KeyEvent.KEYCODE_DPAD_CENTER || kc == KeyEvent.KEYCODE_ENTER || kc == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            WebView w = currentWeb();
            if (w != null && w.hasFocus()) {
                if (down) {
                    if (e.getRepeatCount() == 0) {
                        okHeld = true;
                        okLong = false;
                    } else if (okHeld) {
                        okLong = true;
                    }
                    return true;
                } else {
                    boolean wasLong = okLong;
                    boolean wasHeld = okHeld;
                    okHeld = false;
                    okLong = false;
                    if (wasLong) enterMouseMode();
                    else if (wasHeld) replayCenter(w, kc);
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(e);
    }

    private void replayCenter(WebView w, int keyCode) {
        long t = SystemClock.uptimeMillis();
        w.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, keyCode, 0));
        w.dispatchKeyEvent(new KeyEvent(t, t + 20, KeyEvent.ACTION_UP, keyCode, 0));
        ui.postDelayed(() -> checkActiveInput(w), 60);
    }

    @Override
    public void onBackPressed() {
        if (fullscreenView != null) { hideFullscreen(); return; }
        if (mode == MODE_ADDRESS) { closeTextEntry(); return; }
        if (mode == MODE_OVERLAY) { closeOverlay(); return; }
        if (mode == MODE_MOUSE) { exitMouseMode(); return; }
        handleBack();
    }

    private void handleBack() {
        WebView w = currentWeb();
        BrowserTab t = current();
        if (w == null || t == null) { finish(); return; }
        if (t.readerOn) { setReader(t, false); showBanner("已退出阅读模式"); return; }
        if (w.canGoBack()) { w.goBack(); return; }
        if (!t.home) { loadHome(t); return; }
        finish();
    }

    // ------------------------------------------------------------------ overlays

    private void homeBackdrop(boolean on) {
        if (Build.VERSION.SDK_INT >= 31) {
            BrowserTab t = current();
            // Real blur is reserved for the static home surface; arbitrary pages/video keep a cheap tinted backdrop.
            webContainer.setRenderEffect(on && t != null && t.home
                    ? android.graphics.RenderEffect.createBlurEffect(Ui.dp(this, 8), Ui.dp(this, 8),
                        android.graphics.Shader.TileMode.CLAMP) : null);
        }
    }

    private void removeOverlayView() {
        homeBackdrop(false);
        if (overlayView != null) {
            try { root.removeView(overlayView); } catch (Exception ignored) {}
            overlayView = null;
            setWebFocusable(true);
        }
    }

    /**
     * While one of our overlays is open the page behind must not grab focus (pages with autofocus
     * or Chromium error pages do), otherwise arrow keys and OK end up acting on the page.
     */
    private void setWebFocusable(boolean focusable) {
        for (BrowserTab t : tabs) {
            if (t.web == null) continue;
            t.web.setFocusable(focusable);
            t.web.setFocusableInTouchMode(focusable);
        }
    }

    private void closeOverlay() {
        removeOverlayView();
        if (mode == MODE_OVERLAY) mode = MODE_PAGE;
        WebView w = currentWeb();
        if (w != null && mode == MODE_PAGE) w.requestFocus();
    }

    private void openMenu() {
        if (mode != MODE_PAGE) return;
        if (fullscreenView != null) return;
        hideIme();
        removeOverlayView();
        setWebFocusable(false);
        mode = MODE_OVERLAY;

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0x9408111D);
        overlay.setClipChildren(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        // Compact layout on short screens (e.g. phones in landscape, ~411dp) so all 5 rows fit.
        boolean compact = getResources().getConfiguration().screenHeightDp < 480;
        int pad = Ui.dp(this, compact ? 18 : 26);
        col.setPadding(pad, pad, pad, pad);
        col.setBackground(Ui.panelBg(this));
        col.setElevation(Ui.dp(this, 18));

        BrowserTab tab = current();
        String pageName = tab == null || tab.home ? "起始页" : shortLabel(tab.title, tab.url);
        TextView title = Ui.text(this, "浏览器  ·  " + pageName, compact ? 18 : 23, Ui.TEXT, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean narrow = getResources().getConfiguration().screenWidthDp < 520
                && getResources().getConfiguration().screenHeightDp >= 540;
        String[][] items = narrow ? new String[][] {
                {"地址栏", "鼠标", "刷新"},
                {"主页", "后退", "前进"},
                {"收藏", "标签页", "书签"},
                {"历史", "下载", "设置"},
                {"阅读", "夜间", "放大"},
                {"缩小", "桌面版", "原生模式"},
                {"退出", "", ""}
        } : new String[][] {
                {"地址栏", "鼠标", "刷新", "主页"},
                {"后退", "前进", "收藏", "标签页"},
                {"书签", "历史", "下载", "设置"},
                {"阅读", "夜间", "放大", "缩小"},
                {"桌面版", "原生模式", "退出", ""}
        };
        Button first = null;
        int gap = Ui.dp(this, compact ? 8 : 10);
        int rowH = Ui.dp(this, compact ? 46 : narrow ? 46 : 56);
        for (String[] rowItems : items) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, rowH);
            rlp.topMargin = gap;
            row.setLayoutParams(rlp);
            for (String label : rowItems) {
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                blp.leftMargin = Ui.dp(this, 5);
                blp.rightMargin = Ui.dp(this, 5);
                if (label.isEmpty()) {
                    row.addView(new View(this), blp);
                    continue;
                }
                final String action = label;
                String shown = "原生模式".equals(label) && tab != null && tab.nativeMode ? "遥控增强" : label;
                Button b = Ui.button(this, shown, compact ? 15 : 18);
                b.setSingleLine(true);
                b.setEllipsize(TextUtils.TruncateAt.END);
                b.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
                b.setOnClickListener(v -> {
                    closeOverlay();
                    onMenuAction(action);
                });
                row.addView(b, blp);
                if (first == null) first = b;
            }
            col.addView(row);
        }

        TextView hint = Ui.text(this, "方向键选择 · 确定执行 · 返回键关闭", compact ? 12 : 13, Ui.MUTED, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(this, compact ? 10 : 16);
        col.addView(hint, hlp);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        int hm = (int) (getResources().getDisplayMetrics().widthPixels * (compact ? 0.12 : 0.08));
        clp.leftMargin = hm;
        clp.rightMargin = hm;
        overlay.addView(col, clp);
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlayView = overlay;
        homeBackdrop(true);
        Ui.reveal(col, this);
        raiseBanner();
        final Button ff = first;
        overlay.post(() -> {
            if (ff != null) ff.requestFocus();
            hideIme();
            ui.postDelayed(this::hideIme, 150);
            ui.postDelayed(this::hideIme, 400);
        });
    }

    private void onMenuAction(String label) {
        switch (label) {
            case "地址栏":
                openAddressBar();
                break;
            case "鼠标":
            case "鼠标模式":
                enterMouseMode();
                break;
            case "刷新":
                if (current() != null && current().home) loadHome();
                else if (currentWeb() != null) currentWeb().reload();
                break;
            case "主页":
                loadHome();
                break;
            case "后退": {
                WebView w = currentWeb();
                if (w != null && w.canGoBack()) w.goBack();
                else showBanner("没有上一页");
                break;
            }
            case "前进": {
                WebView w = currentWeb();
                if (w != null && w.canGoForward()) w.goForward();
                else showBanner("没有下一页");
                break;
            }
            case "收藏":
                toggleBookmark();
                break;
            case "标签页":
                showTabsPanel();
                break;
            case "书签":
                showBookmarksPanel();
                break;
            case "历史":
                showHistoryPanel();
                break;
            case "设置":
                showSettingsPanel();
                break;
            case "下载":
                showDownloadsPanel();
                break;
            case "阅读":
                toggleReader();
                break;
            case "夜间":
                toggleDark();
                break;
            case "放大":
                zoomStep(1);
                break;
            case "缩小":
                zoomStep(-1);
                break;
            case "原生模式":
                toggleNativeMode();
                break;
            case "桌面版":
                toggleDesktopMode();
                break;
            case "退出":
                finish();
                break;
            default:
                break;
        }
    }

    // ------------------------------------------------------------------ page tools: reader / dark / zoom / desktop UA

    private void toggleReader() {
        BrowserTab t = current();
        if (t == null) return;
        if (t.nativeMode && !t.home) { showBanner("原生模式下请先恢复遥控增强"); return; }
        if (t.home) { showBanner("起始页不支持阅读模式"); return; }
        setReader(t, !t.readerOn);
    }

    private void setReader(BrowserTab t, boolean on) {
        if (t == null) return;
        t.readerOn = on;
        t.web.evaluateJavascript(on
                ? "window.__tvbReader && window.__tvbReader.on()"
                : "window.__tvbReader && window.__tvbReader.off()", null);
        showBanner(on ? "阅读模式：已提取正文 · 返回键退出" : "已退出阅读模式");
    }

    private void toggleDark() {
        BrowserTab t = current();
        if (t == null) return;
        if (t.nativeMode && !t.home) { showBanner("原生模式下请先恢复遥控增强"); return; }
        t.dark = !t.dark;
        t.web.evaluateJavascript("window.__tvbDark && window.__tvbDark(" + t.dark + ")", null);
        showBanner(t.dark ? "夜间模式已开启" : "夜间模式已关闭");
    }

    private void zoomStep(int dir) {
        BrowserTab t = current();
        if (t == null) return;
        if (t.nativeMode && !t.home) { showBanner("原生模式下请先恢复遥控增强"); return; }
        int idx = Math.max(0, Math.min(PAGE_ZOOMS.length - 1, t.zoomIdx + dir));
        if (idx == t.zoomIdx) {
            showBanner(dir > 0 ? "已放到最大" : "已缩到最小");
            return;
        }
        t.zoomIdx = idx;
        t.web.evaluateJavascript(Inject.jsZoom(PAGE_ZOOMS[idx]), null);
        showBanner("网页缩放：" + Math.round(PAGE_ZOOMS[idx] * 100) + "%");
    }

    private void toggleNativeMode() {
        BrowserTab t = current();
        if (t == null || t.home) { showBanner("打开网页后可切换兼容模式"); return; }
        t.nativeMode = !t.nativeMode;
        t.dark = false;
        t.readerOn = false;
        t.zoomIdx = PAGE_ZOOM_DEFAULT;
        t.web.reload();
        showBanner(t.nativeMode ? "原生网页模式：保留网页自己的事件与动画"
                : "已恢复遥控增强模式");
    }

    private void toggleDesktopMode() {
        BrowserTab t = current();
        if (t == null) return;
        t.desktop = !t.desktop;
        t.web.getSettings().setUserAgentString(Prefs.userAgent(this, t.desktop));
        if (!t.home) t.web.reload();
        showBanner(t.desktop ? "已切换为桌面版网站" : "已切换为手机版网站");
    }

    // ------------------------------------------------------------------ downloads panel

    private void showDownloadsPanel() {
        final List<Prefs.Download> list = Prefs.downloads(this);
        final DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
        showPanel("下载", l -> {
            Button refresh = listButton("刷新状态", v -> showDownloadsPanel());
            addRow(l, refresh, null);
            Button clear = listButton("清除已结束的记录", v -> {
                for (Prefs.Download d : list) {
                    String st = downloadStatus(dm, d.id);
                    if (st.startsWith("已完成") || st.startsWith("失败") || st.startsWith("已移除")) {
                        Prefs.removeDownload(MainActivity.this, d.id);
                    }
                }
                showBanner("已清除结束的下载记录");
                showDownloadsPanel();
            });
            addRow(l, clear, null);
            if (list.isEmpty()) {
                addEmptyText(l, "还没有下载记录。网页里点下载链接就会出现在这里。");
            }
            for (Prefs.Download d : list) {
                final long id = d.id;
                String status = downloadStatus(dm, id);
                Button open = listButton(d.name + "  ·  " + status, v -> openDownload(dm, d));
                Button del = listButton("删除", v -> {
                    if (dm != null) {
                        try { dm.remove(id); } catch (Exception ignored) {}
                    }
                    Prefs.removeDownload(MainActivity.this, id);
                    showBanner("已删除下载记录");
                    showDownloadsPanel();
                });
                addRow(l, open, del);
            }
        });
    }

    private String downloadStatus(DownloadManager dm, long id) {
        if (dm == null) return "状态未知";
        Cursor c = null;
        try {
            c = dm.query(new DownloadManager.Query().setFilterById(id));
            if (c == null || !c.moveToFirst()) return "已移除";
            int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            long done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
            long total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
            switch (st) {
                case DownloadManager.STATUS_SUCCESSFUL:
                    return "已完成";
                case DownloadManager.STATUS_FAILED:
                    return "失败";
                case DownloadManager.STATUS_PAUSED:
                    return "已暂停";
                case DownloadManager.STATUS_PENDING:
                    return "等待中";
                case DownloadManager.STATUS_RUNNING:
                    if (total > 0) return "下载中 " + Math.min(100, (int) (done * 100 / total)) + "%";
                    return "下载中";
                default:
                    return "状态未知";
            }
        } catch (Exception e) {
            return "状态未知";
        } finally {
            if (c != null) try { c.close(); } catch (Exception ignored) {}
        }
    }

    private void openDownload(DownloadManager dm, Prefs.Download d) {
        if (dm == null) return;
        String st = downloadStatus(dm, d.id);
        if (!st.startsWith("已完成")) {
            showBanner("还没下载完成（" + st + "）");
            return;
        }
        try {
            Uri uri = dm.getUriForDownloadedFile(d.id);
            if (uri == null) { showBanner("下载文件已不存在"); return; }
            String mime = dm.getMimeTypeForDownloadedFile(d.id);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, mime == null ? "*/*" : mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            showBanner("没有能打开这个文件的应用");
        }
    }

    private void toggleBookmark() {
        BrowserTab t = current();
        if (t == null || t.url.isEmpty()
                || !(t.url.startsWith("http://") || t.url.startsWith("https://"))) {
            showBanner("当前页面不能收藏");
            return;
        }
        String name = (t.title == null || t.title.trim().isEmpty()) ? HomePage.hostOf(t.url) : t.title.trim();
        if (Prefs.isBookmarked(this, t.url)) {
            Prefs.removeBookmark(this, t.url);
            showBanner("已取消收藏");
        } else {
            Prefs.addBookmark(this, name, t.url);
            showBanner("已收藏：" + name);
        }
    }

    // ------------------------------------------------------------------ list panels

    private interface PanelFill { void fill(LinearLayout list); }

    private void showPanel(String title, PanelFill fill) {
        hideIme();
        removeOverlayView();
        setWebFocusable(false);
        mode = MODE_OVERLAY;
        final int wantFocus = nextPanelFocus;
        nextPanelFocus = -1;

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0x9408111D);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 26);
        col.setPadding(pad, pad, pad, pad);
        col.setBackground(Ui.panelBg(this));
        col.setClipChildren(false);
        col.setClipToPadding(false);
        col.setElevation(Ui.dp(this, 18));

        TextView tv = Ui.text(this, title, 28, Ui.TEXT, true);
        col.addView(tv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView sc = new ScrollView(this);
        sc.setFocusable(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(true);
        fill.fill(list);
        sc.addView(list);

        // Size the floating panel to its content (capped at 56% of the screen height) so short
        // lists look like a compact Apple TV sheet instead of a huge mostly-empty box.
        int contentH = 0;
        for (int i = 0; i < list.getChildCount(); i++) {
            View ch = list.getChildAt(i);
            ViewGroup.LayoutParams lp = ch.getLayoutParams();
            int h = lp != null && lp.height > 0 ? lp.height : Ui.dp(this, 60);
            int mt = lp instanceof LinearLayout.LayoutParams
                    ? ((LinearLayout.LayoutParams) lp).topMargin : 0;
            contentH += h + Math.max(0, mt);
        }
        int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.56f);
        int listH = Math.max(Ui.dp(this, 60), Math.min(contentH, maxH));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, listH);
        slp.topMargin = Ui.dp(this, 16);
        col.addView(sc, slp);

        TextView hint = Ui.text(this, "方向键选择 · 确定执行 · 返回键关闭", 13, Ui.MUTED, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(this, 16);
        col.addView(hint, hlp);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        int hm = (int) (getResources().getDisplayMetrics().widthPixels * 0.10);
        clp.leftMargin = hm;
        clp.rightMargin = hm;
        overlay.addView(col, clp);

        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlayView = overlay;
        homeBackdrop(true);
        Ui.reveal(col, this);
        raiseBanner();

        list.post(() -> {
            sc.setClipBounds(new Rect(0, 0, sc.getWidth(), sc.getHeight()));
            View f = null;
            if (wantFocus >= 0 && wantFocus < list.getChildCount()) {
                View ch = list.getChildAt(wantFocus);
                if (ch instanceof ViewGroup) f = findFirstFocusable((ViewGroup) ch);
            }
            if (f == null) f = findFirstFocusable(list);
            if (f != null) f.requestFocus();
            hideIme();
            ui.postDelayed(this::hideIme, 150);
            ui.postDelayed(this::hideIme, 400);
        });
    }

    private View findFirstFocusable(ViewGroup g) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c.isFocusable()) return c;
            if (c instanceof ViewGroup) {
                View r = findFirstFocusable((ViewGroup) c);
                if (r != null) return r;
            }
        }
        return null;
    }

    private Button listButton(String text, View.OnClickListener click) {
        Button b = Ui.button(this, text, 19, false);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        b.setPadding(Ui.dp(this, 22), 0, Ui.dp(this, 22), 0);
        b.setMaxLines(2);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setOnClickListener(click);
        return b;
    }

    private void addRow(LinearLayout list, View main, View extra) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClipChildren(false);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 60));
        rlp.topMargin = Ui.dp(this, 10);
        row.setLayoutParams(rlp);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        row.addView(main, mlp);
        if (extra != null) {
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    Ui.dp(this, 104), ViewGroup.LayoutParams.MATCH_PARENT);
            elp.leftMargin = Ui.dp(this, 10);
            row.addView(extra, elp);
        }
        list.addView(row);
    }

    private void addEmptyText(LinearLayout list, String text) {
        TextView tv = Ui.text(this, text, 16, Ui.MUTED, false);
        tv.setPadding(Ui.dp(this, 6), Ui.dp(this, 16), 0, 0);
        list.addView(tv);
    }

    private String shortLabel(String title, String url) {
        if (title != null && !title.trim().isEmpty()) return title.trim();
        return HomePage.hostOf(url);
    }

    private void showTabsPanel() {
        showPanel("标签页（" + tabs.size() + "）", list -> {
            Button add = listButton("＋ 新建标签页", v -> {
                removeOverlayView();
                mode = MODE_PAGE;
                newTab(null);
            });
            addRow(list, add, null);
            for (int i = 0; i < tabs.size(); i++) {
                final int idx = i;
                BrowserTab t = tabs.get(i);
                String name = t.home ? "起始页" : (t.title == null || t.title.trim().isEmpty()
                        ? HomePage.hostOf(t.url) : t.title.trim());
                String label = (i == currentIndex ? "● " : "○ ") + (i + 1) + ". " + name;
                Button open = listButton(label, v -> {
                    removeOverlayView();
                    mode = MODE_PAGE;
                    selectTab(idx);
                });
                open.setSingleLine(true);
                open.setMaxLines(1);
                open.setEllipsize(TextUtils.TruncateAt.END);
                Button close = listButton("关闭", v -> {
                    closeTab(idx);
                    showTabsPanel();
                });
                addRow(list, open, close);
            }
        });
    }

    private void showBookmarksPanel() {
        List<Prefs.Entry> bm = Prefs.bookmarks(this);
        showPanel("书签", list -> {
            BrowserTab ct = current();
            final boolean canAdd = ct != null && !ct.home
                    && (ct.url.startsWith("http://") || ct.url.startsWith("https://"));
            String addLabel = canAdd ? "＋ 收藏当前页：" + shortLabel(ct.title, ct.url) : "＋ 收藏当前页（当前没有可收藏的网页）";
            Button add = listButton(addLabel, v -> {
                if (!canAdd) { showBanner("当前页面不能收藏"); return; }
                if (!Prefs.isBookmarked(this, ct.url)) Prefs.addBookmark(this, shortLabel(ct.title, ct.url), ct.url);
                showBanner("已收藏：" + shortLabel(ct.title, ct.url));
                showBookmarksPanel();
            });
            addRow(list, add, null);
            if (bm.isEmpty()) {
                addEmptyText(list, "还没有收藏。浏览网页时按「菜单」→「收藏」即可添加。");
            }
            for (Prefs.Entry e : bm) {
                Button open = listButton(shortLabel(e.title, e.url) + "  ·  " + HomePage.hostOf(e.url), v -> {
                    removeOverlayView();
                    mode = MODE_PAGE;
                    openUrl(e.url);
                });
                Button del = listButton("删除", v -> {
                    Prefs.removeBookmark(MainActivity.this, e.url);
                    showBanner("已删除书签");
                    showBookmarksPanel();
                });
                addRow(list, open, del);
            }
        });
    }

    private void showHistoryPanel() {
        List<Prefs.Entry> hist = Prefs.history(this);
        showPanel("历史记录", list -> {
            Button clear = listButton("清空历史记录", v -> {
                Prefs.clearHistory(MainActivity.this);
                showBanner("历史记录已清空");
                showHistoryPanel();
            });
            addRow(list, clear, null);
            if (hist.isEmpty()) {
                addEmptyText(list, "暂无历史记录。");
            }
            for (Prefs.Entry e : hist) {
                Button open = listButton(shortLabel(e.title, e.url) + "  ·  " + HomePage.hostOf(e.url), v -> {
                    removeOverlayView();
                    mode = MODE_PAGE;
                    openUrl(e.url);
                });
                addRow(list, open, null);
            }
        });
    }

    private void applySettingsToTabs() {
        int zoom = Prefs.zoom(this);
        for (BrowserTab t : tabs) {
            WebSettings s = t.web.getSettings();
            s.setUserAgentString(Prefs.userAgent(this, t.desktop));
            s.setTextZoom(zoom);
        }
    }

    private void showSettingsPanel() {
        showPanel("设置", list -> {
            Button se = listButton("搜索引擎：" + Prefs.SEARCH_NAMES[Prefs.searchEngine(this)], v -> {
                int next = (Prefs.searchEngine(this) + 1) % Prefs.SEARCH_NAMES.length;
                Prefs.setSearchEngine(this, next);
                nextPanelFocus = 0;
                showSettingsPanel();
                showBanner("搜索引擎：" + Prefs.SEARCH_NAMES[next]);
            });
            addRow(list, se, null);

            Button ua = listButton("浏览器标识（User-Agent）：" + Prefs.UA_NAMES[Prefs.uaMode(this)], v -> {
                int next = (Prefs.uaMode(this) + 1) % Prefs.UA_NAMES.length;
                Prefs.setUaMode(this, next);
                applySettingsToTabs();
                BrowserTab ct = current();
                if (ct != null && !ct.home) ct.web.reload();
                nextPanelFocus = 1;
                showSettingsPanel();
                showBanner("浏览器标识：" + Prefs.UA_NAMES[next]);
            });
            addRow(list, ua, null);

            Button zoom = listButton("字体大小：" + Prefs.zoom(this) + "%", v -> {
                int cur = Prefs.zoom(this);
                int idx = 0;
                for (int i = 0; i < Prefs.ZOOMS.length; i++) if (Prefs.ZOOMS[i] == cur) idx = i;
                int next = Prefs.ZOOMS[(idx + 1) % Prefs.ZOOMS.length];
                Prefs.setZoom(this, next);
                applySettingsToTabs();
                nextPanelFocus = 2;
                showSettingsPanel();
                showBanner("字体大小：" + next + "%");
            });
            addRow(list, zoom, null);

            Button speed = listButton("鼠标速度：" + Prefs.MOUSE_SPEED_NAMES[Prefs.mouseSpeed(this)], v -> {
                int next = (Prefs.mouseSpeed(this) + 1) % Prefs.MOUSE_SPEED_NAMES.length;
                Prefs.setMouseSpeed(this, next);
                if (mode == MODE_MOUSE) {
                    WebView mw = currentWeb();
                    if (mw != null) mw.evaluateJavascript("window.__tvb && window.__tvb.setSpeed("
                            + Prefs.MOUSE_SPEED_VALUES[next] + ")", null);
                }
                nextPanelFocus = 3;
                showSettingsPanel();
                showBanner("鼠标速度：" + Prefs.MOUSE_SPEED_NAMES[next]);
            });
            addRow(list, speed, null);

            Button pinyin = listButton("中文拼音输入：" + (Prefs.pinyinOn(this) ? "开" : "关"), v -> {
                boolean next = !Prefs.pinyinOn(this);
                Prefs.setPinyinOn(this, next);
                nextPanelFocus = 4;
                showSettingsPanel();
                showBanner("中文拼音输入：" + (next ? "开" : "关"));
            });
            addRow(list, pinyin, null);

            Button clear = listButton("清除 Cookie 与缓存", v -> {
                CookieManager cm = CookieManager.getInstance();
                cm.removeAllCookies(null);
                cm.flush();
                for (BrowserTab t : tabs) {
                    t.web.clearCache(true);
                    t.web.clearHistory();
                }
                showBanner("已清除 Cookie 与缓存");
            });
            addRow(list, clear, null);

            Button engine = listButton("网页内核与媒体自检", v -> {
                closeOverlay();
                openUrl(ENGINE_CHECK);
            });
            addRow(list, engine, null);

            Button about = listButton("关于 TVBrowser v" + BuildConfig.VERSION_NAME, v ->
                    showBanner("TVBrowser：为电视遥控器设计的浏览器"));
            addRow(list, about, null);
        });
    }

    // ------------------------------------------------------------------ text entry: address bar + web input panel

    private void openAddressBar() {
        if (mode == MODE_ADDRESS) return;
        String initial = "";
        BrowserTab ct = current();
        if (ct != null && !ct.home && !ct.url.isEmpty()) initial = ct.url;
        openTextEntry(false, "text", "", initial);
    }

    /** Opens the on-screen keypad to type into a web page input (does not rely on the TV's system IME). */
    private void openInputPanel(String kind, String hint, String value) {
        openTextEntry(true, kind, hint, value);
    }

    private void openTextEntry(boolean forPage, String kind, String hint, String initial) {
        if (mode == MODE_ADDRESS) return;
        removeOverlayView();
        setWebFocusable(false);
        entryForPage = forPage;
        modeBeforeEntry = mode;
        if (mode == MODE_MOUSE) {
            mouseBadge.setVisibility(View.GONE);
            WebView mw = currentWeb();
            if (mw != null) mw.evaluateJavascript("window.__tvb && window.__tvb.hide()", null);
        }
        mode = MODE_ADDRESS;
        hideIme();
        if (forPage) {
            // Suppress page focusin callbacks for the whole time the panel is open (and the short grace after it closes),
            // otherwise the focus restore when the WebView regains view focus would overwrite window.__tvb_input.
            WebView sw = currentWeb();
            if (sw != null) sw.evaluateJavascript("window.__tvbSuppressInputUntil = Date.now() + 3600000;", null);
        }

        entryOverlay = new FrameLayout(this);
        entryOverlay.setBackground(Ui.panelBg(this));
        final boolean compact = getResources().getDisplayMetrics().heightPixels < Ui.dp(this, 540);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, compact ? 18 : 30);
        col.setPadding(pad, pad, pad, pad);

        String cleanHint = hint == null ? "" : hint.trim();
        String titleText = forPage
                ? (cleanHint.isEmpty() ? "输入内容" : "输入：" + cleanHint)
                : "地址或搜索";
        TextView label = Ui.text(this, titleText, compact ? 19 : 22, Ui.TEXT, true);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(label);

        addrEdit = new EditText(this);
        addrEdit.setSingleLine(true);
        addrEdit.setTextSize(compact ? 19 : 21);
        addrEdit.setTextColor(Ui.inputText());
        addrEdit.setHintTextColor(Ui.inputHint());
        addrEdit.setHint(forPage
                ? (cleanHint.isEmpty() ? "请输入" : cleanHint)
                : "输入网址或搜索内容");
        addrEdit.setBackground(Ui.inputBg(this));
        addrEdit.setPadding(Ui.dp(this, 18), Ui.dp(this, compact ? 8 : 12), Ui.dp(this, 18), Ui.dp(this, compact ? 8 : 12));
        addrEdit.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | (forPage ? 0 : InputType.TYPE_TEXT_VARIATION_URI));
        addrEdit.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        addrEdit.setShowSoftInputOnFocus(false);
        if (initial != null && !initial.isEmpty()) {
            addrEdit.setText(initial);
            addrEdit.selectAll();
        }

        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, compact ? 46 : 56));
        elp.topMargin = Ui.dp(this, compact ? 8 : 12);
        col.addView(addrEdit, elp);

        keypad = new KeyPad(this, "num".equals(kind), compact);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.topMargin = Ui.dp(this, compact ? 10 : 16);
        col.addView(keypad, klp);

        boolean numericKind = "num".equals(kind);
        pinyinOn = !numericKind && forPage && Prefs.pinyinOn(this);
        pinyinComp = "";
        pinyinCands.clear();
        keypad.setCandidateListener(this::commitPinyin);
        refreshPinyin();

        TextView hintView = Ui.text(this, forPage
                ? "方向键选字 · 确定键输入 · 拼音候选条按↑进入 · 返回键取消"
                : "输入网址或关键词 · 按「中/英」切拼音 · 确定键=转到 · 返回键=关闭", compact ? 12 : 14, Ui.MUTED, false);
        entryHint = hintView;
        updateEntryHint();
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(this, compact ? 8 : 14);
        col.addView(hintView, hlp);

        addrEdit.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    keypad.requestFocus();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                        || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                    submitEntry();
                    return true;
                }
            }
            return false;
        });

        keypad.setOnUpTop(() -> {
            if (addrEdit != null) addrEdit.requestFocus();
        });
        keypad.setListener(token -> {
            if (addrEdit == null) return;
            switch (token) {
                case "中/英":
                    togglePinyin();
                    break;
                case "空格":
                    if (pinyinOn && !pinyinComp.isEmpty() && !pinyinCands.isEmpty()) commitPinyin(pinyinCands.get(0));
                    else insertAtCursor(" ");
                    break;
                case "删除":
                    if (pinyinOn && !pinyinComp.isEmpty()) {
                        pinyinComp = pinyinComp.substring(0, pinyinComp.length() - 1);
                        refreshPinyin();
                    } else {
                        deleteBeforeCursor();
                    }
                    break;
                case "清空":
                    addrEdit.setText("");
                    pinyinComp = "";
                    refreshPinyin();
                    break;
                case "完成":
                case "转到":
                    if (pinyinOn && !pinyinComp.isEmpty() && !pinyinCands.isEmpty()) commitPinyin(pinyinCands.get(0));
                    submitEntry();
                    break;
                case "输入法": {
                    addrEdit.setShowSoftInputOnFocus(true);
                    addrEdit.requestFocus();
                    InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(addrEdit, InputMethodManager.SHOW_IMPLICIT);
                    break;
                }
                default:
                    if (pinyinOn && isLetterToken(token)) {
                        if (pinyinComp.length() >= 32) pinyinComp = "";
                        pinyinComp += token;
                        refreshPinyin();
                    } else {
                        if (pinyinOn && !pinyinComp.isEmpty() && !pinyinCands.isEmpty()) commitPinyin(pinyinCands.get(0));
                        insertAtCursor(token);
                    }
                    break;
            }
        });

        entryOverlay.addView(col);
        root.addView(entryOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Ui.reveal(col, this);
        entryOverlay.post(() -> { if (addrEdit != null) addrEdit.requestFocus(); });
        if (forPage) {
            ui.postDelayed(this::hideIme, 200);
            ui.postDelayed(this::hideIme, 600);
        }
    }

    // ------------------------------------------------------------------ pinyin input helpers

    private static boolean isLetterToken(String token) {
        return token != null && token.length() == 1 && token.charAt(0) >= 'a' && token.charAt(0) <= 'z';
    }

    private void togglePinyin() {
        pinyinOn = !pinyinOn;
        pinyinComp = "";
        pinyinCands.clear();
        if (entryForPage) Prefs.setPinyinOn(this, pinyinOn);
        refreshPinyin();
        showBanner(pinyinOn ? "中文拼音输入：直接按字母拼写" : "英文输入");
    }

    private void refreshPinyin() {
        if (pinyinOn && !pinyinComp.isEmpty()) {
            PinyinDict d = dict();
            pinyinCands.clear();
            if (d != null) pinyinCands.addAll(d.candidates(pinyinComp));
        } else {
            pinyinCands.clear();
        }
        if (keypad != null) keypad.setPinyinState(pinyinOn, pinyinComp, pinyinCands);
        updateEntryHint();
    }

    private void updateEntryHint() {
        if (entryHint == null) return;
        if (entryForPage) {
            entryHint.setText(pinyinOn
                    ? "方向键选字 · 确定键输入 · 候选条按↑进入 · 返回键取消"
                    : "英文输入 · 确定键输入 · 按「中/英」切拼音 · 返回键取消");
        } else {
            entryHint.setText(pinyinOn
                    ? "拼音搜索：敲字母选词 · 确定键=搜索 · 返回键=关闭"
                    : "输入网址或关键词 · 按「中/英」切拼音 · 确定键=转到 · 返回键=关闭");
        }
    }

    private void commitPinyin(String text) {
        if (text == null) return;
        insertAtCursor(text);
        PinyinDict d = pinyinDict;
        if (d != null) d.remember(text);
        if (text.length() >= 2) Prefs.addRecentWord(this, text);
        pinyinComp = "";
        pinyinCands.clear();
        refreshPinyin();
    }

    /** JS -> Java bridge for web pages. Only reports text-field focus; no page-controlled actions. */
    private class TvBridge {
        private final WebView owner;
        TvBridge(WebView owner) { this.owner = owner; }

        private boolean currentOwner() {
            return owner == currentWeb() && !isFinishing() && !isDestroyed();
        }

        private boolean mouseAllowed() {
            return currentOwner() && mode == MODE_MOUSE
                    && SystemClock.uptimeMillis() <= mouseGestureUntil;
        }

        @JavascriptInterface
        public void onInputFocus(final String kind, final String hint, final String value) {
            ui.post(() -> {
                if (!currentOwner() || current() == null || (current().nativeMode && !current().home)) return;
                if (SystemClock.uptimeMillis() < ignoreInputUntil) return;
                if (mode != MODE_PAGE && mode != MODE_MOUSE) return;
                if (entryOverlay != null || fullscreenView != null) return;
                String k = "num".equals(kind) ? "num" : "text";
                openInputPanel(k, hint == null ? "" : hint, value == null ? "" : value);
            });
        }

        /** Real tap for clicks that JS cannot deliver (cross-origin iframes). Coordinates are CSS pixels. */
        @JavascriptInterface
        public void tapAt(final float x, final float y, final float vw, final float vh) {
            ui.post(() -> { if (mouseAllowed()) realTap(x, y, vw, vh); });
        }

        /** Real touch drag for native controls (range sliders) and cross-origin iframes: phase 0=down, 1=up, 2=move. */
        @JavascriptInterface
        public void touch(final int phase, final float x, final float y, final float vw, final float vh) {
            ui.post(() -> { if (mouseAllowed()) touchEvent(phase, x, y, vw, vh); });
        }

        @JavascriptInterface
        public void onReaderExit() {
            ui.post(() -> {
                BrowserTab t = current();
                if (currentOwner() && t != null) t.readerOn = false;
            });
        }
    }

    private long touchDownTime = 0;

    private boolean validTouch(float x, float y, float w, float h) {
        return !Float.isNaN(x) && !Float.isNaN(y) && !Float.isInfinite(w) && !Float.isInfinite(h)
                && w > 0 && h > 0 && x >= 0 && y >= 0 && x < w && y < h;
    }

    private void touchEvent(int phase, float cssX, float cssY, float vw, float vh) {
        WebView w = currentWeb();
        if (w == null || !validTouch(cssX, cssY, vw, vh)) return;
        float px = cssX / vw * w.getWidth();
        float py = cssY / vh * w.getHeight();
        long now = SystemClock.uptimeMillis();
        try {
            int action;
            if (phase == 0) { touchDownTime = now; action = MotionEvent.ACTION_DOWN; }
            else if (touchDownTime == 0) return;
            else if (phase == 1) action = MotionEvent.ACTION_UP;
            else if (phase == 2) action = MotionEvent.ACTION_MOVE;
            else return;
            MotionEvent ev = MotionEvent.obtain(touchDownTime, now, action, px, py, 0);
            ev.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            w.dispatchTouchEvent(ev);
            ev.recycle();
            if (phase == 1) touchDownTime = 0;
        } catch (Exception ignored) {}
    }

    private void realTap(float cssX, float cssY, float vw, float vh) {
        WebView w = currentWeb();
        if (w == null || !validTouch(cssX, cssY, vw, vh)) return;
        float px = cssX / vw * w.getWidth();
        float py = cssY / vh * w.getHeight();
        long t = SystemClock.uptimeMillis();
        try {
            MotionEvent down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, px, py, 0);
            down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            w.dispatchTouchEvent(down);
            down.recycle();
            MotionEvent up = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, px, py, 0);
            up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            w.dispatchTouchEvent(up);
            up.recycle();
        } catch (Exception ignored) {}
    }

    private void insertAtCursor(String s) {
        if (addrEdit == null) return;
        Editable ed = addrEdit.getText();
        if (ed == null) return;
        int a = Math.max(0, Math.min(addrEdit.getSelectionStart(), ed.length()));
        int b = Math.max(0, Math.min(addrEdit.getSelectionEnd(), ed.length()));
        if (a > b) { int t = a; a = b; b = t; }
        ed.replace(a, b, s);
    }

    private void deleteBeforeCursor() {
        if (addrEdit == null) return;
        Editable ed = addrEdit.getText();
        if (ed == null) return;
        int a = addrEdit.getSelectionStart();
        int b = addrEdit.getSelectionEnd();
        if (a < 0) a = 0;
        if (b < 0) b = 0;
        if (a > ed.length()) a = ed.length();
        if (b > ed.length()) b = ed.length();
        if (a != b) {
            ed.delete(Math.min(a, b), Math.max(a, b));
        } else if (a > 0) {
            ed.delete(a - 1, a);
        }
    }

    private void submitEntry() {
        if (addrEdit == null) return;
        String raw = addrEdit.getText() == null ? "" : addrEdit.getText().toString();
        if (entryForPage) {
            WebView w = currentWeb();
            if (w != null) w.evaluateJavascript(Inject.jsSetInputValue(raw), null);
            closeTextEntry();
            return;
        }
        String url = Prefs.toUrlOrSearch(this, raw);
        if (url.isEmpty()) return;
        closeTextEntry();
        openUrl(url);
    }

    private void closeTextEntry() {
        hideIme();
        if (entryOverlay != null) {
            try { root.removeView(entryOverlay); } catch (Exception ignored) {}
            entryOverlay = null;
            setWebFocusable(true);
        }
        addrEdit = null;
        keypad = null;
        entryHint = null;
        boolean wasEntry = mode == MODE_ADDRESS;
        if (wasEntry) mode = modeBeforeEntry;
        if (mode == MODE_ADDRESS) mode = MODE_PAGE;
        WebView w = currentWeb();
        if (wasEntry && entryForPage) {
            // Blur the page field (so arrow keys navigate again) and remember where it was.
            if (w != null) w.evaluateJavascript(Inject.JS_BLUR_INPUT, null);
            ui.postDelayed(() -> {
                if (entryOverlay != null) return;
                WebView ww = currentWeb();
                if (ww != null) ww.evaluateJavascript(Inject.JS_BLUR_INPUT, null);
            }, 160);
        }
        // Regaining WebView focus re-fires focusin on the last page field; never reopen the panel for it.
        ignoreInputUntil = SystemClock.uptimeMillis() + 700;
        if (w != null) w.evaluateJavascript("window.__tvbSuppressInputUntil = Date.now() + 600;", null);
        if (mode == MODE_MOUSE) {
            mouseBadge.setVisibility(View.VISIBLE);
            if (w != null) {
                w.evaluateJavascript(Inject.JS_MOUSE, null);
                w.evaluateJavascript("window.__tvb && window.__tvb.show()", null);
            }
        } else if (w != null) {
            w.requestFocus();
            // Regaining WebView focus can make Chromium ask the system IME to show again; hide it once focus settled.
            ui.postDelayed(this::hideIme, 180);
        }
    }

    // ------------------------------------------------------------------ web input bridge: detect focused field, write value back

    private void checkActiveInput(WebView w) {
        if (w == null || w != currentWeb() || (current().nativeMode && !current().home)) return;
        if (mode != MODE_PAGE && mode != MODE_MOUSE) return;
        if (entryOverlay != null || fullscreenView != null) return;
        w.evaluateJavascript(Inject.JS_ACTIVE_INPUT, value -> {
            if (value == null) return;
            String json = unquoteJsonString(value);
            if (json == null || json.isEmpty()) return;
            try {
                org.json.JSONObject o = new org.json.JSONObject(json);
                String kind = o.optString("kind");
                if (kind.isEmpty()) return;
                if (mode != MODE_PAGE && mode != MODE_MOUSE) return;
                if (entryOverlay != null) return;
                openInputPanel(kind, o.optString("hint"), o.optString("value"));
            } catch (Exception ignored) {}
        });
    }

    /** evaluateJavascript delivers a JSON string literal; unwrap it to the raw string it carries. */
    private static String unquoteJsonString(String value) {
        if (value == null) return null;
        try {
            Object o = new org.json.JSONTokener(value).nextValue();
            if (o instanceof String) return (String) o;
            if (o == org.json.JSONObject.NULL) return "";
        } catch (Exception ignored) {}
        return null;
    }

    private void hideIme() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm == null) return;
            View f = getCurrentFocus();
            View target = f != null ? f : getWindow().getDecorView();
            if (target.getWindowToken() != null) imm.hideSoftInputFromWindow(target.getWindowToken(), 0);
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ virtual mouse mode

    private void enterMouseMode() {
        if (fullscreenView != null) return;
        mode = MODE_MOUSE;
        mouseBadge.setVisibility(View.VISIBLE);
        WebView w = currentWeb();
        if (w != null) {
            w.evaluateJavascript(Inject.JS_MOUSE, null);
            w.evaluateJavascript("window.__tvb && (window.__tvb.setSpeed("
                    + Prefs.mouseSpeedValue(this) + "), window.__tvb.show())", null);
        }
        showBanner("鼠标模式：长按确定键可拖拽");
    }

    private void exitMouseMode() {
        if (mode != MODE_MOUSE) return;
        if (touchDownTime != 0) {
            WebView cw = currentWeb();
            if (cw != null) {
                MotionEvent cancel = MotionEvent.obtain(touchDownTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, 0, 0, 0);
                cancel.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                cw.dispatchTouchEvent(cancel);
                cancel.recycle();
            }
            touchDownTime = 0;
        }
        mode = MODE_PAGE;
        okHeld = false;
        mouseDragging = false;
        mouseBadge.setVisibility(View.GONE);
        WebView w = currentWeb();
        if (w != null) {
            w.evaluateJavascript("window.__tvb && window.__tvb.hide()", null);
            w.requestFocus();
        }
        showBanner("已退出鼠标模式");
    }

    private void mouseMove(int dx, int dy, KeyEvent e) {
        if (e.getAction() != KeyEvent.ACTION_DOWN) return;
        WebView w = currentWeb();
        if (w == null) return;
        int rep = e.getRepeatCount();
        mouseGestureUntil = SystemClock.uptimeMillis() + 1500;
        w.evaluateJavascript("window.__tvb && window.__tvb.move(" + dx + "," + dy + "," + rep + ")", null);
    }

    private void mouseClick() {
        mouseGestureUntil = SystemClock.uptimeMillis() + 1500;
        WebView w = currentWeb();
        if (w == null) return;
        w.evaluateJavascript("window.__tvb && window.__tvb.click()", null);
        ui.postDelayed(() -> {
            WebView ww = currentWeb();
            if (ww != null) {
                ww.evaluateJavascript("window.__tvbScanFrames && window.__tvbScanFrames()", null);
                checkActiveInput(ww);
            }
        }, 150);
    }

    private void mouseDragEnd() {
        mouseGestureUntil = SystemClock.uptimeMillis() + 1500;
        WebView w = currentWeb();
        if (w == null) return;
        w.evaluateJavascript("window.__tvb && window.__tvb.up()", null);
        showBanner("已结束拖拽");
    }
}
