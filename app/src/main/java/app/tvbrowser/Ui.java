package app.tvbrowser;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

/**
 * Frosted graphite design tokens for the dark, remote-friendly UI:
 * near-black canvas, translucent glass cards, white focus fill with scale-up, SF-like type.
 */
final class Ui {
    static final int BG = 0xFF101723;             // graphite canvas
    static final int PANEL = 0x1FFFFFFF;          // translucent white card fill (12%)
    static final int PANEL_STROKE = 0;            // tvOS cards have no borders
    static final int GLASS = 0xEB1B2839;          // dark glass surface for panels (near-opaque so page text behind does not bleed into labels)
    static final int HAIRLINE = 0x40DCEBFF;       // 1dp hairline that crisps up glass panels
    static final int TEXT = 0xFFF5F5F7;           // primary label
    static final int MUTED = 0xFFB1C0D3;          // secondary label
    static final int ACCENT = 0xFFE4F5FF;         // focused card fill
    static final int ON_ACCENT = 0xFF101723;      // label on a focused card
    static final int BLUE = 0xFF0A84FF;           // progress / links
    static final int CARD = 0x1AFFFFFF;           // resting card fill (10%)
    static final int CARD_PRESSED = 0x33FFFFFF;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static Typeface medium() { return Typeface.create("sans-serif-medium", Typeface.NORMAL); }
    static Typeface light() { return Typeface.create("sans-serif-light", Typeface.NORMAL); }

    /** Floating glass panel: near-opaque charcoal, 24dp corners, subtle hairline edge. */
    static GradientDrawable panelBg(Context c) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xED35475E, GLASS, 0xF2142032});
        g.setCornerRadius(dp(c, 24));
        g.setStroke(Math.max(1, dp(c, 1)), HAIRLINE);
        return g;
    }

    static GradientDrawable round(int fill, int strokeColor, int radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        if (strokeColor != 0) g.setStroke(Math.max(1, radiusPx / 14), strokeColor);
        return g;
    }

    /** Remote focus: resting card is translucent white; focused card turns solid white with dark label. */
    static Drawable focusBg(Context c, int radiusDp) {
        int r = dp(c, radiusDp);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, round(0xFFC1D9EA, 0, r));
        s.addState(new int[]{android.R.attr.state_focused}, round(ACCENT, 0xFFFFFFFF, r));
        s.addState(new int[]{}, round(CARD, HAIRLINE, r));
        return s;
    }

    static Drawable inputBg(Context c) {
        int r = dp(c, 14);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, round(0xFFFFFFFF, 0, r));
        s.addState(new int[]{}, round(CARD, 0, r));
        return s;
    }

    static ColorStateList focusText() {
        return new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_pressed}, new int[]{android.R.attr.state_focused}, new int[]{} },
                new int[]{ON_ACCENT, ON_ACCENT, TEXT});
    }

    static ColorStateList inputText() {
        return new ColorStateList(
                new int[][]{ new int[]{android.R.attr.state_focused}, new int[]{} },
                new int[]{ ON_ACCENT, TEXT });
    }

    static int inputHint() { return 0xFF8E8E93; }

    @SuppressWarnings("deprecation")
    static Button button(Context c, String label, float textSp) {
        return button(c, label, textSp, true);
    }

    @SuppressWarnings("deprecation")
    static Button button(Context c, String label, float textSp, boolean scaleOnFocus) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextSize(textSp);
        b.setAllCaps(false);
        b.setTypeface(medium());
        b.setTextColor(focusText());
        b.setBackground(focusBg(c, 16));
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 10), 0, dp(c, 10), 0);
        b.setFocusable(true);
        b.setFocusableInTouchMode(false);
        b.setStateListAnimator(null);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setElevation(0);
        b.setOnFocusChangeListener((v, hasFocus) -> {
            // Scaling a full-width list row would be clipped square by the list viewport, so only
            // standalone buttons (menu etc.) zoom on focus; list rows just flip to white + shadow.
            if (scaleOnFocus) {
                v.animate().cancel();
                v.animate()
                        .scaleX(hasFocus ? 1.045f : 1f)
                        .scaleY(hasFocus ? 1.045f : 1f)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f))
                        .setDuration(125)
                        .start();
            }
            v.setElevation(hasFocus ? dp(c, 10) : 0);
        });
        return b;
    }

    /** Animate only the foreground panel; never animate/blur a playing WebView continuously. */
    static void reveal(View v, Context c) {
        v.setAlpha(0f);
        v.setTranslationY(dp(c, 8));
        v.animate().alpha(1f).translationY(0f).setDuration(150)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(medium());
        t.setFocusable(false);
        return t;
    }
}
