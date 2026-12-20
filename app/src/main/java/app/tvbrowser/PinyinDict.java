package app.tvbrowser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Offline pinyin dictionary + candidate generator for the built-in TV keyboard.
 * Pure Java (no Android imports) so it can be unit-tested on a desktop JVM.
 *
 * Asset format (assets/pinyin.txt):
 *   #syllables: a ai an ...
 *   char:reading1,reading2          (chars, ordered by frequency; first reading = primary)
 *   ---
 *   word:syl1 syl2 ...              (phrases, syllables space separated, ordered by frequency)
 */
final class PinyinDict {

    private static final class Entry {
        final String text;
        final int rank;
        final String py;   // syllables separated by spaces ("ni hao"), null for single chars
        Entry(String text, int rank, String py) { this.text = text; this.rank = rank; this.py = py; }
    }

    private final Map<String, List<Entry>> charMap = new HashMap<>();        // pinyin -> chars by frequency
    private final TreeMap<String, List<Entry>> phraseMap = new TreeMap<>(); // joined pinyin -> words by frequency
    private final Map<String, List<Entry>> initialsMap = new HashMap<>();   // 首字母简拼 (nh -> 你好) -> words by frequency
    private final List<String> recent = new ArrayList<>();                   // 最近上屏的词（排到候选前面）
    private final Set<String> syllables = new HashSet<>();
    private int maxSyllableLen = 1;

    private PinyinDict() {}

    static PinyinDict load(InputStream in) throws IOException {
        byte[] data = readAll(in);
        String all = new String(data, StandardCharsets.UTF_8);
        PinyinDict d = new PinyinDict();
        int n = all.length(), pos = 0;
        boolean phrases = false;
        int charRank = 0, phraseRank = 0;
        while (pos < n) {
            int nl = all.indexOf('\n', pos);
            if (nl < 0) nl = n;
            int s = pos, e = nl;
            while (s < e && all.charAt(s) <= ' ') s++;
            while (e > s && all.charAt(e - 1) <= ' ') e--;
            pos = nl + 1;
            if (s >= e) continue;
            if (all.charAt(s) == '#') {
                if (all.startsWith("#syllables:", s)) {
                    int p = s + 11;
                    while (p < e) {
                        while (p < e && all.charAt(p) <= ' ') p++;
                        int q = p;
                        while (q < e && all.charAt(q) > ' ') q++;
                        if (q > p) {
                            String syl = all.substring(p, q);
                            d.syllables.add(syl);
                            if (syl.length() > d.maxSyllableLen) d.maxSyllableLen = syl.length();
                        }
                        p = q;
                    }
                }
                continue;
            }
            if (e - s == 3 && all.charAt(s) == '-' && all.charAt(s + 1) == '-' && all.charAt(s + 2) == '-') {
                phrases = true;
                continue;
            }
            int colon = all.indexOf(':', s);
            if (colon <= s || colon >= e) continue;
            String text = all.substring(s, colon);
            if (!phrases) {
                int p = colon + 1, idx = 0;
                while (p < e) {
                    int q = p;
                    while (q < e && all.charAt(q) != ',') q++;
                    if (q > p) {
                        String r = all.substring(p, q);
                        int rank = idx == 0 ? charRank : 100000 + charRank;
                        List<Entry> l = d.charMap.get(r);
                        if (l == null) { l = new ArrayList<>(); d.charMap.put(r, l); }
                        l.add(new Entry(text, rank, null));
                        idx++;
                    }
                    p = q + 1;
                }
                charRank++;
            } else {
                String py = all.substring(colon + 1, e);
                // joined key (spaces removed) for exact lookups
                StringBuilder sb = new StringBuilder(py.length());
                for (int i = 0; i < py.length(); i++) {
                    char ch = py.charAt(i);
                    if (ch != ' ') sb.append(ch);
                }
                String key = sb.toString();
                if (key.isEmpty()) continue;
                List<Entry> l = d.phraseMap.get(key);
                if (l == null) { l = new ArrayList<>(); d.phraseMap.put(key, l); }
                l.add(new Entry(text, phraseRank, py));
                phraseRank++;
            }
        }
        for (List<Entry> l : d.charMap.values()) {
            l.sort((a, b) -> Integer.compare(a.rank, b.rank));
        }
        // 简拼索引：每个词取各音节首字母（你好 ni hao -> nh）
        for (List<Entry> l : d.phraseMap.values()) {
            for (Entry e : l) {
                String key = initialsOf(e.py);
                if (key.length() < 2) continue;
                List<Entry> il = d.initialsMap.get(key);
                if (il == null) { il = new ArrayList<>(); d.initialsMap.put(key, il); }
                il.add(e);
            }
        }
        for (List<Entry> l : d.initialsMap.values()) {
            l.sort((a, b) -> Integer.compare(a.rank, b.rank));
        }
        return d;
    }

    private static String initialsOf(String py) {
        StringBuilder sb = new StringBuilder();
        boolean start = true;
        for (int i = 0; i < py.length(); i++) {
            char ch = py.charAt(i);
            if (ch == ' ') { start = true; continue; }
            if (start) { sb.append(ch); start = false; }
        }
        return sb.toString();
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(1 << 19);
        byte[] buf = new byte[1 << 15];
        int r;
        while ((r = in.read(buf)) > 0) bos.write(buf, 0, r);
        try { in.close(); } catch (IOException ignored) {}
        return bos.toByteArray();
    }

    /** Candidate list (most likely first) for the pinyin letters typed so far. */
    List<String> candidates(String comp) {
        List<String> out = new ArrayList<>();
        if (comp == null) return out;
        comp = comp.toLowerCase();
        if (comp.isEmpty()) return out;
        LinkedHashSet<String> set = new LinkedHashSet<>();

        List<String> seg = segment(comp);
        if (seg != null) {
            if (seg.size() == 1) {
                List<Entry> chars = charMap.get(comp);
                if (chars != null) addTop(set, chars, 0, 8);
                addTop(set, phraseMap.get(comp), 0, 12);
                addPrefixPhrases(set, comp, 10);
                if (chars != null) addTop(set, chars, 0, 70);
            } else {
                addTop(set, phraseMap.get(comp), 0, 16);
                addPrefixPhrases(set, comp, 12);
                addCombos(set, seg, 10);
            }
        } else {
            // Partial input: split into fully-segmentable head syllables + a trailing partial syllable.
            List<String> head = new ArrayList<>();
            int split = -1;
            for (int i = comp.length() - 1; i > 0; i--) {
                List<String> s = segment(comp.substring(0, i));
                if (s != null) { head = s; split = i; break; }
            }
            String tail = split >= 0 ? comp.substring(split) : comp;
            if (isSyllablePrefix(tail)) {
                if (head.isEmpty()) {
                    addPrefixChars(set, tail, 14);
                } else {
                    addHeadTailCombos(set, head, tail, 20);
                }
            }
            addPrefixPhrases(set, comp, 16);
            // 简拼：nh -> 你好、zg -> 中国、zgrm -> 中国人民
            if (comp.length() >= 2) addTop(set, initialsMap.get(comp), 0, 16);
        }

        out.addAll(set);
        if (!recent.isEmpty()) out = boostRecent(out);
        if (out.size() > 80) out = new ArrayList<>(out.subList(0, 80));
        return out;
    }

    /** Remembers a committed word (most recent first) so it appears earlier next time. */
    void remember(String word) {
        if (word == null) return;
        word = word.trim();
        if (word.length() < 2) return;
        recent.remove(word);
        recent.add(0, word);
        while (recent.size() > 100) recent.remove(recent.size() - 1);
    }

    void setRecent(List<String> words) {
        recent.clear();
        if (words == null) return;
        for (String w : words) {
            if (w != null && !w.isEmpty() && !recent.contains(w)) recent.add(w);
        }
    }

    private List<String> boostRecent(List<String> list) {
        List<String> head = new ArrayList<>();
        for (String r : recent) {
            if (list.contains(r)) head.add(r);
        }
        if (head.isEmpty()) return list;
        for (String s : list) {
            if (!head.contains(s)) head.add(s);
        }
        return head;
    }

    /** True when the letters are a prefix of at least one valid pinyin syllable. */
    boolean isSyllablePrefix(String s) {
        if (s == null || s.isEmpty()) return false;
        for (String syl : syllables) if (syl.startsWith(s)) return true;
        return false;
    }

    /** Full segmentation into syllables (longest syllable preferred from the right), or null. */
    private List<String> segment(String s) {
        int n = s.length();
        int[] prev = new int[n + 1];
        for (int i = 0; i <= n; i++) prev[i] = -1;
        prev[0] = 0;
        for (int i = 0; i < n; i++) {
            if (prev[i] < 0) continue;
            int maxLen = Math.min(maxSyllableLen, n - i);
            for (int len = 1; len <= maxLen; len++) {
                if (syllables.contains(s.substring(i, i + len)) && prev[i + len] < 0) prev[i + len] = i;
            }
        }
        if (prev[n] < 0) return null;
        LinkedList<String> out = new LinkedList<>();
        int i = n;
        while (i > 0) {
            int p = prev[i];
            out.addFirst(s.substring(p, i));
            i = p;
        }
        return out;
    }

    private static void addTop(Set<String> set, List<Entry> list, int from, int max) {
        if (list == null) return;
        for (int i = from; i < list.size() && i < max; i++) set.add(list.get(i).text);
    }

    private void addPrefixChars(Set<String> set, String prefix, int max) {
        List<Entry> all = new ArrayList<>();
        for (Map.Entry<String, List<Entry>> e : charMap.entrySet()) {
            if (e.getKey().startsWith(prefix)) all.addAll(e.getValue());
        }
        all.sort((a, b) -> Integer.compare(a.rank, b.rank));
        for (int i = 0; i < all.size() && i < max; i++) set.add(all.get(i).text);
    }

    /** Words whose syllable sequence starts with the typed letters (syllable aligned: "ni" → 你好, not 年代). */
    private void addPrefixPhrases(Set<String> set, String prefix, int max) {
        if (prefix.isEmpty()) return;
        List<Entry> all = new ArrayList<>();
        try {
            for (List<Entry> l : phraseMap.subMap(prefix, true, prefix + "\uffff", false).values()) {
                for (Entry e : l) if (matchesPrefix(e.py, prefix)) all.add(e);
            }
        } catch (Exception ignored) {}
        all.sort((a, b) -> Integer.compare(a.rank, b.rank));
        for (int i = 0; i < all.size() && i < max; i++) set.add(all.get(i).text);
    }

    private boolean matchesPrefix(String py, String comp) {
        int pos = 0, i = 0, len = py.length(), clen = comp.length();
        while (i < len) {
            int j = i;
            while (j < len && py.charAt(j) != ' ') j++;
            int sylLen = j - i;
            if (pos == clen) return true;              // comp ends on a syllable boundary
            int restLen = clen - pos;
            if (restLen >= sylLen) {
                if (!comp.regionMatches(pos, py, i, sylLen)) return false;
                pos += sylLen;
            } else {
                // comp ends inside this syllable: allowed only when the remainder is not a full syllable itself
                if (!py.regionMatches(i, comp, pos, restLen)) return false;
                return !syllables.contains(comp.substring(pos));
            }
            i = j + 1;
        }
        return pos == clen;
    }

    /** Character combinations for a multi-syllable input without a phrase entry (你好 → 你号, 拟好, …). */
    private void addCombos(Set<String> set, List<String> seg, int maxAdd) {
        String[] base = new String[seg.size()];
        for (int i = 0; i < seg.size(); i++) {
            List<Entry> l = charMap.get(seg.get(i));
            if (l == null || l.isEmpty()) return;
            base[i] = l.get(0).text;
        }
        int added = 0;
        if (set.add(join(base))) added++;
        for (int idx = seg.size() - 1; idx >= 0 && added < maxAdd; idx--) {
            List<Entry> l = charMap.get(seg.get(idx));
            if (l == null) continue;
            int n = 0;
            for (int k = 1; k < l.size() && added < maxAdd && n < 8; k++) {
                String old = base[idx];
                base[idx] = l.get(k).text;
                if (set.add(join(base))) added++;
                base[idx] = old;
                n++;
            }
        }
    }

    private void addHeadTailCombos(Set<String> set, List<String> head, String tailPrefix, int max) {
        StringBuilder sb = new StringBuilder();
        for (String syl : head) {
            List<Entry> l = charMap.get(syl);
            if (l == null || l.isEmpty()) return;
            sb.append(l.get(0).text);
        }
        List<Entry> tail = new ArrayList<>();
        for (Map.Entry<String, List<Entry>> e : charMap.entrySet()) {
            if (e.getKey().startsWith(tailPrefix)) tail.addAll(e.getValue());
        }
        tail.sort((a, b) -> Integer.compare(a.rank, b.rank));
        for (int i = 0; i < tail.size() && i < max; i++) set.add(sb.toString() + tail.get(i).text);
    }

    private static String join(String[] parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) sb.append(p);
        return sb.toString();
    }
}
