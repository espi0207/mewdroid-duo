/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

/** The picture sizes of the start menu. The numbers are what is saved in the settings: they do not change. */
final class RenderSize {
    static final int LOW = 0, STANDARD = 1, FULL = 2, LOWEST = 3, SMALLER = 4, SMALLEST = 5;

    private RenderSize() { }

    /** The widest picture of a choice. */
    static int width(int mode) { return mode == SMALLEST ? 720 : mode == SMALLER ? 854 : mode == LOWEST ? 960 : mode == LOW ? 1280 : 1920; }

    /** The size to draw at on a w x h screen, or null for the screen's own. */
    static int[] of(int mode, int w, int h) {
        int l = Math.max(w, h), s = Math.min(w, h), cap = width(mode);
        return mode == FULL || l <= cap ? null : new int[] { cap, Math.round((float) s * cap / l) };
    }
}
