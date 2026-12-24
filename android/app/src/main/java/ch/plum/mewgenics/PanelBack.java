/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ActivityOptions;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.lang.ref.WeakReference;

/**
 * An empty black screen under the second-screen panel. The panel is a Presentation, a window and not an activity, so
 * whatever was on that display (a launcher with an animated wallpaper, say) stayed resumed and kept drawing unseen: on
 * the AYN Thor, most of a core and the heat that goes with it. With this in front of it, Android stops it.
 *
 * With the game on the other display (a TV) it is the panel itself: Android only lets a Presentation on a second display.
 */
public final class PanelBack extends Activity {
    private static final String AT = "at", GAME = "game";
    private static PanelBack live;
    private static MewPanel next;                   // what the one being opened is going to hold
    private MewPanel panel;
    private android.app.Dialog front;
    private static WeakReference<Activity> player = new WeakReference<>(null);

    /** Opens it under the panel of `game`, on display `d`. Once up, it gives the buttons back to the game's screen. */
    static void open(Activity game, Display d) {
        player = new WeakReference<>(game);
        if (live != null) return;
        try {
            game.startActivity(new Intent(game, PanelBack.class).putExtra(AT, SystemClock.elapsedRealtime()).putExtra(GAME, game.getTaskId())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION),
                    ActivityOptions.makeBasic().setLaunchDisplayId(d.getDisplayId()).toBundle());
        } catch (RuntimeException e) { Log.w("Mewgenics", "panel back: " + e); }      // a display that takes no activities
    }

    /** The panel on the device's own display, for a game that is on another one. */
    static void hold(MewActivity game) {
        if (holding()) return;
        if (live != null) {                         // still the cover of the other display: there is only one of these
            close();
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(game::showPanel, 500);
            return;
        }
        next = new MewPanel(game);
        open(game, game.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY));
    }

    static boolean holding() { return live != null && live.panel != null; }

    static void close() {
        if (live != null) live.finishAndRemoveTask();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Android opens it again by itself if the game's process dies: then there is nothing to cover.
        if (b != null || SystemClock.elapsedRealtime() - getIntent().getLongExtra(AT, 0) > 20_000) { finishAndRemoveTask(); return; }
        if (live != null && live != this) live.finishAndRemoveTask();
        live = this;
        panel = next;
        next = null;
        if (panel == null) return;
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // In a window that takes no focus: a touch that has to bring one along is cancelled by Android, and does nothing.
        front = new android.app.Dialog(this, R.style.PanelBack);
        android.view.Window w = front.getWindow();
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        front.setCancelable(false);
        front.setContentView(panel.open(front.getContext()));
        w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT);
        front.show();
        hideBars();
    }

    /** Both ways, as this app also runs on Android 10 and before, where there is no controller for the bars. */
    @SuppressWarnings("deprecation")
    private void hideBars() {
        for (android.view.Window w : new android.view.Window[] { getWindow(), front.getWindow() })
            w.getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                    | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (front != null) hideBars();
    }

    @Override protected void onStart() {
        super.onStart();
        if (panel != null) panel.start();
    }

    @Override protected void onStop() {
        if (panel != null) panel.stop();
        super.onStop();
    }

    @Override protected void onResume() {
        super.onResume();
        int game = getIntent().getIntExtra(GAME, -1);
        getIntent().removeExtra(GAME);
        if (live == this && game != -1) getSystemService(ActivityManager.class).moveTaskToFront(game, ActivityManager.MOVE_TASK_NO_USER_ACTION);
    }

    // Android may still leave the buttons on this display. Whatever arrives here is the game's: with nobody to take it,
    // Android would call the game hung after five seconds and close it.
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        Activity g = player.get();
        return g != null && !g.isFinishing() ? g.dispatchKeyEvent(e) : super.dispatchKeyEvent(e);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        Activity g = player.get();
        return g != null && !g.isFinishing() && e.isFromSource(InputDevice.SOURCE_CLASS_JOYSTICK)
                ? g.dispatchGenericMotionEvent(e) : super.dispatchGenericMotionEvent(e);
    }

    @Override protected void onDestroy() {
        if (live == this) live = null;
        if (front != null) front.dismiss();
        super.onDestroy();
    }
}
