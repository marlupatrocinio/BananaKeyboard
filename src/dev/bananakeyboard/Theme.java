package dev.bananakeyboard;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;

/** A look's colours. The accent is the theme's own, or the one chosen in the settings. */
final class Theme {
    static final int DARK_INK = 0xFF17161C, LIGHT_INK = 0xFFFFFFFF;
    int bg, fg, dim, key, keyFg, fn, fnFg, on, onFg; float radius; boolean retro, flat; Typeface face;
    int go, goFg, band, low; // the accent, what is written on it, and Retro's lighter top and darker bottom edge

    static int own(Context c, String name) { return name.equals("android") ? (night(c) ? 0xFFA9C1FF : 0xFF35539C) : name.equals("minimal") ? 0xFFF4F4F2 : 0xFFF0B429; }
    static boolean night(Context c) { return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES; }
    static int background(Context c, String name) { return name.equals("android") ? (night(c) ? 0xFF1C1D22 : 0xFFE8EAF2) : name.equals("minimal") ? 0xFF0D0E10 : 0xFF17161C; }

    /** accent 0: the theme's own. */
    static Theme of(Context c, String name, int accent) {
        Theme t = new Theme();
        t.bg = background(c, name);
        t.go = accent != 0 ? accent | 0xFF000000 : own(c, name);
        t.goFg = contrast(t.go, DARK_INK) >= contrast(t.go, LIGHT_INK) ? DARK_INK : LIGHT_INK;
        t.band = mix(t.go, 0xFFFFFFFF, .3f); t.low = mix(t.go, 0xFF000000, .2f);
        if (name.equals("android")) {
            boolean n = night(c);
            t.fg = t.keyFg = t.fnFg = n ? 0xFFE8E9F0 : 0xFF1B1C22; t.dim = n ? 0xFFA6A9B6 : 0xFF5A5E6C; t.key = n ? 0xFF363841 : 0xFFFFFFFF; t.fn = n ? 0xFF4A4E5C : 0xFFCBD1E4;
            t.on = mix(t.go, t.bg, .55f); t.radius = 9; t.face = Typeface.create("sans-serif", Typeface.NORMAL);
        } else if (name.equals("minimal")) {
            t.fg = t.fnFg = 0xFFA9ADB5; t.dim = 0xFF8A8F98; t.keyFg = 0xFFF4F4F2;
            t.on = accent != 0 ? mix(t.go, t.bg, .6f) : 0xFF2A2D33; t.radius = 14; t.flat = true; t.face = Typeface.create("sans-serif-light", Typeface.NORMAL);
        } else { // Banana OS's dark palette and key frame
            t.fg = t.keyFg = t.fnFg = 0xFFF1EDE2; t.dim = 0xFFA39D8E; t.key = t.fn = 0xFF17161C;
            if (accent == 0) { t.band = 0xFFFFCF5C; t.low = 0xFFC98F12; }
            t.radius = 14; t.retro = true; t.face = Typeface.createFromAsset(c.getAssets(), "PixelifySans-Medium.ttf");
        }
        // the accent as text on the keys (Shift, while it is on): lighter until it can be read
        t.onFg = t.retro ? (accent == 0 ? 0xFFFFD23F : t.go) : contrast(t.on, t.keyFg) >= 4.5f ? t.keyFg : contrast(t.on, DARK_INK) > contrast(t.on, LIGHT_INK) ? DARK_INK : LIGHT_INK;
        if (t.retro) while (contrast(t.onFg, t.key) < 4.5f) t.onFg = mix(t.onFg, 0xFFFFFFFF, .1f);
        return t;
    }

    static int mix(int a, int b, float k) {
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * k), Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * k), Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k));
    }
    static float contrast(int a, int b) { float x = Color.luminance(a), y = Color.luminance(b); return (Math.max(x, y) + .05f) / (Math.min(x, y) + .05f); }
}
