package dev.bananakeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

final class Prefs {
    static final String PLACE = "place", THEME = "theme", SIZE = "size", FILL = "fill", ACCENT = "accent_", BUTTONS = "buttons", LAYOUTS = "layouts", LAYOUT = "layout", EMOJI = "emoji";
    static final String BOTTOM = "bottom", FOLLOW = "follow";

    static SharedPreferences of(Context c) { return c.getSharedPreferences("keyboard", Context.MODE_PRIVATE); }
    static String place(Context c) { return of(c).getString(PLACE, BOTTOM); }
    static String theme(Context c) { return of(c).getString(THEME, "retro"); }
    /** Whether the keys take all of the bottom screen, or only its lower part. */
    static boolean full(Context c) { return of(c).getString(FILL, "part").equals("full"); }
    static float ratio(Context c) {
        switch (of(c).getString(SIZE, "medium")) { case "small": return .42f; case "large": return .56f; default: return .48f; }
    }
    /** The colour chosen for a theme; 0: the theme's own. */
    static int accent(Context c, String theme) { return of(c).getInt(ACCENT + theme, 0); }
    static boolean buttons(Context c) { return of(c).getString(BUTTONS, "on").equals("on"); }

    /** The layouts switched on, in Layout's order: at first English and the device's own language. */
    static List<Layout> layouts(Context c) {
        String device = c.getResources().getConfiguration().getLocales().get(0).getLanguage();
        String on = of(c).getString(LAYOUTS, "en," + device);
        List<Layout> r = new ArrayList<>();
        for (Layout l : Layout.ALL) if (("," + on + ",").contains("," + l.id + ",")) r.add(l);
        if (r.isEmpty()) r.add(Layout.ALL[0]);
        return r;
    }
    static Layout layout(Context c) {
        List<Layout> on = layouts(c);
        String device = c.getResources().getConfiguration().getLocales().get(0).getLanguage(), id = of(c).getString(LAYOUT, device);
        for (Layout l : on) if (l.id.equals(id)) return l;
        return on.get(0);
    }
    static void set(Context c, String key, String value) { of(c).edit().putString(key, value).apply(); }
}
