/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.Arrays;

/** Saves cut short put back whole. Run with tools/menu_test.sh; WHOLE=folder checks also N.sav with its N.sav-journal against N.sav.bien, what SQLite makes of them. */
public final class SaveWholeTest {
    private static int bad, n;
    private static void is(String what, boolean ok) { n++; if (!ok) { bad++; System.out.println("BAD   " + what); } }

    private static byte[] page(int v) { byte[] p = new byte[512]; Arrays.fill(p, (byte) v); return p; }
    private static byte[] first(int times, int pages) { byte[] p = page(1); ByteBuffer.wrap(p).putShort(16, (short) 512).putInt(24, times).putInt(28, pages); return p; }
    private static byte[] rec1(int times, int pages, int nonce) { return ByteBuffer.allocate(520).putInt(1).put(first(times, pages)).putInt(nonce + 2).array(); }
    private static byte[] join(byte[]... a) { int l = 0; for (byte[] x : a) l += x.length; ByteBuffer b = ByteBuffer.allocate(l); for (byte[] x : a) b.put(x); return b.array(); }
    private static byte[] head(int count, int nonce, int pages) {
        return ByteBuffer.allocate(512).put(new byte[] { (byte) 0xd9, (byte) 0xd5, 5, (byte) 0xf9, 0x20, (byte) 0xa1, 0x63, (byte) 0xd7 }).putInt(count).putInt(nonce).putInt(pages).putInt(512).putInt(512).array();
    }
    private static byte[] rec(int no, int v, int nonce) { return ByteBuffer.allocate(520).putInt(no).put(page(v)).putInt(nonce + 2 * v).array(); }   // two bytes of a page of 512 count: 312 and 112

    public static void main(String[] a) throws IOException {
        byte[] was = join(first(7, 3), page(2), page(3)), half = join(first(7, 3), page(9), page(9), page(9)), more = join(first(8, 4), page(9), page(9), page(9));
        is("no journal", SaveWhole.back(half, new byte[0]) == half);
        is("a journal already used, with zeros", SaveWhole.back(half, new byte[2048]) == half);
        is("two pages back, and the one that was not there gone", Arrays.equals(was, SaveWhole.back(half, join(head(2, 77, 3), rec(2, 2, 77), rec(3, 3, 77)))));
        is("in two parts", Arrays.equals(was, SaveWhole.back(half, join(head(1, 77, 3), rec(2, 2, 77), new byte[504], head(1, 5, 3), rec(3, 3, 5)))));
        is("a record cut short", Arrays.equals(join(first(7, 3), page(2), page(9)), SaveWhole.back(half, Arrays.copyOf(join(head(2, 77, 3), rec(2, 2, 77), rec(3, 3, 77)), 512 + 520 + 100))));
        byte[] wrong = join(head(2, 77, 3), rec(2, 2, 77), rec(3, 3, 78));
        is("a record that does not add up", Arrays.equals(join(first(7, 3), page(2), page(9)), SaveWhole.back(half, wrong)));
        is("the count unknown", Arrays.equals(was, SaveWhole.back(half, join(head(-1, 77, 3), rec(2, 2, 77), rec(3, 3, 77)))));
        is("not a journal", SaveWhole.back(half, join(page(7), page(7))) == half);
        byte[] log = join(head(3, 77, 3), rec(2, 2, 77), rec(3, 3, 77), rec1(7, 3, 77));
        is("the first page too", Arrays.equals(was, SaveWhole.back(more, log)) && Arrays.equals(was, SaveWhole.back(half, log)));
        byte[] other = join(first(30, 3), page(5), page(5)), bigger = join(first(30, 5), page(5), page(5), page(5), page(5));
        is("a save written many times more", SaveWhole.back(other, log) == other && !SaveWhole.theirs(other, log));
        is("an older one", !SaveWhole.theirs(join(first(6, 3), page(5), page(5)), log));
        is("another size, without the first page", SaveWhole.back(bigger, join(head(1, 77, 3), rec(2, 2, 77))) == bigger);
        java.util.Random r = new java.util.Random(3);
        for (int i = 0; i < 20000; i++) {                          // nothing in it may make it fail
            byte[] x = join(head(r.nextInt(4), 77, r.nextInt(6)), rec(r.nextInt(5), 2, 77), rec(3, 3, 77));
            for (int k = r.nextInt(6); k > 0; k--) x[r.nextInt(r.nextBoolean() ? 28 : x.length)] = (byte) r.nextInt();
            try { SaveWhole.back(half, Arrays.copyOf(x, r.nextInt(x.length + 1))); } catch (RuntimeException e) { is("noise: " + e, false); break; }
        }
        File d = Files.createTempDirectory("whole").toFile(), s = new File(d, "a.sav"), j = new File(d, "a.sav-journal");
        Files.write(s.toPath(), half); Files.write(j.toPath(), join(head(2, 77, 3), rec(2, 2, 77), rec(3, 3, 77)));
        is("read, and the save as it was", Arrays.equals(was, SaveWhole.read(s)) && Arrays.equals(half, Files.readAllBytes(s.toPath())) && j.exists());
        SaveWhole.settle(s);
        is("settled", Arrays.equals(was, Files.readAllBytes(s.toPath())) && !j.exists() && d.list().length == 1);
        SaveWhole.settle(s);
        is("settled already", Arrays.equals(was, Files.readAllBytes(s.toPath())));
        Files.write(j.toPath(), new byte[0]); SaveWhole.settle(s);
        is("an empty journal", !j.exists() && Arrays.equals(was, Files.readAllBytes(s.toPath())));
        Files.write(s.toPath(), more); Files.write(j.toPath(), log);
        is("its own journal stays", !SaveWhole.aside(s) && j.exists());
        Files.write(s.toPath(), other);
        is("another's, set aside, and the save as it was", SaveWhole.aside(s) && !j.exists() && new File(d, "a.sav.other-journal").length() == log.length && Arrays.equals(other, Files.readAllBytes(s.toPath())));
        Files.write(j.toPath(), log); SaveWhole.settle(s);
        is("settled with another's", !j.exists() && Arrays.equals(other, Files.readAllBytes(s.toPath())));
        for (File f : d.listFiles()) f.delete();
        d.delete();
        String dir = System.getenv("WHOLE");
        if (dir != null) for (File f : new File(dir).listFiles((where, name) -> name.endsWith(".sav.bien"))) {
            File sav = new File(dir, f.getName().replace(".bien", "")), to = File.createTempFile("whole", ".sav");
            SaveWhole.copy(sav, to);
            is(sav.getName() + " as SQLite leaves it", Arrays.equals(Files.readAllBytes(f.toPath()), Files.readAllBytes(to.toPath())));
            to.delete();
        }
        if (dir != null && new File(dir, "other.save").exists()) for (File f : new File(dir).listFiles((where, name) -> name.endsWith("-journal")))
            is(f.getName() + " is not of another save", !SaveWhole.theirs(Files.readAllBytes(new File(dir, "other.save").toPath()), Files.readAllBytes(f.toPath())));
        System.out.println((bad == 0 ? "good  " : "BAD   ") + "SaveWholeTest, " + n + " checks");
        System.exit(bad == 0 ? 0 : 1);
    }
}
