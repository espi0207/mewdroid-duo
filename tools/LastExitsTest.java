/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Reading Android's crash report (LastExits.crash). On the computer, with the SDK's android.jar only to compile:
 *    javac -encoding UTF-8 -cp android.jar -d /tmp/le LastExits.java tools/LastExitsTest.java && java -cp /tmp/le ch.plum.mewgenics.LastExitsTest [tombstone.pb...] */
public final class LastExitsTest {
    private static int bad;
    private static void is(String what, String got, String want) { boolean ok = want.equals(got); if (!ok) bad++; System.out.println((ok ? "ok    " : "BAD   ") + what + (ok ? "" : ": " + got + ", not " + want)); }
    private static void num(ByteArrayOutputStream o, long v) { while ((v & ~0x7fL) != 0) { o.write((int) (v & 0x7f | 0x80)); v >>>= 7; } o.write((int) v); }
    private static void n(ByteArrayOutputStream o, int field, long v) { num(o, (long) field << 3); num(o, v); }
    private static void b(ByteArrayOutputStream o, int field, byte[] v) { num(o, (long) field << 3 | 2); num(o, v.length); o.write(v, 0, v.length); }
    private static byte[] t(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    private static byte[] report(long where, String abort) {
        ByteArrayOutputStream s = new ByteArrayOutputStream(), o = new ByteArrayOutputStream();
        n(s, 1, 11); b(s, 2, t("SIGSEGV")); n(s, 3, 1); b(s, 4, t("SEGV_MAPERR")); n(s, 8, 1); n(s, 9, where);
        n(o, 1, 1); b(o, 2, t("some/build:15")); b(o, 4, t("2026-12-31")); n(o, 5, 1234); b(o, 9, t("app:game"));
        b(o, 10, s.toByteArray());
        if (abort != null) b(o, 14, t(abort));
        b(o, 16, new byte[5000]);
        return o.toByteArray();
    }

    public static void main(String[] a) throws Exception {
        byte[] r = report(8, null);
        is("signal and address", LastExits.crash(r), ", SIGSEGV SEGV_MAPERR at 0x8");
        is("an address with the top bit", LastExits.crash(report(-1, null)), ", SIGSEGV SEGV_MAPERR at 0xffffffffffffffff");
        is("the reason of an abort", LastExits.crash(report(0, "no\nroom")), ", SIGSEGV SEGV_MAPERR at 0x0, no room");
        is("empty", LastExits.crash(new byte[0]), "");
        is("text, not a report", LastExits.crash(t("*** *** *** pid: 1, tid: 2")), "");
        for (int i = 0; i < r.length; i++) LastExits.crash(Arrays.copyOf(r, i));                     // cut anywhere: never an exception
        Random x = new Random(7);
        for (int i = 0; i < 200000; i++) { byte[] c = r.clone(); for (int k = 0; k < 4; k++) c[x.nextInt(120)] = (byte) x.nextInt(); LastExits.crash(c); }
        System.out.println("ok    cut or broken reports");
        for (String f : a) System.out.println("      " + f + LastExits.crash(java.nio.file.Files.readAllBytes(new File(f).toPath())));
        System.out.println(bad == 0 ? "all right" : "FAILED");
        System.exit(bad == 0 ? 0 : 1);
    }
}
