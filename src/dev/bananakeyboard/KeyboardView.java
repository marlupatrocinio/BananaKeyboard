package dev.bananakeyboard;

import android.content.Context;
import android.graphics.*;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** Draws the keys for whatever size it is given, and reports what was typed. */
final class KeyboardView extends View {
    interface Listener { void onText(String s); void onBackspace(); void onEnter(); void onSettings(); void onMove(); void onHide(); }

    private enum Kind { CHAR, SHIFT, BACK, SYM, SPACE, ENTER, SETTINGS, MOVE, HIDE, ALT }
    private static final class Key {
        final Kind kind; final String text; final RectF r = new RectF(); final RectF hit = new RectF();
        Key(Kind kind, String text) { this.kind = kind; this.text = text; }
    }
    private static final class Cell { final Key key; final float grow; Cell(Key k, float g) { key = k; grow = g; } }

    private static final class Theme {
        int bg, fg, dim, key, keyFg, fn, fnFg, go, goFg, on; float radius; boolean retro, flat; Typeface face;
    }

    private static final String[][] ALTS = { { "a", "áàâãä" }, { "e", "éêèë" }, { "i", "íìîï" }, { "o", "óôõòö" }, { "u", "úüùû" }, { "c", "ç" }, { "n", "ñ" } };
    private static final long LONG_PRESS = 380, REPEAT = 55;

    private final Listener out;
    private final Theme t;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final List<Key> keys = new ArrayList<>();
    private final SparseArray<Key> down = new SparseArray<>();
    private final RectF field = new RectF();
    private Paint dots;
    private boolean full, canMove, symbols;
    private int shift; // 0 off, 1 next letter, 2 locked
    private long shiftAt;
    private String alts = "";
    private float unit = 1, fontSize = 30;
    private Runnable held;
    int dockHeight; // when it shares a screen; 0: as large as it is given

    KeyboardView(Context c, String theme, boolean full, boolean canMove, Listener out) {
        super(c);
        this.out = out; this.full = full; this.canMove = canMove;
        t = theme(c, theme);
        setHapticFeedbackEnabled(true);
    }

    static int background(String theme) { return theme.equals("android") ? 0xFFE8EAF2 : theme.equals("minimal") ? 0xFF0D0E10 : 0xFF17161C; }

    private static Theme theme(Context c, String name) {
        Theme t = new Theme();
        if (name.equals("android")) {
            t.bg = 0xFFE8EAF2; t.fg = 0xFF1B1C22; t.dim = 0xFF5A5E6C; t.key = 0xFFFFFFFF; t.keyFg = 0xFF1B1C22; t.fn = 0xFFCBD1E4; t.fnFg = 0xFF1B1C22;
            t.go = 0xFF35539C; t.goFg = 0xFFFFFFFF; t.on = 0xFFA9B6DC; t.radius = 9; t.face = Typeface.create("sans-serif", Typeface.NORMAL);
        } else if (name.equals("minimal")) {
            t.bg = 0xFF0D0E10; t.fg = 0xFFA9ADB5; t.dim = 0xFF8A8F98; t.key = 0; t.keyFg = 0xFFF4F4F2; t.fn = 0; t.fnFg = 0xFFA9ADB5;
            t.go = 0xFFF4F4F2; t.goFg = 0xFF0D0E10; t.on = 0xFF2A2D33; t.radius = 14; t.flat = true; t.face = Typeface.create("sans-serif-light", Typeface.NORMAL);
        } else { // Banana OS's dark palette and key frame
            t.bg = 0xFF17161C; t.fg = 0xFFF1EDE2; t.dim = 0xFFA39D8E; t.key = 0xFF17161C; t.keyFg = 0xFFF1EDE2; t.fn = 0xFF17161C; t.fnFg = 0xFFF1EDE2;
            t.go = 0xFFF0B429; t.goFg = 0xFF17161C; t.on = 0xFF17161C; t.radius = 14; t.retro = true;
            t.face = Typeface.createFromAsset(c.getAssets(), "PixelifySans-Medium.ttf");
        }
        return t;
    }

    void setAutoShift(boolean on) { if (shift != 2) { int n = on ? 1 : 0; if (n != shift) { shift = n; invalidate(); } } }

    // ---- layout ----

    @Override protected void onMeasure(int w, int h) {
        if (dockHeight > 0) setMeasuredDimension(MeasureSpec.getSize(w), dockHeight); else super.onMeasure(w, h);
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { build(); }

    private static Cell gap(float g) { return new Cell(null, g); }
    private static Cell fn(Kind k, String label, float g) { return new Cell(new Key(k, label), g); }
    private static void chars(List<Cell> row, String s) { for (char c : s.toCharArray()) row.add(new Cell(new Key(Kind.CHAR, String.valueOf(c)), 1)); }

    private void build() {
        float w = getWidth(), h = getHeight();
        keys.clear();
        if (w == 0 || h == 0) return;
        float pad = Math.max(3, Math.min(w, h) * .012f), g = Math.max(2, w * .0042f), gv = Math.max(2, h * .006f);
        float dp = getResources().getDisplayMetrics().density;
        float strip = 36 * dp;
        String[] l = symbols ? new String[] { full ? "~`|{}[]<>^" : "1234567890", "@#$%&-+()", "*\"':;!?" } : new String[] { "qwertyuiop", "asdfghjkl", "zxcvbnm" };
        String sym = symbols ? "abc" : t.retro ? "#+=" : "?123";
        List<List<Cell>> rows = new ArrayList<>();
        List<Cell> r;
        if (full) { r = new ArrayList<>(); chars(r, "1234567890"); rows.add(r); }
        r = new ArrayList<>(); chars(r, l[0]); rows.add(r);
        r = new ArrayList<>(); r.add(gap(.5f)); chars(r, l[1]); r.add(gap(.5f)); rows.add(r);
        r = new ArrayList<>(); r.add(symbols ? fn(Kind.CHAR, "/", 1.5f) : fn(Kind.SHIFT, "Shift", 1.5f)); chars(r, l[2]); r.add(fn(Kind.BACK, "Del", 1.5f)); rows.add(r);
        r = new ArrayList<>(); r.add(fn(Kind.SYM, sym, 1.5f)); chars(r, ","); r.add(fn(Kind.SPACE, "Space", 5)); chars(r, "."); r.add(fn(Kind.ENTER, "Done", 1.5f)); rows.add(r);
        float rowH = (h - 2 * pad - strip) / rows.size(), keyH = rowH - 2 * gv, keyW = (w - 2 * pad) / 10 - 2 * g;
        unit = Math.max(.55f, Math.min(keyW / 54.4f, keyH / 58f));
        fontSize = Math.max(15, Math.min(keyH * .46f, keyW * .56f));
        float y = pad + strip;
        for (List<Cell> row : rows) {
            float total = 0, x = pad;
            for (Cell c : row) total += c.grow;
            for (Cell c : row) {
                float cw = (w - 2 * pad) * c.grow / total;
                if (c.key != null) { c.key.hit.set(x, y, x + cw, y + rowH); c.key.r.set(x + g, y + gv, x + cw - g, y + rowH - gv); keys.add(c.key); }
                x += cw;
            }
            y += rowH;
        }
        // the strip above the keys: a held letter's accents, then the tools
        float tool = Math.min(strip - 2 * gv, 44 * dp), x = w - pad - g, cy = pad + strip / 2;
        Kind[] tools = canMove ? new Kind[] { Kind.HIDE, Kind.MOVE, Kind.SETTINGS } : new Kind[] { Kind.HIDE, Kind.SETTINGS };
        for (Kind k : tools) {
            Key b = new Key(k, "");
            b.r.set(x - tool, cy - tool / 2, x, cy + tool / 2); b.hit.set(x - tool - g, 0, x + g, pad + strip);
            keys.add(b); x -= tool + 3 * g;
        }
        field.set(pad + g, pad + gv, x, pad + strip - gv);
        if (!alts.isEmpty()) {
            float cw = Math.min(keyW * 1.25f, field.width() / alts.length());
            for (int i = 0; i < alts.length(); i++) {
                Key b = new Key(Kind.ALT, alts.substring(i, i + 1));
                b.r.set(field.left + i * cw, field.top, field.left + (i + 1) * cw - 2 * g, field.bottom); b.hit.set(b.r);
                keys.add(b);
            }
        }
        if (t.retro) {
            int s = Math.max(1, Math.round(unit)), n = 4 * s;
            Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
            for (int i = 0; i < s; i++) for (int j = 0; j < s; j++) { b.setPixel(i, j, 0x24FFFFFF); b.setPixel(2 * s + i, 2 * s + j, 0x12FFFFFF); }
            dots = new Paint(); dots.setShader(new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        }
        invalidate();
    }

    // ---- drawing ----

    @Override protected void onDraw(Canvas c) {
        c.drawColor(t.bg);
        if (t.retro && dots != null) c.drawRect(0, 0, getWidth(), getHeight(), dots);
        for (Key k : keys) drawKey(c, k);
    }

    /** Banana OS's box: a hard shadow, a light edge, a lighter band along the top and a darker one along the bottom. */
    private void frame(Canvas c, RectF r, int edge, int body, int band, int low, float u) {
        float rad = 14 * u, b = Math.max(2, (float) Math.floor(3 * u)), off = 3 * u;
        p.setColor(0x73000000); c.drawRoundRect(r.left + off, r.top + off, r.right + off, r.bottom + off, rad, rad, p);
        p.setColor(edge); c.drawRoundRect(r, rad, rad, p);
        float ir = Math.max(0, rad - b);
        path.reset(); path.addRoundRect(r.left + b, r.top + b, r.right - b, r.bottom - b, ir, ir, Path.Direction.CW);
        p.setColor(low); c.drawPath(path, p);
        c.save(); c.clipPath(path);
        p.setColor(body); c.drawRoundRect(r.left + b, r.top - rad, r.right - b, r.bottom - b - 4 * u, ir, ir, p);
        p.setColor(band); c.drawRect(r.left, r.top, r.right, r.top + b + 5 * u, p);
        c.restore();
    }

    private void drawKey(Canvas c, Key k) {
        boolean pressed = down.indexOfValue(k) >= 0, tool = k.kind == Kind.SETTINGS || k.kind == Kind.MOVE || k.kind == Kind.HIDE;
        boolean go = k.kind == Kind.ENTER, fn = k.kind == Kind.SHIFT || k.kind == Kind.BACK || k.kind == Kind.SYM, on = k.kind == Kind.SHIFT && shift > 0;
        int ink;
        if (t.retro) {
            // Banana OS marks the chosen key with the yellow plate
            if (go || pressed) { frame(c, k.r, 0xFFFFFFFF, 0xFFF0B429, 0xFFFFCF5C, 0xFFC98F12, tool || k.kind == Kind.ALT ? unit * .7f : unit); ink = t.goFg; }
            else { frame(c, k.r, on ? 0xFFFFFFFF : 0xFFE8E2D3, 0xFF17161C, 0xFF3A3540, 0xFF0B0A0D, tool || k.kind == Kind.ALT ? unit * .7f : unit); ink = on ? 0xFFFFD23F : t.keyFg; }
        } else {
            int fill = go ? t.go : pressed || on ? t.on : tool ? 0 : fn ? t.fn : t.key;
            float rad = t.radius * unit;
            if (!t.flat && !tool) { p.setColor(0x30000000); c.drawRoundRect(k.r.left, k.r.top + 2, k.r.right, k.r.bottom + 2, rad, rad, p); }
            if (fill != 0) { p.setColor(fill); c.drawRoundRect(k.r, rad, rad, p); if (go && pressed) { p.setColor(0x33000000); c.drawRoundRect(k.r, rad, rad, p); } }
            ink = go ? t.goFg : tool ? t.fg : on || pressed ? t.keyFg : fn ? t.fnFg : t.keyFg;
        }
        p.setColor(ink);
        if (tool) { icon(c, k); return; }
        if (!t.retro && (k.kind == Kind.SHIFT || k.kind == Kind.BACK || go)) { icon(c, k); return; }
        if (t.flat && k.kind == Kind.SPACE) { p.setColor(t.dim); c.drawRect(k.r.centerX() - k.r.width() * .23f, k.r.centerY() - 1, k.r.centerX() + k.r.width() * .23f, k.r.centerY() + 1, p); return; }
        boolean word = k.kind != Kind.CHAR && k.kind != Kind.ALT;
        String s = word ? k.text : shift > 0 && !symbols ? k.text.toUpperCase(java.util.Locale.ROOT) : k.text;
        if (k.kind == Kind.SPACE && !t.retro) s = "space";
        if (k.kind == Kind.SHIFT && shift == 2) s = "SHIFT";
        p.setTypeface(t.face); p.setTextAlign(Paint.Align.CENTER);
        float size = word ? fontSize * (t.retro ? .76f : .6f) : fontSize;
        // the strip is low, and a capital's accent needs room above it
        p.setTextSize(k.kind == Kind.ALT ? Math.min(size, k.r.height() * .58f) : size);
        float room = k.r.width() - 14 * unit, tw = p.measureText(s);
        if (word && tw > room) p.setTextSize(p.getTextSize() * room / tw);
        c.drawText(s, k.r.centerX(), k.r.centerY() - (p.ascent() + p.descent()) / 2 + (k.kind == Kind.ALT ? k.r.height() * .05f : 0), p);
    }

    private static final String[] SLIDERS = { "........##..", "###########.", "........##..", "............", "..##........", ".###########", "..##........", "............", ".......##...", "###########.", ".......##..." };
    private static final String[] SCREENS = { "###########.", "#.........#.", "#.........#.", "###########.", ".....#......", "...#####....", "....###.....", ".....#......", "###########.", "#.........#.", "#.........#.", "###########." };
    private static final String[] CHEVRON = { "............", "............", "............", "#.........#.", "##.......##.", ".##.....##..", "..##...##...", "...##.##....", "....###.....", ".....#......" };

    private void icon(Canvas c, Key k) {
        boolean tool = k.kind == Kind.SETTINGS || k.kind == Kind.MOVE || k.kind == Kind.HIDE;
        float cx = k.r.centerX(), cy = k.r.centerY();
        if (tool && t.retro) {
            String[] m = k.kind == Kind.SETTINGS ? SLIDERS : k.kind == Kind.MOVE ? SCREENS : CHEVRON;
            float s = Math.max(1, Math.round(k.r.height() * .5f / 12)), x0 = Math.round(cx - 5.5f * s), y0 = Math.round(cy - 6 * s);
            for (int y = 0; y < m.length; y++) for (int x = 0; x < 12; x++) if (m[y].charAt(x) == '#') c.drawRect(x0 + x * s, y0 + y * s, x0 + (x + 1) * s, y0 + (y + 1) * s, p);
            return;
        }
        float s = (tool ? k.r.height() * .55f : Math.min(fontSize, k.r.height() * .5f)) / 24;
        float[][] l;
        switch (k.kind) { // polylines on a 24 x 24 grid
            case SHIFT: l = new float[][] { { 12, 4, 4, 13, 8.5f, 13, 8.5f, 19, 15.5f, 19, 15.5f, 13, 20, 13, 12, 4 } }; break;
            case BACK: l = new float[][] { { 9, 5, 21, 5, 21, 19, 9, 19, 3, 12, 9, 5 }, { 12.5f, 9.5f, 17.5f, 14.5f }, { 17.5f, 9.5f, 12.5f, 14.5f } }; break;
            case ENTER: l = new float[][] { { 20, 5, 20, 13, 5, 13 }, { 9, 9, 5, 13, 9, 17 } }; break;
            case SETTINGS: l = new float[][] { { 4, 7, 13, 7 }, { 17, 7, 20, 7 }, { 4, 17, 7, 17 }, { 11, 17, 20, 17 }, { 15, 4.5f, 15, 9.5f }, { 9, 14.5f, 9, 19.5f } }; break;
            case MOVE: l = new float[][] { { 5, 3, 19, 3, 19, 10, 5, 10, 5, 3 }, { 5, 14, 19, 14, 19, 21, 5, 21, 5, 14 }, { 12, 6, 12, 17 }, { 10, 15, 12, 17, 14, 15 } }; break;
            default: l = new float[][] { { 6, 9, 12, 15, 18, 9 } };
        }
        path.reset();
        for (float[] a : l) for (int i = 0; i < a.length; i += 2) {
            float x = cx + (a[i] - 12) * s, y = cy + (a[i + 1] - 12) * s;
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth((t.flat ? 1.5f : 2) * s); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        if (k.kind == Kind.SHIFT && shift == 2) p.setStyle(Paint.Style.FILL_AND_STROKE);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    // ---- touch: letters go out when the finger lifts, so sliding to the right key corrects a miss ----

    private Key at(float x, float y) {
        for (int i = keys.size() - 1; i >= 0; i--) if (keys.get(i).hit.contains(x, y)) return keys.get(i);
        return null;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int i = e.getActionIndex(), id = e.getPointerId(i);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: case MotionEvent.ACTION_POINTER_DOWN: {
                // a second finger landing finishes the first one's key: fast typing overlaps
                for (int n = 0; n < down.size(); n++) { Key k = down.valueAt(n); if (k != null && k.kind != Kind.BACK) fire(k); }
                down.clear(); stopHold();
                Key k = at(e.getX(i), e.getY(i));
                if (k != null) { down.put(id, k); performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); hold(id, k); if (k.kind == Kind.BACK) out.onBackspace(); }
                invalidate(); return true;
            }
            case MotionEvent.ACTION_MOVE:
                for (int n = 0; n < e.getPointerCount(); n++) {
                    int pid = e.getPointerId(n); Key was = down.get(pid);
                    if (was == null || was.kind == Kind.BACK) continue;
                    Key now = at(e.getX(n), e.getY(n));
                    if (now != null && now != was && now.kind != Kind.BACK) { stopHold(); down.put(pid, now); invalidate(); }
                }
                return true;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_POINTER_UP: {
                Key k = down.get(id); down.remove(id); stopHold();
                if (k != null && k.kind != Kind.BACK) fire(k);
                invalidate(); return true;
            }
            case MotionEvent.ACTION_CANCEL: down.clear(); stopHold(); invalidate(); return true;
        }
        return super.onTouchEvent(e);
    }

    private void hold(int id, Key k) {
        if (k.kind == Kind.BACK) held = new Runnable() { public void run() { out.onBackspace(); postDelayed(this, REPEAT); } };
        else if (k.kind == Kind.CHAR) for (String[] a : ALTS) if (a[0].equals(k.text)) held = () -> {
            alts = shift > 0 ? a[1].toUpperCase(java.util.Locale.ROOT) : a[1];
            down.remove(id); held = null;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            build();
        };
        if (held != null) postDelayed(held, LONG_PRESS);
    }
    private void stopHold() { if (held != null) { removeCallbacks(held); held = null; } }

    private void fire(Key k) {
        if (!alts.isEmpty()) { alts = ""; post(this::build); }
        switch (k.kind) {
            case CHAR: out.onText(shift > 0 && !symbols ? k.text.toUpperCase(java.util.Locale.ROOT) : k.text); if (shift == 1) shift = 0; break;
            case ALT: out.onText(k.text); if (shift == 1) shift = 0; break;
            case SPACE: out.onText(" "); break;
            case SHIFT: { long now = android.os.SystemClock.uptimeMillis(); shift = shift == 1 && now - shiftAt < 350 ? 2 : shift == 0 ? 1 : 0; shiftAt = now; break; }
            case SYM: symbols = !symbols; post(this::build); break;
            case ENTER: out.onEnter(); break;
            case SETTINGS: out.onSettings(); break;
            case MOVE: out.onMove(); break;
            case HIDE: out.onHide(); break;
            default:
        }
    }

    @Override protected void onDetachedFromWindow() { stopHold(); down.clear(); super.onDetachedFromWindow(); }
}
