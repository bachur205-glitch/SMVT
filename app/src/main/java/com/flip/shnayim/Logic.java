package com.flip.shnayim;

import java.util.ArrayList;
import java.util.List;

/** Pure Java: reading order, scrolling and Hebrew numbers. No Android imports. */
public final class Logic {
    public static final int MIKRA1 = 0, MIKRA2 = 1, TARGUM = 2, RASHI = 3;

    public static final class Item {
        public final int chapter, verse, part;
        public Item(int chapter, int verse, int part) { this.chapter = chapter; this.verse = verse; this.part = part; }
        public String key() { return chapter + ":" + verse + ":" + part; }
    }

    /**
     * counts[c-1] = verses in chapter c. Linear: pasuk, pasuk, targum, [rashi].
     * Study view: pasuk, targum, [rashi]. openRashi lists "c:v" opened one at a time.
     */
    public static List<Item> build(int[] counts, int c1, int v1, int c2, int v2,
                                   boolean linear, boolean allRashi, java.util.Set<String> openRashi) {
        List<Item> out = new ArrayList<>();
        for (int c = c1; c <= c2; c++) {
            int first = c == c1 ? v1 : 1;
            int last = c == c2 ? v2 : counts[c - 1];
            for (int v = first; v <= last; v++) {
                out.add(new Item(c, v, MIKRA1));
                if (linear) out.add(new Item(c, v, MIKRA2));
                out.add(new Item(c, v, TARGUM));
                if (allRashi || openRashi.contains(c + ":" + v)) out.add(new Item(c, v, RASHI));
            }
        }
        return out;
    }

    /** New scroll position if the focused item continues below the screen, else -1 (move focus). */
    public static int scrollDownWithin(int scroll, int height, int bottom) {
        if (bottom <= scroll + height) return -1;
        return scroll + Math.min(height * 2 / 3, bottom - scroll - height);
    }

    /** Same, upward. */
    public static int scrollUpWithin(int scroll, int height, int top) {
        if (top >= scroll) return -1;
        return Math.max(top, scroll - height * 2 / 3);
    }

    /** Where to scroll when focus lands on an item. fromBelow = the user pressed up. */
    public static int scrollForFocus(int height, int top, int bottom, boolean fromBelow) {
        int size = bottom - top;
        if (size > height) return fromBelow ? bottom - height : top;
        return Math.max(0, top - Math.min(height / 6, height - size));
    }

    public static String hebrew(int n) {
        String[] ones = {"", "א", "ב", "ג", "ד", "ה", "ו", "ז", "ח", "ט"};
        String[] tens = {"", "י", "כ", "ל", "מ", "נ", "ס", "ע", "פ", "צ"};
        String[] hundreds = {"", "ק", "ר", "ש", "ת"};
        StringBuilder s = new StringBuilder(hundreds[n / 100]);
        int r = n % 100;
        if (r == 15) return s.append("טו").toString();
        if (r == 16) return s.append("טז").toString();
        return s.append(tens[r / 10]).append(ones[r % 10]).toString();
    }
}
