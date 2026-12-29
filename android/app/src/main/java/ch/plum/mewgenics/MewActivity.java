package ch.plum.mewgenics;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import org.libsdl.app.SDLActivity;

/** Runs the recompiled game: SDL3 hosts the window, input and audio; libmain.so is the game. */
public class MewActivity extends SDLActivity {

    static native void nativeSetMouseMode(int mode);
    static native int nativeGetMouseMode();
    static native void nativeSetMiddleHold(boolean on);
    static native boolean nativeGetMiddleHold();
    /** In a fight, one of the player's cats can act now and no menu is open. */
    static native boolean nativeMyTurn();
    private static native int nativeFrames();
    private static native void nativeDiag(String line);

    private final Handler ui = new Handler(Looper.getMainLooper());
    private FpsView fps;
    private TextView btnRight, btnMid, btnFold;
    private LinearLayout pill;
    private BadgeNotice badge;
    private DPad dpad;                     // null until onCreate
    private boolean folded;
    private MewPanel panel;
    private boolean resumed;
    /** La segunda pantalla puede aparecer o irse con el juego abierto (funda, cable, plegado). */
    private final android.hardware.display.DisplayManager.DisplayListener displayListener =
            new android.hardware.display.DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { if (resumed) showPanel(); }
        @Override public void onDisplayRemoved(int id) {
            if (panel != null && panel.getDisplay().getDisplayId() == id) { hidePanel(); if (resumed) showPanel(); }
        }
        @Override public void onDisplayChanged(int id) { }
    };
    private final Runnable syncTask = new Runnable() {
        @Override public void run() {
            syncPillState();
            ui.postDelayed(this, 180);
        }
    };

    @Override protected String[] getLibraries() {
        return new String[] { "SDL3", "main" };
    }

    @Override protected String[] getArguments() {
        return new String[] { Launcher.gameDir(this).getAbsolutePath(), Launcher.userDir(this).getAbsolutePath() };
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @Override protected void onCreate(Bundle b) {
        if (MewPanel.displayFor(this) != null) GameSettings.endTurnKey(Launcher.userDir(this));
        boolean perf = getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_PERF, false);
        try { android.system.Os.setenv("W64_PICTURES", new String[] { "light", "smooth", "pc" }[Launcher.pictures(this)], true); }
        catch (Exception e) { Log.w("mew", "setenv W64_PICTURES", e); }
        try { android.system.Os.setenv("W64_EFFECTS", getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_EFFECTS, false) ? "light" : "full", true); }
        catch (Exception e) { Log.w("mew", "setenv W64_EFFECTS", e); }
        try { android.system.Os.setenv("W64_WEATHER", getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_WEATHER, false) ? "light" : "full", true); }
        catch (Exception e) { Log.w("mew", "setenv W64_WEATHER", e); }
        try { android.system.Os.setenv("W64_TAP_TWICE", getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_TAP_TWICE, false) ? "1" : "0", true); }
        catch (Exception e) { Log.w("mew", "setenv W64_TAP_TWICE", e); }
        perfEnv(perf);   // before SDL starts the game thread, which reads them once
        super.onCreate(b);
        SteamTls.tryOut(this);
        try { SteamAccount.play(this); } catch (UnsatisfiedLinkError e) { Log.w("mew", "steam", e); }
        SharedPreferences prefs = getSharedPreferences(Launcher.PREFS, MODE_PRIVATE);
        dpad = new DPad(this, ui, prefs);
        badge = new BadgeNotice(this, (RelativeLayout) mLayout, ui);
        badge.start();
        if (perf) {
            perfThread = new android.os.HandlerThread("mew-perf");
            perfThread.start();
            new Handler(perfThread.getLooper()).postDelayed(perfTask, 5000);
        }
        int renderMode = getIntent() != null && getIntent().hasExtra(Launcher.PREF_RENDER_MODE)
                ? getIntent().getIntExtra(Launcher.PREF_RENDER_MODE, 1)
                : Launcher.getRenderMode(prefs);
        boolean showPill = getIntent() != null && getIntent().hasExtra(Launcher.PREF_TOUCH_PILL)
                ? getIntent().getBooleanExtra(Launcher.PREF_TOUCH_PILL, true)
                : prefs.getBoolean(Launcher.PREF_TOUCH_PILL, true);
        keepBarsHidden();
        applyRenderScale(renderMode);
        matchScreenRate();
        if (showPill) {
            installMousePill(prefs);
        }
        if (mLayout != null && prefs.getBoolean(Launcher.PREF_SHOW_FPS, false)) {
            fps = new FpsView(this);
            RelativeLayout.LayoutParams at = new RelativeLayout.LayoutParams(dp(FpsView.WIDE), dp(FpsView.TALL));      // a fixed size: a new number moves nothing else
            at.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
            at.rightMargin = dp(12);
            at.topMargin = getResources().getDisplayMetrics().heightPixels / 11;      // under the row of turns
            mLayout.addView(fps, at);
        }
        if (mLayout != null && gameFrames() == 0) mLayout.addView(new LoadingView(this), new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /**
     * "Performance report" in the launcher's More page: the runtime's sampling profiler (W64_PROF), import calls per
     * frame (W64_GLSTAT) and a [perf] line every 5 s (W64_FRAMESTAT, given the frame cap), plus a [diag] line with
     * the temperature state and free memory, which only Android can tell. All of it lands in runtime.log, which
     * Export log already sends. Off by default: the profiler costs a little speed.
     */
    private void perfEnv(boolean on) {
        String cap = GameSettings.get(Launcher.userDir(this), GameSettings.FRAME_CAP);
        try { android.system.Os.setenv("W64_FRAME_CAP", cap != null ? cap : "30", true); }   // the performance hint's frame time
        catch (Exception e) { Log.w("mew", "setenv W64_FRAME_CAP", e); }
        String[][] vars = { { "W64_PROF", "1" }, { "W64_GLSTAT", "1" }, { "W64_FRAMESTAT", cap != null ? cap : "30" } };
        for (String[] v : vars) {
            try {
                if (on) android.system.Os.setenv(v[0], v[1], true); else android.system.Os.unsetenv(v[0]);
            } catch (Exception e) { Log.w("mew", "setenv " + v[0], e); }
        }
    }

    private android.os.HandlerThread perfThread;   // binder calls and /proc reads stay off the UI thread

    private static String procStatus() {
        StringBuilder out = new StringBuilder();
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader("/proc/self/status"))) {
            for (String l; (l = r.readLine()) != null; ) {
                if (l.startsWith("VmRSS:") || l.startsWith("VmSwap:")) {
                    long kb = Long.parseLong(l.replaceAll("[^0-9]", ""));
                    if (out.length() > 0) out.append(", ");
                    out.append(l.startsWith("VmRSS") ? "in RAM " : "swapped ").append(kb >> 10).append(" MB");
                }
            }
        } catch (Exception e) { return "?"; }
        return out.toString();
    }

    private static final String[] THERMAL = { "none", "light", "moderate", "severe", "critical", "emergency", "shutdown" };
    private final Runnable perfTask = new Runnable() {
        @Override public void run() {
            StringBuilder sb = new StringBuilder();
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && android.os.Build.VERSION.SDK_INT >= 29) {
                int t = pm.getCurrentThermalStatus();
                sb.append("thermal ").append(t >= 0 && t < THERMAL.length ? THERMAL[t] : String.valueOf(t));
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    float h = pm.getThermalHeadroom(10);
                    if (!Float.isNaN(h)) sb.append(String.format(java.util.Locale.US, " (headroom %.2f)", h));
                }
                sb.append(" | ");
            }
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (am != null) {
                android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                sb.append("memory free ").append(mi.availMem >> 20).append(" of ").append(mi.totalMem >> 20).append(" MB");
                if (mi.lowMemory) sb.append(" (LOW)");
            }
            sb.append(" | game ").append(procStatus());   // resident and swapped-out memory of this process
            try { nativeDiag(sb.toString()); } catch (Throwable ignored) { }
            if (perfThread != null) new Handler(perfThread.getLooper()).postDelayed(this, 5000);
        }
    };

    /** Frames shown, 0 while the game still loads. */
    static int gameFrames() { try { return nativeFrames(); } catch (Throwable t) { return 0; } }

    @Override protected void onResume() {
        super.onResume();
        if (badge != null) badge.start();
        resumed = true;
        showPanel();
        displays().registerDisplayListener(displayListener, ui);
        if (pill != null) { ui.removeCallbacks(syncTask); ui.postDelayed(syncTask, 200); }
        if (fps != null) fps.go(true);
    }

    @Override protected void onPause() {
        super.onPause();
        if (badge != null) badge.stop();
        try { SteamAccount.pause(this); } catch (UnsatisfiedLinkError e) { Log.w("mew", "steam", e); }
        resumed = false;
        displays().unregisterDisplayListener(displayListener);
        hidePanel();
        ui.removeCallbacks(syncTask);
        if (fps != null) fps.go(false);
    }

    /**
     * SDL hides the system bars with the old view flags, and Android 13 drops those when the previous window (the start
     * menu, a full-screen frontend) had the bars hidden already: the game then ran with both bars over it. Whenever the
     * bars come back they are hidden again; a swipe from the edge still shows them for a moment.
     */
    private void keepBarsHidden() {
        if (android.os.Build.VERSION.SDK_INT < 30) return;
        int bars = android.view.WindowInsets.Type.systemBars();
        android.view.View decor = getWindow().getDecorView();
        Runnable hide = () -> {
            android.view.WindowInsetsController c = getWindow().getInsetsController();
            if (c == null) return;
            c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            c.hide(bars);
        };
        decor.setOnApplyWindowInsetsListener((v, in) -> {
            if (in.isVisible(android.view.WindowInsets.Type.statusBars()) || in.isVisible(android.view.WindowInsets.Type.navigationBars())) v.post(hide);
            return v.onApplyWindowInsets(in);
        });
    }

    /** 45 and 90 frames a second need a screen rate that suits them (FrameRate), and Android is asked for it: phones keep
     *  games at 60 Hz otherwise. The rate set in the system's settings is the limit, whatever the app asks. */
    private void matchScreenRate() {
        final int cap;
        try { cap = Integer.parseInt(GameSettings.get(Launcher.userDir(this), GameSettings.FRAME_CAP)); }
        catch (NumberFormatException e) { return; }                   // none yet: the game starts at 30
        android.view.Display d = getWindowManager().getDefaultDisplay();
        java.util.List<android.view.Display.Mode> same = Launcher.sameSizeModes(d);
        int i = FrameRate.pick(cap, Launcher.rates(same));
        if (i < 0) return;
        final float rate = same.get(i).getRefreshRate();
        android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.preferredDisplayModeId = same.get(i).getModeId();
        getWindow().setAttributes(lp);
        Log.i("Mewgenics", "frame cap " + cap + ": asked for " + rate + " Hz (now " + d.getRefreshRate() + ")");
        if (mSurface == null || android.os.Build.VERSION.SDK_INT < 30) return;
        mSurface.getHolder().addCallback(new android.view.SurfaceHolder.Callback() {
            @Override public void surfaceCreated(android.view.SurfaceHolder h) { }
            @Override public void surfaceDestroyed(android.view.SurfaceHolder h) { }
            @Override public void surfaceChanged(android.view.SurfaceHolder h, int f, int w, int t) {
                try { h.getSurface().setFrameRate(rate, android.view.Surface.FRAME_RATE_COMPATIBILITY_DEFAULT); }
                catch (RuntimeException e) { Log.w("Mewgenics", "screen rate", e); }
            }
        });
    }

    private void applyRenderScale(int mode) {
        if (mSurface == null) return;
        DisplayMetrics dm = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        int[] size = RenderSize.of(mode, dm.widthPixels, dm.heightPixels);
        if (size == null) return;                                     // the screen's own
        int sw = size[0], sh = size[1];
        Log.i("Mewgenics", "render surface " + sw + "x" + sh + " (display " + dm.widthPixels + "x" + dm.heightPixels + ", mode " + mode + ")");
        mSurface.setLayoutParams(new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mSurface.getHolder().setFixedSize(sw, sh);
        nativeSetenv("W64_RENDER_SIZE", sw + "x" + sh);
    }

    private void installMousePill(SharedPreferences prefs) {
        if (mLayout == null) return;
        pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.VERTICAL);
        pill.setGravity(Gravity.CENTER_HORIZONTAL);
        pill.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(155, 22, 18, 30));
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), Color.argb(110, 255, 214, 120));
        pill.setBackground(bg);

        // Drag handle + collapse toggle
        btnFold = makeBtn("≡ ›", 12, dp(38), dp(24));
        btnFold.setTextColor(Color.argb(200, 210, 200, 220));
        pill.addView(btnFold);

        // R = Right-Click (tap = next tap is right click, long-press = locked right click)
        btnRight = makeBtn("R", 15, dp(38), dp(36));
        btnRight.setOnClickListener(v -> {
            int cur = safeGetMouseMode();
            int next = (cur == 0) ? 1 : 0;
            safeSetMouseMode(next);
            syncPillState();
        });
        btnRight.setOnLongClickListener(v -> {
            int cur = safeGetMouseMode();
            safeSetMouseMode(cur == 2 ? 0 : 2);
            syncPillState();
            return true;
        });
        pill.addView(btnRight);

        // M = Middle-Click (toggles tactical view hold ON / OFF)
        btnMid = makeBtn("M", 15, dp(38), dp(36));
        btnMid.setOnClickListener(v -> {
            boolean cur = safeGetMiddleHold();
            safeSetMiddleHold(!cur);
            syncPillState();
        });
        pill.addView(btnMid);

        // Draggable handle: tap folds/unfolds, drag repositions pill anywhere on screen
        btnFold.setOnTouchListener(new View.OnTouchListener() {
            float downRx, downRy, startX, startY;
            boolean dragging;
            @Override public boolean onTouch(View v, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRx = ev.getRawX(); downRy = ev.getRawY();
                    startX = pill.getX(); startY = pill.getY();
                    dragging = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = ev.getRawX() - downRx, dy = ev.getRawY() - downRy;
                    if (!dragging && (dx * dx + dy * dy) > dp(8) * dp(8)) dragging = true;
                    if (dragging) {
                        int pw = mLayout.getWidth(), ph = mLayout.getHeight();
                        float nx = Math.max(dp(4), Math.min(pw - pill.getWidth() - dp(4), startX + dx));
                        float ny = Math.max(dp(4), Math.min(ph - pill.getHeight() - dp(4), startY + dy));
                        pill.setX(nx); pill.setY(ny);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (dragging) {
                        prefs.edit().putFloat(Launcher.PREF_PILL_X, pill.getX()).putFloat(Launcher.PREF_PILL_Y, pill.getY()).apply();
                    } else {
                        folded = !folded;
                        btnRight.setVisibility(folded ? View.GONE : View.VISIBLE);
                        btnMid.setVisibility(folded ? View.GONE : View.VISIBLE);
                        btnFold.setText(folded ? "‹" : "≡ ›");
                    }
                    return true;
                }
                return false;
            }
        });

        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
        lp.addRule(RelativeLayout.CENTER_VERTICAL);
        lp.rightMargin = dp(8);
        mLayout.addView(pill, lp);

        // Restore saved drag position once laid out
        if (prefs.contains(Launcher.PREF_PILL_X) && prefs.contains(Launcher.PREF_PILL_Y)) {
            final float sx = prefs.getFloat(Launcher.PREF_PILL_X, -1f);
            final float sy = prefs.getFloat(Launcher.PREF_PILL_Y, -1f);
            pill.post(() -> {
                int pw = mLayout.getWidth(), ph = mLayout.getHeight();
                if (pw > 0 && ph > 0 && sx >= 0 && sy >= 0) {
                    pill.setX(Math.max(dp(4), Math.min(pw - pill.getWidth() - dp(4), sx)));
                    pill.setY(Math.max(dp(4), Math.min(ph - pill.getHeight() - dp(4), sy)));
                }
            });
        }
        syncPillState();
    }

    private TextView makeBtn(String label, float sp, int w, int h) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.topMargin = dp(3);
        tv.setLayoutParams(lp);
        return tv;
    }

    private void styleBtn(TextView tv, int bgColor, int fgColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(bgColor);
        d.setCornerRadius(dp(10));
        tv.setBackground(d);
        tv.setTextColor(fgColor);
    }

    // With a controller in hand the mouse buttons only cover the game's text (its dialogs reach that edge): they go away
    // with the first button or stick, and come back with the first touch. Not while one of them is on: it has to be seen.
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN && (KeyEvent.isGamepadButton(e.getKeyCode()) || e.isFromSource(InputDevice.SOURCE_DPAD))) showPill(false);
        if (dpad != null && dpad.key(e)) return true;
        return super.dispatchKeyEvent(e);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (e.isFromSource(InputDevice.SOURCE_CLASS_JOYSTICK) && (pushed(e, MotionEvent.AXIS_X) || pushed(e, MotionEvent.AXIS_Y)
                || pushed(e, MotionEvent.AXIS_Z) || pushed(e, MotionEvent.AXIS_RZ)
                || pushed(e, MotionEvent.AXIS_HAT_X) || pushed(e, MotionEvent.AXIS_HAT_Y))) showPill(false);
        if (dpad != null && e.isFromSource(InputDevice.SOURCE_CLASS_JOYSTICK) && e.getActionMasked() == MotionEvent.ACTION_MOVE) dpad.axis(e);
        return super.dispatchGenericMotionEvent(e);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) showPill(true);
        return super.dispatchTouchEvent(e);
    }

    private static boolean pushed(MotionEvent e, int axis) { return Math.abs(e.getAxisValue(axis)) > 0.5f; }

    private void showPill(boolean on) {
        if (pill == null || on == (pill.getVisibility() == View.VISIBLE)) return;
        if (!on && (safeGetMouseMode() != 0 || safeGetMiddleHold())) return;
        pill.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
    }

    private void syncPillState() {
        if (btnRight == null || btnMid == null) return;
        int rm = safeGetMouseMode();
        if (rm == 2) {
            btnRight.setText("R🔒");
            styleBtn(btnRight, Color.argb(230, 230, 110, 20), Color.WHITE);
        } else if (rm == 1) {
            btnRight.setText("R");
            styleBtn(btnRight, Color.argb(225, 245, 180, 40), Color.rgb(24, 18, 30));
        } else {
            btnRight.setText("R");
            styleBtn(btnRight, Color.argb(120, 65, 58, 82), Color.rgb(235, 230, 245));
        }

        boolean mh = safeGetMiddleHold();
        if (mh) {
            styleBtn(btnMid, Color.argb(225, 65, 195, 235), Color.rgb(16, 22, 32));
        } else {
            styleBtn(btnMid, Color.argb(120, 65, 58, 82), Color.rgb(235, 230, 245));
        }
    }

    private int safeGetMouseMode()     { try { return nativeGetMouseMode(); } catch (Throwable t) { return 0; } }
    private void safeSetMouseMode(int m) { try { nativeSetMouseMode(m); } catch (Throwable t) {} }
    private boolean safeGetMiddleHold() { try { return nativeGetMiddleHold(); } catch (Throwable t) { return false; } }
    private void safeSetMiddleHold(boolean on) { try { nativeSetMiddleHold(on); } catch (Throwable t) {} }

    // ---- Panel de la segunda pantalla (opcional: sin ella, todo esto no hace nada) ---------------

    private android.hardware.display.DisplayManager displays() {
        return (android.hardware.display.DisplayManager) getSystemService(DISPLAY_SERVICE);
    }

    private void showPanel() {
        if (panel != null && panel.isShowing()) return;
        try {
            android.view.Display d = MewPanel.displayFor(this);
            if (d == null) return;
            panel = new MewPanel(this, d);
            panel.show();
            PanelBack.open(this, d);
        } catch (Throwable t) {
            Log.w("Mewgenics", "panel: " + t);
            panel = null;
        }
    }

    private void hidePanel() {
        if (panel == null) return;
        try { panel.dismiss(); } catch (Throwable ignored) { }
        panel = null;
    }

    @Override protected void onStop() {
        super.onStop();
        // Asleep it stays, ready for waking up; if you go somewhere else, the other display goes back to what it had.
        if (getSystemService(android.os.PowerManager.class).isInteractive()) PanelBack.close();
    }

    @Override protected void onDestroy() {
        PanelBack.close();
        hidePanel();
        if (perfThread != null) { perfThread.quit(); perfThread = null; }
        super.onDestroy();
    }

    int panelGetMouseMode()            { return safeGetMouseMode(); }
    void panelSetMouseMode(int m)      { safeSetMouseMode(m); }
    boolean panelGetMiddleHold()       { return safeGetMiddleHold(); }
    void panelSetMiddleHold(boolean on) { safeSetMiddleHold(on); }
}
