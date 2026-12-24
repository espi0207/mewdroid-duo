/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.annotation.SuppressLint;
import android.app.Presentation;
import android.content.Context;
import android.graphics.Color;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;

import org.json.JSONObject;
import org.libsdl.app.SDLActivity;

import java.io.File;
import java.nio.charset.Charset;

/**
 * Panel de la pantalla de abajo (consolas con dos pantallas, como la AYN Thor), versión 4. Con el juego en una tele, en la
 * del propio aparato.
 *
 * Es una página (files/panel/index.html) que se ve en un WebView. Unas 4 veces por segundo este código le pasa:
 *  - las líneas de combate del registro del juego (quién empieza turno, qué habilidad usa, quién cae…), y
 *  - la ficha en directo de quien juega y de todas las unidades, leída de la memoria del juego (nativeLive).
 * La página manda las acciones al juego con las teclas que el propio juego tiene asignadas (Q, W…T, 1-3, F5, Esc).
 *
 * El paquete files/panel/ lleva dibujos y textos del juego: lo hace la app en el aparato con la copia de cada cual
 * (Prepare, panelkit); no va dentro del APK. Si falta, no hay panel y el lanzador lo dice (ver displayFor).
 */
final class MewPanel {
    /** El panel en una segunda pantalla. La del propio aparato no admite una Presentation: allí lo lleva PanelBack. */
    static final class Window extends Presentation {
        private final MewPanel panel;
        Window(MewActivity act, Display d) { super(act, d); panel = new MewPanel(act); }
        @Override protected void onCreate(Bundle b) {
            super.onCreate(b);
            // Que tocar el panel no le quite el foco (ni el teclado) al juego.
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            setContentView(panel.open(getContext()));
        }
        @Override protected void onStart() { super.onStart(); panel.start(); }
        @Override protected void onStop() { panel.stop(); super.onStop(); }
    }

    static native byte[] nativePollLog();
    static native String nativeLive();
    static native void nativeCaja(long id);
    static native void nativeLimpia(boolean on);
    static native String nativeCajaEstado();
    static native String nativeGatos(boolean todo);
    static native String nativePartida();

    private static final Charset CP1252 = Charset.forName("windows-1252");
    private static final long TICK_MS = 250;

    private final MewActivity act;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private WebView web;
    private boolean running, ready, nativeOk = true;
    private volatile boolean clean;
    private String lastLive = null, lastCaja = "";   // null: la primera vez se avisa siempre, aunque no haya combate
    private int lastToggles = -1;
    // Lo escrito por el juego desde que empezó el combate. Al ir a otra aplicación y volver, el panel es nuevo: sin esto
    // no sabría los nombres de los gatos ni qué habilidades están gastadas. Solo se toca desde el hilo de la interfaz.
    private static final StringBuilder story = new StringBuilder();
    private boolean told;
    // partida guardada (fuera de combate): se relee en otro hilo cuando cambia el archivo
    private final java.util.concurrent.ExecutorService saveThread = java.util.concurrent.Executors.newSingleThreadExecutor();
    private long saveSeen = -1, saveCheckedAt;
    private String saveName;             // la partida que el juego tiene abierta
    private volatile boolean saveBusy;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            frame();
            if (running) ui.postDelayed(this, TICK_MS);
        }
    };

    /** ¿Está el paquete del panel (files/panel/) copiado en el aparato? */
    static boolean installed(Context ctx) {
        return new File(dir(ctx), "index.html").isFile();
    }

    static File dir(Context ctx) { return new File(ctx.getExternalFilesDir(null), "panel"); }

    /**
     * La pantalla donde va el panel, o null si no toca: hace falta la versión del juego para la que están hechos los
     * enganches, una segunda pantalla, el paquete copiado y la casilla del lanzador puesta.
     */
    static Display displayFor(android.app.Activity ctx) { return wanted(ctx) ? findSecondDisplay(ctx) : null; }

    /** ¿Puede haber panel, y está puesto en el menú? */
    static boolean wanted(android.app.Activity ctx) {
        return GameImporter.knownBuild(Launcher.gameDir(ctx)) && installed(ctx)
                && ctx.getSharedPreferences(Launcher.PREFS, Context.MODE_PRIVATE).getBoolean(Launcher.PREF_PANEL, true);
    }

    /** La pantalla para el juego cuando no va en la del aparato: de varias, la última en llegar (la tele, en una consola de dos). */
    static Display findAwayDisplay(Context ctx) {
        Display best = null;
        for (Display d : ctx.getSystemService(DisplayManager.class).getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION))
            if (best == null || d.getDisplayId() > best.getDisplayId()) best = d;
        return best != null ? best : findSecondDisplay(ctx);
    }

    /** La segunda pantalla, o null si el aparato solo tiene una. */
    static Display findSecondDisplay(Context ctx) {
        DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
        if (dm == null) return null;
        Display[] ds = dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION);
        if (ds.length > 0) return ds[0];
        for (Display d : dm.getDisplays()) if (d.getDisplayId() != Display.DEFAULT_DISPLAY) return d;
        return null;
    }

    /** Idioma del panel, el del juego (current_language en settings.txt): los europeos que tiene el juego; los demás, «en». */
    static String panelLanguage(String game) {
        switch (game) {
            case "sp": case "es": return "es";
            case "fr": case "de": case "it": case "ru": return game;
            case "pt-br": case "pt": return "pt";
            default: return "en";
        }
    }

    /** Idioma del panel, el del juego (current_language en settings.txt). */
    private static String language(android.app.Activity ctx) {
        File[] ids = new File(Launcher.userDir(ctx), "pref/Glaiel Games/Mewgenics").listFiles();
        File last = null;
        if (ids != null) for (File id : ids) {
            File f = new File(id, "settings.txt");
            if (f.isFile() && (last == null || f.lastModified() > last.lastModified())) last = f;
        }
        if (last != null) try (java.util.Scanner s = new java.util.Scanner(last, "UTF-8")) {
            while (s.hasNextLine()) {
                String l = s.nextLine().trim();
                if (l.startsWith("current_language ")) return panelLanguage(l.substring(17).trim());
            }
        } catch (java.io.IOException e) { Log.w("Mewgenics", "panel language: " + e); }
        return panelLanguage(java.util.Locale.getDefault().getLanguage());   // primer arranque
    }

    MewPanel(MewActivity act) { this.act = act; }

    @SuppressLint({ "SetJavaScriptEnabled", "AddJavascriptInterface" })
    WebView open(Context where) {
        File dir = dir(act);
        try { Prepare.page(act, dir); } catch (java.io.IOException e) { Log.w("Mewgenics", "panel: " + e); }
        File index = new File(dir, "index.html");
        web = new WebView(where);
        web.setBackgroundColor(Color.BLACK);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // ajustes del panel (localStorage)
        s.setAllowFileAccess(true);            // dibujos y letra del paquete
        s.setAllowContentAccess(false);
        s.setSupportZoom(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        web.addJavascriptInterface(new Bridge(), "Mew");
        web.setWebViewClient(new android.webkit.WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) { ready = true; lastLive = null; lastCaja = ""; lastToggles = -1; saveSeen = -1; told = false; }
            @Override public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest r) { return true; }
        });
        web.loadUrl(index.toURI() + "#" + language(act));
        return web;
    }

    void start() {
        running = true;
        if (nativeOk && clean) try { nativeLimpia(true); } catch (Throwable ignored) { }
        ui.removeCallbacks(tick);
        ui.post(tick);
    }

    void stop() {
        running = false;
        if (nativeOk) try { nativeLimpia(false); } catch (Throwable ignored) { }     // sin panel, arriba tiene que estar todo
        ui.removeCallbacks(tick);
    }

    // ---- Bucle: registro + memoria del juego → página ------------------------------------------

    private void frame() {
        if (web == null || !ready) return;
        try {
            int tg = (act.panelGetMouseMode() != 0 ? 1 : 0) | (act.panelGetMiddleHold() ? 2 : 0);
            if (tg != lastToggles) {
                lastToggles = tg;
                web.evaluateJavascript("mew.toggles(" + ((tg & 1) != 0) + "," + ((tg & 2) != 0) + ")", null);
            }
            if (!nativeOk) return;
            checkSave();
            String caja = nativeCajaEstado();   // ¿casa cargada?, gatos en la caja de aventura y respuesta a «a la caja»
            if (caja != null && !caja.equals(lastCaja)) { lastCaja = caja; web.evaluateJavascript("mew.caja(" + caja + ")", null); }
            String gatos = nativeGatos(!told);   // características, vida y habitaciones, calculadas por el juego
            if (gatos != null) web.evaluateJavascript("mew.reales(" + gatos + ")", null);
            if (!told) {
                told = true;
                if (story.length() > 0) web.evaluateJavascript("mew.repasar(" + JSONObject.quote(story.toString()) + ")", null);
            }
            byte[] raw = nativePollLog();
            if (raw != null) remember(new String(raw, CP1252));
            String live = nativeLive();
            if (live == null) live = "";
            if (raw == null && live.equals(lastLive)) return;
            lastLive = live;
            String lines = raw == null ? "" : new String(raw, CP1252);
            web.evaluateJavascript("mew.recibir(" + JSONObject.quote(lines) + "," + (live.isEmpty() ? "null" : live) + ")", null);
        } catch (Throwable t) {
            nativeOk = false;   // libmain.so sin estas funciones: la página se queda con lo que tenga
            Log.w("Mewgenics", "panel: " + t);
        }
    }

    private static void remember(String lines) {
        int i = lines.lastIndexOf("LOAD LEVEL");
        if (i >= 0) { story.setLength(0); lines = lines.substring(i); }
        if (story.length() + lines.length() < 400_000) story.append(lines);
    }

    /** Al cargar una partida y luego cada 3 s: si ha cambiado, la lee (en otro hilo) y se la pasa a la página. Cuál es lo dice el juego. */
    private void checkSave() {
        long now = android.os.SystemClock.uptimeMillis();
        String name = nativePartida();
        if (name == null) return;
        if (!name.equals(saveName)) { saveName = name; saveSeen = -1; saveCheckedAt = 0; }
        if (saveBusy || now - saveCheckedAt < 3000) return;
        saveCheckedAt = now;
        File sav = MewSave.find(Launcher.userDir(act), name);
        if (sav == null || sav.lastModified() == saveSeen) return;
        final long mt = sav.lastModified();
        saveBusy = true;
        final File cache = act.getCacheDir();
        saveThread.execute(() -> {
            String json = MewSave.read(sav, cache);
            ui.post(() -> {
                saveBusy = false;
                if (json == null || web == null || !ready || !name.equals(saveName)) return;
                saveSeen = mt;
                web.evaluateJavascript("mew.partida(" + json + ")", null);
            });
        });
    }

    // ---- Lo que la página puede pedir ----------------------------------------------------------

    private final class Bridge {
        /** Pulsar una tecla del juego: Q, W, E, R, T, Y, 1, 2, 3, F5 o ESC. */
        @JavascriptInterface public void tecla(String k) {
            final int code = keyFor(k);
            if (code == 0) return;
            ui.post(() -> {
                try {
                    SDLActivity.onNativeKeyDown(code);
                    ui.postDelayed(() -> { try { SDLActivity.onNativeKeyUp(code); } catch (Throwable ignored) { } }, 70);
                } catch (Throwable t) { Log.w("Mewgenics", "panel tecla " + k + ": " + t); }
            });
        }

        @JavascriptInterface public void vibrar(int ms) {
            ui.post(() -> { if (web != null) web.performHapticFeedback(ms >= 40 ? HapticFeedbackConstants.LONG_PRESS : HapticFeedbackConstants.VIRTUAL_KEY,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING); });
        }

        /** Mete en la caja de aventura al gato con esta clave (la de la tabla cats de la partida); con «-clave», lo saca. */
        @JavascriptInterface public void caja(String id) {
            try { nativeCaja(Long.parseLong(id)); } catch (Throwable t) { Log.w("Mewgenics", "panel caja: " + t); }
        }

        /** ¿Quitar de arriba, en combate, lo que ya enseña el panel? */
        @JavascriptInterface public void limpia(boolean on) {
            clean = on;
            if (nativeOk && running) try { nativeLimpia(on); } catch (Throwable t) { Log.w("Mewgenics", "panel: " + t); }
        }

        /** El siguiente toque arriba es clic derecho (examinar). Devuelve si queda puesto. */
        @JavascriptInterface public boolean examinar() {
            boolean on = act.panelGetMouseMode() == 0;
            act.panelSetMouseMode(on ? 1 : 0);
            lastToggles = -1;
            return on;
        }

        /** Vista táctica (mantener Ctrl) puesta o quitada. Devuelve si queda puesta. */
        @JavascriptInterface public boolean tactica() {
            boolean on = !act.panelGetMiddleHold();
            act.panelSetMiddleHold(on);
            lastToggles = -1;
            return on;
        }
    }

    private static int keyFor(String k) {
        if (k == null) return 0;
        switch (k) {
            case "Q": return KeyEvent.KEYCODE_Q;
            case "W": return KeyEvent.KEYCODE_W;
            case "E": return KeyEvent.KEYCODE_E;
            case "R": return KeyEvent.KEYCODE_R;
            case "T": return KeyEvent.KEYCODE_T;
            case "Y": return KeyEvent.KEYCODE_Y;
            case "1": return KeyEvent.KEYCODE_1;
            case "2": return KeyEvent.KEYCODE_2;
            case "3": return KeyEvent.KEYCODE_3;
            case "F5": return KeyEvent.KEYCODE_F5;
            case "ESC": return KeyEvent.KEYCODE_ESCAPE;
            default: return 0;
        }
    }
}
