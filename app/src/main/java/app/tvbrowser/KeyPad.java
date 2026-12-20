package app.tvbrowser;

import android.content.Context;
import android.graphics.Rect;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Remote-controlled on-screen keyboard (a single focused view moves its own highlight).
 * Two layouts: ABC (address bar / text fields) and NUM (numeric fields such as phone numbers).
 */
final class KeyPad extends LinearLayout {

    interface Listener { void onToken(String token); }

    private static final String[][] LAYOUT_ABC = {
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l", "-"},
            {"z", "x", "c", "v", "b", "n", "m", ".", "/", "_"},
            {"www.", ".com", ".cn", "123", "空格", "删除", "清空", "输入法", "完成"}
    };

    private static final String[][] LAYOUT_NUM = {
            {"1", "2", "3", "4", "5"},
            {"6", "7", "8", "9", "0"},
            {"+", "-", ".", "@", "_"},
            {"ABC", "空格", "删除", "清空", "输入法"},
            {"完成"}
    };

    private final List<Button[]> rows = new ArrayList<>();
    private String[][] layout = LAYOUT_ABC;
    private boolean numeric = false;
    private int row = 0;
    private int col = 0;
    private Listener listener;
    private Runnable onUpTop;

    KeyPad(Context c, boolean startNumeric) {
        super(c);
        setOrientation(VERTICAL);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setClipChildren(false);
        setClipToPadding(false);
        setOnFocusChangeListener((v, has) -> paint());
        rebuild(startNumeric);
    }

    private void rebuild(boolean num) {
        numeric = num;
        layout = num ? LAYOUT_NUM : LAYOUT_ABC;
        Context c = getContext();
        removeAllViews();
        rows.clear();
        int gap = Ui.dp(c, 5);
        for (int r = 0; r < layout.length; r++) {
            LinearLayout line = new LinearLayout(c);
            line.setOrientation(HORIZONTAL);
            LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT,
                    Ui.dp(c, r == layout.length - 1 ? 46 : 42));
            lp.topMargin = gap;
            line.setLayoutParams(lp);
            Button[] arr = new Button[layout[r].length];
            for (int i = 0; i < layout[r].length; i++) {
                final int rr = r;
                final int cc = i;
                String label = layout[r][i];
                Button b = new Button(c);
                b.setText(label);
                b.setTextSize(label.length() >= 3 ? 11 : (label.length() == 2 ? 13 : 16));
                b.setMaxLines(1);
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
                    fire(layout[rr][cc]);
                });
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
                blp.setMargins(Ui.dp(c, 2), 0, Ui.dp(c, 2), 0);
                line.addView(b, blp);
                arr[i] = b;
            }
            rows.add(arr);
            addView(line);
        }
        row = Math.min(row, layout.length - 1);
        clampCol();
        paint();
    }

    void setListener(Listener l) { listener = l; }
    void setOnUpTop(Runnable r) { onUpTop = r; }

    private void paint() {
        boolean focused = hasFocus();
        Context c = getContext();
        for (int r = 0; r < rows.size(); r++) {
            Button[] arr = rows.get(r);
            for (int i = 0; i < arr.length; i++) {
                boolean sel = focused && r == row && i == col;
                arr[i].setBackground(sel
                        ? Ui.round(Ui.ACCENT, 0, Ui.dp(c, 7))
                        : Ui.round(0xFF22303F, 0xFF33475C, Ui.dp(c, 7)));
                arr[i].setTextColor(sel ? Ui.ON_ACCENT : Ui.TEXT);
            }
        }
    }

    private void fire(String token) {
        if (token.equals("123") || token.equals("ABC")) {
            rebuild(!numeric);
            return;
        }
        if (listener != null) listener.onToken(token);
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
                if (col < layout[row].length - 1) { col++; paint(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (row > 0) { row--; clampCol(); paint(); }
                else if (onUpTop != null) onUpTop.run();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (row < layout.length - 1) { row++; clampCol(); paint(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                fire(layout[row][col]);
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private void clampCol() {
        if (col > layout[row].length - 1) col = layout[row].length - 1;
    }
}
