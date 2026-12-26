/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

/** The frame rates of the menu and the screen rate asked for each. Run with tools/render_size_test.sh. */
public final class FrameRateTest {
    private static int bad, n;
    private static void is(String what, Object got, Object want) {
        n++; if (!got.equals(want)) { bad++; System.out.println("BAD   " + what + ": " + got + ", not " + want); }
    }
    private static String caps(float... r) { return java.util.Arrays.toString(FrameRate.caps(r)); }
    private static float hz(int cap, float... r) { int i = FrameRate.pick(cap, r); return i < 0 ? 0 : r[i]; }
    public static void main(String[] a) {
        is("a 60 Hz screen", caps(60f), "[30, 45, 60]");
        is("a 60.4 Hz one", caps(60.4f), "[30, 45, 60]");
        is("no rates at all", caps(), "[30, 45, 60]");
        is("90 Hz", caps(60f, 90f), "[30, 45, 60, 90]");
        is("the AYN Thor", caps(60.000004f, 120.00001f), "[30, 45, 60, 90]");
        is("119.88 Hz", caps(59.94f, 119.88f), "[30, 45, 60, 90]");
        is("144 Hz", caps(60f, 144f), "[30, 45, 60, 90]");
        is("30 asks for nothing", hz(30, 60f, 120f), 0f);
        is("60 asks for nothing", hz(60, 60f, 120f), 0f);
        is("no cap", hz(0, 60f, 120f), 0f);
        is("45 on 60 and 90", hz(45, 60f, 90f), 90f);
        is("45 on 60, 90 and 120", hz(45, 60f, 90f, 120f), 90f);
        is("45 on 60 and 120: none is even", hz(45, 60f, 120f), 120f);
        is("90 on 60, 90 and 120", hz(90, 60f, 90f, 120f), 90f);
        is("90 on 60 and 120: none is even", hz(90, 60f, 120f), 120f);
        is("90 on 89.9", hz(90, 59.9f, 89.9f), 89.9f);
        is("90 on a 60 Hz screen", hz(90, 60f), 60f);
        is("no rates to choose from", hz(90), 0f);
        System.out.println(bad == 0 ? "good  FrameRateTest, " + n + " checks" : bad + " bad of " + n);
        if (bad > 0) System.exit(1);
    }
}
