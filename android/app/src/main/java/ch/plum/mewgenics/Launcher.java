package ch.plum.mewgenics;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;
import java.util.ArrayList;
import java.io.File;

/**
 * MewDroid Duo's start menu. On the left the mark and Play; on the right a row for each thing one may come to do (saves,
 * mods, picture, controls, second screen, Steam, the app itself, help), with how it is now. Every setting is at most two
 * steps away and in one place only. The menu speaks the language chosen for the game.
 */
public class Launcher extends Activity {
    private static final int PICK_FOLDER = 1;
    private static final int PICK_SAVE_IMPORT = 2;
    private static final int PICK_SAVE_EXPORT = 3;
    private static final int PICK_EXPORT_LOG = 4;
    private static final int PICK_MOD_ZIP = 5;

    static final String PREFS = "mewgenics";
    static final String PREF_FULL_RES = "full_res";          // legacy boolean
    static final String PREF_PICTURES = "pictures";          // see pictures()
    static final String PREF_EFFECTS = "light_effects";      // without the ones that cover the whole screen
    static final String PREF_TAP_TWICE = "tap_twice";       // in fights, a second tap on the same tile to act
    static final String PREF_WEATHER = "light_weather";      // fewer particles in rain, snow, wind…
    static final String PREF_SHOW_FPS = "show_fps";      // the frames per second, in a corner of the game
    static final String PREF_RENDER_MODE = "render_mode";    // RenderSize's numbers
    static final String PREF_TOUCH_PILL = "touch_pill";      // floating R / M helper pill
    static final String PREF_PANEL = "second_screen_panel";  // companion panel on a second display (AOT only)
    static final String PREF_SKIP_MENU = "skip_menu";        // the icon opens the game straight away
    static final String PREF_PERF = "performance_report";    // CPU / GPU / memory measurements in runtime.log
    /** Long-press shortcut "Options" (publishOptionsShortcut): always shows the menu. */
    static final String ACTION_OPTIONS = "ch.plum.mewgenics.OPCIONES";
    static final String PREF_PILL_X = "pill_x";
    static final String PREF_PILL_Y = "pill_y";

    // a painted door with its brass
    static final int DOOR = 0xFF173F39, PANEL = 0xFF0E2B27, LINE = 0xFF245049, BRASS = 0xFFE5AE4A,
            BRASS_DARK = 0xFFB98A33, SMOKE = 0xFF9CC2B8, PAPER = 0xFFF2EBDD, ALERT = 0xFFF5B08F;
    private static final int PAGE_MAIN = 0, PAGE_LANGUAGE = 1, PAGE_SAVES = 2, PAGE_MODS = 3, PAGE_LIBRARY = 4, PAGE_STEAM = 5, PAGE_COPIES = 6, PAGE_LICENSES = 7, PAGE_OWN = 8,
            PAGE_PICTURE = 9, PAGE_CONTROLS = 10, PAGE_APP = 11, PAGE_HELP = 12, PAGE_SIZE = 13, PAGE_DETAIL = 14, PAGE_DPAD = 15, PAGE_BADGES = 16, PAGE_CLOUD = 17, PAGE_COPY = 18, PAGES = 19;

    private TextView status, saveStatus, dataInfo, play, importBtn, clearJitBtn, tagline;
    private ProgressBar bar;
    private ScrollView pages;
    private int page = PAGE_MAIN;
    private Typeface display, body, strong;
    private GameImporter importer;
    private TextView steamBtn, stopBtn;                        // the game from Steam: to ask for it, and to stop it
    private int pendingExportSlot = 0;
    private boolean pendingExportClean = false;
    private boolean gameLaunched = false;
    private static final String PREF_GAME_SINCE = "game_since";
    private final Handler ui = new Handler(Looper.getMainLooper());

    /** Where the game data is imported to (Launcher import, USB copy). */
    static File importDir(Context a) { return new File(a.getExternalFilesDir(null), "game"); }
    /** Where Plum Hub's store puts the app's companion files (its OBB folder). */
    static File obbDir(Context a) { return a.getObbDir(); }
    /** The game data the game runs from: the imported copy, else the Plum Hub download. */
    static File gameDir(Context a) {
        File imp = importDir(a);
        if (GameImporter.installed(imp)) return imp;
        File obb = obbDir(a);
        if (obb != null && GameImporter.installed(obb)) return obb;
        return imp;
    }
    static File userDir(Context a) { return new File(a.getExternalFilesDir(null), "user"); }

    static int getRenderMode(SharedPreferences prefs) {
        if (prefs.contains(PREF_RENDER_MODE)) return prefs.getInt(PREF_RENDER_MODE, 1);
        return prefs.getBoolean(PREF_FULL_RES, false) ? 2 : 1;
    }

    private int dp(int v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    /** The menu's own language is the game's, not the device's. */
    @Override protected void attachBaseContext(Context base) {
        Configuration c = new Configuration();
        c.setLocale(GameSettings.locale(GameSettings.language(new File(base.getExternalFilesDir(null), "user"))));
        super.attachBaseContext(base.createConfigurationContext(c));
    }

    @SuppressWarnings("deprecation")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        SteamTls.tryOut(this);
        publishOptionsShortcut();
        if (b != null) { pendingExportSlot = b.getInt("exportSlot"); pendingExportClean = b.getBoolean("exportClean"); }
        // Relaunched from the home screen while the game runs further up the same task: show the game.
        if (!isTaskRoot() && Intent.ACTION_MAIN.equals(getIntent().getAction())
                && getIntent().hasCategory(Intent.CATEGORY_LAUNCHER)) {
            finish();
            return;
        }
        importDir(this).mkdirs();
        userDir(this).mkdirs();
        if (SteamCopy.job == null) try { DepotCopy.settle(importDir(this)); } catch (java.io.IOException e) { android.util.Log.w("MewDroid", "steam copy: " + e); }     // the phone went off between one file and the other

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean oldMods = OwnMods.anyOld(Mods.folder(this), Mods.own(this));   // after an update of the app that brings others
        if (b == null && prefs.getBoolean(PREF_SKIP_MENU, false) && sentMod() == null && !ACTION_OPTIONS.equals(getIntent().getAction())
                && GameImporter.installed(gameDir(this)) && !Prepare.running() && !Prepare.needed(this) && !oldMods && SaveManager.locked(userDir(this)) == null && classesMissing(null).isEmpty()) {
            startGame();
            finish();
            return;
        }

        display = font("'wght' 800, 'wdth' 78, 'opsz' 72");
        body = font("'wght' 420, 'wdth' 100, 'opsz' 14");
        strong = font("'wght' 640, 'wdth' 96, 'opsz' 18");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackground(new Planks(dp(18), dp(1)));
        root.setOnApplyWindowInsetsListener((v, in) -> {
            Rect r = insets(in);
            v.setPadding(r.left, r.top, r.right, r.bottom);
            return in;
        });
        root.addView(leftSide(b == null), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.42f));

        pages = new ScrollView(this);
        pages.setFillViewport(true);
        pages.setVerticalScrollBarEnabled(false);
        GradientDrawable panel = shape(PANEL, 6);
        panel.setStroke(dp(1), LINE);
        pages.setBackground(panel);
        pages.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.58f);
        lp.setMargins(0, dp(20), dp(24), dp(20));
        root.addView(pages, lp);
        setContentView(root);
        getSystemService(android.hardware.display.DisplayManager.class).registerDisplayListener(screens, ui);
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        show(b == null ? PAGE_MAIN : b.getInt("page", PAGE_MAIN));
        refresh();
        if (play.isEnabled()) play.requestFocus();
        else if (importBtn.getVisibility() == View.VISIBLE) importBtn.requestFocus();
        if (oldMods) modWork(q -> Mods.renewOwn(this, q));
        if (b == null && sentMod() != null) askSent(sentMod());
    }

    /** A pack that another app opens with this one, or shares with it: the browser, the list of downloads or a file manager. */
    @SuppressWarnings("deprecation")
    private Uri sentMod() {
        Intent i = getIntent();
        Uri u = Intent.ACTION_VIEW.equals(i.getAction()) ? i.getData() : Intent.ACTION_SEND.equals(i.getAction()) ? (Uri) i.getParcelableExtra(Intent.EXTRA_STREAM) : null;
        return u != null && "content".equals(u.getScheme()) ? u : null;                    // never a path: it could be one of this app's own files
    }

    private void askSent(Uri u) {
        if (!GameImporter.installed(gameDir(this))) { say(getString(R.string.mod_no_game), true); return; }
        show(PAGE_MODS);
        String n = ModLibrary.words(ModZip.title(SaveManager.displayName(getContentResolver(), u)), 70);
        ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(n.isEmpty() ? getString(R.string.row_mods) : n).setMessage(R.string.mod_sent)
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.lib_install, (d, w) -> modWork(q -> Mods.fromZip(this, u, q))));
    }

    /** One pack with several mods: the player says which. None is chosen beforehand, as they may be versions of the same one. */
    private void askWhich(Mods.Pack k) {
        LinearLayout l = column();
        l.setPadding(dp(8), 0, dp(8), 0);
        l.addView(note(getString(R.string.mods_which_help)));
        java.util.Set<java.io.File> on = new java.util.LinkedHashSet<>();
        for (java.io.File m : k.in) {
            Switch s = modSwitch(false);
            l.addView(row(Mods.title(m), null, s, v -> { s.setChecked(!s.isChecked()); if (s.isChecked()) on.add(m); else on.remove(m); }));
        }
        ScrollView v = new ScrollView(this);
        v.addView(l);
        Runnable no = () -> { Context c = getApplicationContext(); new Thread(() -> Mods.forget(c), "mods").start(); };
        ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(R.string.mods_which).setView(v).setOnCancelListener(d -> no.run())
                .setNegativeButton(R.string.btn_cancel, (d, w) -> no.run())
                .setPositiveButton(R.string.lib_install, (d, w) -> { if (on.isEmpty()) no.run(); else modWork(q -> Mods.keep(this, k, new java.util.ArrayList<>(on))); }));
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("exportClean", pendingExportClean);
        out.putInt("exportSlot", pendingExportSlot);       // Android may close the app while the file picker is open
        out.putInt("page", page == PAGE_LANGUAGE ? above(page) : page);
    }

    @SuppressWarnings("deprecation")
    private static Rect insets(WindowInsets in) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            return new Rect(i.left, i.top, i.right, i.bottom);
        }
        return new Rect(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
    }

    // ---------------------------------------------------------------- left: the mark and Play

    private View leftSide(boolean swing) {
        LinearLayout col = column();
        col.setGravity(Gravity.CENTER_VERTICAL);
        boolean low = getResources().getConfiguration().screenHeightDp < 420;   // phones lying down: Play must fit
        col.setPadding(dp(40), dp(low ? 10 : 16), dp(36), dp(low ? 10 : 16));

        mark = new ImageView(this);
        mark.setImageResource(R.drawable.gatera_marca_anim);
        mark.setScaleType(ImageView.ScaleType.FIT_START);
        col.addView(mark, new LinearLayout.LayoutParams(dp(low ? 64 : 90), dp(low ? 78 : 110)));
        // the flap swings once when the menu opens
        if (swing && ValueAnimator.areAnimatorsEnabled() && mark.getDrawable() instanceof Animatable)
            mark.postDelayed(((Animatable) mark.getDrawable())::start, 350);

        TextView title = text(getString(R.string.app_name), (low ? 46 : 58) / Math.max(1, getResources().getConfiguration().fontScale / 1.2f), display, PAPER);  // a sign, not something to read: it grows less
        title.setIncludeFontPadding(false);
        col.addView(title, below(6));
        tagline = text(getString(R.string.tagline), 15, body, SMOKE);
        col.addView(tagline, below(2));

        play = text(getString(R.string.btn_play), 24, display, PANEL);
        play.setGravity(Gravity.CENTER);
        StateListDrawable plate = new StateListDrawable();
        plate.addState(new int[] { android.R.attr.state_pressed }, new Plate(BRASS_DARK, 0));
        plate.addState(new int[] { android.R.attr.state_focused }, new Plate(BRASS, PAPER));
        plate.addState(new int[0], new Plate(BRASS, 0));
        play.setBackground(plate);
        play.setFocusable(true);
        play.setOnClickListener(v -> { if (Prepare.needed(this)) prepare(true); else play(); });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        play.setMinHeight(dp(60));
        plp.topMargin = dp(low ? 14 : 20);
        col.addView(play, plp);

        importBtn = button(R.string.btn_import_data, v -> pickFolder());     // in Play's place, above what is said: it never scrolls out
        importBtn.setVisibility(View.GONE);
        LinearLayout two = column();                             // as wide as each other
        col.addView(two, wrap(low ? 14 : 20));
        two.addView(importBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        steamBtn = button(R.string.get_btn, v -> openCopy());
        steamBtn.setVisibility(View.GONE);
        two.addView(steamBtn, below(8));

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgressTintList(ColorStateList.valueOf(BRASS));
        bar.setVisibility(View.GONE);
        col.addView(bar, below(12));

        status = text("", 13.5f, body, SMOKE);
        status.setVisibility(View.GONE);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        col.addView(status, below(10));
        stopBtn = button(R.string.get_stop, v -> { SteamCopy.Job j = SteamCopy.job; if (j != null) { j.stop = true; v.setEnabled(false); v.setAlpha(0.4f); } });
        stopBtn.setVisibility(View.GONE);
        col.addView(stopBtn, wrap(8));

        roomForStatus();
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(col);
        return sv;
    }

    /** What is going on matters more than what the app is: the line under the name gives it its place. */
    private void roomForStatus() {
        boolean low = getResources().getConfiguration().screenHeightDp < 420, said = status.getVisibility() == View.VISIBLE;
        float big = low ? getResources().getConfiguration().fontScale : 1;       // large letters on a phone: Play first
        mark.setVisibility(stopBtn.getVisibility() == View.VISIBLE || big > 1.5f || low && said && status.length() > 90 ? View.GONE : View.VISIBLE);
        tagline.setVisibility(said || importBtn.getVisibility() == View.VISIBLE || big > 1.15f ? View.GONE : View.VISIBLE);
    }

    // ---------------------------------------------------------------- right: the pages

    /** Where each page was left: how far down, and which row was chosen. */
    private final int[] leftAt = new int[PAGES], leftRow = new int[PAGES];

    private void show(int which) { show(which, which == page); }

    /** `asLeft`: the page comes back as it was (after a switch, or on the way back); otherwise it starts at the top. */
    private void show(int which, boolean asLeft) {
        if (pages.getChildCount() > 0) {
            ViewGroup old = (ViewGroup) pages.getChildAt(0);
            View f = old.getFocusedChild();
            leftAt[page] = pages.getScrollY();
            if (f != null || !pages.isInTouchMode()) leftRow[page] = f == null ? -1 : old.indexOfChild(f);
        } else asLeft = false;
        int y = asLeft ? leftAt[which] : 0, at = asLeft ? leftRow[which] : -1;
        page = which;
        if (which != PAGE_STEAM) stopAsking();
        saveStatus = dataInfo = clearJitBtn = null;
        LinearLayout p = page(which);
        pages.removeAllViews();
        pages.addView(p);
        pages.scrollTo(0, 0);
        View top = p.getChildAt(0);                              // from Play, a gamepad goes to the first row, not to the one beside it
        if (top.getId() == View.NO_ID) top.setId(View.generateViewId());
        play.setNextFocusUpId(play.getId());     // nothing above it: the nearest thing was a row of the list
        play.setNextFocusRightId(top.getId());
        importBtn.setNextFocusRightId(top.getId());
        View f = at >= 0 && at < p.getChildCount() ? p.getChildAt(at) : which != PAGE_MAIN ? p.getChildAt(0) : null;
        if (f != null && !f.requestFocus()) p.getChildAt(0).requestFocus();
        refreshInfo();
        if (y > 0) pages.post(() -> pages.scrollTo(0, y));
    }

    private LinearLayout page(int which) {
        switch (which) {
            case PAGE_LANGUAGE: return languagePage();
            case PAGE_SAVES: return savesPage();
            case PAGE_COPIES: return copiesPage();
            case PAGE_MODS: return modsPage();
            case PAGE_LIBRARY: return libraryPage();
            case PAGE_OWN: return ownPage();
            case PAGE_PICTURE: return picturePage();
            case PAGE_SIZE: return sizePage();
            case PAGE_DETAIL: return detailPage();
            case PAGE_CONTROLS: return controlsPage();
            case PAGE_DPAD: return dpadPage();
            case PAGE_STEAM: return steamPage();
            case PAGE_BADGES: return badgesPage();
            case PAGE_CLOUD: return cloudPage();
            case PAGE_COPY: return copyPage();
            case PAGE_APP: return appPage();
            case PAGE_HELP: return helpPage();
            case PAGE_LICENSES: return licensesPage();
            default: return mainPage();
        }
    }

    /** The page a page hangs from: where Back goes. */
    private int above(int which) {
        switch (which) {
            case PAGE_LIBRARY: case PAGE_OWN: return PAGE_MODS;
            case PAGE_COPIES: return PAGE_SAVES;
            case PAGE_SIZE: case PAGE_DETAIL: return PAGE_PICTURE;
            case PAGE_DPAD: return PAGE_CONTROLS;
            case PAGE_BADGES: case PAGE_CLOUD: return PAGE_STEAM;
            case PAGE_COPY: return copyFrom;
            case PAGE_LANGUAGE: return GameImporter.installed(gameDir(this)) ? PAGE_APP : PAGE_MAIN;
            case PAGE_LICENSES: return PAGE_HELP;
            default: return PAGE_MAIN;
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (page != PAGE_MAIN) show(above(page), true); else super.onBackPressed();
    }

    /** Esc on a keyboard goes back a page, as Back does. The one that has just closed a message does not count: it did not start here. */
    @Override public boolean onKeyDown(int code, android.view.KeyEvent e) {
        if (code != android.view.KeyEvent.KEYCODE_ESCAPE || page == PAGE_MAIN) return super.onKeyDown(code, e);
        e.startTracking();
        return true;
    }

    @SuppressWarnings("deprecation")
    @Override public boolean onKeyUp(int code, android.view.KeyEvent e) {
        if (code != android.view.KeyEvent.KEYCODE_ESCAPE || !e.isTracking() || e.isCanceled()) return super.onKeyUp(code, e);
        if (page != PAGE_MAIN) onBackPressed();
        return true;
    }

    private boolean secondShown;                                // whether the first page was made with a second screen connected

    private LinearLayout mainPage() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean game = GameImporter.installed(gameDir(this));
        LinearLayout p = column();
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setPadding(dp(10), dp(4), dp(10), dp(4));

        strays(p, 0, false);
        if (!game) first(p, languageRow());                      // the first time: before anything else, to understand the rest
        first(p, row(getString(R.string.row_saves), getString(R.string.row_saves_help), arrow(0), v -> show(PAGE_SAVES)));
        if (game) {
            java.util.List<Mods.Mod> mods = Mods.all(this);
            int on = 0;
            for (Mods.Mod m : mods) if (m.on()) on++;
            first(p, row(getString(R.string.row_mods), mods.isEmpty() ? getString(R.string.mods_none) : getString(R.string.mods_count, on, mods.size()), arrow(0), v -> show(PAGE_MODS)));
        }
        first(p, row(getString(R.string.row_picture), getString(R.string.fps_short, frameCap()) + " · " + getString(SIZE_NAMES[sizeNow(prefs)]) + " · " + getString(DETAIL_NAMES[pictures(this)]),
                arrow(0), v -> show(PAGE_PICTURE)));
        first(p, row(getString(R.string.row_controls), getString(prefs.getBoolean(PREF_TAP_TWICE, false) ? R.string.twice_label : R.string.controls_once)
                + (prefs.getBoolean(PREF_TOUCH_PILL, true) ? " · " + getString(R.string.controls_pill) : ""), arrow(0), v -> show(PAGE_CONTROLS)));
        secondShown = MewPanel.findSecondDisplay(this) != null;
        if (secondShown) {
            int help = game && !GameImporter.knownBuild(gameDir(this)) ? R.string.panel_missing
                    : !BuildConfig.LAZY_JIT && !MewPanel.installed(this) ? R.string.panel_push : R.string.row_panel_help;
            first(p, toggleRow(R.string.row_panel, getString(help), prefs.getBoolean(PREF_PANEL, true), true, PREF_PANEL));
        }
        boolean in = SteamAccount.in(this);
        int[] have = in ? SteamAccount.count(this) : null;
        first(p, row(getString(R.string.row_steam), !in ? getString(R.string.row_steam_help) : SteamAccount.last(this) == SteamAccount.SIGN_IN_AGAIN ? getString(R.string.row_steam_again)
                : have != null ? getString(R.string.badges_have, have[0], have[1]) : getString(R.string.row_steam_in),
                arrow(0), v -> show(PAGE_STEAM)));
        first(p, row(getString(R.string.row_app), GameSettings.name(GameSettings.language(userDir(this))) + " · " + getString(R.string.hdr_game_data), arrow(0), v -> show(PAGE_APP)));
        first(p, row(getString(R.string.row_help), getString(R.string.row_help_help), arrow(0), v -> show(PAGE_HELP)));
        return p;
    }

    /** A row of the first page: lower than the others, so that all of them fit without scrolling on a handheld. */
    private void first(LinearLayout p, View r) {
        r.setMinimumHeight(dp(48));
        r.setPadding(dp(14), dp(4), dp(14), dp(4));
        if (p.getChildCount() > 0) p.addView(line());
        p.addView(r);
    }

    private LinearLayout languageRow() {
        return row(getString(R.string.row_language), getString(R.string.row_language_help),
                withArrow(text(GameSettings.name(GameSettings.language(userDir(this))), 17, strong, BRASS)), v -> show(PAGE_LANGUAGE));
    }

    private final android.hardware.display.DisplayManager.DisplayListener screens = new android.hardware.display.DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { look(); }
        @Override public void onDisplayRemoved(int id) { look(); }
        @Override public void onDisplayChanged(int id) { }
        private void look() { if (page == PAGE_MAIN && pages != null && secondShown != (MewPanel.findSecondDisplay(Launcher.this) != null)) show(PAGE_MAIN); }
    };

    /** The rates of a screen at the size it has now. */
    static java.util.List<android.view.Display.Mode> sameSizeModes(android.view.Display d) {
        android.view.Display.Mode now = d.getMode();
        java.util.List<android.view.Display.Mode> same = new java.util.ArrayList<>();
        for (android.view.Display.Mode m : d.getSupportedModes())
            if (m.getPhysicalWidth() == now.getPhysicalWidth() && m.getPhysicalHeight() == now.getPhysicalHeight()) same.add(m);
        return same;
    }

    static float[] rates(java.util.List<android.view.Display.Mode> modes) {
        float[] r = new float[modes.size()];
        for (int i = 0; i < r.length; i++) r[i] = modes.get(i).getRefreshRate();
        return r;
    }

    private View fpsPicker() {
        LinearLayout seg = new LinearLayout(this);
        final int[] caps = FrameRate.caps(rates(sameSizeModes(getWindowManager().getDefaultDisplay())));
        final TextView[] b = new TextView[caps.length];
        Runnable paint = () -> {
            String now = frameCap();
            for (int i = 0; i < caps.length; i++) {
                boolean on = String.valueOf(caps[i]).equals(now);
                StateListDrawable bg = new StateListDrawable();
                GradientDrawable f = shape(on ? BRASS : 0, 5), n = shape(on ? BRASS : 0, 5);
                f.setStroke(dp(2), PAPER);
                if (!on) n.setStroke(dp(1), SMOKE);
                bg.addState(new int[] { android.R.attr.state_focused }, f);
                bg.addState(new int[0], n);
                b[i].setBackground(bg);
                b[i].setTextColor(on ? PANEL : PAPER);
                b[i].setSelected(on);
            }
        };
        for (int i = 0; i < caps.length; i++) {
            final String v = String.valueOf(caps[i]);
            b[i] = text(v, 18, strong, PAPER);
            b[i].setGravity(Gravity.CENTER);
            b[i].setFocusable(true);
            b[i].setContentDescription(getString(R.string.fps_value, caps[i]));
            final boolean over60 = caps[i] > 60;
            b[i].setOnClickListener(x -> {
                GameSettings.put(userDir(this), GameSettings.FRAME_CAP, v);
                if (over60) GameSettings.put(userDir(this), GameSettings.IN_BETWEEN, "true");
                paint.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
            if (i > 0) lp.leftMargin = dp(8);
            seg.addView(b[i], lp);
        }
        paint.run();
        return seg;
    }

    /** The cap the game will use; 30 until it has settings of its own. */
    private String frameCap() {
        String v = GameSettings.get(userDir(this), GameSettings.FRAME_CAP);
        return v != null ? v : "30";
    }

    private LinearLayout languagePage() {
        LinearLayout p = subPage(R.string.row_language);
        String now = GameSettings.language(userDir(this));
        LinearLayout pair = null;
        for (int i = 0; i < GameSettings.CODES.length; i++) {
            if (i % 2 == 0) { pair = new LinearLayout(this); p.addView(pair); }
            final String code = GameSettings.CODES[i];
            boolean on = code.equals(now);
            TextView t = text(GameSettings.NAMES[i], 18, on ? strong : body, on ? BRASS : PAPER);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(dp(14), dp(8), dp(14), dp(8));
            t.setMinHeight(dp(56));                            // two lines when the phone has large letters
            t.setTextLocale(GameSettings.locale(code));
            t.setBackground(rowStates());
            t.setFocusable(true);
            t.setSelected(on);
            t.setOnClickListener(v -> {
                GameSettings.put(userDir(this), GameSettings.LANGUAGE, code);
                recreate();   // the menu changes language too
            });
            pair.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        return p;
    }

    /** One choice among several, a row each. Those from number `usable` on are shown but cannot be chosen on this device. */
    private void choices(LinearLayout p, int[] values, int[] labels, int[] helps, int current, int usable, java.util.function.IntConsumer chosen) {
        final RadioButton[] dots = new RadioButton[values.length];
        for (int i = 0; i < values.length; i++) {
            final int value = values[i], me = i;
            dots[i] = new RadioButton(this);
            dots[i].setButtonTintList(new ColorStateList(new int[][] { { android.R.attr.state_checked }, { } }, new int[] { BRASS, SMOKE }));
            dots[i].setClickable(false);
            dots[i].setFocusable(false);
            dots[i].setChecked(value == current);
            LinearLayout r = row(getString(labels[i]), getString(helps[i]), dots[i], v -> {
                chosen.accept(value);
                for (int k = 0; k < dots.length; k++) dots[k].setChecked(k == me);
            });
            if (i >= usable) {
                dots[i].setAlpha(0.4f);
                r.setOnClickListener(null);
                r.setClickable(false);
                r.setFocusable(false);
            }
            p.addView(r);
        }
    }

    /** How the game draws: 0 light, 1 smooth edges, 2 as on PC. */
    static int pictures(Context c) {
        int k = c.getSharedPreferences(PREFS, MODE_PRIVATE).getInt(PREF_PICTURES, 0);
        return k == 2 && !canPc(c) ? 1 : k < 0 || k > 2 ? 0 : k;
    }

    /** With the pictures of the PC the game takes 5.4 GB: only with 12 GB of memory, which Android reports as a bit over 11. */
    static boolean canPc(Context c) { return ramMb(c) >= 10800; }

    private static final int[] SIZES = { RenderSize.SMALLEST, RenderSize.SMALLER, RenderSize.LOWEST, RenderSize.LOW, RenderSize.STANDARD, RenderSize.FULL },
            SIZE_NAMES = { R.string.res_min, R.string.res_854, R.string.res_low, R.string.res_perf, R.string.res_std, R.string.res_full },
            SIZE_HELPS = { R.string.res_min_help, R.string.res_854_help, R.string.res_low_help, R.string.res_perf_help, R.string.res_std_help, R.string.res_full_help },
            DETAIL_NAMES = { R.string.pic_light, R.string.pic_smooth, R.string.pic_pc },
            DETAIL_HELPS = { R.string.pic_light_help, R.string.pic_smooth_help, R.string.pic_pc_help };

    /** The place in SIZES of the size chosen. */
    private static int sizeNow(SharedPreferences prefs) {
        int mode = getRenderMode(prefs), std = 0;
        for (int i = 0; i < SIZES.length; i++) { if (SIZES[i] == mode) return i; if (SIZES[i] == RenderSize.STANDARD) std = i; }
        return std;
    }

    private LinearLayout picturePage() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        LinearLayout p = subPage(R.string.row_picture);
        LinearLayout fps = row(getString(R.string.row_fps), getString(R.string.row_fps_help), null, null);
        ((LinearLayout) fps.getChildAt(0)).addView(fpsPicker(), below(8));      // up to four of them beside the words would leave no room for these
        p.addView(fps);
        p.addView(line());
        int size = sizeNow(prefs), detail = pictures(this);
        p.addView(row(getString(R.string.hdr_render_res), getString(SIZE_HELPS[size]), withArrow(text(getString(SIZE_NAMES[size]), 17, strong, BRASS)), v -> show(PAGE_SIZE)));
        p.addView(line());
        p.addView(row(getString(R.string.hdr_pictures), getString(DETAIL_HELPS[detail]), withArrow(text(getString(DETAIL_NAMES[detail]), 17, strong, BRASS)), v -> show(PAGE_DETAIL)));
        p.addView(line());
        p.addView(toggleRow(R.string.effects_label, getString(R.string.effects_help), prefs.getBoolean(PREF_EFFECTS, false), true, PREF_EFFECTS));
        p.addView(line());
        p.addView(toggleRow(R.string.weather_label, getString(R.string.weather_help), prefs.getBoolean(PREF_WEATHER, false), true, PREF_WEATHER));
        p.addView(note(getString(R.string.picture_slow)));      // about the two switches above it
        p.addView(line());
        p.addView(toggleRow(R.string.show_fps_label, getString(R.string.show_fps_help), prefs.getBoolean(PREF_SHOW_FPS, false), true, PREF_SHOW_FPS));
        return p;
    }

    private LinearLayout sizePage() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        LinearLayout p = subPage(R.string.hdr_render_res);
        choices(p, SIZES, SIZE_NAMES, SIZE_HELPS, getRenderMode(prefs), SIZES.length,
                mode -> prefs.edit().putInt(PREF_RENDER_MODE, mode).putBoolean(PREF_FULL_RES, mode == 2).apply());
        return p;
    }

    private LinearLayout detailPage() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        LinearLayout p = subPage(R.string.hdr_pictures);
        choices(p, new int[] { 0, 1, 2 }, DETAIL_NAMES, DETAIL_HELPS, pictures(this), canPc(this) ? 3 : 2,
                kind -> prefs.edit().putInt(PREF_PICTURES, kind).apply());
        return p;
    }

    private LinearLayout controlsPage() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        LinearLayout p = subPage(R.string.row_controls);
        p.addView(toggleRow(R.string.twice_label, getString(R.string.twice_help), prefs.getBoolean(PREF_TAP_TWICE, false), true, PREF_TAP_TWICE));
        p.addView(line());
        p.addView(toggleRow(R.string.touch_pill_label, getString(R.string.touch_help), prefs.getBoolean(PREF_TOUCH_PILL, true), true, PREF_TOUCH_PILL));
        p.addView(line());
        StringBuilder pad = new StringBuilder();
        for (int i = 0; i < 4; i++) if (DPad.action(prefs, i) != 0) pad.append(pad.length() > 0 ? " · " : "").append(getResources().getStringArray(R.array.dpad_actions)[DPad.action(prefs, i)]);
        p.addView(row(getString(R.string.dpad_label), pad.length() > 0 ? pad.toString() : getString(R.string.dpad_help), arrow(0), v -> show(PAGE_DPAD)));
        p.addView(line());
        p.addView(unfolds(R.string.gestures, R.string.gestures_help, getString(R.string.gestures_all)));
        return p;
    }

    /** What each direction of the D-pad does in your turn (DPad.java). */
    private LinearLayout dpadPage() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        LinearLayout p = subPage(R.string.dpad_label);
        p.addView(note(getString(R.string.dpad_more)));
        String[] ways = getResources().getStringArray(R.array.dpad_ways), acts = getResources().getStringArray(R.array.dpad_actions);
        for (int i = 0; i < 4; i++) {
            final int way = i;
            if (i > 0) p.addView(line());
            p.addView(row(ways[i], acts[DPad.action(prefs, i)], arrow(0), v ->
                ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(ways[way]).setNegativeButton(R.string.btn_cancel, null)
                    .setSingleChoiceItems(acts, DPad.action(prefs, way), (d, a) -> {
                        prefs.edit().putInt(DPad.PREFS[way], a).apply();
                        d.dismiss();
                        ((TextView) ((LinearLayout) ((LinearLayout) v).getChildAt(0)).getChildAt(1)).setText(acts[a]);
                    }))));
        }
        return p;
    }

    private LinearLayout savesPage() {
        LinearLayout p = subPage(R.string.row_saves);
        saveStatus = note("");
        p.addView(saveStatus);
        p.addView(buttons(button(R.string.btn_import_save, v -> pickSaveImport()), button(R.string.btn_export_save, v -> pickSaveExportSlot())));
        strays(p, p.getChildCount(), true);
        p.addView(row(getString(R.string.copies_title), getString(R.string.copies_help), arrow(0), v -> show(PAGE_COPIES)));
        p.addView(line());
        p.addView(unfolds(R.string.where_title, R.string.where_help, getString(R.string.save_where)));
        return p;
    }

    private LinearLayout appPage() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        LinearLayout p = subPage(R.string.row_app);
        p.addView(languageRow());
        p.addView(line());
        p.addView(toggleRow(R.string.row_direct, getString(R.string.row_direct_help), prefs.getBoolean(PREF_SKIP_MENU, false), true, PREF_SKIP_MENU));

        p.addView(heading(R.string.hdr_game_data));
        dataInfo = note("");
        p.addView(dataInfo);
        TextView again = button(R.string.btn_import_data, v -> pickFolder());
        if (BuildConfig.LAZY_JIT) clearJitBtn = button(R.string.btn_clear_jit, v -> clearJitCache());
        p.addView(clearJitBtn == null ? buttons(again) : buttons(again, clearJitBtn));
        if (BuildConfig.LAZY_JIT) p.addView(row(getString(R.string.get_title), getString(R.string.get_help), arrow(0), v -> openCopy()));
        if (clearJitBtn != null) p.addView(note(getString(R.string.clear_jit_help)));
        p.addView(unfolds(R.string.files_title, R.string.files_help, getString(R.string.help_footer, importDir(this).getAbsolutePath(),
                obbDir(this) != null ? obbDir(this).getAbsolutePath() : "Android/obb/" + getPackageName())));
        return p;
    }

    private LinearLayout helpPage() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        LinearLayout p = subPage(R.string.row_help);
        p.addView(toggleRow(R.string.perf_label, getString(R.string.perf_help), prefs.getBoolean(PREF_PERF, false), true, PREF_PERF));
        p.addView(buttons(button(R.string.btn_copy_log, v -> copyDiagnosticLog()), button(R.string.btn_export_log, v -> exportDiagnosticLog())));

        p.addView(heading(R.string.hdr_about));
        p.addView(note(getString(Origin.ours(this) ? R.string.origin_ours : R.string.origin_other)));
        p.addView(note(getString(R.string.about, BuildConfig.VERSION_NAME, BuildConfig.LAZY_JIT ? "Lazy JIT" : "AOT")));
        p.addView(row(getString(R.string.licenses_title), getString(R.string.licenses_help), arrow(0), v -> show(PAGE_LICENSES)));
        return p;
    }

    /** A row that opens under itself what does not fit in its line. */
    private View unfolds(int title, int help, String all) {
        LinearLayout box = column();
        TextView words = note(all);
        words.setVisibility(View.GONE);
        ImageView turn = arrow(90);
        box.addView(row(getString(title), getString(help), turn, v -> {
            boolean open = words.getVisibility() != View.VISIBLE;
            words.setVisibility(open ? View.VISIBLE : View.GONE);
            turn.setRotation(open ? 270 : 90);
            if (open) pages.post(() -> words.requestRectangleOnScreen(new Rect(0, 0, words.getWidth(), words.getHeight())));
        }));
        box.addView(words);
        return box;
    }

    /** What others wrote and is in the app, each with its license (assets/licenses.txt, made by tools/licenses.py). */
    private LinearLayout licensesPage() {
        LinearLayout p = subPage(R.string.licenses_title);
        p.addView(note(getString(R.string.licenses_note)));
        StringBuilder all = new StringBuilder();
        try (java.io.Reader r = new java.io.InputStreamReader(getAssets().open("licenses.txt"), java.nio.charset.StandardCharsets.UTF_8)) {
            char[] b = new char[8192];
            for (int n; (n = r.read(b)) > 0; ) all.append(b, 0, n);
        } catch (java.io.IOException e) { return p; }
        for (String one : all.toString().split("\f")) {
            String[] part = one.split("\n", 3);
            if (part.length < 3) continue;
            TextView[] words = { null };                          // only made if somebody wants to read it
            LinearLayout box = column();
            box.addView(row(part[0], part[1], null, v -> {
                if (words[0] == null) { words[0] = note(part[2]); words[0].setTextIsSelectable(true); box.addView(words[0]); }
                else words[0].setVisibility(words[0].getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            }));
            p.addView(box);
        }
        return p;
    }

    // ---------------------------------------------------------------- the Steam account

    private volatile int asking;                                // which of the sign-ins is the one on the screen; 0, none
    private static int asked;
    private void stopAsking() { if (asking != 0) { asking = 0; new Thread(() -> { try { SteamAccount.forget(); } catch (UnsatisfiedLinkError e) { /* then there is nothing to forget */ } }).start(); } }

    private LinearLayout steamPage() {
        LinearLayout p = subPage(R.string.row_steam);
        if (SteamAccount.in(this)) {
            int last = SteamAccount.last(this), n = SteamAccount.waiting(this);
            p.addView(row(SteamAccount.name(this), getString(last == SteamAccount.SIGN_IN_AGAIN ? R.string.steam_again : last == SteamAccount.NOT_OWNED ? R.string.steam_not_owned : R.string.steam_on), null, null));
            if (n > 0) p.addView(note(getResources().getQuantityString(R.plurals.steam_waiting, n, n)));
            int[] have = SteamAccount.count(this);
            p.addView(line());
            p.addView(row(getString(R.string.badges), have != null ? getString(R.string.badges_have, have[0], have[1]) : getString(R.string.badges_help), arrow(0), v -> show(PAGE_BADGES)));
            p.addView(line());
            p.addView(row(getString(R.string.cloud), getString(R.string.cloud_help), arrow(0), v -> show(PAGE_CLOUD)));
            p.addView(line());
            if (BuildConfig.LAZY_JIT) {
                p.addView(row(getString(R.string.get_title), getString(R.string.get_help), arrow(0), v -> openCopy()));
                p.addView(line());
            }
            p.addView(note(getString(R.string.steam_rules)));
            p.addView(buttons(button(R.string.steam_out, v -> modWork(x -> {
                System.loadLibrary("SDL3");
                System.loadLibrary("main");
                boolean told = SteamAccount.leave(getApplicationContext());
                return new Mods.Result(told, getString(told ? R.string.steam_out_done : R.string.steam_out_half));
            }))));
            return p;
        }
        p.addView(note(getString(R.string.steam_what)));
        p.addView(note(getString(R.string.steam_without)));
        p.addView(note(getString(R.string.steam_safe)));
        p.addView(buttons(button(R.string.steam_enter, v -> askSteam(p))));
        return p;
    }

    // ---- the saves in Steam's cloud: CloudSaves.java

    private int cloudTurn;
    private LinearLayout cloudPage() {
        LinearLayout p = subPage(R.string.cloud), in = column();
        p.addView(note(getString(R.string.cloud_note)));
        TextView how = note(getString(R.string.badges_asking));
        how.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        p.addView(how);
        p.addView(in);
        int me = ++cloudTurn;
        new Thread(() -> {
            CloudSaves.Answer a;
            try { System.loadLibrary("SDL3"); System.loadLibrary("main"); a = CloudSaves.look(getApplicationContext()); }
            catch (UnsatisfiedLinkError e) { a = new CloudSaves.Answer(); a.how = CloudSaves.FAILED; }
            SaveManager.Copy[] here = new SaveManager.Copy[3], there = new SaveManager.Copy[3];
            boolean[] same = new boolean[3];
            for (int k = 0; k < 3; k++) {
                File f = SaveManager.slotFile(userDir(this), k);
                if (f.isFile() && f.length() > 0) SaveManager.look(this, here[k] = new SaveManager.Copy(f, k, f.lastModified(), 0));
                if (a.slots[k] == null) continue;
                SaveManager.look(this, there[k] = new SaveManager.Copy(a.slots[k].file, k, a.slots[k].when, 0));
                try { same[k] = here[k] != null && CloudSaves.sha(SaveWhole.read(f)).equals(a.slots[k].sha); } catch (java.io.IOException e) { /* then they are two */ }
            }
            final CloudSaves.Answer got = a;
            ui.post(() -> {
                if (isDestroyed() || me != cloudTurn || page != PAGE_CLOUD) return;
                if (got.how != CloudSaves.OK) { how.setText(cloudWhy(got.how)); return; }
                boolean any = false;
                for (int k = 0; k < 3; k++) {
                    if (here[k] == null && there[k] == null) continue;
                    any = true;
                    in.addView(heading(getString(R.string.copies_slot, k + 1)));
                    in.addView(row(getString(R.string.cloud_there), there[k] == null ? getString(R.string.cloud_empty) : what(there[k]) + "\n" + when(there[k]), newest(there[k], here[k], same[k]), null));
                    in.addView(row(getString(R.string.cloud_here), here[k] == null ? getString(R.string.cloud_empty) : what(here[k]) + "\n" + when(here[k]), newest(here[k], there[k], same[k]), null));
                    if (same[k]) { in.addView(note(getString(R.string.cloud_same))); continue; }
                    final int slot = k;
                    TextView down = button(R.string.cloud_down, v -> cloudDown(slot, got.slots[slot], there[slot], here[slot])), up = button(R.string.cloud_up, v -> cloudUp(slot, got.slots[slot], here[slot], there[slot]));
                    for (TextView b : new TextView[] { down, up }) if (b == down ? there[k] == null || !there[k].readable() : here[k] == null || !here[k].readable()) { b.setEnabled(false); b.setFocusable(false); b.setAlpha(0.4f); }
                    in.addView(buttons(down, up));
                }
                if (any) how.setVisibility(View.GONE); else how.setText(R.string.cloud_none);
            });
        }, "cloud").start();
        return p;
    }

    // ---- the game, from Steam: SteamCopy.java

    private int copyTurn, copyFrom = PAGE_STEAM;
    private void openCopy() { if (page != PAGE_COPY) copyFrom = page == PAGE_APP ? PAGE_APP : SteamAccount.in(this) ? PAGE_STEAM : PAGE_MAIN; show(PAGE_COPY); }

    private LinearLayout copyPage() {
        LinearLayout p = subPage(R.string.get_title), in = column();
        p.addView(note(getString(R.string.get_note)));
        if (!SteamAccount.in(this)) {
            p.addView(note(getString(R.string.get_out)));
            p.addView(buttons(button(R.string.steam_enter, v -> show(PAGE_STEAM))));
            return p;
        }
        if (SteamCopy.job != null) { p.addView(note(getString(R.string.get_going))); return p; }
        TextView how = note(getString(R.string.badges_asking));
        how.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        p.addView(how);
        p.addView(in);
        int me = ++copyTurn;
        File dir = importDir(this);
        new Thread(() -> {
            SteamCopy.Offer o = SteamCopy.look(getApplicationContext());
            int n = o.orders == null ? 0 : o.orders.size();
            boolean[] has = new boolean[n];
            long[] comes = new long[n];
            String half = DepotCopy.halfway(dir);
            for (int k = 0; k < n; k++) { has[k] = DepotCopy.has(dir, o.orders.get(k)); comes[k] = has[k] ? 0 : DepotCopy.toDownload(dir, o.orders.get(k)); }
            ui.post(() -> {
                if (isDestroyed() || me != copyTurn || page != PAGE_COPY) return;
                if (o.how != SteamCopy.OK) { how.setText(copyWhy(o.how, null)); in.addView(buttons(button(R.string.lib_again, v -> show(PAGE_COPY)))); return; }
                how.setVisibility(View.GONE);
                for (int k = 0; k < n; k++) {
                    DepotCopy.Order one = o.orders.get(k);
                    boolean main = one.version.branch.equals("public"), started = !has[k] && one.version.id().equals(half);
                    String name = SteamCopy.name(one.version), title = getString(main ? R.string.get_main : one.version.branch.equals("beta") ? R.string.get_beta : R.string.get_other, one.version.branch) + (name != null ? " · " + name : "");
                    String help = getString(R.string.get_from, java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, getResources().getConfiguration().getLocales().get(0)).format(new java.util.Date(one.version.when * 1000)));
                    if (!has[k]) help += "\n" + getString(started ? R.string.get_left : R.string.get_size, size(comes[k]));
                    if (name == null) help += "\n" + getString(R.string.get_unknown);
                    final long bring = comes[k];
                    if (k > 0) in.addView(line());
                    in.addView(row(title, help, copyMark(has[k] ? R.string.get_here : started ? R.string.get_go_on : R.string.get_bring), has[k] ? null : v -> askCopy(one, title, bring)));
                }
                in.addView(note(getString(R.string.get_more)));
                if (half != null) in.addView(buttons(button(R.string.get_forget, v -> ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(R.string.get_forget_ask).setMessage(R.string.get_forget_text)
                        .setNegativeButton(R.string.btn_cancel, null).setPositiveButton(R.string.get_forget_yes, (d, w) -> { DepotCopy.forget(dir); show(PAGE_COPY); say(getString(R.string.get_forgotten), false); })))));
            });
        }, "steam-look").start();
        return p;
    }

    private String size(long n) { return size(this, n); }
    static String size(android.content.Context c, long n) { return n < 1000000000L ? c.getString(R.string.get_mb, n == 0 ? 0 : Math.max(1, n / 1000000)) : c.getString(R.string.get_gb, n / 1e9); }

    private TextView copyMark(int words) {
        TextView t = text(getString(words), 15, strong, words == R.string.get_here ? SMOKE : BRASS);
        t.setGravity(Gravity.END);
        t.setMaxWidth(dp(130));
        return t;
    }

    private void askCopy(DepotCopy.Order o, String title, long comes) {
        boolean first = !GameImporter.installed(gameDir(this));
        android.net.ConnectivityManager net = getSystemService(android.net.ConnectivityManager.class);
        boolean paid = false;
        try { paid = net.isActiveNetworkMetered(); } catch (SecurityException e) { /* then it is not said */ }
        ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(getString(R.string.get_ask, title)).setMessage((paid ? getString(R.string.get_paid) + "\n\n" : "") + getString(R.string.get_ask_size, size(comes))
                        + "\n\n" + getString(first ? R.string.get_ask_first : R.string.get_ask_more))
                .setNegativeButton(R.string.btn_cancel, null).setPositiveButton(R.string.get_bring, (d, w) -> withGameClosed(() -> {
                    if (modBusy || importer != null || Prepare.running() || SteamCopy.job != null) return;
                    try { if (!first) SaveManager.keepAll(userDir(this)); } catch (java.io.IOException e) { say(getString(R.string.cloud_error), true); return; }
                    SteamCopy.bring(getApplicationContext(), o);
                    follow();
                    show(PAGE_COPY);
                })));
    }

    /** What is being brought, on the left, whatever page is on the right; and what to do when it ends. */
    private boolean following;
    private void follow() {
        play.setEnabled(false);
        play.setAlpha(0.4f);
        importBtn.setVisibility(View.GONE);
        steamBtn.setVisibility(View.GONE);
        bar.setVisibility(View.VISIBLE);
        stopBtn.setVisibility(View.VISIBLE);
        stopBtn.setEnabled(true);
        stopBtn.setAlpha(1f);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (!following) { following = true; ui.post(this::followed); }
    }
    private void followed() {
        SteamCopy.Job j = SteamCopy.job;
        if (isDestroyed() || j == null) { following = false; return; }
        if (!j.over()) {
            long done, total, net; int stage;
            synchronized (j) { done = j.done; total = j.total; net = j.net; stage = j.stage; }
            boolean bringing = stage != DepotCopy.CHECKING && net < j.toCome;
            double part = done / (double) Math.max(1, total);                  // it also counts what was already here: not ahead of what the text says
            bar.setProgress((int) (1000 * (bringing ? Math.min(part, net / (double) j.toCome) : part)));
            double v = j.speed();
            say(stage == DepotCopy.CHECKING ? getString(R.string.get_checking) : !bringing ? getString(R.string.get_putting)
                    : getString(R.string.get_working, size(net), size(j.toCome)) + (v >= 0.1 ? getString(R.string.get_speed, v) : ""), false);
            ui.postDelayed(this::followed, 300);
            return;
        }
        SteamCopy.job = null;
        following = false;
        bar.setVisibility(View.GONE);
        stopBtn.setVisibility(View.GONE);
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        refresh();
        show(j.how == SteamCopy.OK ? PAGE_MAIN : page);
        if (j.how != SteamCopy.OK) say(copyWhy(j.how, j), j.how != SteamCopy.STOPPED);
        else if (Prepare.needed(this)) prepare(false);
        else say(getString(R.string.get_done), false);
    }

    private String copyWhy(int how, SteamCopy.Job j) {
        switch (how) {
            case SteamCopy.STOPPED: return getString(R.string.get_stopped);
            case SteamCopy.CUT: return getString(R.string.get_cut);
            case SteamCopy.NO_ROOM: return getString(R.string.imp_no_space, size(j.need), size(j.free));
            case SteamCopy.NOT_OWNED: return getString(R.string.get_not_owned);
            case SteamCopy.NO_NET: return getString(R.string.steam_no_net);
            case SteamCopy.SIGN_IN_AGAIN: return getString(R.string.steam_again);
            default: return getString(R.string.cloud_error);
        }
    }

    private String cloudWhy(int how) {
        return getString(how == CloudSaves.SIGN_IN_AGAIN ? R.string.steam_again : how == CloudSaves.NOT_OWNED ? R.string.steam_not_owned : how == CloudSaves.CHANGED ? R.string.cloud_changed
                : how == CloudSaves.NO_NET ? R.string.steam_no_net : R.string.cloud_error);
    }

    private View newest(SaveManager.Copy a, SaveManager.Copy b, boolean same) {
        if (same || a == null || b == null || a.when <= b.when) return null;
        TextView t = text(getString(R.string.cloud_newest), 13, body, BRASS);
        t.setGravity(Gravity.END);
        t.setMaxWidth(dp(130));
        return t;
    }

    /** What is lost with `gone`, first of all: a date alone deceives when an old copy has been brought back. */
    private String better(SaveManager.Copy gone, SaveManager.Copy comes, int where) {
        if (gone == null || comes == null) return "";
        boolean later = gone.when > comes.when, longer = gone.frames / 3600 > comes.frames / 3600;
        return !later && !longer ? "" : getString(later && longer ? R.string.cloud_loses_both : later ? R.string.cloud_loses_newer : R.string.cloud_loses_longer, getString(where)) + "\n\n";
    }

    private void cloudDown(int slot, CloudSaves.Save s, SaveManager.Copy c, SaveManager.Copy here) {
        ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(getString(R.string.cloud_down_ask, slot + 1)).setMessage(better(here, c, R.string.cloud_here) + getString(R.string.cloud_there) + ": " + what(c) + ", " + when(c)
                        + "\n" + getString(R.string.cloud_here) + ": " + (here == null ? getString(R.string.cloud_empty) : what(here) + ", " + when(here)) + "\n\n" + getString(R.string.cloud_down_more))
                .setNegativeButton(R.string.btn_cancel, null).setPositiveButton(R.string.cloud_down, (d, w) -> withGameClosed(() -> modWork(q -> {
                    SaveManager.Result r = SaveManager.fromCloud(this, s.file, userDir(this), slot);
                    return new Mods.Result(r.ok, r.message);
                }))));
    }

    /** Only one that the game of the PC can open: nothing of the mods', neither in the save nor on now. */
    private void cloudUp(int slot, CloudSaves.Save seen, SaveManager.Copy here, SaveManager.Copy there) {
        boolean mods = false;
        for (Mods.Mod m : Mods.all(this)) mods |= m.on();
        java.util.Set<String> rest = new java.util.TreeSet<>();
        try { mods |= !SaveCheck.needs(this, here.file, rest).isEmpty() || !rest.isEmpty(); } catch (java.io.IOException e) { say(getString(R.string.copy_bad), true); return; }
        if (mods) {
            ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(R.string.cloud_mods).setMessage(R.string.cloud_mods_more).setPositiveButton(R.string.cloud_understood, null));
            return;
        }
        ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(getString(R.string.cloud_up_ask, slot + 1))
                .setMessage(better(there, here, R.string.cloud_there) + getString(R.string.cloud_here) + ": " + what(here) + ", " + when(here) + "\n" + getString(R.string.cloud_there) + ": " + (there == null ? getString(R.string.cloud_empty) : what(there) + ", " + when(there))
                        + "\n\n" + getString(there == null ? R.string.cloud_up_new : R.string.cloud_up_more))
                .setNegativeButton(R.string.btn_cancel, null).setPositiveButton(R.string.cloud_up, (d, w) -> withGameClosed(() -> modWork(q -> {
                    try {
                        System.loadLibrary("SDL3");
                        System.loadLibrary("main");
                        int how = CloudSaves.send(getApplicationContext(), SaveWhole.read(here.file), slot, seen, userDir(this));
                        return new Mods.Result(how == CloudSaves.OK, how == CloudSaves.OK ? getString(R.string.cloud_up_done, slot + 1) : cloudWhy(how));
                    } catch (java.io.IOException | UnsatisfiedLinkError e) { return new Mods.Result(false, getString(R.string.cloud_error)); }
                }))));
    }

    // ---- the account's achievements

    private int badgesTab, badgesTurn;                          // all, those it has, those left; and which of the lists is the one on the screen
    private final java.util.Set<String> shown = new java.util.HashSet<>();      // hidden ones that the player has asked to see

    private LinearLayout badgesPage() {
        LinearLayout p = subPage(R.string.badges);
        if (!SteamAccount.in(this)) {
            p.addView(note(getString(R.string.badges_out)));
            p.addView(buttons(button(R.string.steam_enter, v -> show(PAGE_STEAM))));
            return p;
        }
        TextView how = note(getString(R.string.badges_asking));
        how.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout list = column();
        p.addView(how);
        p.addView(list);
        String l = getResources().getConfiguration().getLocales().get(0).getLanguage();
        int me = ++badgesTurn;
        new Thread(() -> {
            List<Badges.Badge> old = SteamAccount.badges(this, l);
            if (old != null) ui.post(() -> { if (me == badgesTurn && page == PAGE_BADGES) badges(list, old); });
            int s = SteamAccount.NO_NET;
            try { System.loadLibrary("SDL3"); System.loadLibrary("main"); s = SteamAccount.look(getApplicationContext()); }
            catch (UnsatisfiedLinkError e) { android.util.Log.w("MewDroid", "steam: " + e.getMessage()); }
            List<Badges.Badge> now = s == SteamAccount.OK ? SteamAccount.badges(this, l) : null;
            long day = SteamAccount.badgesDay(this);
            int was = s;
            ui.post(() -> {
                if (isDestroyed() || me != badgesTurn || page != PAGE_BADGES) return;
                if (now != null) { badges(list, now); how.setVisibility(View.GONE); return; }
                String why = getString(was == SteamAccount.SIGN_IN_AGAIN ? R.string.steam_again : was == SteamAccount.NOT_OWNED ? R.string.steam_not_owned : R.string.steam_no_net);
                how.setText(old == null ? why : why + " " + getString(R.string.badges_old, when(day)));
            });
        }, "badges").start();
        return p;
    }

    private void badges(LinearLayout list, List<Badges.Badge> all) {
        SteamAccount.counted(this, all);
        list.removeAllViews();
        int got = Badges.got(all), n = all.size();
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.BOTTOM);
        top.setPadding(dp(14), dp(2), dp(14), dp(6));
        top.addView(text(String.valueOf(got), 40, display, BRASS));
        TextView of = text(getString(R.string.badges_of, n), 17, strong, PAPER);
        of.setPadding(dp(8), 0, 0, dp(6));
        top.addView(of, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView part = text((got > 0 ? Math.max(1, got * 100 / n) : 0) + " %", 17, strong, SMOKE);
        part.setPadding(0, 0, 0, dp(6));
        top.addView(part);
        list.addView(top);
        View line = new View(this);
        line.setBackground(new Drawable() {
            private final Paint k = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(Canvas c) {
                Rect b = getBounds();
                float r = b.height() / 2f;
                k.setColor(LINE);
                c.drawRoundRect(b.left, b.top, b.right, b.bottom, r, r, k);
                k.setColor(BRASS);
                if (got > 0) c.drawRoundRect(b.left, b.top, b.left + Math.max(b.height(), b.width() * (float) got / n), b.bottom, r, r, k);
            }
            @Override public void setAlpha(int a) { }
            @Override public void setColorFilter(ColorFilter f) { }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        });
        line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10));
        lp.setMargins(dp(14), 0, dp(14), dp(10));
        list.addView(line, lp);
        LinearLayout tabs = new LinearLayout(this);
        tabs.setPadding(dp(14), 0, dp(14), dp(8));
        tabs.setBaselineAligned(false);
        LinearLayout rows = column();
        String[] names = { getString(R.string.badges_all), getString(R.string.badges_got), getString(R.string.badges_left) };
        int[] many = { n, got, n - got };
        TextView[] bs = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int k = i;
            bs[i] = text(names[i] + "  " + many[i], 15, strong, PAPER);
            bs[i].setGravity(Gravity.CENTER);
            bs[i].setMinHeight(dp(44));
            bs[i].setFocusable(true);
            bs[i].setOnClickListener(v -> { badgesTab = k; tabs(bs); rows(rows, all); });
            LinearLayout.LayoutParams t = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);  // as tall as each other
            if (i > 0) t.leftMargin = dp(8);
            tabs.addView(bs[i], t);
        }
        tabs(bs);
        list.addView(tabs);
        list.addView(rows);
        rows(rows, all);
    }

    private void tabs(TextView[] bs) {
        for (int i = 0; i < bs.length; i++) {
            boolean on = i == badgesTab;
            StateListDrawable d = new StateListDrawable();
            GradientDrawable f = shape(on ? BRASS : 0, 5), no = shape(on ? BRASS : 0, 5);
            f.setStroke(dp(2), PAPER);
            if (!on) no.setStroke(dp(1), SMOKE);
            d.addState(new int[] { android.R.attr.state_focused }, f);
            d.addState(new int[0], no);
            bs[i].setBackground(d);
            bs[i].setTextColor(on ? PANEL : PAPER);
            bs[i].setSelected(on);
        }
    }

    /** Some now, and the rest between one frame and the next: there are over three hundred. */
    private void rows(LinearLayout p, List<Badges.Badge> all) {
        p.removeAllViews();
        Object me = new Object();
        p.setTag(me);
        List<Badges.Badge> l = new ArrayList<>();
        for (Badges.Badge b : all) if (badgesTab == 0 || (b.got || b.waiting) == (badgesTab == 1)) l.add(b);
        if (l.isEmpty()) { p.addView(note(getString(badgesTab == 1 ? R.string.badges_none : R.string.badges_every))); return; }
        java.util.Iterator<Badges.Badge> i = l.iterator();
        java.text.DateFormat day = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, lang());
        new Runnable() {
            @Override public void run() {
                if (p.getTag() != me || isDestroyed() || page != PAGE_BADGES) return;
                for (int k = 0; k < 12 && i.hasNext(); k++) p.addView(badge(i.next(), day));
                if (i.hasNext()) ui.post(this);
            }
        }.run();
    }

    private View badge(Badges.Badge b, java.text.DateFormat day) {
        boolean have = b.got || b.waiting, secret = b.hidden && !have && !shown.contains(b.id);
        TextView when = text(b.got && b.when > 0 ? day.format(new java.util.Date(b.when * 1000)) : b.waiting ? getString(R.string.badges_waiting) : "", 13, body, have ? BRASS : SMOKE);
        when.setGravity(Gravity.END);
        when.setMaxWidth(dp(130));
        LinearLayout r = row(secret ? getString(R.string.badges_secret) : b.name, secret ? getString(R.string.badges_secret_tap) : b.words, when, null);
        if (!have) ((TextView) ((LinearLayout) r.getChildAt(0)).getChildAt(0)).setTextColor(SMOKE);
        ImageView pic = new ImageView(this);
        pic.setBackground(shape(DOOR, 5));
        pic.setClipToOutline(true);
        pic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(48), dp(48));
        lp.rightMargin = dp(14);
        r.addView(pic, 0, lp);
        r.setBackground(rowStates());
        r.setFocusable(true);
        if (secret) pic.setImageResource(R.drawable.ic_cup);
        else BadgePictures.into(pic, have ? b.picture : b.grey);
        if (secret) r.setOnClickListener(v -> {
            shown.add(b.id);
            LinearLayout p = (LinearLayout) v.getParent();
            int at = p.indexOfChild(v);
            boolean f = v.isFocused();
            View now = badge(b, day);
            p.removeViewAt(at);
            p.addView(now, at);
            if (f) now.requestFocus();
        });
        return r;
    }

    private void askSteam(LinearLayout p) {
        final int me = asking = ++asked;
        p.removeViews(1, p.getChildCount() - 1);
        ImageView code = new ImageView(this);
        code.setContentDescription(getString(R.string.steam_scan));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(190), dp(190));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.setMargins(0, dp(6), 0, dp(6));
        p.addView(code, lp);
        TextView words = note(getString(R.string.steam_asking));
        p.addView(words);
        TextView here = button(R.string.steam_same, null);
        View same = buttons(here);
        same.setVisibility(View.GONE);
        p.addView(same);
        new Thread(() -> {
            try {
                System.loadLibrary("SDL3");
                System.loadLibrary("main");
                String url = SteamAccount.begin(SteamAccount.device());
                int misses = 0;
                String fail = getString(R.string.steam_no_net);
                while (url != null && asking == me) {
                    if (!url.startsWith("https://s.team/")) { url = null; break; }         // only Steam's own
                    byte[] s = SteamAccount.squares(url);
                    final String now = url;
                    ui.post(() -> {
                        if (asking != me || s == null) return;
                        code.setImageDrawable(new Squares(s));
                        words.setText(R.string.steam_scan);
                        same.setVisibility(View.VISIBLE);
                        here.setOnClickListener(v -> { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(now))); } catch (android.content.ActivityNotFoundException e) { say(getString(R.string.steam_no_app), true); } });
                    });
                    String next = null;
                    while (next == null && asking == me) {
                        Thread.sleep(5000);
                        if (asking != me) return;
                        String[] r = SteamAccount.poll();
                        if (r[0].equals("in")) {
                            int how = SteamAccount.welcome(getApplicationContext(), r[1], r[2], r[3]);
                            String what = getString(how == SteamAccount.KEPT ? R.string.steam_done : how == SteamAccount.NOT_KEPT ? R.string.steam_cannot_keep : R.string.steam_no_game)
                                    + (how == SteamAccount.WITHOUT_GAME_UNTOLD ? " " + getString(R.string.steam_out_half) : "");
                            ui.post(() -> { if (isDestroyed()) return; asking = 0; if (how == SteamAccount.KEPT && !GameImporter.installed(gameDir(this))) openCopy(); else show(PAGE_STEAM); say(what, how != SteamAccount.KEPT); });
                            return;
                        }
                        if (r[0].equals("code")) next = r[1];
                        else if (r[0].equals("over")) next = SteamAccount.begin(SteamAccount.device());
                        misses = r[0].equals("none") ? misses + 1 : 0;
                        if (misses > 6 || (r[0].equals("over") && next == null)) break;
                    }
                    url = next;
                }
                if (asking == me) ui.post(() -> { if (!isDestroyed() && asking == me) { show(PAGE_STEAM); say(fail, true); } });
            } catch (InterruptedException e) { /* over */
            } catch (UnsatisfiedLinkError e) {
                android.util.Log.w("MewDroid", "steam: " + e.getMessage());
                ui.post(() -> { if (!isDestroyed() && asking == me) { show(PAGE_STEAM); say(getString(R.string.steam_no_net), true); } });
            }
        }, "steam-sign-in").start();
    }

    /** A QR code: dark on light with its margin, whatever the menu's colours are, or cameras do not see it. */
    private static final class Squares extends Drawable {
        private final byte[] m;
        private final int n;
        private final Paint ink = new Paint();
        Squares(byte[] m) { this.m = m; n = (int) Math.round(Math.sqrt(m.length)); }
        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            int s = Math.max(1, Math.min(b.width(), b.height()) / (n + 8)), x = b.left + (b.width() - s * n) / 2, y = b.top + (b.height() - s * n) / 2;
            ink.setColor(0xFFFFFFFF);
            c.drawRect(x - 4 * s, y - 4 * s, x + (n + 4) * s, y + (n + 4) * s, ink);
            ink.setColor(0xFF000000);
            for (int i = 0; i < m.length; i++) if (m[i] != 0) c.drawRect(x + i % n * s, y + i / n * s, x + (i % n + 1) * s, y + (i / n + 1) * s, ink);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ---------------------------------------------------------------- earlier saves

    /** The copies of the saves, by slot, each with what tells it from the others. */
    private LinearLayout copiesPage() {
        LinearLayout p = subPage(R.string.copies_title), in = column();
        p.addView(note(getString(R.string.copies_note)));
        p.addView(in);
        web.execute(() -> {
            java.util.List<SaveManager.Copy> l = SaveManager.copies(userDir(this));
            for (SaveManager.Copy c : l) SaveManager.look(this, c);
            ui.post(() -> {
                if (isDestroyed() || in.getParent() != p) return;
                in.removeAllViews();
                if (l.isEmpty()) in.addView(note(getString(R.string.copies_none)));
                for (int slot = 0; slot < SaveManager.SLOT_FILES.length; slot++) {
                    boolean first = true;
                    for (SaveManager.Copy c : l) {
                        if (c.slot != slot) continue;
                        if (first) in.addView(heading(getString(R.string.copies_slot, slot + 1)));
                        first = false;
                        LinearLayout r = row(when(c), what(c), arrow(0), v -> askReturn(c));
                        if (!c.readable()) { r.setOnClickListener(null); r.setClickable(false); r.setFocusable(false); r.setAlpha(0.5f); }
                        in.addView(r);
                    }
                }
            });
        });
        return p;
    }

    private static final String PREF_STRAYS = "strays_seen";
    private static String mark(File f) { return f.getPath() + "|" + f.length() + "|" + f.lastModified(); }

    /** A row for each save that is where the game does not look. In the first page, only until it has been touched once. */
    private void strays(LinearLayout p, int at, boolean seenToo) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        web.execute(() -> {
            java.util.Set<String> seen = prefs.getStringSet(PREF_STRAYS, java.util.Collections.emptySet());
            java.util.List<SaveManager.Copy> l = SaveManager.strays(getExternalFilesDir(null));
            l.removeIf(c -> !seenToo && seen.contains(mark(c.file)));
            for (SaveManager.Copy c : l) SaveManager.look(this, c);
            l.removeIf(c -> !c.readable());
            if (!l.isEmpty()) ui.post(() -> {
                if (isDestroyed()) return;
                int k = at;
                for (SaveManager.Copy c : l) {
                    p.addView(row(getString(R.string.stray_title, c.file.getName()), what(c) + "\n" + getString(R.string.stray_help), arrow(0), v -> {
                        java.util.Set<String> now = new java.util.HashSet<>(prefs.getStringSet(PREF_STRAYS, java.util.Collections.emptySet()));
                        now.add(mark(c.file));
                        prefs.edit().putStringSet(PREF_STRAYS, now).apply();
                        askImportSlotAndRun(Uri.fromFile(c.file));
                    }), k++);
                    if (!seenToo) p.addView(line(), k++);
                }
            });
        });
    }

    private java.util.Locale lang() { return getResources().getConfiguration().getLocales().get(0); }
    private String when(SaveManager.Copy c) { return when(c.when); }
    private String when(long ms) {
        java.util.Locale l = lang();                        // the app's: Android would write it in the device's
        java.util.Calendar then = java.util.Calendar.getInstance(), now = java.util.Calendar.getInstance();
        then.setTimeInMillis(ms);
        String k = then.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) ? "EEEdMMM" : "EEEdMMMy";
        return new java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(l, k + (android.text.format.DateFormat.is24HourFormat(this) ? "Hm" : "hma")), l).format(then.getTime());
    }

    private String what(SaveManager.Copy c) {
        if (!c.readable()) return getString(R.string.copy_bad);
        String s = getString(R.string.copy_what, c.day, c.percent, c.frames / 216000, c.frames / 3600 % 60);
        if (c.away) s += " · " + getString(R.string.copy_away);
        return c.why == 0 ? s : s + " · " + getString(c.why);
    }

    private void askReturn(SaveManager.Copy c) {
        ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(getString(R.string.copy_ask, c.slot + 1, when(c)))
                .setMessage(what(c) + "\n\n" + getString(R.string.copy_ask_more)).setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.copy_yes, (d, w) -> withGameClosed(() -> new Thread(() -> {
                    SaveManager.Result r = SaveManager.restore(this, c, userDir(this));
                    ui.post(() -> { if (isDestroyed()) return; if (page == PAGE_COPIES) show(PAGE_COPIES); say(r.message, !r.ok); });
                }, "save-return").start())));
    }

    /** The game keeps the save it opened in memory and would write it over whatever is put in its place. */
    private void withGameClosed(Runnable then) {
        java.util.List<Integer> open = new java.util.ArrayList<>();
        java.util.List<android.app.ActivityManager.RunningAppProcessInfo> l = getSystemService(android.app.ActivityManager.class).getRunningAppProcesses();
        if (l != null) for (android.app.ActivityManager.RunningAppProcessInfo q : l) if (q.processName.endsWith(":game")) open.add(q.pid);
        if (open.isEmpty()) { then.run(); return; }
        ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(R.string.close_game).setMessage(R.string.close_game_more).setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.close_game_yes, (d, w) -> {
                    for (int pid : open) android.os.Process.killProcess(pid);
                    ui.postDelayed(then, 400);
                }));
    }

    // ---------------------------------------------------------------- mods

    /** A switch that only shows: the whole row is what is touched. */
    private Switch modSwitch(boolean on) {
        Switch s = new Switch(this);
        s.setChecked(on);
        s.setClickable(false);
        s.setFocusable(false);
        s.setThumbTintList(new ColorStateList(new int[][] { { android.R.attr.state_checked }, { } }, new int[] { BRASS, SMOKE }));
        s.setTrackTintList(new ColorStateList(new int[][] { { android.R.attr.state_checked }, { } }, new int[] { BRASS_DARK, LINE }));
        return s;
    }

    private LinearLayout modsPage() {
        LinearLayout p = subPage(R.string.row_mods);
        java.util.List<Mods.Mod> mods = new java.util.ArrayList<>(Mods.all(this));
        mods.removeIf(m -> OwnMods.is(Mods.folder(this), m.dir));     // those have their page
        if (OwnMods.here(Mods.own(this))) p.addView(row(getString(R.string.own_title), getString(R.string.own_help), arrow(0), v -> show(PAGE_OWN)));
        p.addView(row(getString(R.string.lib_title), getString(R.string.lib_help), arrow(0), v -> show(PAGE_LIBRARY)));
        p.addView(row("Nexus Mods", getString(R.string.nexus_help), arrow(0), v -> { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(NEXUS))); } catch (android.content.ActivityNotFoundException e) { say(NEXUS, false); } }));
        for (Mods.Mod m : mods) {
            Switch s = modSwitch(m.on());
            p.addView(row(m.name, null, s, v -> { if (modBusy) return; if (Mods.turn(m, !m.on())) s.setChecked(m.on()); else say(getString(R.string.mod_stays, m.name), true); }));
        }
        p.addView(note(getString(mods.isEmpty() ? R.string.mods_empty : R.string.mods_saves)));
        if (!mods.isEmpty()) p.addView(row(getString(R.string.mods_remove), getString(R.string.mods_remove_help), arrow(0), v -> askRemove(mods)));
        p.addView(buttons(button(R.string.btn_add_zip, v -> { if (!modBusy) startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK_MOD_ZIP); })));
        return p;
    }

    private static final int[][] OWN = {                  // as in OwnMods.ALL
        { R.string.own_hacker, R.string.own_hacker_help }, { R.string.own_grandmaster, R.string.own_grandmaster_help }, { R.string.own_chef, R.string.own_chef_help },
        { R.string.own_handyman, R.string.own_handyman_help }, { R.string.own_bomber, R.string.own_bomber_help } };

    /** What espi0207 has made for the game: the new classes, that come in the app. */
    private LinearLayout ownPage() {
        LinearLayout p = subPage(R.string.own_title);
        p.addView(heading(R.string.own_classes));
        p.addView(note(getString(R.string.own_how)));
        for (int i = 0; i < OwnMods.ALL.length; i++) {
            String id = OwnMods.ALL[i], name = getString(OWN[i][0]);
            Switch s = modSwitch(OwnMods.on(Mods.folder(this), id));
            LinearLayout r = row(name, getString(OWN[i][1]), s, v -> {
                if (modBusy) return;
                if (!s.isChecked()) { modWork(q -> Mods.own(this, id, name, true, q)); return; }
                askOff(id, name);
            });
            ImageView pic = new ImageView(this);
            pic.setScaleType(ImageView.ScaleType.FIT_CENTER);
            try (java.io.InputStream in = getAssets().open("own/" + id + ".png")) { pic.setImageBitmap(android.graphics.BitmapFactory.decodeStream(in)); }
            catch (java.io.IOException e) { android.util.Log.w("MewDroid", "picture: " + e); }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(56), dp(56));
            lp.rightMargin = dp(14);
            r.addView(pic, 0, lp);
            p.addView(r);
        }
        p.addView(note(getString(R.string.own_rights)));
        return p;
    }

    /** Off, at once if no save has the class. If one has it, it goes out of the save too: without its class the game would close in the middle of an adventure. */
    private void askOff(String id, String name) {
        StringBuilder in = new StringBuilder();
        for (java.util.Map.Entry<Integer, java.util.Set<String>> e : SaveCheck.slots(this, null).entrySet())
            if (e.getValue().contains(id)) in.append(in.length() > 0 ? ", " : "").append(e.getKey() + 1);
        if (in.length() == 0) { withGameClosed(() -> modWork(q -> Mods.own(this, id, name, false, q))); return; }
        ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(name).setMessage(getString(R.string.own_off, in)).setNegativeButton(R.string.own_off_no, null)
                .setPositiveButton(R.string.own_off_yes, (d, w) -> withGameClosed(() -> modWork(q -> Mods.ownOut(this, id, name, q)))));
    }

    /** The classes in the saves that are not in the game now: ours, and in `others` those of other people's mods. */
    private java.util.Set<String> classesMissing(java.util.Set<String> others) {
        java.util.Set<String> need = new java.util.TreeSet<>(), rest = new java.util.TreeSet<>();
        for (java.util.Set<String> s : SaveCheck.slots(this, rest).values()) need.addAll(s);
        need.removeIf(id -> OwnMods.on(Mods.folder(this), id));
        if (others != null) { rest.removeAll(SaveCheck.brought(Mods.all(this))); others.addAll(rest); }
        return need;
    }

    private void askRemove(java.util.List<Mods.Mod> mods) {
        if (modBusy) return;
        String[] names = new String[mods.size()];
        for (int i = 0; i < names.length; i++) names[i] = mods.get(i).name;
        ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(R.string.mods_remove).setNegativeButton(R.string.btn_cancel, null).setItems(names, (d, i) ->
                ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(names[i]).setMessage(R.string.mods_remove_sure).setNegativeButton(R.string.btn_cancel, null)
                        .setPositiveButton(R.string.mods_remove_yes, (e, w) -> modWork(q -> Mods.remove(this, mods.get(i)))))));
    }

    private static final String NEXUS = "https://www.nexusmods.com/games/mewgenics/mods";
    private static boolean modBusy;                       // it outlives a rotation
    private interface ModWork { Mods.Result run(Mods.Progress p); }

    private void modWork(ModWork w) {
        if (modBusy || Prepare.running() || SteamCopy.job != null) return;
        modBusy = true;
        play.setEnabled(false);
        play.setAlpha(0.4f);
        bar.setProgress(0);
        bar.setVisibility(View.VISIBLE);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        new Thread(() -> {
            long[] last = { 0 };
            Mods.Result r = w.run((name, pct) -> {
                long now = System.currentTimeMillis();
                if (now - last[0] < 150) return;
                last[0] = now;
                ui.post(() -> { bar.setProgress(pct * 10); say(getString(R.string.mod_working, name, pct), false); });
            });
            ui.post(() -> {
                modBusy = false;
                if (isDestroyed()) return;
                bar.setVisibility(View.GONE);
                getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                refresh();
                show(page);
                say(r.message, !r.ok);
                if (r.pack != null) askWhich(r.pack);
            });
        }, "mods").start();
    }

    private static java.util.List<ModLibrary.Item> shelf;                // as it came the last time, while the menu lives
    private static long shelfAt;
    private boolean looking;
    private final java.util.concurrent.ExecutorService web = java.util.concurrent.Executors.newFixedThreadPool(3);

    @Override protected void onDestroy() { getSystemService(android.hardware.display.DisplayManager.class).unregisterDisplayListener(screens); stopAsking(); web.shutdownNow(); super.onDestroy(); }

    /** What there is on GameBanana for this game, each with its picture and its author. */
    private LinearLayout libraryPage() {
        LinearLayout p = subPage(R.string.lib_title), in = column();
        p.addView(note(getString(R.string.lib_from)));
        p.addView(in);
        if (shelf != null && System.currentTimeMillis() - shelfAt < 15 * 60000L) { fill(in, shelf); return p; }
        in.addView(note(getString(R.string.lib_loading)));
        web.execute(() -> {
            java.util.List<ModLibrary.Item> l = null;
            try { l = ModLibrary.list(); } catch (java.io.IOException | org.json.JSONException | RuntimeException e) { android.util.Log.w("MewDroid", "library: " + e); }
            final java.util.List<ModLibrary.Item> got = l;
            ui.post(() -> {
                if (isDestroyed() || in.getParent() != p) return;
                in.removeAllViews();
                if (got != null) { shelf = got; shelfAt = System.currentTimeMillis(); }
                if (got == null) { in.addView(note(getString(R.string.mod_no_net))); in.addView(buttons(button(R.string.lib_again, v -> show(PAGE_LIBRARY)))); }
                else if (got.isEmpty()) in.addView(note(getString(R.string.lib_empty)));
                else fill(in, got);
            });
        });
        return p;
    }

    private void fill(LinearLayout in, java.util.List<ModLibrary.Item> items) {
        java.util.Set<String> have = new java.util.HashSet<>();
        for (Mods.Mod m : Mods.all(this)) have.add(m.mark());
        for (ModLibrary.Item x : items) {
            boolean mine = have.contains("gb" + x.id);
            LinearLayout r = row(x.name, x.author.isEmpty() ? null : getString(R.string.lib_by, x.author), mine ? withArrow(text(getString(R.string.lib_have), 15, strong, BRASS)) : arrow(0), v -> askMod(x, mine));
            android.widget.ImageView pic = new android.widget.ImageView(this);
            pic.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            pic.setBackground(shape(LINE, 6));
            pic.setClipToOutline(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(64), dp(48));
            lp.rightMargin = dp(14);
            r.addView(pic, 0, lp);
            in.addView(r);
            web.execute(() -> { android.graphics.Bitmap b = isDestroyed() ? null : ModLibrary.picture(x); if (b != null) ui.post(() -> pic.setImageBitmap(b)); });
        }
    }

    private void askMod(ModLibrary.Item x, boolean mine) {
        if (modBusy || looking) return;
        looking = true;
        say(getString(R.string.lib_loading), false);
        web.execute(() -> {
            ModLibrary.Offer o = null;
            try { o = ModLibrary.offer(x); } catch (java.io.IOException | org.json.JSONException | RuntimeException e) { android.util.Log.w("MewDroid", "library: " + e); }
            final ModLibrary.Offer got = o;
            ui.post(() -> {
                looking = false;
                if (isDestroyed() || page != PAGE_LIBRARY) return;
                say(got == null ? getString(R.string.mod_no_net) : "", got == null);
                if (got == null) return;
                String what = (got.text.isEmpty() ? "" : got.text + "\n\n") + (got.file != null ? getString(R.string.lib_what, x.author, android.text.format.Formatter.formatShortFileSize(this, got.size)) : getString(got.otherKind ? R.string.lib_other_kind : R.string.lib_none));
                AlertDialog.Builder b = new AlertDialog.Builder(this, Dress.PLAIN).setTitle(x.name).setMessage(what)
                        .setNegativeButton(R.string.btn_cancel, null)
                        .setNeutralButton(R.string.lib_page, (d, w) -> { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(x.page))); } catch (android.content.ActivityNotFoundException e) { say(x.page, false); } });
                if (got.file != null) b.setPositiveButton(mine ? R.string.lib_update : R.string.lib_install, (d, w) -> modWork(q -> Mods.fromLibrary(this, x, got, q)));
                ask(b);
            });
        });
    }

    // ---------------------------------------------------------------- pieces

    /** A question, dressed like the rest of the menu. */
    private AlertDialog ask(AlertDialog.Builder b) {
        Dress.Look k = new Dress.Look();
        k.title = display; k.strong = strong; k.body = body; k.round = 8;
        k.back = PANEL; k.line = LINE; k.words = PAPER; k.soft = SMOKE; k.call = BRASS; k.onCall = PANEL;
        return Dress.on(b.show(), k);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    /** A page with its name on top; the name goes back. */
    private LinearLayout subPage(int title) {
        LinearLayout p = column();
        p.setPadding(dp(10), dp(8), dp(10), dp(20));
        LinearLayout back = new LinearLayout(this);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(dp(10), 0, dp(14), 0);
        back.setBackground(rowStates());
        back.setFocusable(true);
        back.setContentDescription(getString(R.string.back_from, getString(title)));
        back.setOnClickListener(v -> show(above(page), true));
        back.addView(arrow(180));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(8);
        back.addView(text(getString(title), 24, display, PAPER), lp);
        p.addView(back, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(56)));
        return p;
    }

    private LinearLayout row(String title, String help, View control, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(60));
        r.setPadding(dp(14), dp(9), dp(14), dp(9));
        LinearLayout words = column();
        words.addView(text(title, 17, strong, PAPER));
        if (help != null) words.addView(text(help, 13, body, SMOKE));
        r.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(18);
        if (control != null) r.addView(control, lp);
        if (click != null) {
            r.setBackground(rowStates());
            r.setFocusable(true);
            r.setOnClickListener(click);
        }
        return r;
    }

    private View toggleRow(int title, String help, boolean on, boolean enabled, String pref) {
        Switch s = new Switch(this);
        int[][] st = { { android.R.attr.state_checked }, { } };
        s.setThumbTintList(new ColorStateList(st, new int[] { BRASS, SMOKE }));
        s.setTrackTintList(new ColorStateList(st, new int[] { BRASS_DARK, 0xFF4F7A71 }));
        s.setChecked(on);
        s.setClickable(false);
        s.setFocusable(false);
        LinearLayout r = row(getString(title), help, s, v -> {
            s.toggle();
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(pref, s.isChecked()).apply();
        });
        if (!enabled) {
            s.setEnabled(false);
            s.setAlpha(0.4f);
            r.setOnClickListener(null);
            r.setClickable(false);
            r.setFocusable(false);
        }
        return r;
    }

    private View withArrow(TextView value) {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.addView(value);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(20), dp(20));
        lp.leftMargin = dp(6);
        l.addView(arrow(0), lp);
        return l;
    }

    private ImageView arrow(int turn) {
        ImageView i = new ImageView(this);
        i.setImageResource(R.drawable.ic_flecha);
        i.setRotation(turn);
        return i;
    }

    private View line() {
        View v = new View(this);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.setMargins(dp(14), 0, dp(14), 0);
        v.setLayoutParams(lp);
        return v;
    }

    private TextView heading(int s) { return heading(getString(s)); }

    private TextView heading(String s) {
        TextView t = text(s, 19, display, BRASS);
        t.setPadding(dp(14), dp(24), dp(14), dp(4));
        t.setAccessibilityHeading(true);
        return t;
    }

    private TextView note(String s) {
        TextView t = text(s, 13, body, SMOKE);
        t.setPadding(dp(14), dp(4), dp(14), dp(6));
        return t;
    }

    private TextView button(int label, View.OnClickListener click) {
        TextView t = text(getString(label), 15, strong, PAPER);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        t.setPadding(dp(16), dp(6), dp(16), dp(6));
        StateListDrawable bg = new StateListDrawable();
        GradientDrawable pr = shape(LINE, 5), fo = shape(0, 5), no = shape(0, 5);
        pr.setStroke(dp(1), SMOKE);
        fo.setStroke(dp(2), BRASS);
        no.setStroke(dp(1), SMOKE);
        bg.addState(new int[] { android.R.attr.state_pressed }, pr);
        bg.addState(new int[] { android.R.attr.state_focused }, fo);
        bg.addState(new int[0], no);
        t.setBackground(bg);
        t.setFocusable(true);
        t.setOnClickListener(click);
        return t;
    }

    /** Side by side, all as tall as the tallest one now: a page that was first measured upright kept that height, and their lower edge was cut. */
    private static final class Even extends LinearLayout {
        Even(Context c) { super(c); setBaselineAligned(false); }
        @Override protected void onMeasure(int w, int h) {
            super.onMeasure(w, h);
            int tall = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                v.measure(MeasureSpec.makeMeasureSpec(v.getMeasuredWidth(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                tall = Math.max(tall, v.getMeasuredHeight());
            }
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(tall + getPaddingTop() + getPaddingBottom(), MeasureSpec.EXACTLY));
        }
    }
    private View buttons(TextView... bs) {
        LinearLayout l = new Even(this);
        l.setPadding(dp(14), dp(6), dp(14), dp(6));
        for (int i = 0; i < bs.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (i > 0) lp.leftMargin = dp(10);
            l.addView(bs[i], lp);
        }
        return l;
    }

    private TextView text(String s, float sp, Typeface tf, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(tf);
        t.setTextColor(color);
        return t;
    }

    private Typeface font(String axes) {
        Typeface t = new Typeface.Builder(getAssets(), "fonts/BricolageGrotesque.ttf")
                .setFontVariationSettings(axes).setFallback("sans-serif").build();
        return t != null ? t : Typeface.DEFAULT;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private StateListDrawable rowStates() {
        StateListDrawable s = new StateListDrawable();
        GradientDrawable f = shape(0, 5);
        f.setStroke(dp(2), BRASS);
        s.addState(new int[] { android.R.attr.state_pressed }, shape(LINE, 5));
        s.addState(new int[] { android.R.attr.state_focused }, f);
        return s;
    }

    private LinearLayout.LayoutParams below(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(top);
        return lp;
    }

    private LinearLayout.LayoutParams wrap(int top) {
        LinearLayout.LayoutParams lp = below(top);
        lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
        return lp;
    }

    /** The door's boards: a dark joint and the light on its edge. The joints frame the text, they never cross it. */
    private static final class Planks extends Drawable {
        private final Paint p = new Paint();
        private final int edge, thin;
        Planks(int edge, int thin) { this.edge = edge; this.thin = Math.max(1, thin); }
        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            c.drawColor(DOOR);
            for (int x : new int[] { b.left + edge, b.left + Math.round(b.width() * 0.42f) - edge }) {
                p.setColor(0x38000000);
                c.drawRect(x, b.top, x + thin, b.bottom, p);
                p.setColor(0x12FFFFFF);
                c.drawRect(x + thin, b.top, x + 2 * thin, b.bottom, p);
            }
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /** Play's brass plate, screwed to the door. */
    private final class Plate extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color, ring;
        Plate(int color, int ring) { this.color = color; this.ring = ring; }
        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float r = dp(6);
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            c.drawRoundRect(b.left, b.top, b.right, b.bottom, r, r, p);
            float in = dp(13), s = dp(4), cy = b.exactCenterY();
            for (float cx : new float[] { b.left + in, b.right - in }) {
                p.setColor(BRASS_DARK == color ? 0xFF8C6724 : BRASS_DARK);
                c.drawCircle(cx, cy, s, p);
                p.setColor(PANEL);
                p.setStrokeWidth(dp(1));
                c.drawLine(cx - s * 0.6f, cy - s * 0.6f, cx + s * 0.6f, cy + s * 0.6f, p);
            }
            if (ring != 0) {
                float w = dp(3);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w);
                p.setColor(ring);
                c.drawRoundRect(b.left + w / 2, b.top + w / 2, b.right - w / 2, b.bottom - w / 2, r, r, p);
            }
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    @Override protected void onResume() {
        super.onResume();
        if (Prepare.running()) prepare(playWhenReady);
        else if (play != null && importer == null) refresh();
    }

    @Override protected void onPause() {
        super.onPause();
        closed = null;
        ui.removeCallbacks(watchPrepare);
    }

    private static boolean playWhenReady;      // Play was pressed: open the game when the translation ends

    /** Translate the game (once per game version), showing how far it is. */
    private void prepare(boolean thenPlay) {
        playWhenReady = thenPlay;
        Prepare.start(this);
        play.setEnabled(false);
        play.setAlpha(0.4f);
        importBtn.setVisibility(View.GONE);
        bar.setProgress(Prepare.progress());
        bar.setVisibility(View.VISIBLE);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ui.removeCallbacks(watchPrepare);
        ui.post(watchPrepare);
    }

    private final Runnable watchPrepare = new Runnable() {
        @Override public void run() {
            if (Prepare.running()) {
                int p = Prepare.progress();
                bar.setProgress(p);
                say(getString(R.string.status_preparing, p / 10), false);
                ui.postDelayed(this, 250);
                return;
            }
            bar.setVisibility(View.GONE);
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            boolean ok = Boolean.TRUE.equals(Prepare.takeResult());
            refresh();
            if (!ok) say(getString(R.string.status_prepare_failed), true);
            else if (playWhenReady) play();
            else { say(getString(R.string.status_ready), false); play.requestFocus(); }
            playWhenReady = false;
        }
    };

    private long jitCacheBytes() {
        File cacheDir = new File(userDir(this), "jit_cache");
        long total = 0;
        File[] cf = cacheDir.listFiles();
        if (cf != null) for (File f : cf) if (f.isFile()) total += f.length();
        return total;
    }

    private void clearJitCache() {
        File cacheDir = new File(userDir(this), "jit_cache");
        int removed = 0;
        File[] cf = cacheDir.listFiles();
        if (cf != null) for (File f : cf) if (f.isFile() && f.delete()) removed++;
        refresh();
        say(getString(R.string.status_jit_cleared, removed), false);
    }

    /** A line under Play: only problems and the result of what was just done. */
    private void say(String msg, boolean alert) {
        status.setText(msg);
        status.setTextColor(alert ? ALERT : SMOKE);
        status.setVisibility(msg == null || msg.isEmpty() ? View.GONE : View.VISIBLE);
        roomForStatus();
    }

    private void refresh() {
        if (SteamCopy.job != null) { follow(); return; }
        boolean ok = GameImporter.installed(gameDir(this));
        play.setEnabled(ok);
        play.setAlpha(ok ? 1f : 0.4f);
        play.setVisibility(ok ? View.VISIBLE : View.GONE);        // with nothing to play yet, its place goes to Import: on a phone both did not fit
        importBtn.setVisibility(ok ? View.GONE : View.VISIBLE);
        steamBtn.setVisibility(ok || !BuildConfig.LAZY_JIT ? View.GONE : View.VISIBLE);
        roomForStatus();
        if (!ok) say(tightMemory() ? getString(R.string.memory_short, ramGb()) : getString(R.string.status_no_data), true);
        else {
            String note = howItClosed();
            if (note != null) closed = note;                  // the menu refreshes twice as it opens: it stays until it is left
            say(closed, closed != null);
        }
        refreshInfo();
    }

    /** What the pages of the saves and of the app say about them. */
    private void refreshInfo() {
        if (saveStatus != null) saveStatus.setText(SaveManager.allSlotsSummary(this, userDir(this)));
        long cache = BuildConfig.LAZY_JIT ? jitCacheBytes() : 0;
        if (clearJitBtn != null) { clearJitBtn.setEnabled(cache > 0); clearJitBtn.setAlpha(cache > 0 ? 1f : 0.4f); }
        if (dataInfo == null) return;
        if (!GameImporter.installed(gameDir(this))) { dataInfo.setText(R.string.status_no_data); return; }
        String msg = getString(R.string.status_data_found, new File(gameDir(this), "resources.gpak").length() / 1e9,
                getString(gameDir(this).equals(importDir(this)) ? R.string.source_imported : R.string.source_plum_hub));
        if (BuildConfig.LAZY_JIT) msg += "\n" + (cache > 0 ? getString(R.string.status_jit_cache_ready, cache / 1e6) : getString(R.string.status_jit_first_run));
        dataInfo.setText(msg);
    }

    /** What to say about the last game, if it did not close by itself. Android may kill this menu along with the game when
     *  memory runs out, so when it started is kept on disk, and Android itself tells how it ended. */
    private String howItClosed() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        long since = prefs.getLong(PREF_GAME_SINCE, 0);
        boolean here = gameLaunched;                          // this same menu opened it
        gameLaunched = false;
        if (since == 0) return null;
        boolean told = false;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            for (android.app.ApplicationExitInfo e : am.getHistoricalProcessExitReasons(null, 0, 0)) {   // newest first
                if (e.getTimestamp() < since || !e.getProcessName().endsWith(":game")) continue;
                told = true;
                prefs.edit().remove(PREF_GAME_SINCE).apply();
                int why = e.getReason();
                boolean inFront = e.getImportance() <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE;
                boolean memory = why == android.app.ApplicationExitInfo.REASON_LOW_MEMORY
                        || why == android.app.ApplicationExitInfo.REASON_SIGNALED && e.getStatus() == 9
                           && !android.app.ActivityManager.isLowMemoryKillReportSupported();
                if (memory) return !inFront ? null : tightMemory() ? getString(R.string.closed_memory_short, ramGb()) : getString(R.string.closed_memory);
                here |= why == android.app.ApplicationExitInfo.REASON_CRASH || why == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE;
                break;
            }
        }
        if (!told && !here && !askedAgain) {                  // Android writes it down a moment after the menu is back
            askedAgain = true;
            ui.postDelayed(() -> { if (!isDestroyed() && play != null && importer == null && !Prepare.running()) refresh(); }, 1500);
            return null;
        }
        prefs.edit().remove(PREF_GAME_SINCE).apply();
        return here ? readCrashHint(new File(userDir(this), "runtime.log")) : null;
    }
    private ImageView mark;
    private String closed;
    private boolean askedAgain;

    /** The game alone takes some 3 GB while it loads: of the phones sold with 6 GB, some hold it and on others Android closes it. */
    private boolean tightMemory() { return ramMb(this) < 6500; }

    /** The memory on the phone's box: Android counts a little less. */
    private int ramGb() { return (int) (ramMb(this) / 1024) + 1; }

    private String readCrashHint(File log) {
        if (!log.isFile() || log.length() == 0) return null;
        try (java.io.RandomAccessFile rf = new java.io.RandomAccessFile(log, "r")) {
            long len = rf.length();
            long start = Math.max(0, len - 8192);
            rf.seek(start);
            byte[] buf = new byte[(int) (len - start)];
            rf.readFully(buf);
            String tail = new String(buf, java.nio.charset.StandardCharsets.UTF_8);
            if (tail.contains("[android] exit 0") || tail.contains("[proc] ExitProcess(0)")) return null;
            String[] lines = tail.split("\n");
            for (int i = lines.length - 1; i >= 0; i--) {
                String l = lines[i].trim();
                if (l.contains("FATAL:") || l.contains("cannot load")) {
                    return getString(R.string.crash_hint_fatal, l);
                }
            }
            return getString(R.string.crash_hint_unexpected);
        } catch (Exception ignored) {
            return null;
        }
    }

    /** The long-press "Options" shortcut, published from here. A static one (res/xml) has to name the app id, which
     *  changes with MEW_APP_ID, and Android does not resolve a @string there: it pointed at no app and did nothing.
     *  New task and clear task, as Android starts static shortcuts: the menu replaces a game left open. Published on
     *  every start, so its label follows the system language. */
    private void publishOptionsShortcut() {
        try {
            android.content.pm.ShortcutManager sm = getSystemService(android.content.pm.ShortcutManager.class);
            if (sm == null) return;
            Intent i = new Intent(ACTION_OPTIONS).setClass(this, Launcher.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            android.content.pm.ShortcutInfo s = new android.content.pm.ShortcutInfo.Builder(this, "options")
                    .setShortLabel(getString(R.string.shortcut_options))
                    .setLongLabel(getString(R.string.shortcut_options_long))
                    .setIcon(android.graphics.drawable.Icon.createWithResource(this, R.mipmap.ic_launcher))
                    .setIntent(i).build();
            sm.setDynamicShortcuts(java.util.Collections.singletonList(s));
        } catch (RuntimeException ignored) {
            // a launcher without shortcuts, or the rate limit: the menu is still one tap away with the switch off
        }
    }

    /** The game plays on when it cannot save, and closes at the first try. Better to say it before. */
    private void play() {
        File no = SaveManager.locked(userDir(this));
        if (no == null) { playWithClasses(); return; }
        ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(R.string.saves_locked).setMessage(getString(R.string.saves_locked_more, no.getPath()))
                .setPositiveButton(R.string.btn_cancel, null).setNegativeButton(R.string.saves_locked_play, (d, w) -> playWithClasses()));
    }

    /** A save that has a class of ours is never opened without it: it is turned on again. Of the ones in other mods the player is told, once for each. */
    private void playWithClasses() {
        java.util.Set<String> others = new java.util.TreeSet<>(), missing = classesMissing(others);
        if (!missing.isEmpty()) {
            StringBuilder names = new StringBuilder();
            for (int i = 0; i < OwnMods.ALL.length; i++) if (missing.contains(OwnMods.ALL[i])) names.append(names.length() > 0 ? ", " : "").append(getString(OWN[i][0]));
            AlertDialog.Builder b = new AlertDialog.Builder(this, Dress.PLAIN).setTitle(names).setMessage(R.string.own_needed).setNegativeButton(R.string.btn_cancel, null)
                    .setNeutralButton(R.string.own_needed_out, (d, w) -> withGameClosed(() -> modWork(q -> Mods.fromSaves(this, missing))));
            if (OwnMods.here(Mods.own(this))) b.setPositiveButton(R.string.own_needed_yes, (d, w) -> modWork(q -> {
                        for (int i = 0; i < OwnMods.ALL.length; i++)
                            if (missing.contains(OwnMods.ALL[i])) {
                                Mods.Result r = Mods.own(this, OwnMods.ALL[i], getString(OWN[i][0]), true, q);
                                if (!r.ok) return r;
                            }
                        return new Mods.Result(true, getString(R.string.own_all_on));
                    }));
            ask(b);
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        others.removeAll(prefs.getStringSet("classes_told", java.util.Collections.emptySet()));
        if (others.isEmpty()) { startGame(); return; }
        ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(String.join(", ", others)).setMessage(R.string.class_missing).setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.class_missing_play, (d, w) -> {
                    java.util.Set<String> told = new java.util.HashSet<>(prefs.getStringSet("classes_told", java.util.Collections.emptySet()));
                    told.addAll(others);
                    prefs.edit().putStringSet("classes_told", told).apply();
                    startGame();
                }));
    }

    private void startGame() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        GameSettings.prepare(userDir(this), frameCap());
        SaveManager.guard(userDir(this));
        Mods.keepSaves(this);
        try { CatNames.toGame(CatNames.OURS, Mods.folder(this), GameSettings.language(userDir(this))); }
        catch (java.io.IOException e) { android.util.Log.w("MewDroid", "names: " + e); }
        try { ModFit.all(gameDir(this), Mods.folder(this)); }
        catch (java.io.IOException e) { android.util.Log.w("MewDroid", "mods for this version: " + e); }
        Intent i = new Intent(this, MewActivity.class);
        i.putExtra(PREF_RENDER_MODE, getRenderMode(prefs));
        i.putExtra(PREF_TOUCH_PILL, prefs.getBoolean(PREF_TOUCH_PILL, true));
        gameLaunched = true;
        prefs.edit().putLong(PREF_GAME_SINCE, System.currentTimeMillis()).commit();     // on disk before the game takes the memory
        startActivity(i);
    }

    private String buildDiagnosticHeader() {
        String abi = android.os.Build.SUPPORTED_ABIS.length > 0 ? android.os.Build.SUPPORTED_ABIS[0] : "?";
        int mode = getRenderMode(getSharedPreferences(PREFS, MODE_PRIVATE));
        String resLabel = mode == RenderSize.FULL ? "the screen's" : "up to " + RenderSize.width(mode) + " px wide";
        return "=== Mewgenics Diagnostics ===\n"
                + "App: " + BuildConfig.VERSION_NAME + " (versionCode=" + BuildConfig.VERSION_CODE
                + ", mode=" + (BuildConfig.LAZY_JIT ? "Lazy JIT" : "AOT") + ")\n"
                + "Device: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                + " (Android " + android.os.Build.VERSION.RELEASE + ", SDK " + android.os.Build.VERSION.SDK_INT + ", ABI " + abi + ")\n"
                + "Render Resolution: " + resLabel + " | Renderer: OpenGL ES 3.x (SDL3)\n"
                + "Chip: " + chip() + " | RAM: " + ramMb(this) + " MB | Pictures: " + new String[] { "light", "smooth edges", "as on PC" }[pictures(this)] + (getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(PREF_EFFECTS, false) ? ", light effects" : "")
                + (getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(PREF_WEATHER, false) ? ", light weather" : "") + (getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(PREF_TAP_TWICE, false) ? ", tap twice" : "") + (getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(PREF_SHOW_FPS, false) ? ", fps shown" : "") + " | Frame cap: " + frameCap()
                + " | Performance report: " + (getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(PREF_PERF, false) ? "on" : "off") + "\n"
                + LastExits.text(this)
                + "=============================\n";
    }

    private static String chip() {
        if (android.os.Build.VERSION.SDK_INT >= 31) return android.os.Build.SOC_MANUFACTURER + " " + android.os.Build.SOC_MODEL;
        return android.os.Build.HARDWARE;
    }

    private static long ramMb(Context c) {
        android.app.ActivityManager am = (android.app.ActivityManager) c.getSystemService(ACTIVITY_SERVICE);
        android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
        if (am != null) am.getMemoryInfo(mi);
        return mi.totalMem / (1024 * 1024);
    }

    /** Logs end in public: without the device's name nor the account's, among other things (LogClean). */
    private String cleanLog(String log) {
        String device = android.provider.Settings.Global.getString(getContentResolver(), "device_name"), model = android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL;
        String account = SteamAccount.name(this);
        return LogClean.of(log, device == null || model.contains(device.trim()) ? null : device, account.equals("Steam") ? null : account);
    }

    private void copyDiagnosticLog() {
        String header = buildDiagnosticHeader();
        String body = LogExporter.readFilteredTail(new File(userDir(this), "runtime.log"), 100);
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(android.content.ClipData.newPlainText("Mewgenics log", cleanLog(header + body)));
        }
        say(getString(R.string.status_log_copied), false);
    }

    private void exportDiagnosticLog() {
        Intent i = LogExporter.createExportIntent("mewgenics");
        try {
            startActivityForResult(i, PICK_EXPORT_LOG);
        } catch (Exception e) {
            say(getString(R.string.status_log_export_failed, String.valueOf(e.getMessage())), true);
        }
    }

    private void pickFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        startActivityForResult(i, PICK_FOLDER);
    }

    private void pickSaveImport() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, PICK_SAVE_IMPORT);
    }

    private void pickSaveExportSlot() {
        String[] items = new String[SaveManager.SLOT_FILES.length];
        for (int i = 0; i < items.length; i++) items[i] = SaveManager.slotSummary(this, userDir(this), i);
        ask(new AlertDialog.Builder(this, Dress.PLAIN)
                .setTitle(R.string.dlg_export_title)
                .setItems(items, (d, which) -> {
                    File f = SaveManager.slotFile(userDir(this), which);
                    if (!f.isFile() || f.length() == 0) {
                        say(getString(R.string.status_slot_empty, which + 1), true);
                        return;
                    }
                    pendingExportSlot = which;
                    pendingExportClean = false;
                    boolean has;
                    try { has = !SaveCheck.needs(this, f, null).isEmpty(); } catch (java.io.IOException e) { has = false; }
                    if (!has) { pickExportFile(); return; }
                    ask(new AlertDialog.Builder(this, Dress.PLAIN).setTitle(R.string.own_export).setMessage(R.string.own_export_help).setNeutralButton(R.string.btn_cancel, null)
                            .setNegativeButton(R.string.own_export_as_is, (e, w) -> pickExportFile())
                            .setPositiveButton(R.string.own_export_clean, (e, w) -> { pendingExportClean = true; pickExportFile(); }));
                })
                .setNegativeButton(R.string.btn_cancel, null));
    }

    private void pickExportFile() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/octet-stream");
        i.putExtra(Intent.EXTRA_TITLE, SaveManager.SLOT_FILES[pendingExportSlot]);
        startActivityForResult(i, PICK_SAVE_EXPORT);
    }

    private void askImportSlotAndRun(Uri srcUri) {
        String name = SaveManager.displayName(getContentResolver(), srcUri);
        int suggested = SaveManager.guessSlot(name);
        String[] items = new String[SaveManager.SLOT_FILES.length];
        for (int i = 0; i < items.length; i++) {
            items[i] = SaveManager.slotSummary(this, userDir(this), i) + (i == suggested ? "  ★" : "");
        }
        ask(new AlertDialog.Builder(this, Dress.PLAIN)
                .setTitle(getString(R.string.dlg_import_title, name))
                .setItems(items, (d, which) -> {
                    withGameClosed(() -> {
                        say(getString(R.string.status_importing_slot, which + 1), false);
                        new Thread(() -> {
                            SaveManager.Result r = SaveManager.importSave(this, getContentResolver(), srcUri, userDir(this), which);
                            ui.post(() -> {
                                if (isDestroyed()) return;
                                if (r.ok && page == PAGE_MAIN) show(PAGE_MAIN);   // without the row of the one just taken in
                                refresh();
                                say(r.message, !r.ok);
                            });
                        }, "save-import").start();
                    });
                })
                .setNegativeButton(R.string.btn_cancel, null));
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == PICK_EXPORT_LOG) {
            final String hdr = buildDiagnosticHeader();
            final File udir = userDir(this);
            say(getString(R.string.status_log_exporting), false);
            new Thread(() -> {
                try {
                    String content = cleanLog(LogExporter.buildFullExport(hdr, udir, "runtime.log"));
                    long n = LogExporter.writeToUri(getContentResolver(), uri, content);
                    ui.post(() -> say(getString(R.string.status_log_exported, Math.max(1L, (n + 1023L) / 1024L)), false));
                } catch (Exception e) {
                    ui.post(() -> say(getString(R.string.status_log_export_failed, String.valueOf(e.getMessage())), true));
                }
            }, "log-export").start();
            return;
        }
        if (req == PICK_MOD_ZIP) { modWork(q -> Mods.fromZip(this, uri, q)); return; }
        if (req == PICK_SAVE_IMPORT) {
            askImportSlotAndRun(uri);
            return;
        }
        if (req == PICK_SAVE_EXPORT) {
            int slot = pendingExportSlot;
            boolean clean = pendingExportClean;
            new Thread(() -> {
                SaveManager.Result r = SaveManager.exportSave(this, getContentResolver(), userDir(this), slot, uri, clean);
                ui.post(() -> say(r.message, !r.ok));
            }, "save-export").start();
            return;
        }
        if (req != PICK_FOLDER) return;
        if (SteamCopy.job != null || modBusy) return;
        play.setEnabled(false);
        importBtn.setEnabled(false);
        steamBtn.setEnabled(false);
        bar.setVisibility(View.VISIBLE);
        importer = new GameImporter(this, getContentResolver(), importDir(this), (file, done, total, bps) -> ui.post(() -> {
            bar.setProgress(total > 0 ? (int) (done * 1000 / total) : 0);
            String spd = bps > 0 ? getString(R.string.status_speed, bps / 1e6) : "";
            say(getString(R.string.status_copying, file, done / 1e9, total / 1e9, spd), false);
        }));
        new Thread(() -> {
            GameImporter.Result r = importer.importTree(uri);
            ui.post(() -> {
                importer = null;
                bar.setVisibility(View.GONE);
                importBtn.setEnabled(true);
                steamBtn.setEnabled(true);
                refresh();
                if (page == PAGE_MAIN) show(PAGE_MAIN);                // now with the mods, and the language in its place
                if (!r.ok || !GameImporter.installed(gameDir(this))) say(r.message, true);
                else if (Prepare.needed(this)) prepare(false);
                else say(r.message + getString(R.string.status_ready_suffix), false);
            });
        }, "import").start();
    }
}
