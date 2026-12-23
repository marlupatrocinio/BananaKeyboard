package dev.bananakeyboard;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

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
        choice("Height when not full screen", Prefs.SIZE, Prefs.of(this).getString(Prefs.SIZE, "medium"), new String[][] { { "small", "Small" }, { "medium", "Medium" }, { "large", "Large" } });
        page.addView(label("Try it here"));
        field("Type something", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field("Password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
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
