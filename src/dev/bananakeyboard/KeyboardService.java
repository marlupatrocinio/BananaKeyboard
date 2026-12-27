package dev.bananakeyboard;

import android.app.ActivityOptions;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.provider.Settings;
import android.text.InputType;
import android.util.Log;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.window.TrustedPresentationThresholds;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Android puts an input method's own window on the screen of the text field. To keep the keys on the bottom screen, that
 * window stays empty and the keys go in a window of their own on the other display; they type through this service's
 * connection. That window is an overlay, or, for an app that hides overlays (Files), a presentation: those are never
 * hidden, but the app behind them on the bottom screen goes black.
 */
public final class KeyboardService extends InputMethodService implements KeyboardView.Listener, SharedPreferences.OnSharedPreferenceChangeListener {
    private static final String TAG = "BananaKeyboard"; // (never logs what is typed)
    private KeyboardView keys;
    private View overlay;
    private WindowManager overlayWm;
    private boolean shown, emptyView, noWindow;
    private static final int PRESENTATION = 2037; // WindowManager.LayoutParams.TYPE_PRESENTATION, not in the SDK
    private int overlayType;
    private boolean hidden; // the overlay was, since the keys came up
    private boolean seen; // the overlay is really on the screen
    private Object watch;
    private final Set<String> hiders = new HashSet<>(); // the apps found to hide overlays
    private final Handler main = new Handler(Looper.getMainLooper());
    // the last things copied; only here, never written anywhere
    private static final List<String> CLIPS = new ArrayList<>();
    private final ClipboardManager.OnPrimaryClipChangedListener copied = this::copied;
    private Buttons buttons;

    @Override public void onCreate() {
        super.onCreate();
        Prefs.of(this).registerOnSharedPreferenceChangeListener(this);
        getSystemService(ClipboardManager.class).addPrimaryClipChangedListener(copied);
        buttons = new Buttons(this);
        copied();
    }
    @Override public void onDestroy() {
        Prefs.of(this).unregisterOnSharedPreferenceChangeListener(this);
        getSystemService(ClipboardManager.class).removePrimaryClipChangedListener(copied);
        buttons.stop(); removeOverlay(); super.onDestroy();
    }

    private void copied() {
        ClipData d;
        try { d = getSystemService(ClipboardManager.class).getPrimaryClip(); } catch (RuntimeException e) { return; }
        if (d == null || d.getItemCount() == 0) return;
        PersistableBundle x = d.getDescription().getExtras();
        if (x != null && x.getBoolean("android.content.extra.IS_SENSITIVE")) return; // (a password manager's, say)
        CharSequence t = d.getItemAt(0).getText();
        if (t == null || t.toString().trim().isEmpty() || t.length() > 20000) return;
        CLIPS.remove(t.toString()); CLIPS.add(0, t.toString());
        while (CLIPS.size() > 8) CLIPS.remove(CLIPS.size() - 1);
        if (keys != null) keys.clipsChanged();
    }
    @Override public List<String> clips() { return CLIPS; }
    @Override public void onClearClips() {
        CLIPS.clear();
        try { getSystemService(ClipboardManager.class).clearPrimaryClip(); } catch (RuntimeException e) { Log.w(TAG, "clipboard not cleared", e); }
        if (keys != null) keys.clipsChanged();
    }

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
        if (b == null || noWindow || !Prefs.place(this).equals(Prefs.BOTTOM)) return false;
        Display here = getWindow().getWindow().getDecorView().getDisplay();
        return (here != null ? here : getDisplay()).getDisplayId() != b.getDisplayId();
    }
    /** The input view for the screen the text field is on now, made again when that changed. */
    private void place() {
        boolean o = useOverlay();
        if (o != emptyView) setInputView(onCreateInputView());
        if (o) showOverlay(); else removeOverlay();
        // Android draws its hide and switch buttons on the text field's screen: see-through there, or in the keys' colour
        int bg = o ? 0 : Theme.background(this, Prefs.theme(this));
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

    private String app() { EditorInfo e = getCurrentInputEditorInfo(); return e == null || e.packageName == null ? "" : e.packageName; }
    private boolean mayHide(String app) {
        PackageManager pm = getPackageManager();
        return pm.checkPermission("android.permission.HIDE_OVERLAY_WINDOWS", app) == PackageManager.PERMISSION_GRANTED || pm.checkPermission("android.permission.HIDE_NON_SYSTEM_OVERLAY_WINDOWS", app) == PackageManager.PERMISSION_GRANTED;
    }

    private void showOverlay() {
        Display d = bottom();
        if (d == null) return;
        // (Android 15 can tell whether the overlay is seen: see below; before it, by what the app may do)
        boolean hides = hidden || (Build.VERSION.SDK_INT >= 35 ? hiders.contains(app()) : mayHide(app()));
        int type = Settings.canDrawOverlays(this) && !hides ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : PRESENTATION;
        if (overlay != null) { if (overlayType == type) return; removeOverlay(); }
        Context c = createDisplayContext(d).createWindowContext(type, null);
        WindowManager wm = c.getSystemService(WindowManager.class);
        Rect b = wm.getMaximumWindowMetrics().getBounds();
        // clear of the status bar and of a navigation bar with buttons, which take the touches there; gestures' thin line does not
        WindowInsets bars = wm.getMaximumWindowMetrics().getWindowInsets();
        int bar = bars.getInsetsIgnoringVisibility(WindowInsets.Type.tappableElement()).bottom, status = bars.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top;
        boolean full = Prefs.full(this);
        int h = full ? b.height() - bar - status : partHeight(b);
        // not focusable: the text field on the other screen must keep the focus, or typing stops
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(b.width(), h, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE);
        lp.gravity = Gravity.BOTTOM | Gravity.LEFT; lp.y = bar;
        lp.setFitInsetsTypes(0);
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        lp.setTitle("BananaKeyboard");
        KeyboardView v = new KeyboardView(c, Prefs.theme(this), full, true, this);
        try { wm.addView(v, lp); } catch (RuntimeException e) {
            Log.e(TAG, "no window on display " + d.getDisplayId(), e);
            noWindow = true; setInputView(onCreateInputView()); // (the keys on the text field's screen, then)
            return;
        }
        keys = v; overlay = v; overlayWm = wm; overlayType = type;
        Log.i(TAG, "keys on display " + d.getDisplayId() + " " + b.width() + "x" + h + (type == PRESENTATION ? " (presentation)" : ""));
        tellField(true);
        if (Build.VERSION.SDK_INT >= 35 && type != PRESENTATION) watch(v, wm);
    }

    /** Files and some system pages hide every overlay while they are open: then the keys go in a presentation. */
    @android.annotation.TargetApi(35)
    private void watch(View v, WindowManager wm) {
        seen = false;
        Consumer<Boolean> w = (on) -> { seen = on; if (!on) check(v); };
        v.post(() -> {
            if (overlay != v || v.getWindowToken() == null) return;
            wm.registerTrustedPresentationListener(v.getWindowToken(), new TrustedPresentationThresholds(.5f, .5f, 1), getMainExecutor(), w);
            watch = w;
        });
        check(v);
    }
    private void check(View v) {
        main.postDelayed(() -> {
            if (overlay != v || !shown || seen) return;
            Log.i(TAG, "overlay hidden; in " + app() + (mayHide(app()) ? ", which can" : ""));
            hidden = true; // (this time; an app that can do it, or one on the bottom screen)
            if (mayHide(app())) hiders.add(app());
            showOverlay();
        }, 450);
    }

    @android.annotation.TargetApi(35)
    @SuppressWarnings("unchecked")
    private void removeOverlay() {
        if (overlay == null) return;
        if (watch != null) { overlayWm.unregisterTrustedPresentationListener((Consumer<Boolean>) watch); watch = null; }
        try { overlayWm.removeViewImmediate(overlay); } catch (RuntimeException e) { Log.w(TAG, "overlay already gone", e); }
        if (keys == overlay) keys = null;
        overlay = null; overlayWm = null;
    }

    @Override public void onWindowShown() {
        super.onWindowShown(); shown = true;
        place();
        tellField(true);
    }
    @Override public void onWindowHidden() { super.onWindowHidden(); shown = false; hidden = false; buttons.stop(); removeOverlay(); }
    @Override public void onStartInputView(EditorInfo info, boolean restarting) { super.onStartInputView(info, restarting); if (shown) place(); tellField(!restarting); }
    @Override public void onUpdateSelection(int a, int b, int c, int d, int e, int f) { super.onUpdateSelection(a, b, c, d, e, f); refresh(); }

    /** What the keys are for now: letters or numbers, and the Enter key's name. */
    private void tellField(boolean fresh) {
        EditorInfo ei = getCurrentInputEditorInfo();
        if (keys == null || ei == null) return;
        int type = ei.inputType, var = type & InputType.TYPE_MASK_VARIATION;
        KeyboardView.Field f = KeyboardView.Field.TEXT;
        boolean secret = false;
        switch (type & InputType.TYPE_MASK_CLASS) {
            case InputType.TYPE_CLASS_NUMBER: secret = var == InputType.TYPE_NUMBER_VARIATION_PASSWORD; f = secret ? KeyboardView.Field.PIN : KeyboardView.Field.NUMBER; break;
            case InputType.TYPE_CLASS_PHONE: f = KeyboardView.Field.PHONE; break;
            case InputType.TYPE_CLASS_DATETIME: f = KeyboardView.Field.DATE; break;
            case InputType.TYPE_CLASS_TEXT: secret = var == InputType.TYPE_TEXT_VARIATION_PASSWORD || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD; break;
            default:
        }
        keys.setField(f, secret, action(ei), fresh);
        refresh();
    }
    private static String action(EditorInfo ei) {
        if (ei.actionLabel != null && ei.actionLabel.length() > 0) return ei.actionLabel.toString();
        switch (ei.imeOptions & (EditorInfo.IME_MASK_ACTION | EditorInfo.IME_FLAG_NO_ENTER_ACTION)) {
            case EditorInfo.IME_ACTION_GO: return "Go";
            case EditorInfo.IME_ACTION_SEARCH: return "Search";
            case EditorInfo.IME_ACTION_SEND: return "Send";
            case EditorInfo.IME_ACTION_NEXT: return "Next";
            case EditorInfo.IME_ACTION_PREVIOUS: return "Back";
            case EditorInfo.IME_ACTION_DONE: return "Done";
            default: return "Enter"; // (a new line)
        }
    }

    /** Whether the next letter is a capital. */
    private void refresh() {
        InputConnection ic = getCurrentInputConnection();
        EditorInfo ei = getCurrentInputEditorInfo();
        if (keys == null || ic == null || ei == null) return;
        keys.setAutoShift(ei.inputType != 0 && ic.getCursorCapsMode(ei.inputType) != 0);
    }
    @Override public void onText(String s) { InputConnection ic = getCurrentInputConnection(); if (ic != null) ic.commitText(s, 1); }
    @Override public void onBackspace() { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL); }
    @Override public void onEnter() {
        EditorInfo ei = getCurrentInputEditorInfo(); InputConnection ic = getCurrentInputConnection();
        if (ei != null && ic != null && ei.actionLabel != null && ei.actionLabel.length() > 0) { ic.performEditorAction(ei.actionId); return; }
        if (!sendDefaultEditorAction(true)) sendKeyChar('\n');
    }
    @Override public void onEmoji(String s) { onText(s); Emoji.used(this, s); }
    /** The cursor moved; never past the text's ends, where the arrow would go to another field. */
    @Override public void onCursor(int by) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        int n = Math.abs(by);
        CharSequence t = by < 0 ? ic.getTextBeforeCursor(n * 2, 0) : ic.getTextAfterCursor(n * 2, 0);
        for (int i = 0, at = 0; t != null && i < n && at < t.length(); i++) {
            int c = by < 0 ? Character.codePointBefore(t, t.length() - at) : Character.codePointAt(t, at);
            at += Character.charCount(c);
            sendDownUpKeyEvents(by < 0 ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT);
        }
    }

    // ---- the handheld's buttons, while the keys are up ----

    private boolean byButtons(InputEvent e) { return shown && keys != null && Prefs.buttons(this) && Buttons.gamepad(e); }
    @Override public boolean onKeyDown(int code, KeyEvent e) { return byButtons(e) && buttons.down(keys, code, e.getRepeatCount()) || super.onKeyDown(code, e); }
    @Override public boolean onKeyUp(int code, KeyEvent e) { return buttons.up(keys, code) || super.onKeyUp(code, e); }
    @Override public boolean onGenericMotionEvent(MotionEvent e) { return byButtons(e) && buttons.stick(e) || super.onGenericMotionEvent(e); }
    KeyboardView keys() { return keys; }

    /** Light or dark, or another language. */
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); rebuild(); }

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
        if (Prefs.EMOJI.equals(key) || Prefs.LAYOUT.equals(key) || Prefs.BUTTONS.equals(key)) return; // (the keys up see to these)
        rebuild();
    }
    private void rebuild() {
        removeOverlay();
        setInputView(onCreateInputView());
        if (shown) { place(); tellField(true); }
    }
}
