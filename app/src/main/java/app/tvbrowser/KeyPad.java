package app.tvbrowser;

import android.content.Context;
import android.graphics.Rect;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Remote-controlled on-screen keyboard (a single focused view moves its own highlight).
 * Two layouts: ABC (address bar / text fields) and NUM (numeric fields such as phone numbers).
 * In ABC layout a pinyin candidate strip sits above the keys when Chinese input is on.
 */
final class KeyPad extends LinearLayout {

    interface Listener { void onToken(String token); }

    interface CandidateListener { void onCandidate(String text); }

    private static final String[][] LAYOUT_ABC = {
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l", "-"},
            {"z", "x", "c", "v", "b", "n", "m", ".", "/", "_"},
            {"中/英", "123", "空格", "删除", "清空", ".com", ".cn", "输入法", "完成"}
    };

    private static final String[][] LAYOUT_NUM = {
            {"1", "2", "3", "4", "5"},
            {"6", "7", "8", "9", "0"},
            {"+", "-", ".", "@", "_"},
            {"ABC", "空格", "删除", "清空", "输入法"},
            {"完成"}
    };

    private static final int CAND_PAGE_SIZE = 8;

    private final List<Button[]> rows = new ArrayList<>();
    private String[][] layout = LAYOUT_ABC;
    private boolean numeric = false;
    private int row = 0;
    private int col = 0;
    private Listener listener;
    private CandidateListener candidateListener;
    private Runnable onUpTop;

    // ---- pinyin candidate strip ----
    private LinearLayout candRow;
    private final List<Button> candBtns = new ArrayList<>();
    private final List<Integer> candIndex = new ArrayList<>(); // >=0 index into candidates, -1 prev page, -2 next page
    private final List<String> candidates = new ArrayList<>();
    private boolean pinyinOn = false;
    private String comp = "";
    private boolean onCand = false;
    private int candSel = 0;
    private int candPage = 0;

    private final boolean compact;

    KeyPad(Context c, boolean startNumeric, boolean compact) {
        super(c);
        this.compact = compact;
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
        onCand = false;
        int gap = Ui.dp(c, compact ? 4 : 5);
        if (!num) addCandRow(c, gap);
        for (int r = 0; r < layout.length; r++) {
            LinearLayout line = new LinearLayout(c);
            line.setOrientation(HORIZONTAL);
            int rowH = compact ? (r == layout.length - 1 ? 36 : 33) : (r == layout.length - 1 ? 46 : 42);
            LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, rowH));
            lp.topMargin = gap;
            line.setLayoutParams(lp);
            Button[] arr = new Button[layout[r].length];
            for (int i = 0; i < layout[r].length; i++) {
                final int rr = r;
                final int cc = i;
                String label = layout[r][i];
                Button b = new Button(c);
                b.setText(label);
                b.setTextSize(compact ? (label.length() >= 3 ? 10 : (label.length() == 2 ? 12 : 14))
                        : (label.length() >= 3 ? 11 : (label.length() == 2 ? 13 : 16)));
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
        updateCandRow();
        paint();
    }

    private void addCandRow(Context c, int gap) {
        candRow = new LinearLayout(c);
        candRow.setOrientation(HORIZONTAL);
        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, compact ? 32 : 40));
        lp.topMargin = gap;
        candRow.setLayoutParams(lp);
        candRow.setBackground(Ui.round(Ui.CARD, 0, Ui.dp(c, 12)));
        addView(candRow);
    }

    /** Called by the activity whenever pinyin mode / composition / candidates change. */
    void setPinyinState(boolean on, String composition, List<String> cands) {
        pinyinOn = on;
        comp = composition == null ? "" : composition;
        candidates.clear();
        if (cands != null) candidates.addAll(cands);
        if (candidates.isEmpty()) candPage = 0;
        updateCandRow();
        paint();
    }

    private void updateCandRow() {
        if (candRow == null) return;
        Context c = getContext();
        candRow.removeAllViews();
        candBtns.clear();
        candIndex.clear();
        if (!pinyinOn || numeric) {
            candRow.setVisibility(GONE);
            onCand = false;
            return;
        }
        candRow.setVisibility(VISIBLE);
        TextView compView = Ui.text(c, comp.isEmpty() ? "拼音" : comp, compact ? 15 : 17,
                comp.isEmpty() ? Ui.MUTED : Ui.TEXT, true);
        compView.setSingleLine(true);
        compView.setEllipsize(TextUtils.TruncateAt.END);
        compView.setGravity(android.view.Gravity.CENTER_VERTICAL);
        compView.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 10), 0);
        LayoutParams clp = new LayoutParams(0, LayoutParams.MATCH_PARENT);
        clp.weight = comp.isEmpty() ? 1f : 1.3f;
        candRow.addView(compView, clp);

        if (candidates.isEmpty()) {
            TextView hint = Ui.text(c, "按字母开始拼写，如 nihao → 你好", compact ? 12 : 14, Ui.MUTED, false);
            hint.setSingleLine(true);
            hint.setGravity(android.view.Gravity.CENTER_VERTICAL);
            LayoutParams hlp = new LayoutParams(0, LayoutParams.MATCH_PARENT);
            hlp.weight = 5f;
            candRow.addView(hint, hlp);
            onCand = false;
            return;
        }

        int total = candidates.size();
        int wpx = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
        int perPage = Math.max(3, Math.min(CAND_PAGE_SIZE, (wpx - Ui.dp(c, 136)) / Ui.dp(c, 58)));
        int pages = (total + perPage - 1) / perPage;
        if (candPage >= pages) candPage = pages - 1;
        if (candPage < 0) candPage = 0;
        int start = candPage * perPage;
        int end = Math.min(total, start + perPage);

        if (pages > 1) addCandButton(c, "‹", -1);
        for (int i = start; i < end; i++) addCandButton(c, candidates.get(i), i);
        if (pages > 1) addCandButton(c, "›", -2);

        if (onCand && candSel >= candBtns.size()) candSel = candBtns.size() - 1;
        if (candSel < 0) candSel = 0;
    }

    private void addCandButton(Context c, String label, int index) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextSize(compact ? (label.length() >= 3 ? 13 : 15) : (label.length() >= 3 ? 15 : 17));
        b.setAllCaps(false);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setFocusable(false);
        b.setFocusableInTouchMode(false);
        b.setPadding(0, 0, 0, 0);
        b.setMinWidth(0);
        b.setMinHeight(0);
        b.setMaxLines(1);
        final int idx = candIndex.size();
        b.setOnClickListener(v -> {
            onCand = true;
            candSel = idx;
            paint();
            activateCand();
        });
        LayoutParams blp = new LayoutParams(0, LayoutParams.MATCH_PARENT);
        blp.weight = index == -1 || index == -2 ? 0.5f : (label.length() >= 3 ? 1.5f : 1f);
        blp.setMargins(Ui.dp(c, 1), Ui.dp(c, 2), Ui.dp(c, 1), Ui.dp(c, 2));
        candRow.addView(b, blp);
        candBtns.add(b);
        candIndex.add(index);
    }

    private int firstCandSel() {
        for (int i = 0; i < candIndex.size(); i++) if (candIndex.get(i) >= 0) return i;
        return 0;
    }

    private void activateCand() {
        if (candSel < 0 || candSel >= candIndex.size()) return;
        int idx = candIndex.get(candSel);
        if (idx == -1) {
            candPage = Math.max(0, candPage - 1);
            candSel = firstCandSel();
            updateCandRow();
            paint();
        } else if (idx == -2) {
            candPage++;
            candSel = firstCandSel();
            updateCandRow();
            paint();
        } else if (idx >= 0 && idx < candidates.size()) {
            String text = candidates.get(idx);
            if (candidateListener != null) candidateListener.onCandidate(text);
        }
    }

    void setListener(Listener l) { listener = l; }
    void setCandidateListener(CandidateListener l) { candidateListener = l; }
    void setOnUpTop(Runnable r) { onUpTop = r; }

    private void paint() {
        boolean focused = hasFocus();
        Context c = getContext();
        for (int r = 0; r < rows.size(); r++) {
            Button[] arr = rows.get(r);
            for (int i = 0; i < arr.length; i++) {
                boolean sel = focused && !onCand && r == row && i == col;
                arr[i].setBackground(sel
                        ? Ui.round(Ui.ACCENT, 0, Ui.dp(c, 10))
                        : Ui.round(Ui.CARD, 0, Ui.dp(c, 10)));
                arr[i].setTextColor(sel ? Ui.ON_ACCENT : Ui.TEXT);
            }
        }
        for (int i = 0; i < candBtns.size(); i++) {
            boolean sel = focused && onCand && i == candSel;
            Button b = candBtns.get(i);
            b.setBackground(sel
                    ? Ui.round(Ui.ACCENT, 0, Ui.dp(c, 9))
                    : Ui.round(0x14FFFFFF, 0, Ui.dp(c, 9)));
            b.setTextColor(sel ? Ui.ON_ACCENT : Ui.TEXT);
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
        if (!gainFocus) onCand = false;
        paint();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (!hasFocus()) return super.onKeyDown(keyCode, event);
        if (onCand) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (candSel > 0) { candSel--; paint(); }
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (candSel < candBtns.size() - 1) { candSel++; paint(); }
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    onCand = false;
                    paint();
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    activateCand();
                    return true;
                default:
                    return super.onKeyDown(keyCode, event);
            }
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (col > 0) { col--; paint(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (col < layout[row].length - 1) { col++; paint(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (row > 0) { row--; clampCol(); paint(); }
                else if (!candBtns.isEmpty() && candRow != null && candRow.getVisibility() == VISIBLE) {
                    onCand = true;
                    candSel = firstCandSel();
                    paint();
                } else if (onUpTop != null) onUpTop.run();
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
