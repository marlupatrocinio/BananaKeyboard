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
class KeyboardView extends View {
    interface Listener {
        void onText(String s); void onBackspace(); void onEnter(); void onSettings(); void onMove(); void onHide();
        void onCursor(int by); void onEmoji(String s); List<String> clips(); void onClearClips();
    }
    /** What the text field takes. */
    enum Field { TEXT, NUMBER, PIN, PHONE, DATE }

    private enum Page { LETTERS, SYMBOLS, NUMBERS, EMOJI, CLIPS }
    private enum Kind { CHAR, SHIFT, BACK, SYM, SPACE, ENTER, LAYOUT, ALT, EMOJI, TAB, CLIP, CLEAR, SETTINGS, MOVE, HIDE, EMOJIS, CLIPS;
        boolean tool() { return ordinal() >= SETTINGS.ordinal(); } }
    private static final class Key {
        final Kind kind; final String text; final int index; final RectF r = new RectF(); final RectF hit = new RectF();
        Key(Kind kind, String text, int index) { this.kind = kind; this.text = text; this.index = index; }
    }
    private static final class Cell { final Key key; final float grow; Cell(Key k, float g) { key = k; grow = g; } }

    private static final long LONG_PRESS = 380, REPEAT = 55;

    private final Listener out;
    private final String themeName;
    private Theme t;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final List<Key> keys = new ArrayList<>();
    private final SparseArray<Key> down = new SparseArray<>();
    private final RectF field = new RectF();
    private Paint dots;
    private final boolean full, canMove;
    private Page page = Page.LETTERS;
    private Field kind = Field.TEXT;
    private boolean password;
    private String enter = "Done";
    private int shift; // 0 off, 1 next letter, 2 locked
    private long shiftAt;
    private String alts = "";
    private int tab = 1, turn; // the emoji group, and its page
    private int turns = 1;
    private float unit = 1, fontSize = 30;
    private Runnable held;
    private float touchX; private int slid; private boolean sliding; // the space bar moving the cursor
    private Key chosen; private boolean choosing, chosenDown; private float cx, cy; // the key the handheld's buttons are on
    int dockHeight; // when it shares a screen; 0: as large as it is given

    KeyboardView(Context c, String theme, boolean full, boolean canMove, Listener out) {
        super(c);
        this.out = out; this.full = full; this.canMove = canMove; themeName = theme;
        t = Theme.of(c, theme, Prefs.accent(c, theme));
        setHapticFeedbackEnabled(true);
    }

    /** Another accent, while it is being chosen. */
    void setAccent(int accent) { t = Theme.of(getContext(), themeName, accent); invalidate(); }
    void setAutoShift(boolean on) { if (shift != 2) { int n = on ? 1 : 0; if (n != shift) { shift = n; invalidate(); } } }
    /** The text field typed in now, and what its Enter key does. */
    void setField(Field f, boolean secret, String action, boolean fresh) {
        if (fresh || f != kind) page = f == Field.TEXT ? Page.LETTERS : Page.NUMBERS;
        if (secret && page == Page.EMOJI) page = Page.LETTERS;
        if (fresh) alts = "";
        kind = f; password = secret; enter = action;
        build();
    }
    void clipsChanged() { if (page == Page.CLIPS) build(); }

    // ---- layout ----

    @Override protected void onMeasure(int w, int h) {
        if (dockHeight > 0) setMeasuredDimension(MeasureSpec.getSize(w), dockHeight); else super.onMeasure(w, h);
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { build(); }

    private static Cell gap(float g) { return new Cell(null, g); }
    private static Cell fn(Kind k, String label, float g) { return new Cell(new Key(k, label, 0), g); }
    private static void chars(List<Cell> row, String s) { for (char c : s.toCharArray()) row.add(fn(Kind.CHAR, String.valueOf(c), 1)); }
    private static List<Cell> row(Object... cells) {
        List<Cell> r = new ArrayList<>();
        for (Object o : cells) if (o instanceof Cell) r.add((Cell) o); else chars(r, (String) o);
        return r;
    }

    private List<List<Cell>> rows() {
        List<List<Cell>> rows = new ArrayList<>();
        Cell del = fn(Kind.BACK, "Del", 1.5f), go = fn(Kind.ENTER, enter, 1.5f);
        String abc = kind == Field.TEXT ? "abc" : "123";
        int n = full ? 4 : 3;
        switch (page) {
            case NUMBERS: {
                Cell d = fn(Kind.BACK, "Del", 1), e = fn(Kind.ENTER, enter, 1);
                rows.add(row("123", d));
                rows.add(row("456", kind == Field.PIN ? gap(1) : kind == Field.PHONE ? "+" : kind == Field.DATE ? "/" : "-"));
                rows.add(row("789", kind == Field.PIN ? gap(1) : kind == Field.PHONE || kind == Field.DATE ? "-" : "."));
                rows.add(kind == Field.PHONE ? row("*0#", e) : kind == Field.DATE ? row(":0.", e) : kind == Field.PIN ? row(gap(1), "0", gap(1), e) : row(fn(Kind.SYM, "abc", 1), "0,", e));
                return rows;
            }
            case EMOJI: {
                List<String> all = Emoji.group(getContext(), tab);
                turns = Math.max(1, (all.size() + 10 * n - 1) / (10 * n)); turn = Math.min(turn, turns - 1);
                for (int y = 0; y < n; y++) {
                    List<Cell> r = new ArrayList<>();
                    for (int x = 0; x < 10; x++) { int i = turn * 10 * n + y * 10 + x; r.add(i < all.size() ? fn(Kind.EMOJI, all.get(i), 1) : gap(1)); }
                    rows.add(r);
                }
                List<Cell> r = row(fn(Kind.SYM, abc, 1.3f));
                for (int i = 0; i < Emoji.TABS.length; i++) r.add(new Cell(new Key(Kind.TAB, Emoji.TABS[i], i), 1));
                r.add(fn(Kind.BACK, "Del", 1.3f)); rows.add(r);
                return rows;
            }
            case CLIPS: {
                List<String> clips = out.clips();
                for (int y = 0; y < n; y++) {
                    List<Cell> r = new ArrayList<>();
                    for (int x = 0; x < 2; x++) { int i = y * 2 + x; r.add(i < clips.size() ? new Cell(new Key(Kind.CLIP, clips.get(i), i), 1) : gap(1)); }
                    rows.add(r);
                }
                rows.add(row(fn(Kind.SYM, abc, 1.5f), gap(1), fn(Kind.SPACE, "Space", 3), clips.isEmpty() ? gap(2) : fn(Kind.CLEAR, "Clear", 2), gap(1), del));
                return rows;
            }
            default:
        }
        boolean symbols = page == Page.SYMBOLS;
        Layout lay = Prefs.layout(getContext());
        String[] l = symbols ? new String[] { full ? "~`|{}[]<>^" : "1234567890", "@#$%&-+()", "*\"':;!?" } : lay.rows;
        if (full) rows.add(row("1234567890"));
        rows.add(row(l[0]));
        float side = Math.max(0, (l[0].length() - l[1].length()) / 2f);
        rows.add(side > 0 ? row(gap(side), l[1], gap(side)) : row(l[1]));
        rows.add(row(symbols ? fn(Kind.CHAR, "/", 1.5f) : fn(Kind.SHIFT, "Shift", 1.5f), l[2], del));
        Cell sym = fn(Kind.SYM, symbols ? "abc" : kind != Field.TEXT ? "123" : t.retro ? "#+=" : "?123", 1.5f);
        boolean several = Prefs.layouts(getContext()).size() > 1;
        rows.add(several ? row(sym, fn(Kind.LAYOUT, lay.id.toUpperCase(java.util.Locale.ROOT), 1), ",", fn(Kind.SPACE, lay.name, 4), ".", go) : row(sym, ",", fn(Kind.SPACE, "Space", 5), ".", go));
        return rows;
    }

    private void build() {
        float w = getWidth(), h = getHeight();
        keys.clear();
        if (w == 0 || h == 0) return;
        float pad = Math.max(3, Math.min(w, h) * .012f), g = Math.max(2, w * .0042f), gv = Math.max(2, h * .006f);
        float dp = getResources().getDisplayMetrics().density;
        float strip = 36 * dp;
        List<List<Cell>> rows = rows();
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
        // the strip above the keys: the emoji and clipboard pages (or a held letter's accents), then the tools
        float tool = Math.min(strip - 2 * gv, 44 * dp), x = w - pad - g, cy = pad + strip / 2;
        Kind[] tools = canMove ? new Kind[] { Kind.HIDE, Kind.MOVE, Kind.SETTINGS } : new Kind[] { Kind.HIDE, Kind.SETTINGS };
        for (Kind k : tools) {
            Key b = new Key(k, "", 0);
            b.r.set(x - tool, cy - tool / 2, x, cy + tool / 2); b.hit.set(x - tool - g, 0, x + g, pad + strip);
            keys.add(b); x -= tool + 3 * g;
        }
        field.set(pad + g, pad + gv, x, pad + strip - gv);
        if (!alts.isEmpty()) {
            float cw = Math.min(keyW * 1.25f, field.width() / alts.length());
            for (int i = 0; i < alts.length(); i++) {
                Key b = new Key(Kind.ALT, alts.substring(i, i + 1), i);
                b.r.set(field.left + i * cw, field.top, field.left + (i + 1) * cw - 2 * g, field.bottom); b.hit.set(b.r);
                keys.add(b);
            }
        } else {
            float left = pad + g;
            for (Kind k : password || kind != Field.TEXT ? new Kind[] { Kind.CLIPS } : new Kind[] { Kind.EMOJIS, Kind.CLIPS }) {
                Key b = new Key(k, "", 0);
                b.r.set(left, cy - tool / 2, left + tool, cy + tool / 2); b.hit.set(left - g, 0, left + tool + g, pad + strip);
                keys.add(b); left += tool + 3 * g;
            }
            field.left = left + 2 * g;
        }
        if (t.retro) {
            int s = Math.max(1, Math.round(unit)), n = 4 * s;
            Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
            for (int i = 0; i < s; i++) for (int j = 0; j < s; j++) { b.setPixel(i, j, 0x24FFFFFF); b.setPixel(2 * s + i, 2 * s + j, 0x12FFFFFF); }
            dots = new Paint(); dots.setShader(new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        }
        if (choosing) choose(nearest(this.cx, this.cy));
        invalidate();
    }

    // ---- drawing ----

    @Override protected void onDraw(Canvas c) {
        c.drawColor(t.bg);
        if (t.retro && dots != null) c.drawRect(0, 0, getWidth(), getHeight(), dots);
        for (Key k : keys) drawKey(c, k);
        String note = page == Page.EMOJI && turns > 1 && alts.isEmpty() ? (turn + 1) + " / " + turns : page == Page.CLIPS ? (out.clips().isEmpty() ? "Nothing copied yet" : "Tap to paste") : null;
        if (note != null) {
            p.setTypeface(t.face); p.setTextAlign(Paint.Align.LEFT); p.setColor(t.dim); p.setTextSize(field.height() * .5f);
            c.drawText(note, field.left, field.centerY() - (p.ascent() + p.descent()) / 2, p);
        }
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
        boolean tool = k.kind.tool(), at = k == chosen, pressed = down.indexOfValue(k) >= 0 || at && (t.retro || chosenDown);
        boolean fn = k.kind == Kind.SHIFT || k.kind == Kind.BACK || k.kind == Kind.SYM || k.kind == Kind.LAYOUT || k.kind == Kind.CLEAR;
        boolean on = k.kind == Kind.SHIFT && shift > 0 || k.kind == Kind.TAB && k.index == tab || k.kind == Kind.EMOJIS && page == Page.EMOJI || k.kind == Kind.CLIPS && page == Page.CLIPS;
        // (Retro marks the chosen key with the accent's plate, so while the buttons choose, Done gives it up)
        boolean go = k.kind == Kind.ENTER && !(t.retro && chosen != null && !pressed), bare = k.kind == Kind.EMOJI && !pressed;
        float u = tool || k.kind == Kind.ALT ? unit * .7f : unit;
        int ink;
        if (t.retro) {
            if (go || pressed) { frame(c, k.r, 0xFFFFFFFF, t.go, t.band, t.low, u); ink = t.goFg; }
            else { if (!bare) frame(c, k.r, on ? (k.kind == Kind.TAB ? t.onFg : 0xFFFFFFFF) : 0xFFE8E2D3, 0xFF17161C, 0xFF3A3540, 0xFF0B0A0D, u); ink = on ? t.onFg : t.keyFg; }
        } else {
            int fill = go ? t.go : pressed || on ? t.on : tool || bare ? 0 : fn ? t.fn : t.key;
            float rad = t.radius * unit;
            if (!t.flat && !tool && !bare) { p.setColor(0x30000000); c.drawRoundRect(k.r.left, k.r.top + 2, k.r.right, k.r.bottom + 2, rad, rad, p); }
            if (fill != 0) { p.setColor(fill); c.drawRoundRect(k.r, rad, rad, p); if (go && pressed) { p.setColor(0x33000000); c.drawRoundRect(k.r, rad, rad, p); } }
            if (at) {
                float b = 3 * unit;
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(b); p.setColor(go ? t.fg : t.go);
                c.drawRoundRect(k.r.left + b / 2, k.r.top + b / 2, k.r.right - b / 2, k.r.bottom - b / 2, rad, rad, p); p.setStyle(Paint.Style.FILL);
            }
            ink = go ? t.goFg : on || pressed ? t.onFg : tool ? t.fg : fn ? t.fnFg : t.keyFg;
        }
        p.setColor(ink);
        if (tool || !t.retro && (k.kind == Kind.SHIFT || k.kind == Kind.BACK || k.kind == Kind.ENTER && ENTERS.contains(k.text))) { icon(c, k); return; }
        if (k.kind == Kind.EMOJI || k.kind == Kind.TAB) {
            p.setTypeface(Typeface.DEFAULT); p.setTextAlign(Paint.Align.CENTER); p.setColor(0xFF000000 | ink);
            p.setTextSize(Math.min(k.r.height() * (k.kind == Kind.TAB ? .5f : .68f), k.r.width() * (k.kind == Kind.TAB ? .5f : .66f)));
            c.drawText(k.text, k.r.centerX(), k.r.centerY() - (p.ascent() + p.descent()) / 2, p); return;
        }
        if (k.kind == Kind.SPACE && sliding) { p.setTypeface(t.face); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(fontSize); c.drawText("<   >", k.r.centerX(), k.r.centerY() - (p.ascent() + p.descent()) / 2, p); return; }
        if (t.flat && k.kind == Kind.SPACE && k.text.equals("Space")) { p.setColor(t.dim); c.drawRect(k.r.centerX() - k.r.width() * .23f, k.r.centerY() - 1, k.r.centerX() + k.r.width() * .23f, k.r.centerY() + 1, p); return; }
        p.setTypeface(t.face);
        if (k.kind == Kind.CLIP) {
            p.setTextAlign(Paint.Align.LEFT); p.setTextSize(Math.min(fontSize * .66f, k.r.height() * .42f));
            float in = 12 * unit;
            android.text.TextPaint tp = new android.text.TextPaint(p);
            CharSequence s = android.text.TextUtils.ellipsize(k.text.trim().replaceAll("\\s+", " "), tp, k.r.width() - 2 * in, android.text.TextUtils.TruncateAt.END);
            c.drawText(s.toString(), k.r.left + in, k.r.centerY() - (p.ascent() + p.descent()) / 2, p); return;
        }
        boolean word = k.kind != Kind.CHAR && k.kind != Kind.ALT;
        String s = k.kind == Kind.CHAR && shift > 0 && page == Page.LETTERS ? Layout.upper(k.text) : k.text;
        if (k.kind == Kind.SPACE && !t.retro && s.equals("Space")) s = "space";
        if (k.kind == Kind.SHIFT && shift == 2) s = "SHIFT";
        p.setTextAlign(Paint.Align.CENTER);
        float size = word ? fontSize * (t.retro ? .76f : .6f) : page == Page.NUMBERS ? Math.min(fontSize * 1.25f, k.r.height() * .5f) : fontSize;
        // the strip is low, and a capital's accent needs room above it
        p.setTextSize(k.kind == Kind.ALT ? Math.min(size, k.r.height() * .58f) : size);
        float room = k.r.width() - 14 * unit, tw = p.measureText(s);
        if (word && tw > room) p.setTextSize(p.getTextSize() * room / tw);
        c.drawText(s, k.r.centerX(), k.r.centerY() - (p.ascent() + p.descent()) / 2 + (k.kind == Kind.ALT ? k.r.height() * .05f : 0), p);
    }
    private static final List<String> ENTERS = java.util.Arrays.asList("Enter", "Done", "Go", "Next", "Search", "Send");

    private static final String[] SMILE = { "...#####....", ".##.....##..", ".#.......#..", "#..#...#..#.", "#..#...#..#.", "#.........#.", "#.#.....#.#.", "#..#####..#.", ".#.......#..", ".##.....##..", "...#####...." };
    private static final String[] BOARD = { "....###.....", ".####.####..", ".#..###..#..", ".#.......#..", ".#.#####.#..", ".#.......#..", ".#.#####.#..", ".#.......#..", ".#.###...#..", ".#.......#..", ".#########.." };
    private static final String[] SLIDERS = { "........##..", "###########.", "........##..", "............", "..##........", ".###########", "..##........", "............", ".......##...", "###########.", ".......##..." };
    private static final String[] SCREENS = { "###########.", "#.........#.", "#.........#.", "###########.", ".....#......", "...#####....", "....###.....", ".....#......", "###########.", "#.........#.", "#.........#.", "###########." };
    private static final String[] CHEVRON = { "............", "............", "............", "#.........#.", "##.......##.", ".##.....##..", "..##...##...", "...##.##....", "....###.....", ".....#......" };

    private void icon(Canvas c, Key k) {
        boolean tool = k.kind.tool();
        float cx = k.r.centerX(), cy = k.r.centerY(); // (the icon's middle)
        if (tool && t.retro) {
            String[] m = k.kind == Kind.SETTINGS ? SLIDERS : k.kind == Kind.MOVE ? SCREENS : k.kind == Kind.EMOJIS ? SMILE : k.kind == Kind.CLIPS ? BOARD : CHEVRON;
            float s = Math.max(1, Math.round(k.r.height() * .5f / 12)), x0 = Math.round(cx - 5.5f * s), y0 = Math.round(cy - 6 * s);
            for (int y = 0; y < m.length; y++) for (int x = 0; x < 12; x++) if (m[y].charAt(x) == '#') c.drawRect(x0 + x * s, y0 + y * s, x0 + (x + 1) * s, y0 + (y + 1) * s, p);
            return;
        }
        float s = (tool ? k.r.height() * .55f : Math.min(fontSize, k.r.height() * .5f)) / 24;
        float[][] l;
        switch (k.kind) { // polylines on a 24 x 24 grid
            case SHIFT: l = new float[][] { { 12, 4, 4, 13, 8.5f, 13, 8.5f, 19, 15.5f, 19, 15.5f, 13, 20, 13, 12, 4 } }; break;
            case BACK: l = new float[][] { { 9, 5, 21, 5, 21, 19, 9, 19, 3, 12, 9, 5 }, { 12.5f, 9.5f, 17.5f, 14.5f }, { 17.5f, 9.5f, 12.5f, 14.5f } }; break;
            case ENTER:
                switch (k.text) {
                    case "Done": l = new float[][] { { 5, 12.5f, 10, 17.5f, 19.5f, 7 } }; break;
                    case "Go": case "Next": l = new float[][] { { 4, 12, 20, 12 }, { 14, 6, 20, 12, 14, 18 } }; break;
                    case "Search": l = new float[][] { { 15, 15, 20.5f, 20.5f } }; break;
                    case "Send": l = new float[][] { { 4, 5, 21, 12, 4, 19, 7, 12, 4, 5 }, { 7, 12, 14, 12 } }; break;
                    default: l = new float[][] { { 20, 5, 20, 13, 5, 13 }, { 9, 9, 5, 13, 9, 17 } };
                }
                break;
            case EMOJIS: l = new float[][] { { 9, 9, 9, 10.5f }, { 15, 9, 15, 10.5f }, { 8, 14.5f, 10, 16.3f, 12, 16.8f, 14, 16.3f, 16, 14.5f } }; break;
            case CLIPS: l = new float[][] { { 9, 5, 5.5f, 5, 5.5f, 21, 18.5f, 21, 18.5f, 5, 15, 5 }, { 9, 3.5f, 15, 3.5f, 15, 7, 9, 7, 9, 3.5f }, { 9, 12, 15, 12 }, { 9, 16, 13, 16 } }; break;
            case SETTINGS: l = new float[][] { { 4, 7, 13, 7 }, { 17, 7, 20, 7 }, { 4, 17, 7, 17 }, { 11, 17, 20, 17 }, { 15, 4.5f, 15, 9.5f }, { 9, 14.5f, 9, 19.5f } }; break;
            case MOVE: l = new float[][] { { 5, 3, 19, 3, 19, 10, 5, 10, 5, 3 }, { 5, 14, 19, 14, 19, 21, 5, 21, 5, 14 }, { 12, 6, 12, 17 }, { 10, 15, 12, 17, 14, 15 } }; break;
            default: l = new float[][] { { 6, 9, 12, 15, 18, 9 } };
        }
        path.reset();
        for (float[] a : l) for (int i = 0; i < a.length; i += 2) {
            float x = cx + (a[i] - 12) * s, y = cy + (a[i + 1] - 12) * s;
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        if (k.kind == Kind.EMOJIS) path.addCircle(cx, cy, 9.5f * s, Path.Direction.CW);
        if (k.kind == Kind.ENTER && k.text.equals("Search")) path.addCircle(cx - 1.5f * s, cy - 1.5f * s, 6 * s, Path.Direction.CW);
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
                choosing = false; chosen = null; // (a finger: the buttons' mark goes)
                // a second finger landing finishes the first one's key: fast typing overlaps
                for (int n = 0; n < down.size(); n++) { Key k = down.valueAt(n); if (k != null && k.kind != Kind.BACK && !sliding) fire(k); }
                down.clear(); stopHold(); sliding = false; slid = 0; touchX = e.getX(i);
                Key k = at(e.getX(i), e.getY(i));
                if (k != null) { down.put(id, k); performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); hold(id, k); if (k.kind == Kind.BACK) out.onBackspace(); }
                invalidate(); return true;
            }
            case MotionEvent.ACTION_MOVE:
                for (int n = 0; n < e.getPointerCount(); n++) {
                    int pid = e.getPointerId(n); Key was = down.get(pid);
                    if (was == null || was.kind == Kind.BACK) continue;
                    float dx = e.getX(n) - touchX, dp = getResources().getDisplayMetrics().density;
                    if (was.kind == Kind.SPACE && (sliding || Math.abs(dx) > 14 * dp)) {
                        if (!sliding) { sliding = true; touchX = e.getX(n); invalidate(); continue; }
                        int to = Math.round(dx / (9 * dp));
                        if (to != slid) { out.onCursor(to - slid); slid = to; }
                        continue;
                    }
                    if (was.kind == Kind.EMOJI && Math.abs(dx) > 48 * dp) { down.clear(); stopHold(); turnEmoji(dx < 0 ? 1 : -1); return true; }
                    Key now = at(e.getX(n), e.getY(n));
                    if (now != null && now != was && now.kind != Kind.BACK) { stopHold(); down.put(pid, now); invalidate(); }
                }
                return true;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_POINTER_UP: {
                Key k = down.get(id); down.remove(id); stopHold();
                if (k != null && k.kind != Kind.BACK && !sliding) fire(k);
                sliding = false;
                invalidate(); return true;
            }
            case MotionEvent.ACTION_CANCEL: down.clear(); stopHold(); sliding = false; invalidate(); return true;
        }
        return super.onTouchEvent(e);
    }

    private void hold(int id, Key k) {
        if (k.kind == Kind.BACK) held = new Runnable() { public void run() { out.onBackspace(); postDelayed(this, REPEAT); } };
        else if (hasAlts(k)) held = () -> {
            down.remove(id); held = null;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            openAlts(k);
        };
        if (held != null) postDelayed(held, LONG_PRESS);
    }
    private void stopHold() { if (held != null) { removeCallbacks(held); held = null; } }

    private boolean hasAlts(Key k) { return k.kind == Kind.CHAR && page == Page.LETTERS && !Prefs.layout(getContext()).alts(k.text).isEmpty(); }
    private void openAlts(Key k) {
        String a = Prefs.layout(getContext()).alts(k.text);
        if (shift > 0) { StringBuilder b = new StringBuilder(); for (char ch : a.toCharArray()) b.append(Layout.upper(String.valueOf(ch))); a = b.toString(); }
        alts = a; build();
    }
    private void show(Page to) { page = to; turn = 0; post(this::build); }
    private void turnEmoji(int by) { turn = (turn + by + turns) % turns; build(); }

    private void fire(Key k) {
        if (!alts.isEmpty()) { alts = ""; post(this::build); }
        Page home = kind == Field.TEXT ? Page.LETTERS : Page.NUMBERS;
        switch (k.kind) {
            case CHAR: out.onText(shift > 0 && page == Page.LETTERS ? Layout.upper(k.text) : k.text); if (shift == 1) shift = 0; break;
            case ALT: out.onText(k.text); if (shift == 1) shift = 0; break;
            case SPACE: out.onText(" "); break;
            case SHIFT: { long now = android.os.SystemClock.uptimeMillis(); shift = shift == 1 && now - shiftAt < 350 ? 2 : shift == 0 ? 1 : 0; shiftAt = now; break; }
            case SYM: show(page == Page.NUMBERS ? Page.LETTERS : page == Page.LETTERS && home == Page.LETTERS ? Page.SYMBOLS : home); break;
            case LAYOUT: nextLayout(); break;
            case ENTER: out.onEnter(); break;
            case EMOJI: out.onEmoji(k.text); break;
            case TAB: if (k.index == tab) turnEmoji(1); else { tab = k.index; show(Page.EMOJI); } break;
            case CLIP: out.onText(k.text); break;
            case CLEAR: out.onClearClips(); break;
            case EMOJIS: show(page == Page.EMOJI ? home : Page.EMOJI); break;
            case CLIPS: show(page == Page.CLIPS ? home : Page.CLIPS); break;
            case SETTINGS: out.onSettings(); break;
            case MOVE: out.onMove(); break;
            case HIDE: out.onHide(); break;
            default:
        }
        invalidate();
    }

    // ---- the handheld's buttons: a mark on one key, moved by the D-pad ----

    void nextLayout() {
        List<Layout> on = Prefs.layouts(getContext());
        Prefs.set(getContext(), Prefs.LAYOUT, on.get((on.indexOf(Prefs.layout(getContext())) + 1) % on.size()).id);
        post(this::build);
    }
    void pressShift() { fire(new Key(Kind.SHIFT, "", 0)); }
    void pressSymbols() { fire(new Key(Kind.SYM, "", 0)); }
    void pressEmojis() { if (!password && kind == Field.TEXT) fire(new Key(Kind.EMOJIS, "", 0)); }

    private void choose(Key k) { chosen = k; if (k != null) { cx = k.r.centerX(); cy = k.r.centerY(); } invalidate(); }
    private Key nearest(float x, float y) {
        Key best = null; float d = Float.MAX_VALUE;
        for (Key k : keys) { float dx = Math.max(0, Math.abs(k.r.centerX() - x) - k.r.width() / 2), dy = Math.max(0, Math.abs(k.r.centerY() - y) - k.r.height() / 2), s = dx * dx + dy * dy + Math.abs(k.r.centerX() - x) * .01f; if (s < d) { d = s; best = k; } }
        return best;
    }
    /** The mark one key over; the first press only shows it. */
    void go(int dx, int dy) {
        if (chosen == null) { choosing = true; choose(nearest(getWidth() / 2f, getHeight() * .6f)); return; }
        Key best = null, wrap = null; float d = Float.MAX_VALUE, far = -1;
        for (Key k : keys) {
            if (k == chosen) continue;
            boolean sameRow = k.r.centerY() > chosen.r.top && k.r.centerY() < chosen.r.bottom;
            float along = dx != 0 ? (k.r.centerX() - chosen.r.centerX()) * dx : (k.r.centerY() - chosen.r.centerY()) * dy;
            if (dx != 0 && !sameRow) continue;
            if (dy != 0 && sameRow) continue;
            // (up and down from where the mark last was, so a wide Space doesn't pull it to the middle)
            float off = dx != 0 ? 0 : Math.max(0, Math.abs(k.r.centerX() - cx) - k.r.width() / 2);
            if (along > 1) { float s = along + off * 3; if (s < d) { d = s; best = k; } }
            else { float s = -along - off * 3; if (s > far) { far = s; wrap = k; } }
        }
        if (dx != 0 && page == Page.EMOJI && best == null && chosen.kind == Kind.EMOJI && turns > 1) { cx = dx > 0 ? 0 : getWidth(); turnEmoji(dx); return; }
        if (best == null) best = wrap;
        if (best == null) return;
        float keep = cx; choose(best); if (dy != 0 && keep > best.r.left && keep < best.r.right) cx = keep;
    }
    void chosenDown(int repeat) {
        if (chosen == null) { if (repeat == 0) go(0, 0); return; }
        if (chosen.kind == Kind.BACK) { out.onBackspace(); return; }
        if (repeat == 0) { chosenDown = true; invalidate(); }
        else if (chosenDown && alts.isEmpty() && hasAlts(chosen)) { chosenDown = false; choosing = true; cx = 0; cy = 0; openAlts(chosen); }
    }
    void chosenUp() { if (!chosenDown) return; chosenDown = false; if (chosen != null) fire(chosen); invalidate(); }

    @Override protected void onDetachedFromWindow() { stopHold(); down.clear(); super.onDetachedFromWindow(); }
}
