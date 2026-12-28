/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/** "Show FPS": how many frames the game drew in the last second. Small, dim and never still for long (OLED screens keep
 *  the mark of what does not move). It takes no touches. The number moves inside a box that stays put: over the game,
 *  Android only shows a view where it was laid out, so moving the view itself cut the number. */
final class FpsView extends TextView {
    private static final int[] DX = { 0, -3, -6, -9, -12, -9, -6, -3 }, DY = { 0, 2, 4, 6, 8, 6, 4, 2 };      // dp: to the left and down, never out of the box
    static final int WIDE = 48, TALL = 30;      // dp
    private static final long MOVE_MS = 45000;
    private int last = -1, step;
    private long at;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            int n = MewActivity.gameFrames();
            long now = SystemClock.uptimeMillis();
            String s = last > 0 && n >= last && now > at ? String.valueOf(rate(n - last, now - at)) : "";
            last = n;
            at = now;
            if (!s.contentEquals(getText())) setText(s);
            int k = (int) (now / MOVE_MS % DX.length);
            if (k != step) { step = k; invalidate(); }
            postDelayed(this, 1000);
        }
    };

    FpsView(Context c) {
        super(c);
        setTextColor(0x8CD8D0C0);
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);      // the box does not grow with the large letters of Android
        setGravity(Gravity.TOP | Gravity.END);
        setIncludeFontPadding(false);
        int pad = Math.round(3 * getResources().getDisplayMetrics().density);      // room for the shadow
        setPadding(pad, pad, pad, pad);
        setShadowLayer(3, 0, 0, 0xB0000000);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);     // a number every second would never let a screen reader speak
    }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        c.save();
        c.translate(DX[step] * d, DY[step] * d);
        super.onDraw(c);
        c.restore();
    }

    static int rate(int frames, long ms) { return (int) Math.round(frames * 1000.0 / ms); }

    void go(boolean on) {
        removeCallbacks(tick);
        last = -1;
        if (on) post(tick); else setText("");
    }
}
