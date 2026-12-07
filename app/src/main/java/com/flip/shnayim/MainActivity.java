package com.flip.shnayim;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Html;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int BLUE = 0xFF1565C0, GREEN = 0xFF2E7D32, FOCUS = 0xFFDCEBFA;
    private static final String[] ALIYOT = {"ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שביעי"};

    private SharedPreferences prefs;
    private Typeface font;
    private TextView header, leftKey, rightKey;
    private ScrollView scroll, menuScroll;
    private LinearLayout list, menu;

    private JSONArray weeks;          // schedule for Israel or diaspora
    private JSONObject parsha;        // the week being read
    private JSONObject book;          // text of the current chumash
    private String bookName;
    private int aliyah, focus;
    private List<Logic.Item> items = new ArrayList<>();
    private final Set<String> openRashi = new HashSet<>();
    private Set<String> read = new HashSet<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("shnayim", MODE_PRIVATE);
        font = Typeface.createFromAsset(getAssets(), "fonts/cardo.ttf");
        buildViews();
        try {
            loadSchedule();
            openParsha(currentWeek());
        } catch (Exception e) {
            header.setText("Could not load text: " + e.getMessage());
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        savePosition();
    }

    // ---------- views ----------

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView bar(int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        t.setTextColor(Color.WHITE);
        t.setBackgroundColor(color);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(4), 0, dp(4), 0);
        return t;
    }

    private void buildViews() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        header = bar(BLUE);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(22)));

        FrameLayout middle = new FrameLayout(this);
        scroll = new ScrollView(this);
        scroll.setFocusable(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        middle.addView(scroll);
        menuScroll = new ScrollView(this);
        menuScroll.setBackgroundColor(Color.WHITE);
        menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menuScroll.addView(menu);
        menuScroll.setVisibility(View.GONE);
        middle.addView(menuScroll);
        root.addView(middle, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout keys = new LinearLayout(this);
        keys.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        leftKey = bar(BLUE);
        rightKey = bar(BLUE);
        leftKey.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        rightKey.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        keys.addView(leftKey, new LinearLayout.LayoutParams(0, -1, 1));
        keys.addView(rightKey, new LinearLayout.LayoutParams(0, -1, 1));
        root.addView(keys, new LinearLayout.LayoutParams(-1, dp(19)));
        setContentView(root);
        labelKeys();
    }

    private void labelKeys() {
        boolean swap = prefs.getBoolean("swap", false);
        boolean open = menuScroll.getVisibility() == View.VISIBLE;
        String options = open ? "Close" : "Options";
        String other = open ? "" : "Rashi";
        leftKey.setText(swap ? other : options);
        rightKey.setText(swap ? options : other);
    }

    // ---------- data ----------

    private String asset(String path) throws IOException {
        try (InputStream in = getAssets().open(path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }

    private void loadSchedule() throws IOException, JSONException {
        JSONObject all = new JSONObject(asset("schedule.json"));
        weeks = all.getJSONArray(prefs.getBoolean("israel", false) ? "il" : "diaspora");
    }

    /** First reading dated today or later. */
    private int currentWeek() throws JSONException {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        for (int i = 0; i < weeks.length(); i++) {
            if (weeks.getJSONObject(i).getString("d").compareTo(today) >= 0) return i;
        }
        return weeks.length() - 1;
    }

    private String weekId() throws JSONException {
        return (prefs.getBoolean("israel", false) ? "il_" : "d_") + parsha.getString("d");
    }

    private void openParsha(int index) throws JSONException, IOException {
        parsha = weeks.getJSONObject(index);
        String name = parsha.getString("b");
        if (!name.equals(bookName)) {
            book = new JSONObject(asset("text/" + name + ".json"));
            bookName = name;
        }
        read = new HashSet<>(prefs.getStringSet("read_" + weekId(), new HashSet<String>()));
        openRashi.clear();
        aliyah = prefs.getInt("aliyah_" + weekId(), 0);
        showAliyah(aliyah, prefs.getString("item_" + weekId(), null), false);
    }

    private void savePosition() {
        if (parsha == null || items.isEmpty()) return;
        try {
            prefs.edit()
                    .putInt("aliyah_" + weekId(), aliyah)
                    .putString("item_" + weekId(), items.get(focus).key())
                    .putStringSet("read_" + weekId(), new HashSet<>(read))
                    .apply();
        } catch (JSONException ignored) { }
    }

    // ---------- reading list ----------

    private int[] verseCounts() throws JSONException {
        int[] counts = new int[book.length()];
        for (int c = 0; c < counts.length; c++) counts[c] = book.getJSONArray(String.valueOf(c + 1)).length();
        return counts;
    }

    private void showAliyah(int which, String itemKey, boolean atEnd) throws JSONException {
        aliyah = which;
        JSONArray range = parsha.getJSONArray("a").getJSONArray(which);
        String[] from = range.getString(0).split(":"), to = range.getString(1).split(":");
        items = Logic.build(verseCounts(),
                Integer.parseInt(from[0]), Integer.parseInt(from[1]),
                Integer.parseInt(to[0]), Integer.parseInt(to[1]),
                prefs.getBoolean("linear", true), prefs.getBoolean("rashi", false), openRashi);

        list.removeAllViews();
        focus = atEnd ? items.size() - 1 : 0;
        for (int i = 0; i < items.size(); i++) {
            list.addView(itemView(items.get(i)));
            if (items.get(i).key().equals(itemKey)) focus = i;
        }
        for (int i = 0; i < items.size(); i++) paint(i);
        updateHeader();
        final int target = focus;
        scroll.post(() -> scrollToFocus(target, atEnd));
    }

    private TextView itemView(Logic.Item it) throws JSONException {
        JSONArray verse = book.getJSONArray(String.valueOf(it.chapter)).getJSONArray(it.verse - 1);
        int size = prefs.getInt("size", 20);
        TextView t = new TextView(this);
        t.setTypeface(font);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        t.setGravity(Gravity.RIGHT);
        t.setTextColor(Color.BLACK);
        t.setPadding(dp(5), dp(2), dp(5), dp(4));
        t.setLineSpacing(0, 1.15f);
        String ref = Logic.hebrew(it.chapter) + "," + Logic.hebrew(it.verse);
        if (it.part == Logic.RASHI) {
            JSONArray comments = verse.getJSONArray(2);
            StringBuilder html = new StringBuilder("<small>רש״י " + ref + "</small>");
            for (int i = 0; i < comments.length(); i++) html.append("<br>").append(comments.getString(i));
            if (comments.length() == 0) html.append("<br>—");
            t.setText(Html.fromHtml(html.toString()));
            t.setTextSize(size - 4);
            t.setTextColor(0xFF333333);
        } else {
            String label = it.part == Logic.TARGUM ? "תרגום " : it.part == Logic.MIKRA2 ? "ב׳ " : "";
            String text = verse.getString(it.part == Logic.TARGUM ? 1 : 0);
            t.setText(Html.fromHtml("<small><font color='#1565C0'>" + label + ref + "</font></small> " + text));
            t.setTextSize(it.part == Logic.TARGUM ? size - 2 : size);
        }
        return t;
    }

    private void paint(int i) {
        View v = list.getChildAt(i);
        Logic.Item it = items.get(i);
        if (i == focus) v.setBackgroundColor(FOCUS);
        else if (read.contains(it.key())) v.setBackgroundColor(0xFFEAF5EA);
        else v.setBackgroundColor(Color.WHITE);
    }

    /** An aliyah is done when every pasuk was read twice plus targum (linear mode). */
    private boolean aliyahDone(int which) throws JSONException {
        JSONArray range = parsha.getJSONArray("a").getJSONArray(which);
        String[] from = range.getString(0).split(":"), to = range.getString(1).split(":");
        for (Logic.Item it : Logic.build(verseCounts(),
                Integer.parseInt(from[0]), Integer.parseInt(from[1]),
                Integer.parseInt(to[0]), Integer.parseInt(to[1]), true, false, new HashSet<String>())) {
            if (!read.contains(it.key())) return false;
        }
        return true;
    }

    private void updateHeader() throws JSONException {
        String done = aliyahDone(aliyah) ? " ✓" : "";
        header.setText(parsha.getString("he") + " · " + ALIYOT[aliyah] + done
                + (items.isEmpty() ? "" : " · " + Logic.hebrew(items.get(focus).verse)));
        header.setBackgroundColor(done.isEmpty() ? BLUE : GREEN);
    }

    private void scrollToFocus(int i, boolean fromBelow) {
        View v = list.getChildAt(i);
        if (v != null) scroll.scrollTo(0, Logic.scrollForFocus(scroll.getHeight(), v.getTop(), v.getBottom(), fromBelow));
    }

    private void moveFocus(int to, boolean fromBelow) throws JSONException {
        int old = focus;
        focus = to;
        paint(old);
        paint(focus);
        updateHeader();
        scrollToFocus(focus, fromBelow);
    }

    private void markRead() {
        // Only linear mode shows each pasuk twice, so only linear mode counts progress.
        if (prefs.getBoolean("linear", true)) read.add(items.get(focus).key());
    }

    private void down() throws JSONException {
        header.setVisibility(View.GONE);
        View v = list.getChildAt(focus);
        int y = Logic.scrollDownWithin(scroll.getScrollY(), scroll.getHeight(), v.getBottom());
        if (y >= 0) {
            scroll.scrollTo(0, y);
            return;
        }
        markRead();
        if (focus < items.size() - 1) {
            moveFocus(focus + 1, false);
            return;
        }
        savePosition();
        if (aliyah < 6) {
            toast(ALIYOT[aliyah + 1]);
            showAliyah(aliyah + 1, null, false);
        } else {
            paint(focus);
            updateHeader();
            header.setVisibility(View.VISIBLE);
            toast(allDone() ? "חזק! סיימת את הפרשה" : "End of parsha. Some aliyot are not finished.");
        }
    }

    private boolean allDone() throws JSONException {
        for (int a = 0; a < 7; a++) if (!aliyahDone(a)) return false;
        return true;
    }

    private void up() throws JSONException {
        View v = list.getChildAt(focus);
        int y = Logic.scrollUpWithin(scroll.getScrollY(), scroll.getHeight(), v.getTop());
        if (y >= 0) scroll.scrollTo(0, y);
        else if (focus > 0) moveFocus(focus - 1, true);
        else {
            header.setVisibility(View.VISIBLE);
            scroll.scrollTo(0, 0);
        }
    }

    private void jump(int which) throws JSONException {
        if (which < 0 || which > 6) return;
        savePosition();
        showAliyah(which, null, false);
        header.setVisibility(View.VISIBLE);
    }

    /** Rebuild after a setting changes, staying on the same pasuk. */
    private void rebuild() throws JSONException {
        Logic.Item it = items.get(focus);
        String key = it.key();
        boolean rashiShown = prefs.getBoolean("rashi", false) || openRashi.contains(it.chapter + ":" + it.verse);
        if (it.part == Logic.RASHI && !rashiShown) key = it.chapter + ":" + it.verse + ":" + Logic.TARGUM;
        if (it.part == Logic.MIKRA2 && !prefs.getBoolean("linear", true)) key = it.chapter + ":" + it.verse + ":" + Logic.MIKRA1;
        showAliyah(aliyah, key, false);
    }

    private void toggleVerseRashi() throws JSONException {
        if (prefs.getBoolean("rashi", false)) {
            toast("Press 0 to hide all Rashi");
            return;
        }
        Logic.Item it = items.get(focus);
        String k = it.chapter + ":" + it.verse;
        if (!openRashi.remove(k)) openRashi.add(k);
        rebuild();
    }

    private void flip(String name, boolean def) throws JSONException {
        prefs.edit().putBoolean(name, !prefs.getBoolean(name, def)).apply();
        rebuild();
    }

    private void resize(int delta) throws JSONException {
        int size = Math.max(14, Math.min(36, prefs.getInt("size", 20) + delta));
        prefs.edit().putInt("size", size).apply();
        rebuild();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    // ---------- menus ----------

    private interface Action { void run() throws Exception; }

    private void startMenu() {
        menu.removeAllViews();
        menuScroll.setVisibility(View.VISIBLE);
        menuScroll.scrollTo(0, 0);
        labelKeys();
    }

    private TextView row(String label, Action action) {
        final TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(15);
        t.setTextColor(Color.BLACK);
        t.setPadding(dp(8), dp(7), dp(8), dp(7));
        t.setFocusable(true);
        t.setFocusableInTouchMode(true);
        t.setClickable(true);
        t.setOnFocusChangeListener((v, has) -> v.setBackgroundColor(has ? FOCUS : Color.WHITE));
        t.setOnClickListener(v -> safely(action));
        menu.addView(t, new ViewGroup.LayoutParams(-1, -2));
        return t;
    }

    private void closeMenu() {
        menuScroll.setVisibility(View.GONE);
        labelKeys();
    }

    private void showOptions() {
        startMenu();
        boolean linear = prefs.getBoolean("linear", true);
        boolean rashi = prefs.getBoolean("rashi", false);
        boolean israel = prefs.getBoolean("israel", false);
        row("Go to aliyah…", this::showAliyot).requestFocus();
        row("Choose parsha…", this::showParshiyot);
        row("View: " + (linear ? "Shnayim Mikra (*)" : "Study, once (*)"), () -> { closeMenu(); flip("linear", true); });
        row("All Rashi: " + (rashi ? "on (0)" : "off (0)"), () -> { closeMenu(); flip("rashi", false); });
        row("Bigger text (9)", () -> { closeMenu(); resize(2); });
        row("Smaller text (8)", () -> { closeMenu(); resize(-2); });
        row("Schedule: " + (israel ? "Israel" : "Diaspora"), () -> {
            savePosition();
            prefs.edit().putBoolean("israel", !israel).apply();
            closeMenu();
            loadSchedule();
            openParsha(currentWeek());
        });
        row("Swap soft keys", () -> {
            prefs.edit().putBoolean("swap", !prefs.getBoolean("swap", false)).apply();
            closeMenu();
        });
        row("Reset this week's progress", () -> {
            read.clear();
            closeMenu();
            showAliyah(0, null, false);
            savePosition();
        });
    }

    private void showAliyot() throws JSONException {
        startMenu();
        for (int a = 0; a < 7; a++) {
            final int which = a;
            JSONArray r = parsha.getJSONArray("a").getJSONArray(a);
            TextView t = row((a + 1) + ". " + ALIYOT[a] + "  " + r.getString(0) + "–" + r.getString(1)
                    + (aliyahDone(a) ? "  ✓" : ""), () -> { closeMenu(); jump(which); });
            if (a == aliyah) t.requestFocus();
        }
    }

    private void showParshiyot() throws JSONException {
        startMenu();
        int now = currentWeek();
        // A few weeks back for catching up, then a full year ahead.
        for (int i = Math.max(0, now - 4); i < Math.min(weeks.length(), now + 56); i++) {
            final int index = i;
            JSONObject w = weeks.getJSONObject(i);
            TextView t = row(w.getString("he") + "  " + w.getString("d"), () -> {
                savePosition();
                closeMenu();
                openParsha(index);
                header.setVisibility(View.VISIBLE);
            });
            if (i == now) t.requestFocus();
        }
    }

    // ---------- keys ----------

    private void safely(Action action) {
        try {
            action.run();
        } catch (Exception e) {
            toast("Error: " + e.getMessage());
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        final int code = event.getKeyCode();
        final boolean pressed = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean swap = prefs.getBoolean("swap", false);
        int optionsKey = swap ? KeyEvent.KEYCODE_SOFT_RIGHT : KeyEvent.KEYCODE_SOFT_LEFT;
        int rashiKey = swap ? KeyEvent.KEYCODE_SOFT_LEFT : KeyEvent.KEYCODE_SOFT_RIGHT;
        boolean open = menuScroll.getVisibility() == View.VISIBLE;

        if (code == optionsKey || code == KeyEvent.KEYCODE_MENU) {
            if (pressed && event.getRepeatCount() == 0 && parsha != null) {
                if (open) closeMenu(); else showOptions();
            }
            return true;
        }
        if (open) {
            if (code == KeyEvent.KEYCODE_BACK) {
                if (!pressed) closeMenu();
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (parsha == null || items.isEmpty() || !handles(code, rashiKey)) return super.dispatchKeyEvent(event);
        // Holding up/down repeats; every other key acts once.
        boolean repeats = code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_DPAD_UP;
        if (pressed && (repeats || event.getRepeatCount() == 0)) safely(() -> handle(code, rashiKey));
        return true;
    }

    private boolean handles(int code, int rashiKey) {
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) return true;
        return code == rashiKey || code == KeyEvent.KEYCODE_STAR || code == KeyEvent.KEYCODE_POUND
                || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
                || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
    }

    private void handle(int code, int rashiKey) throws JSONException {
        if (code == KeyEvent.KEYCODE_DPAD_DOWN) down();
        else if (code == KeyEvent.KEYCODE_DPAD_UP) up();
        // Hebrew order: left goes forward, right goes back.
        else if (code == KeyEvent.KEYCODE_DPAD_LEFT) jump(aliyah + 1);
        else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) jump(aliyah - 1);
        else if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == rashiKey) toggleVerseRashi();
        else if (code >= KeyEvent.KEYCODE_1 && code <= KeyEvent.KEYCODE_7) jump(code - KeyEvent.KEYCODE_1);
        else if (code == KeyEvent.KEYCODE_8) resize(-2);
        else if (code == KeyEvent.KEYCODE_9) resize(2);
        else if (code == KeyEvent.KEYCODE_0) flip("rashi", false);
        else if (code == KeyEvent.KEYCODE_STAR) {
            flip("linear", true);
            toast(prefs.getBoolean("linear", true) ? "Shnayim Mikra view" : "Study view");
        } else if (code == KeyEvent.KEYCODE_POUND) {
            header.setVisibility(header.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        }
    }
}
