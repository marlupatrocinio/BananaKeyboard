package dev.bananakeyboard;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    static final String PLACE = "place", THEME = "theme", SIZE = "size", FILL = "fill";
    static final String BOTTOM = "bottom", FOLLOW = "follow";

    static SharedPreferences of(Context c) { return c.getSharedPreferences("keyboard", Context.MODE_PRIVATE); }
    static String place(Context c) { return of(c).getString(PLACE, BOTTOM); }
    static String theme(Context c) { return of(c).getString(THEME, "retro"); }
    /** Whether the keys take all of the bottom screen, or only its lower part. */
    static boolean full(Context c) { return of(c).getString(FILL, "part").equals("full"); }
    static float ratio(Context c) {
        switch (of(c).getString(SIZE, "medium")) { case "small": return .42f; case "large": return .56f; default: return .48f; }
    }
    static void set(Context c, String key, String value) { of(c).edit().putString(key, value).apply(); }
}
