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

/** Small helpers for the dark, remote-friendly TV UI. */
final class Ui {
    static final int BG = 0xFF0E1620;
    static final int PANEL = 0xFF16212E;
    static final int PANEL_STROKE = 0xFF2C3E52;
    static final int TEXT = 0xFFE8EEF5;
    static final int MUTED = 0xFF9FB0C2;
    static final int ACCENT = 0xFFFFC83D;
    static final int ON_ACCENT = 0xFF10161E;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable round(int fill, int strokeColor, int radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        if (strokeColor != 0) g.setStroke(Math.max(1, radiusPx / 5), strokeColor);
        return g;
    }

    static Drawable focusBg(Context c, int radiusDp) {
        int r = dp(c, radiusDp);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, round(ACCENT, 0, r));
        s.addState(new int[]{android.R.attr.state_pressed}, round(0xFFFFE082, 0, r));
        s.addState(new int[]{}, round(PANEL, PANEL_STROKE, r));
        return s;
    }

    static Drawable inputBg(Context c) {
        int r = dp(c, 10);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, round(0xFF17283B, ACCENT, r));
        s.addState(new int[]{}, round(0xFF17283B, 0xFF3D5876, r));
        return s;
    }

    static ColorStateList focusText() {
        return new ColorStateList(
                new int[][]{ new int[]{android.R.attr.state_focused}, new int[]{} },
                new int[]{ ON_ACCENT, TEXT });
    }

    @SuppressWarnings("deprecation")
    static Button button(Context c, String label, float textSp) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextSize(textSp);
        b.setAllCaps(false);
        b.setTextColor(focusText());
        b.setBackground(focusBg(c, 10));
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 10), 0, dp(c, 10), 0);
        b.setFocusable(true);
        b.setFocusableInTouchMode(false);
        b.setStateListAnimator(null);
        b.setOnFocusChangeListener((v, hasFocus) -> v.animate()
                .scaleX(hasFocus ? 1.05f : 1f)
                .scaleY(hasFocus ? 1.05f : 1f)
                .setDuration(80)
                .start());
        return b;
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setFocusable(false);
        return t;
    }
}
