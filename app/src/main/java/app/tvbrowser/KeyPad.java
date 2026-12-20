package app.tvbrowser;

import android.content.Context;
import android.graphics.Rect;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/** Remote-controlled on-screen keyboard for the address bar (a single focused view moves its own highlight). */
final class KeyPad extends LinearLayout {

    interface Listener { void onToken(String token); }

    private static final String[][] LAYOUT = {
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l", "-"},
            {"z", "x", "c", "v", "b", "n", "m", ".", "/", "_"},
            {"www.", ".com", ".cn", "空格", "删除", "清空", "输入法", "转到"}
    };

    private final List<Button[]> rows = new ArrayList<>();
    private int row = 0;
    private int col = 0;
    private Listener listener;
    private Runnable onUpTop;

    KeyPad(Context c) {
        super(c);
        setOrientation(VERTICAL);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setClipChildren(false);
        setClipToPadding(false);
        int gap = Ui.dp(c, 5);
        for (int r = 0; r < LAYOUT.length; r++) {
            LinearLayout line = new LinearLayout(c);
            line.setOrientation(HORIZONTAL);
            LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, r == LAYOUT.length - 1 ? 46 : 42));
            lp.topMargin = gap;
            line.setLayoutParams(lp);
            Button[] arr = new Button[LAYOUT[r].length];
            for (int i = 0; i < LAYOUT[r].length; i++) {
                final int rr = r;
                final int cc = i;
                Button b = new Button(c);
                b.setText(LAYOUT[r][i]);
                b.setTextSize(LAYOUT[r][i].length() > 1 ? 14 : 16);
                b.setAllCaps(false);
                b.setFocusable(false);
                b.setFocusableInTouchMode(false);
                b.setPadding(0, 0, 0, 0);
                b.setMinWidth(0);
                b.setMinHeight(0);
                b.setOnClickListener(v -> {
                    row = rr;
                    col = cc;
                    paint();
                    trigger();
                });
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
                blp.setMargins(Ui.dp(c, 2), 0, Ui.dp(c, 2), 0);
                line.addView(b, blp);
                arr[i] = b;
            }
            rows.add(arr);
            addView(line);
        }
        setOnFocusChangeListener((v, has) -> paint());
        paint();
    }

    void setListener(Listener l) { listener = l; }
    void setOnUpTop(Runnable r) { onUpTop = r; }

    private void paint() {
        boolean focused = hasFocus();
        for (int r = 0; r < rows.size(); r++) {
            Button[] arr = rows.get(r);
            for (int i = 0; i < arr.length; i++) {
                boolean sel = focused && r == row && i == col;
                arr[i].setBackground(sel
                        ? Ui.round(Ui.ACCENT, 0, Ui.dp(getContext(), 7))
                        : Ui.round(0xFF22303F, 0xFF33475C, Ui.dp(getContext(), 7)));
                arr[i].setTextColor(sel ? Ui.ON_ACCENT : Ui.TEXT);
            }
        }
    }

    private void trigger() {
        if (listener == null) return;
        listener.onToken(LAYOUT[row][col]);
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, Rect previouslyFocusedRect) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        paint();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (!hasFocus()) return super.onKeyDown(keyCode, event);
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (col > 0) { col--; paint(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (col < LAYOUT[row].length - 1) { col++; paint(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (row > 0) { row--; clampCol(); paint(); }
                else if (onUpTop != null) onUpTop.run();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (row < LAYOUT.length - 1) { row++; clampCol(); paint(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                trigger();
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private void clampCol() {
        if (col > LAYOUT[row].length - 1) col = LAYOUT[row].length - 1;
    }
}
