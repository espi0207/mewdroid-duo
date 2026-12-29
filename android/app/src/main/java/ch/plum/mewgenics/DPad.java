/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.content.SharedPreferences;
import android.os.Handler;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import org.libsdl.app.SDLActivity;
import org.libsdl.app.SDLControllerManager;

/**
 * Shortcuts on the D-pad in fights: each direction can do something of your cat's turn. Only while the game would take it (your turn, no
 * menu open); the rest of the time, and in the directions left alone, the D-pad is the game's.
 * Idea from MewDroid DS (Maximiliano Cortés, GPL-3.0-or-later).
 */
final class DPad {
    static final int UP = 0, RIGHT = 1, DOWN = 2, LEFT = 3;
    static final String[] PREFS = { "dpad_up", "dpad_right", "dpad_down", "dpad_left" };
    /** The game's own keys, in the order of R.array.dpad_actions: 0 leaves it to the game, -1 is the tactical view. */
    private static final int[] KEYS = { 0, KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_R,
            KeyEvent.KEYCODE_T, KeyEvent.KEYCODE_Y, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_3, -1, KeyEvent.KEYCODE_F5 };

    private final int[] does = new int[4];
    private final boolean[] held = new boolean[4];   // this press was a shortcut: the game does not see it, nor its end
    private final MewActivity act;
    private final Handler ui;
    private int hatX, hatY;

    static int action(SharedPreferences p, int way) { int a = p.getInt(PREFS[way], 0); return a < 0 || a >= KEYS.length ? 0 : a; }

    DPad(MewActivity act, Handler ui, SharedPreferences p) {
        this.act = act;
        this.ui = ui;
        for (int i = 0; i < 4; i++) does[i] = KEYS[action(p, i)];
    }

    /** True when it was a shortcut. */
    private boolean press(int way) {
        int key = does[way];
        try { if (key == 0 || !MewActivity.nativeMyTurn()) return false; } catch (UnsatisfiedLinkError e) { return false; }
        if (key < 0) act.panelSetMiddleHold(!act.panelGetMiddleHold());
        else {
            try {
                SDLActivity.onNativeKeyDown(key);
                ui.postDelayed(() -> { try { SDLActivity.onNativeKeyUp(key); } catch (Throwable ignored) { } }, 70);
            } catch (Throwable t) { Log.w("Mewgenics", "D-pad: " + t); return false; }
        }
        return held[way] = true;
    }

    /** Controllers whose D-pad is four buttons. True if the game must not get it. */
    boolean key(KeyEvent e) {
        int way;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP: way = UP; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: way = RIGHT; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: way = DOWN; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: way = LEFT; break;
            default: return false;
        }
        if (!e.isFromSource(InputDevice.SOURCE_GAMEPAD) && !e.isFromSource(InputDevice.SOURCE_DPAD)) return false;   // the arrows of a keyboard
        if (e.getAction() == KeyEvent.ACTION_UP) { boolean was = held[way]; held[way] = false; return was; }
        return held[way] || e.getRepeatCount() == 0 && press(way);
    }

    /** Controllers whose D-pad is an axis: SDL is told which one not to pass on. */
    void axis(MotionEvent e) {
        int x = Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_X)), y = Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_Y));
        if (x != hatX) { SDLControllerManager.hatOffX = x != 0 && press(x > 0 ? RIGHT : LEFT); held[LEFT] = held[RIGHT] = false; hatX = x; }
        if (y != hatY) { SDLControllerManager.hatOffY = y != 0 && press(y > 0 ? DOWN : UP); held[UP] = held[DOWN] = false; hatY = y; }
    }
}
