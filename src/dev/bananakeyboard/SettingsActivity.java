package dev.bananakeyboard;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class SettingsActivity extends Activity {
    private LinearLayout page;
    private float dp;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF17181C); scroll.setFitsSystemWindows(true);
        page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setPadding(px(20), px(14), px(20), px(20));
        scroll.addView(page); setContentView(scroll);
    }
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f && !(getCurrentFocus() instanceof EditText)) draw(); }
    /** Light or dark: the preview follows. */
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); if (!(getCurrentFocus() instanceof EditText)) draw(); }
    private int px(float v) { return Math.round(v * dp); }

    private void draw() {
        page.removeAllViews();
        page.addView(text("BananaKeyboard", 22, 0xFFF1F1F4));
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        boolean enabled = false;
        for (InputMethodInfo i : imm.getEnabledInputMethodList()) enabled |= i.getPackageName().equals(getPackageName());
        String now = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        boolean chosen = now != null && new ComponentName(this, KeyboardService.class).equals(ComponentName.unflattenFromString(now));
        if (!enabled) step("1. Turn on BananaKeyboard", v -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        if (!Settings.canDrawOverlays(this)) step("2. Allow it to show on the other screen", v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        if (enabled && !chosen) step("3. Switch to BananaKeyboard", v -> imm.showInputMethodPicker());
        choice("Where the keyboard opens", Prefs.PLACE, Prefs.place(this), new String[][] { { "bottom", "Always bottom screen" }, { "follow", "Screen I’m using" } });
        if (Prefs.place(this).equals(Prefs.BOTTOM)) choice("Size on the bottom screen", Prefs.FILL, Prefs.full(this) ? "full" : "part", new String[][] { { "part", "Part of the screen" }, { "full", "Full screen" } });
        choice("Theme", Prefs.THEME, Prefs.theme(this), new String[][] { { "android", "Android" }, { "minimal", "Minimal" }, { "retro", "Retro" } });
        accent(Prefs.theme(this));
        choice("Height when not full screen", Prefs.SIZE, Prefs.of(this).getString(Prefs.SIZE, "medium"), new String[][] { { "small", "Small" }, { "medium", "Medium" }, { "large", "Large" } });
        languages();
        choice("Type with the handheld’s buttons", Prefs.BUTTONS, Prefs.buttons(this) ? "on" : "off", new String[][] { { "on", "On" }, { "off", "Off" } });
        if (Prefs.buttons(this)) page.addView(text("D-pad: choose a key   A: type it (hold for accents)   B: delete   Y: space   X: Shift   L: symbols   R: next language, or emoji   L2, R2: move the cursor   START: Enter   SELECT: close", 13, 0xFF9A9CA6));
        page.addView(label("Try it here"));
        field("Type something", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field("Number", InputType.TYPE_CLASS_NUMBER);
        field("Password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    }
    private static final int[] COLORS = { 0xFFFF6B5E, 0xFFFF9F43, 0xFF6BCB77, 0xFF35C2C1, 0xFF4D96FF, 0xFF9B6BFF, 0xFFFF7AB8 };
    private static final String[] NAMES = { "Red", "Orange", "Green", "Teal", "Blue", "Purple", "Pink" };

    /** The accent colour of one theme: ready-made ones, three sliders, and keys that show it as it changes. */
    private void accent(String theme) {
        int own = Theme.own(this, theme), saved = Prefs.accent(this, theme), now = saved != 0 ? saved : own;
        page.addView(label("Accent color"));
        KeyboardView keys = new KeyboardView(this, theme, false, false, NOTHING) { @Override public boolean dispatchTouchEvent(MotionEvent e) { return false; } };
        keys.dockHeight = px(170); keys.setAutoShift(true);
        keys.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        page.addView(keys, new LinearLayout.LayoutParams(-1, px(170)));

        LinearLayout row = new LinearLayout(this); row.setPadding(0, px(10), 0, px(4));
        for (int i = 0; i < COLORS.length; i++) {
            int c = COLORS[i];
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(48), 1); lp.rightMargin = px(8);
            Button b = button("", c, c == saved ? 0xFFFFFFFF : c, 0, v -> save(theme, c)); b.setContentDescription(NAMES[i]);
            row.addView(b, lp);
        }
        page.addView(row);

        int[] rgb = { Color.red(now), Color.green(now), Color.blue(now) };
        String[] names = { "Red", "Green", "Blue" }; int[] tints = { 0xFFFF6B5E, 0xFF6BCB77, 0xFF4D96FF };
        for (int i = 0; i < 3; i++) {
            int at = i;
            LinearLayout line = new LinearLayout(this); line.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = text(names[i], 14, 0xFFF1F1F4), value = text("" + rgb[i], 14, 0xFFF1F1F4); value.setGravity(Gravity.END);
            SeekBar bar = new SeekBar(this); bar.setMax(255); bar.setProgress(rgb[i]); bar.setContentDescription(names[i]);
            bar.setProgressTintList(ColorStateList.valueOf(tints[i])); bar.setThumbTintList(ColorStateList.valueOf(tints[i]));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                private boolean dragging;
                @Override public void onStartTrackingTouch(SeekBar s) { dragging = true; }
                @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                    if (!user) return;
                    rgb[at] = v; value.setText("" + v); keys.setAccent(color());
                    if (!dragging) store(); // (moved with the D-pad)
                }
                @Override public void onStopTrackingTouch(SeekBar s) { dragging = false; store(); }
                private int color() { return Color.rgb(rgb[0], rgb[1], rgb[2]); }
                private void store() { Prefs.of(SettingsActivity.this).edit().putInt(Prefs.ACCENT + theme, color()).apply(); }
            });
            line.addView(name, new LinearLayout.LayoutParams(px(52), -2)); line.addView(bar, new LinearLayout.LayoutParams(0, px(48), 1)); line.addView(value, new LinearLayout.LayoutParams(px(36), -2));
            page.addView(line);
        }
        String back = theme.equals("retro") ? "Back to yellow" : theme.equals("minimal") ? "Back to white" : "Back to blue";
        page.addView(button(back, 0xFF22242A, 0xFF383B44, 0xFFF1F1F4, v -> save(theme, 0)), new LinearLayout.LayoutParams(-1, px(48)));
    }
    private void save(String theme, int color) { Prefs.of(this).edit().putInt(Prefs.ACCENT + theme, color).apply(); draw(); }
    private static final KeyboardView.Listener NOTHING = new KeyboardView.Listener() {
        public void onText(String s) { } public void onBackspace() { } public void onEnter() { } public void onSettings() { } public void onMove() { } public void onHide() { }
        public void onCursor(int by) { } public void onEmoji(String s) { } public List<String> clips() { return Collections.emptyList(); } public void onClearClips() { }
    };

    /** Any number of layouts, at least one. */
    private void languages() {
        page.addView(label("Languages (a key switches between those that are on)"));
        LinearLayout row = new LinearLayout(this);
        List<Layout> on = Prefs.layouts(this);
        for (Layout l : Layout.ALL) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(48), 1); lp.rightMargin = px(8);
            Button b = button(l.name, 0xFF22242A, on.contains(l) ? 0xFF8FB0FF : 0xFF383B44, 0xFFF1F1F4, v -> {
                List<Layout> next = new ArrayList<>(on);
                if (!next.remove(l)) next.add(l);
                if (next.isEmpty()) return;
                StringBuilder ids = new StringBuilder();
                for (Layout x : next) ids.append(ids.length() > 0 ? "," : "").append(x.id);
                Prefs.set(this, Prefs.LAYOUTS, ids.toString()); draw();
            });
            b.setPadding(0, 0, 0, 0); b.setSelected(on.contains(l));
            row.addView(b, lp);
        }
        page.addView(row);
    }

    private TextView text(String s, float size, int color) { TextView v = new TextView(this); v.setText(s); v.setTextSize(size); v.setTextColor(color); return v; }
    private TextView label(String s) { TextView v = text(s, 14, 0xFFB9BBC4); v.setPadding(0, px(16), 0, px(6)); return v; }
    private GradientDrawable plate(int fill, int line) { GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(px(12)); g.setStroke(px(2), line); return g; }
    private Button button(String s, int fill, int line, int ink, View.OnClickListener l) {
        Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setTextSize(15); b.setTextColor(ink); b.setBackground(plate(fill, line)); b.setStateListAnimator(null); b.setOnClickListener(l); return b;
    }
    private void step(String s, View.OnClickListener l) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, px(48)); lp.topMargin = px(10);
        page.addView(button(s, 0xFFF0B429, 0xFFF0B429, 0xFF17161C, l), lp);
    }
    private void choice(String title, String key, String now, String[][] options) {
        page.addView(label(title));
        LinearLayout row = new LinearLayout(this);
        for (String[] o : options) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(48), 1); lp.rightMargin = px(8);
            row.addView(button(o[1], 0xFF22242A, o[0].equals(now) ? 0xFF8FB0FF : 0xFF383B44, 0xFFF1F1F4, v -> { Prefs.set(this, key, o[0]); draw(); }), lp);
        }
        page.addView(row);
    }
    private void field(String hint, int type) {
        EditText e = new EditText(this); e.setHint(hint); e.setInputType(type); e.setTextColor(0xFFF1F1F4); e.setHintTextColor(0xFF9A9CA6); e.setBackground(plate(0xFF22242A, 0xFF383B44)); e.setPadding(px(14), 0, px(14), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, px(48)); lp.bottomMargin = px(8); page.addView(e, lp);
    }
}
