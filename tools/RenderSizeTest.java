/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

/** The size the game draws at for each choice of the menu. Run with tools/render_size_test.sh. */
public final class RenderSizeTest {
    private static int bad, n;
    private static void is(String what, int mode, int w, int h, String want) {
        int[] s = RenderSize.of(mode, w, h); String got = s == null ? "the screen's" : s[0] + "x" + s[1]; n++;
        if (!got.equals(want)) { bad++; System.out.println("BAD   " + what + ": " + got + ", not " + want); }
    }
    public static void main(String[] a) {
        is("smallest, 16:9", RenderSize.SMALLEST, 1920, 1080, "720x405");
        is("smaller, 16:9", RenderSize.SMALLER, 1920, 1080, "854x480");
        is("smaller, a long phone", RenderSize.SMALLER, 2400, 1080, "854x384");
        is("smallest, held upright", RenderSize.SMALLEST, 1080, 2400, "720x324");
        is("smaller, a screen smaller than that", RenderSize.SMALLER, 800, 480, "the screen's");
        is("lowest", RenderSize.LOWEST, 1920, 1080, "960x540");
        is("low", RenderSize.LOW, 1920, 1080, "1280x720");
        is("standard on a big one", RenderSize.STANDARD, 2560, 1440, "1920x1080");
        is("standard on the same size", RenderSize.STANDARD, 1920, 1080, "the screen's");
        is("full", RenderSize.FULL, 3120, 1440, "the screen's");
        is("a choice of a newer version", 99, 2560, 1440, "1920x1080");
        System.out.println(bad == 0 ? "good  RenderSizeTest, " + n + " checks" : bad + " bad of " + n);
        if (bad > 0) System.exit(1);
    }
}
