/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

/** The system's questions, in the menu's clothes: they keep doing what they do with a pad, a keyboard and a screen reader. */
final class Dress {
    /** The menu's letters and colours: `call` is the one of what a question is for. */
    static final class Look { Typeface title, strong, body; int back, line, words, soft, call, onCall; float round; }

    /** Android's own dialog: the maker's theme may put a panel of its own over ours (One UI). */
    static final int PLAIN = android.R.style.Theme_Material_Dialog_Alert;

    private Dress() { }

    static AlertDialog on(AlertDialog d, Look k) {
        Window w = d.getWindow();
        if (w == null) return d;
        float dp = d.getContext().getResources().getDisplayMetrics().density;
        GradientDrawable box = new GradientDrawable();
        box.setColor(k.back); box.setCornerRadius(k.round * dp); box.setStroke(Math.round(dp), k.line);
        w.setBackgroundDrawable(new InsetDrawable(box, Math.round(16 * dp)));
        w.setDimAmount(.68f);
        int id = d.getContext().getResources().getIdentifier("alertTitle", "id", "android");
        View title = id == 0 ? null : d.findViewById(id), said = d.findViewById(android.R.id.message);
        if (title instanceof TextView) { ((TextView) title).setTypeface(k.title); ((TextView) title).setTextColor(k.words); ((TextView) title).setTextSize(22); }
        if (said instanceof TextView) { ((TextView) said).setTypeface(k.body); ((TextView) said).setTextColor(k.soft); ((TextView) said).setTextSize(15); ((TextView) said).setLineSpacing(0, 1.12f); }
        for (int which : new int[] { AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL }) {
            Button b = d.getButton(which);
            if (b == null || b.getVisibility() != View.VISIBLE) continue;
            boolean main = which == AlertDialog.BUTTON_POSITIVE;
            b.setTypeface(k.strong); b.setAllCaps(false); b.setTextSize(15); b.setLetterSpacing(0);
            b.setTextColor(main ? k.onCall : k.words);
            StateListDrawable s = new StateListDrawable();
            s.addState(new int[] { android.R.attr.state_pressed }, plate(k, dp, main ? k.soft : k.line, 0));
            s.addState(new int[] { android.R.attr.state_focused }, plate(k, dp, main ? k.call : 0, main ? k.words : k.call));
            s.addState(new int[0], plate(k, dp, main ? k.call : 0, 0));
            b.setBackground(new InsetDrawable(s, 0, Math.round(4 * dp), 0, Math.round(4 * dp)));
            b.setMinHeight(Math.round(48 * dp));
            b.setPadding(Math.round(16 * dp), 0, Math.round(16 * dp), 0);
            if (main && b.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) { ((ViewGroup.MarginLayoutParams) b.getLayoutParams()).setMarginStart(Math.round(8 * dp)); b.requestLayout(); }
        }
        ListView l = d.getListView();
        if (l != null) {
            StateListDrawable s = new StateListDrawable();
            s.addState(new int[0], plate(k, dp, k.line, 0));
            l.setSelector(s);
            l.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override public void onChildViewAdded(View p, View c) { row(c, k); }
                @Override public void onChildViewRemoved(View p, View c) { }
            });
            for (int i = 0; i < l.getChildCount(); i++) row(l.getChildAt(i), k);
        }
        return d;
    }

    private static void row(View v, Look k) {
        if (v instanceof TextView) { ((TextView) v).setTypeface(k.strong); ((TextView) v).setTextColor(ColorStateList.valueOf(k.words)); ((TextView) v).setTextSize(16); }
    }

    private static GradientDrawable plate(Look k, float dp, int color, int ring) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(k.round * dp * .7f);
        if (ring != 0) g.setStroke(Math.round(2 * dp), ring);
        return g;
    }
}
