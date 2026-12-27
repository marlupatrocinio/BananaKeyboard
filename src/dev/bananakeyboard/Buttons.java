package dev.bananakeyboard;

import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.util.HashSet;
import java.util.Set;

/**
 * Typing with the handheld's buttons, as Banana OS's keyboard does it: the D-pad or left stick chooses a key, A types it
 * (held: its accents), B deletes, Y is a space, X Shift, L symbols, R the next language (or the emoji), L2 and R2 move
 * the cursor, START is Enter and SELECT closes. Asked only while the keys are up: games keep their buttons.
 */
final class Buttons {
    private final KeyboardService s;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Set<Integer> ours = new HashSet<>(); // pressed here: their release is ours too
    private int dx, dy;
    private final Runnable again = new Runnable() { public void run() { KeyboardView v = s.keys(); if (v == null || dx == 0 && dy == 0) return; v.go(dx, dy); h.postDelayed(this, 90); } };

    Buttons(KeyboardService s) { this.s = s; }

    /** From a game controller, not a keyboard's arrows. */
    static boolean gamepad(InputEvent e) {
        InputDevice d = e.getDevice();
        int src = e.getSource() | (d == null ? 0 : d.getSources());
        return (src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD || (src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }

    boolean down(KeyboardView v, int code, int repeat) {
        boolean first = repeat == 0;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT: v.go(-1, 0); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: v.go(1, 0); break;
            case KeyEvent.KEYCODE_DPAD_UP: v.go(0, -1); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: v.go(0, 1); break;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_BUTTON_A: v.chosenDown(repeat); break;
            case KeyEvent.KEYCODE_BUTTON_B: s.onBackspace(); break;
            case KeyEvent.KEYCODE_BUTTON_Y: s.onText(" "); break;
            case KeyEvent.KEYCODE_BUTTON_X: if (first) v.pressShift(); break;
            case KeyEvent.KEYCODE_BUTTON_L1: if (first) v.pressSymbols(); break;
            case KeyEvent.KEYCODE_BUTTON_R1: if (first) { if (Prefs.layouts(s).size() > 1) v.nextLayout(); else v.pressEmojis(); } break;
            case KeyEvent.KEYCODE_BUTTON_L2: s.onCursor(-1); break;
            case KeyEvent.KEYCODE_BUTTON_R2: s.onCursor(1); break;
            case KeyEvent.KEYCODE_BUTTON_START: if (first) s.onEnter(); break;
            case KeyEvent.KEYCODE_BUTTON_SELECT: if (first) s.onHide(); break;
            default: return false;
        }
        ours.add(code);
        return true;
    }
    boolean up(KeyboardView v, int code) {
        if (!ours.remove(code)) return false;
        if (v != null && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_BUTTON_A)) v.chosenUp();
        return true;
    }

    /** A D-pad that reports itself as an axis, or the left stick. */
    boolean stick(MotionEvent e) {
        if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK)) return false;
        int x = way(e.getAxisValue(MotionEvent.AXIS_HAT_X), e.getAxisValue(MotionEvent.AXIS_X), dx), y = way(e.getAxisValue(MotionEvent.AXIS_HAT_Y), e.getAxisValue(MotionEvent.AXIS_Y), dy);
        if (x != 0 && y != 0) { if (dx != 0) y = 0; else x = 0; }
        if (x == dx && y == dy) return true;
        dx = x; dy = y; h.removeCallbacks(again);
        KeyboardView v = s.keys();
        if (v != null && (x != 0 || y != 0)) { v.go(x, y); h.postDelayed(again, 380); }
        return true;
    }
    /** Past half way out counts, and it lets go under a third. */
    private static int way(float hat, float stick, int now) {
        if (Math.abs(hat) > .5f) return hat > 0 ? 1 : -1;
        return Math.abs(stick) > (now != 0 ? .33f : .55f) ? (stick > 0 ? 1 : -1) : 0;
    }
    void stop() { dx = dy = 0; h.removeCallbacks(again); }
}
