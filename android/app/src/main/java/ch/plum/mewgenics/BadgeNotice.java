/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** «Achievement» for some seconds at the edge of the game, when it gives one that the account did not have. Touches go through it. */
final class BadgeNotice {
    private static final int EVERY = 1500, FOR = 4500;
    private final MewActivity act;
    private final RelativeLayout over;
    private final Handler ui;
    private final ArrayDeque<Badges.Badge> wait = new ArrayDeque<>();
    private volatile Map<String, Badges.Badge> all;
    private boolean on, busy;

    BadgeNotice(MewActivity act, RelativeLayout over, Handler ui) { this.act = act; this.over = over; this.ui = ui; }

    private final Runnable look = new Runnable() {
        @Override public void run() {
            if (!on) return;
            try { for (String n; (n = SteamAccount.given()) != null; ) told(n); } catch (UnsatisfiedLinkError e) { return; }
            ui.postDelayed(this, EVERY);
        }
    };
    void start() { if (on || over == null || !SteamAccount.playing()) return; on = true; ui.postDelayed(look, EVERY); }
    void stop() { on = false; ui.removeCallbacks(look); }

    private void told(String id) {
        new Thread(() -> {
            // the names are Steam's: read once, the first time one is needed
            if (all == null) {
                Map<String, Badges.Badge> m = new HashMap<>();
                java.util.List<Badges.Badge> l = SteamAccount.badges(act, act.getResources().getConfiguration().getLocales().get(0).getLanguage());
                if (l != null) for (Badges.Badge b : l) m.put(b.id, b);
                all = m;
            }
            Badges.Badge b = all.get(id);
            if (b == null || b.got) return;             // no name to show, or the account had it and there was no connection to know
            b.got = true;
            ui.post(() -> { wait.add(b); next(); });
        }, "badge").start();
    }

    private int dp(int v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, act.getResources().getDisplayMetrics())); }
    private TextView text(String s, float sp, int color, boolean strong) {
        TextView t = new TextView(act);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        try { t.setTypeface(new Typeface.Builder(act.getAssets(), "fonts/BricolageGrotesque.ttf").setFontVariationSettings(strong ? "'wght' 640" : "'wght' 420").build()); }
        catch (RuntimeException e) { Log.w("mew", "font", e); }
        return t;
    }

    private void next() {
        if (busy || wait.isEmpty() || act.isDestroyed()) return;
        busy = true;
        Badges.Badge b = wait.poll();
        LinearLayout box = new LinearLayout(act);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(8), dp(8), dp(16), dp(8));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xF20E2B27);
        g.setCornerRadius(dp(6));
        g.setStroke(dp(1), Launcher.BRASS);
        box.setBackground(g);
        ImageView pic = new ImageView(act);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(40), dp(40));
        ip.rightMargin = dp(12);
        box.addView(pic, ip);
        LinearLayout words = new LinearLayout(act);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text(act.getString(R.string.badge_new), 12, Launcher.BRASS, false));
        words.addView(text(b.name, 16, Launcher.PAPER, true));
        box.addView(words);
        box.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.addRule(RelativeLayout.ALIGN_PARENT_END);
        lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        lp.setMargins(0, over.getHeight() / 7, dp(12), 0);
        over.addView(box, lp);
        BadgePictures.into(pic, b.picture);
        box.setAlpha(0);
        box.setTranslationX(dp(24));
        box.animate().alpha(1).translationX(0).setDuration(220);
        ui.postDelayed(() -> box.animate().alpha(0).setDuration(260).withEndAction(() -> { over.removeView(box); busy = false; next(); }), FOR);
    }
}
