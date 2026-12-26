package app.tvbrowser;

public class BrowserIdentityTest {
    public static void main(String[] args) {
        String device = "Mozilla/5.0 (Linux; Android 12; TV; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/109.0.5414.118 Safari/537.36";
        String mobile = BrowserIdentity.forMode(device, 0);
        String desktop = BrowserIdentity.forMode(device, 1);
        if (!mobile.contains("Chrome/109.0.5414.118 Mobile Safari") || mobile.contains("; wv")) throw new AssertionError(mobile);
        if (!desktop.contains("X11; Linux x86_64") || desktop.contains(" Mobile ") || !desktop.contains("Chrome/109.0.5414.118")) throw new AssertionError(desktop);
        if (!device.equals(BrowserIdentity.forMode(device, 2))) throw new AssertionError("device");
        if (!"unknown".equals(BrowserIdentity.forMode("unknown", 0))) throw new AssertionError("fallback");
        if (!BrowserIdentity.forMode("Chrome/136.0.0.0", 0).contains("Chrome/136.0.0.0")) throw new AssertionError("current");
        System.out.println("BrowserIdentity: 5 checks passed");
    }
}
