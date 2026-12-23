package dev.bananakeyboard;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.inputmethodservice.InputMethodService;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

/**
 * Android puts an input method's own window on the screen of the text field. To keep the keys on the bottom screen, that
 * window stays empty and the keys go in an overlay on the other display; they type through this service's connection.
 */
public final class KeyboardService extends InputMethodService implements KeyboardView.Listener, SharedPreferences.OnSharedPreferenceChangeListener {
    private static final String TAG = "BananaKeyboard"; // (never logs what is typed)
    private KeyboardView keys;
    private View overlay;
    private WindowManager overlayWm;
    private boolean shown, emptyView;

    @Override public void onCreate() { super.onCreate(); Prefs.of(this).registerOnSharedPreferenceChangeListener(this); }
    @Override public void onDestroy() { Prefs.of(this).unregisterOnSharedPreferenceChangeListener(this); removeOverlay(); super.onDestroy(); }

    @Override public boolean onEvaluateFullscreenMode() { return false; }
    // the handheld's buttons count as a hardware keyboard, which would keep this one hidden
    @Override public boolean onEvaluateInputViewShown() { super.onEvaluateInputViewShown(); return true; }

    private Display bottom() {
        for (Display d : getSystemService(DisplayManager.class).getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) if (d.getDisplayId() != Display.DEFAULT_DISPLAY) return d;
        return null;
    }
    /** The keys go to the other screen; not when the text field is on the bottom one itself, which they would cover. */
    private boolean useOverlay() {
        Display b = bottom();
        if (b == null || !Prefs.place(this).equals(Prefs.BOTTOM) || !Settings.canDrawOverlays(this)) return false;
        Display here = getWindow().getWindow().getDecorView().getDisplay();
        return (here != null ? here : getDisplay()).getDisplayId() != b.getDisplayId();
    }
    /** The input view for the screen the text field is on now, made again when that changed. */
    private void place() {
        boolean o = useOverlay();
        if (o != emptyView) setInputView(onCreateInputView());
        if (o) showOverlay(); else removeOverlay();
        // Android draws its hide and switch buttons on the text field's screen: see-through there, or in the keys' colour
        int bg = o ? 0 : KeyboardView.background(Prefs.theme(this));
        android.view.Window w = getWindow().getWindow();
        w.setNavigationBarContrastEnforced(false);
        w.setNavigationBarColor(bg);
        int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        w.getInsetsController().setSystemBarsAppearance(!o && android.graphics.Color.luminance(bg) > .5f ? light : 0, light);
    }

    private int partHeight(Rect screen) { return Math.round(Prefs.ratio(this) * Math.min(screen.height(), screen.width() * 1.6f)); }

    @Override public View onCreateInputView() {
        emptyView = useOverlay();
        if (emptyView) {
            View empty = new View(this);
            empty.setMinimumHeight(1);
            return empty;
        }
        int h = partHeight(getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds());
        keys = new KeyboardView(this, Prefs.theme(this), false, bottom() != null, this);
        keys.dockHeight = h;
        return keys;
    }

    @Override public void onComputeInsets(Insets out) {
        super.onComputeInsets(out);
        if (overlay == null) return;
        // nothing of ours is on the text field's screen: the app keeps all of it, and its touches
        int h = getWindow().getWindow().getDecorView().getHeight();
        out.contentTopInsets = out.visibleTopInsets = h;
        out.touchableInsets = Insets.TOUCHABLE_INSETS_REGION;
        out.touchableRegion.setEmpty();
    }

    private void showOverlay() {
        Display d = bottom();
        if (overlay != null || d == null) return;
        Context c = createDisplayContext(d).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        WindowManager wm = c.getSystemService(WindowManager.class);
        Rect b = wm.getMaximumWindowMetrics().getBounds();
        boolean full = Prefs.full(this);
        int h = full ? b.height() : partHeight(b);
        // not focusable: the text field on the other screen must keep the focus, or typing stops
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(b.width(), h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE);
        lp.gravity = Gravity.BOTTOM | Gravity.LEFT;
        lp.setFitInsetsTypes(0);
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        lp.setTitle("BananaKeyboard");
        KeyboardView v = new KeyboardView(c, Prefs.theme(this), full, true, this);
        try { wm.addView(v, lp); } catch (RuntimeException e) { Log.e(TAG, "no window on display " + d.getDisplayId(), e); return; }
        keys = v; overlay = v; overlayWm = wm;
        Log.i(TAG, "keys on display " + d.getDisplayId() + " " + b.width() + "x" + h);
        refresh();
    }
    private void removeOverlay() {
        if (overlay == null) return;
        try { overlayWm.removeViewImmediate(overlay); } catch (RuntimeException e) { Log.w(TAG, "overlay already gone", e); }
        if (keys == overlay) keys = null;
        overlay = null; overlayWm = null;
    }

    @Override public void onWindowShown() {
        super.onWindowShown(); shown = true;
        place();
        refresh();
    }
    @Override public void onWindowHidden() { super.onWindowHidden(); shown = false; removeOverlay(); }
    @Override public void onStartInputView(EditorInfo info, boolean restarting) { super.onStartInputView(info, restarting); if (shown) place(); refresh(); }
    @Override public void onUpdateSelection(int a, int b, int c, int d, int e, int f) { super.onUpdateSelection(a, b, c, d, e, f); refresh(); }

    /** Whether the next letter is a capital. */
    private void refresh() {
        InputConnection ic = getCurrentInputConnection();
        EditorInfo ei = getCurrentInputEditorInfo();
        if (keys == null || ic == null || ei == null) return;
        keys.setAutoShift(ei.inputType != 0 && ic.getCursorCapsMode(ei.inputType) != 0);
    }
    @Override public void onText(String s) { InputConnection ic = getCurrentInputConnection(); if (ic != null) ic.commitText(s, 1); }
    @Override public void onBackspace() { sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_DEL); }
    @Override public void onEnter() { if (!sendDefaultEditorAction(true)) sendKeyChar('\n'); }
    @Override public void onHide() { requestHideSelf(0); }
    @Override public void onMove() { Prefs.set(this, Prefs.PLACE, Prefs.place(this).equals(Prefs.BOTTOM) ? Prefs.FOLLOW : Prefs.BOTTOM); }
    @Override public void onSettings() {
        requestHideSelf(0);
        Display d = bottom();
        ActivityOptions o = ActivityOptions.makeBasic();
        if (d != null && Prefs.place(this).equals(Prefs.BOTTOM)) o.setLaunchDisplayId(d.getDisplayId());
        startActivity(new Intent(this, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), o.toBundle());
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        removeOverlay();
        setInputView(onCreateInputView());
        if (shown) { place(); refresh(); }
    }
}
