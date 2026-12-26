package app.tvbrowser;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Compatibility UA uses the real WebView Chromium version; it never pretends to upgrade the engine. */
final class BrowserIdentity {
    private static final Pattern CHROME = Pattern.compile("(?:Chrome|Chromium)/([0-9]+(?:\\.[0-9]+){0,3})");
    private BrowserIdentity() {}

    static String forMode(String device, int mode) {
        if (device == null || mode == 2) return device;
        Matcher m = CHROME.matcher(device);
        if (!m.find()) return device;
        String chrome = "Chrome/" + m.group(1);
        String platform = mode == 1 ? "X11; Linux x86_64" : "Linux; Android 10; K";
        return "Mozilla/5.0 (" + platform + ") AppleWebKit/537.36 (KHTML, like Gecko) "
                + chrome + (mode == 1 ? " Safari/537.36" : " Mobile Safari/537.36");
    }
}
