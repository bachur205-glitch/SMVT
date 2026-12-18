package com.flip.shnayim;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.Html;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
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
    // Light, Dark, Sepia
    private static final String[] THEME_NAMES = {"Light", "Dark", "Sepia"};
    private static final int[] BG = {0xFFFFFFFF, 0xFF121212, 0xFFF4ECD8};
    private static final int[] TEXT = {0xFF000000, 0xFFE6E6E6, 0xFF3B2F1E};
    private static final int[] SUBTEXT = {0xFF333333, 0xFFBBBBBB, 0xFF5A4A35};
    private static final int[] BAR = {0xFF1565C0, 0xFF0D3B66, 0xFF7A5230};
    private static final int[] DONE = {0xFF2E7D32, 0xFF2E6B33, 0xFF5E7D2E};
    private static final int[] FOCUSED = {0xFFDCEBFA, 0xFF2A4060, 0xFFE3D3B0};
    private static final int[] READ = {0xFFEAF5EA, 0xFF1B3B1F, 0xFFDDE5C4};
    private static final int[] REF = {0xFF1565C0, 0xFF64B5F6, 0xFF8B5E34};
    private static final String[] REF_HEX = {"#1565C0", "#64B5F6", "#8B5E34"};
    private static final String[] ALIYOT = {"ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שביעי", "הפטרה"};
    private static final int HAFTARAH = 7;
    private static final String[] FONT_FILES = {"cardo", "liberation-serif", "liberation-sans", "freeserif", "ezra-sil"};
    private static final String[] FONT_NAMES = {"Cardo", "Liberation Serif", "Liberation Sans", "FreeSerif", "Ezra SIL"};

    private SharedPreferences prefs;
    private Typeface font;
    private TextView header, leftKey, rightKey;
    private ScrollView scroll, menuScroll;
    private LinearLayout list, menu;

    private JSONArray weeks;          // schedule for Israel or diaspora
    private JSONArray customs;        // haftarah minhagim
    private final List<String> haftara = new ArrayList<>(); // "ref|text" of each haftarah verse
    private JSONObject parsha;        // the week being read
    private JSONObject book;          // text of the current chumash
    private String bookName;
    private int aliyah, focus;
    private List<Logic.Item> items = new ArrayList<>();
    private final Set<String> openRashi = new HashSet<>();
    private Set<String> read = new HashSet<>();

    private int theme;
    private LinearLayout root;
    private View splash;
    private boolean started;
    private final Handler handler = new Handler();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("shnayim", MODE_PRIVATE);
        font = loadFont(prefs.getInt("font", 0));
        theme = Math.max(0, Math.min(THEME_NAMES.length - 1, prefs.getInt("theme", 0)));
        hideSystemBars();
        buildViews();
        showSplash();
    }

    // ---------- launch animation ----------

    /** Icon pops in, the title fades up under it, then the text loads and the splash fades out. */
    private void showSplash() {
        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(BG[theme]);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.splash);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams iconParams = new FrameLayout.LayoutParams(dp(130), dp(130));
        iconParams.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        iconParams.topMargin = dp(60);
        box.addView(icon, iconParams);

        TextView title = new TextView(this);
        title.setText("שנים מקרא ואחד תרגום");
        title.setTypeface(font);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        title.setTextColor(REF[theme]);
        title.setSingleLine(true);
        title.setGravity(Gravity.CENTER);
        title.setTextDirection(View.TEXT_DIRECTION_RTL);
        FrameLayout.LayoutParams titleParams = new FrameLayout.LayoutParams(-1, -2);
        titleParams.gravity = Gravity.BOTTOM;
        titleParams.bottomMargin = dp(36);
        box.addView(title, titleParams);

        addContentView(box, new ViewGroup.LayoutParams(-1, -1));
        splash = box;

        icon.setAlpha(0f);
        icon.setScaleX(0.5f);
        icon.setScaleY(0.5f);
        icon.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(700)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f)).start();
        title.setAlpha(0f);
        title.setTranslationY(dp(14));
        title.animate().alpha(1f).translationY(0f).setStartDelay(500).setDuration(600).start();

        handler.postDelayed(this::finishSplash, 1700);
    }

    /** Loads the text and removes the splash. Safe to call twice; any key skips the wait. */
    private void finishSplash() {
        if (started) return;
        started = true;
        handler.removeCallbacksAndMessages(null);
        try {
            loadSchedule();
            openParsha(currentWeek());
        } catch (Exception e) {
            header.setText("Could not load text: " + e.getMessage());
        }
        final View s = splash;
        s.animate().alpha(0f).setDuration(350).withEndAction(() -> s.setVisibility(View.GONE)).start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        savePosition();
    }

    // ---------- views ----------

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private Typeface loadFont(int i) {
        return Typeface.createFromAsset(getAssets(), "fonts/" + FONT_FILES[i] + ".ttf");
    }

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
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        header = bar(BAR[theme]);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(22)));

        FrameLayout middle = new FrameLayout(this);
        scroll = new ScrollView(this);
        scroll.setFocusable(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        middle.addView(scroll);
        menuScroll = new ScrollView(this);
                menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menuScroll.addView(menu);
        menuScroll.setVisibility(View.GONE);
        middle.addView(menuScroll);
        root.addView(middle, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout keys = new LinearLayout(this);
        keys.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        leftKey = bar(BAR[theme]);
        rightKey = bar(BAR[theme]);
        leftKey.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        rightKey.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        keys.addView(leftKey, new LinearLayout.LayoutParams(0, -1, 1));
        keys.addView(rightKey, new LinearLayout.LayoutParams(0, -1, 1));
        root.addView(keys, new LinearLayout.LayoutParams(-1, dp(19)));
        setContentView(root);
        applyTheme();
        labelKeys();
    }

    private void applyTheme() {
        root.setBackgroundColor(BG[theme]);
        menuScroll.setBackgroundColor(BG[theme]);
        header.setBackgroundColor(BAR[theme]);
        leftKey.setBackgroundColor(BAR[theme]);
        rightKey.setBackgroundColor(BAR[theme]);
    }

    /**
     * Hides the phone's bottom bar where it allows that. Where it does not, the layout still
     * extends underneath it (the bar is transparent), so our soft-key bar is at the very bottom.
     */
    private void hideSystemBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    private void labelKeys() {
        boolean open = menuScroll.getVisibility() == View.VISIBLE;
        leftKey.setText(open ? "Close" : "Options");
        rightKey.setText(open || aliyah == HAFTARAH ? "" : "Rashi");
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
        customs = all.getJSONArray("customs");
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
        loadHaftarah();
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

    private int custom() {
        String name = prefs.getString("custom", "Ashkenaz");
        for (int i = 0; i < customs.length(); i++) {
            try {
                if (customs.getJSONObject(i).getString("en").equals(name)) return i;
            } catch (JSONException ignored) { }
        }
        return 0;
    }

    private JSONArray haftarahSpans() throws JSONException {
        return parsha.getJSONArray("h").getJSONArray(parsha.getJSONArray("hc").getInt(custom()));
    }

    /** Collects the verses of the chosen minhag's haftarah, in reading order. */
    private void loadHaftarah() throws JSONException, IOException {
        haftara.clear();
        JSONArray spans = haftarahSpans();
        JSONObject prophet = null;
        String loaded = null;
        for (int s = 0; s < spans.length(); s++) {
            JSONArray span = spans.getJSONArray(s);
            String name = span.getString(0);
            if (!name.equals(loaded)) {
                prophet = new JSONObject(asset("text/" + name + ".json"));
                loaded = name;
            }
            String[] from = span.getString(1).split(":"), to = span.getString(2).split(":");
            int c2 = Integer.parseInt(to[0]), v2 = Integer.parseInt(to[1]);
            for (int c = Integer.parseInt(from[0]), v = Integer.parseInt(from[1]); c < c2 || (c == c2 && v <= v2); ) {
                JSONArray chapter = prophet.getJSONArray(String.valueOf(c));
                haftara.add(Logic.hebrew(c) + "," + Logic.hebrew(v) + "|" + chapter.getString(v - 1));
                if (++v > chapter.length()) {
                    c++;
                    v = 1;
                }
            }
        }
    }

    /** The lines of one section: an aliyah, or the haftarah (read once). */
    private List<Logic.Item> section(int which, boolean linear, boolean allRashi, Set<String> open)
            throws JSONException {
        if (which == HAFTARAH) {
            List<Logic.Item> out = new ArrayList<>();
            // Chapter 0 marks haftarah lines; the minhag is part of the key.
            for (int i = 0; i < haftara.size(); i++) out.add(new Logic.Item(0, i + 1, 100 + custom()));
            return out;
        }
        JSONArray range = parsha.getJSONArray("a").getJSONArray(which);
        String[] from = range.getString(0).split(":"), to = range.getString(1).split(":");
        return Logic.build(verseCounts(),
                Integer.parseInt(from[0]), Integer.parseInt(from[1]),
                Integer.parseInt(to[0]), Integer.parseInt(to[1]), linear, allRashi, open);
    }

    private void showAliyah(int which, String itemKey, boolean atEnd) throws JSONException {
        aliyah = which;
        items = section(which, prefs.getBoolean("linear", true), prefs.getBoolean("rashi", false), openRashi);
        labelKeys();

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
        JSONArray verse = it.chapter == 0 ? null
                : book.getJSONArray(String.valueOf(it.chapter)).getJSONArray(it.verse - 1);
        int size = prefs.getInt("size", 20);
        TextView t = new TextView(this);
        t.setTypeface(font);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        t.setGravity(Gravity.RIGHT);
        t.setTextColor(TEXT[theme]);
        t.setPadding(dp(5), dp(2), dp(5), dp(4));
        t.setLineSpacing(0, 1.15f);
        String ref = Logic.hebrew(it.chapter) + "," + Logic.hebrew(it.verse);
        if (it.chapter == 0) {
            String[] line = haftara.get(it.verse - 1).split("\\|", 2);
            t.setText(Html.fromHtml("<small><font color='" + REF_HEX[theme] + "'>" + line[0] + "</font></small> " + line[1]));
            t.setTextSize(size);
        } else if (it.part == Logic.RASHI) {
            JSONArray comments = verse.getJSONArray(2);
            StringBuilder html = new StringBuilder("<small>רש״י " + ref + "</small>");
            for (int i = 0; i < comments.length(); i++) html.append("<br>").append(comments.getString(i));
            if (comments.length() == 0) html.append("<br>—");
            t.setText(Html.fromHtml(html.toString()));
            t.setTextSize(size - 4);
            t.setTextColor(SUBTEXT[theme]);
        } else {
            String label = it.part == Logic.TARGUM ? "תרגום " : it.part == Logic.MIKRA2 ? "ב׳ " : "";
            String text = verse.getString(it.part == Logic.TARGUM ? 1 : 0);
            t.setText(Html.fromHtml("<small><font color='" + REF_HEX[theme] + "'>" + label + ref + "</font></small> " + text));
            t.setTextSize(it.part == Logic.TARGUM ? size - 2 : size);
        }
        return t;
    }

    private void paint(int i) {
        View v = list.getChildAt(i);
        Logic.Item it = items.get(i);
        if (i == focus) v.setBackgroundColor(FOCUSED[theme]);
        else if (read.contains(it.key())) v.setBackgroundColor(READ[theme]);
        else v.setBackgroundColor(BG[theme]);
    }

    /** Done when every line was read: each pasuk twice plus targum, or the whole haftarah. */
    private boolean aliyahDone(int which) throws JSONException {
        for (Logic.Item it : section(which, true, false, new HashSet<String>())) {
            if (!read.contains(it.key())) return false;
        }
        return true;
    }

    private void updateHeader() throws JSONException {
        String done = aliyahDone(aliyah) ? " ✓" : "";
        String title = parsha.getString("he") + " · " + ALIYOT[aliyah] + done;
        if (aliyah == HAFTARAH) {
            title += " · " + customs.getJSONObject(custom()).getString("he");
            if (parsha.has("n")) title += " · " + parsha.getString("n");
        } else if (!items.isEmpty()) {
            title += " · " + Logic.hebrew(items.get(focus).verse);
        }
        header.setText(title);
        header.setBackgroundColor(done.isEmpty() ? BAR[theme] : DONE[theme]);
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
        // Only linear mode shows each pasuk twice, so only it counts Torah progress.
        if (aliyah == HAFTARAH || prefs.getBoolean("linear", true)) read.add(items.get(focus).key());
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
        if (aliyah < HAFTARAH) {
            toast(ALIYOT[aliyah + 1]);
            showAliyah(aliyah + 1, null, false);
        } else {
            paint(focus);
            updateHeader();
            header.setVisibility(View.VISIBLE);
            toast(allDone() ? "חזק! סיימת את הפרשה" : "Some aliyot are not finished.");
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
        if (which < 0 || which > HAFTARAH) return;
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
        if (aliyah == HAFTARAH) return;
        if (prefs.getBoolean("rashi", false)) {
            toast("Turn off All Rashi in Options");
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
        t.setTextColor(TEXT[theme]);
        t.setPadding(dp(8), dp(7), dp(8), dp(7));
        t.setFocusable(true);
        t.setFocusableInTouchMode(true);
        t.setClickable(true);
        t.setOnFocusChangeListener((v, has) -> v.setBackgroundColor(has ? FOCUSED[theme] : BG[theme]));
        t.setOnClickListener(v -> safely(action));
        menu.addView(t, new ViewGroup.LayoutParams(-1, -2));
        return t;
    }

    private void closeMenu() {
        menuScroll.setVisibility(View.GONE);
        labelKeys();
    }

    private void showOptions() throws JSONException {
        startMenu();
        boolean linear = prefs.getBoolean("linear", true);
        boolean rashi = prefs.getBoolean("rashi", false);
        boolean israel = prefs.getBoolean("israel", false);
        row("Go to aliyah / haftarah…", this::showAliyot).requestFocus();
        row("Choose parsha…", this::showParshiyot);
        row("Haftarah minhag: " + customs.getJSONObject(custom()).getString("he"), this::showMinhagim);
        row("Font: " + FONT_NAMES[prefs.getInt("font", 0)], this::showFonts);
        row("Theme: " + THEME_NAMES[theme], this::showThemes);
        row("Bigger text (0)", () -> { closeMenu(); resize(2); });
        row("Smaller text (9)", () -> { closeMenu(); resize(-2); });
        row("View: " + (linear ? "Shnayim Mikra (*)" : "Study, once (*)"), () -> { closeMenu(); flip("linear", true); });
        row("All Rashi: " + (rashi ? "on" : "off"), () -> { closeMenu(); flip("rashi", false); });
        row("Schedule: " + (israel ? "Israel" : "Diaspora"), () -> {
            savePosition();
            prefs.edit().putBoolean("israel", !israel).apply();
            closeMenu();
            loadSchedule();
            openParsha(currentWeek());
        });
        row("Reset this week's progress", () -> {
            read.clear();
            closeMenu();
            showAliyah(0, null, false);
            savePosition();
        });
        row("Help", this::showHelp);
        row("Screen info", this::showScreenInfo);
    }

    private void showMinhagim() throws JSONException {
        startMenu();
        for (int i = 0; i < customs.length(); i++) {
            JSONObject c = customs.getJSONObject(i);
            final String name = c.getString("en");
            TextView t = row(c.getString("he") + "  " + name, () -> {
                // Save first: the old position belongs to the old minhag's haftarah.
                savePosition();
                prefs.edit().putString("custom", name).apply();
                closeMenu();
                loadHaftarah();
                showAliyah(HAFTARAH, null, false);
                header.setVisibility(View.VISIBLE);
            });
            if (i == custom()) t.requestFocus();
        }
    }

    private void showThemes() {
        startMenu();
        for (int i = 0; i < THEME_NAMES.length; i++) {
            final int which = i;
            TextView t = row(THEME_NAMES[i], () -> {
                theme = which;
                prefs.edit().putInt("theme", which).apply();
                closeMenu();
                applyTheme();
                rebuild();
            });
            if (i == theme) t.requestFocus();
        }
    }

    private void showFonts() throws JSONException {
        startMenu();
        for (int i = 0; i < FONT_FILES.length; i++) {
            final int which = i;
            TextView t = row(FONT_NAMES[i] + "\nבְּרֵאשִׁ֖ית בָּרָ֣א", () -> {
                prefs.edit().putInt("font", which).apply();
                font = loadFont(which);
                closeMenu();
                rebuild();
            });
            t.setTypeface(loadFont(i));
            if (i == prefs.getInt("font", 0)) t.requestFocus();
        }
    }

    /** Sizes the phone reports, in case the bottom of the screen still needs fixing. */
    private void showScreenInfo() {
        startMenu();
        DisplayMetrics real = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(real);
        DisplayMetrics app = getResources().getDisplayMetrics();
        String[] lines = {
                "Real screen: " + real.widthPixels + " x " + real.heightPixels,
                "App area: " + app.widthPixels + " x " + app.heightPixels,
                "App layout: " + root.getWidth() + " x " + root.getHeight(),
                "Density: " + app.densityDpi + "   Android " + Build.VERSION.SDK_INT,
                "Version 1.5"};
        for (int i = 0; i < lines.length; i++) {
            TextView t = row(lines[i], () -> { });
            if (i == 0) t.requestFocus();
        }
    }

    private void showHelp() {
        startMenu();
        String[] lines = {
                "Down / Up: next or previous line. A long pasuk scrolls first.",
                "Left / Right: next or previous aliyah.",
                "1-7: jump to an aliyah.",
                "8: haftarah.",
                "9: smaller text.   0: bigger text.",
                "OK or right soft key: Rashi for this pasuk.",
                "*: Shnayim Mikra view (pasuk, pasuk, Targum) or study view (once).",
                "#: show or hide the top bar.",
                "Left soft key or Menu: options. Back: close options.",
                "Green: a line you have read. In Shnayim Mikra view, pressing Down marks it. A green top bar with ✓ means the section is done.",
                "Theme: Light, Dark or Sepia, in Options.",
                "Haftarah minhag: Ashkenaz, Sefard or Chabad. Choose in Options. The default is Ashkenaz.",
                "The haftarah changes by itself for special Shabbosos such as Chanukah, Rosh Chodesh and the four parshiyos. Ask your rav if your shul does otherwise."};
        for (int i = 0; i < lines.length; i++) {
            TextView t = row(lines[i], () -> { });
            if (i == 0) t.requestFocus();
        }
    }

    private void showAliyot() throws JSONException {
        startMenu();
        for (int a = 0; a <= HAFTARAH; a++) {
            final int which = a;
            String where;
            if (a == HAFTARAH) {
                JSONArray first = haftarahSpans().getJSONArray(0);
                where = first.getString(0) + " " + first.getString(1);
            } else {
                JSONArray r = parsha.getJSONArray("a").getJSONArray(a);
                where = r.getString(0) + "–" + r.getString(1);
            }
            TextView t = row((a + 1) + ". " + ALIYOT[a] + "  " + where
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
        if (!started) {
            if (pressed && event.getRepeatCount() == 0) finishSplash();
            return true;
        }
        boolean open = menuScroll.getVisibility() == View.VISIBLE;

        if (code == KeyEvent.KEYCODE_SOFT_LEFT || code == KeyEvent.KEYCODE_MENU) {
            if (pressed && event.getRepeatCount() == 0 && parsha != null) {
                if (open) closeMenu(); else safely(this::showOptions);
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
        if (parsha == null || items.isEmpty() || !handles(code)) return super.dispatchKeyEvent(event);
        // Holding up/down repeats; every other key acts once.
        boolean repeats = code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_DPAD_UP;
        if (pressed && (repeats || event.getRepeatCount() == 0)) safely(() -> handle(code));
        return true;
    }

    private boolean handles(int code) {
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) return true;
        return code == KeyEvent.KEYCODE_SOFT_RIGHT || code == KeyEvent.KEYCODE_STAR || code == KeyEvent.KEYCODE_POUND
                || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
                || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
    }

    private void handle(int code) throws JSONException {
        if (code == KeyEvent.KEYCODE_DPAD_DOWN) down();
        else if (code == KeyEvent.KEYCODE_DPAD_UP) up();
        // Hebrew order: left goes forward, right goes back.
        else if (code == KeyEvent.KEYCODE_DPAD_LEFT) jump(aliyah + 1);
        else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) jump(aliyah - 1);
        else if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_SOFT_RIGHT) toggleVerseRashi();
        else if (code >= KeyEvent.KEYCODE_1 && code <= KeyEvent.KEYCODE_8) jump(code - KeyEvent.KEYCODE_1);
        else if (code == KeyEvent.KEYCODE_9) resize(-2);
        else if (code == KeyEvent.KEYCODE_0) resize(2);
        else if (code == KeyEvent.KEYCODE_STAR) {
            flip("linear", true);
            toast(prefs.getBoolean("linear", true) ? "Shnayim Mikra view" : "Study view");
        } else if (code == KeyEvent.KEYCODE_POUND) {
            header.setVisibility(header.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        }
    }
}
