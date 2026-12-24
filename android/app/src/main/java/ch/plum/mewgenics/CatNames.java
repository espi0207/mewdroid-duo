/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Our own names among the ones the game gives to the cats that are born or turn up. They reach it as a mod that adds lines to its
 * lists (data/catnames_*.txt.append), so nothing of the game's is changed.
 *
 * The game picks a list, the one of the cat's sex or, one time in four, the neutral one, and then any of its lines, all alike.
 * A few names among its thousands would never be seen: each is written as many times as it takes for SHARE.
 */
final class CatNames {
    /** Its folder among the mods; the menu does not count it as one. */
    static final String FOLDER = "mewdroid_names";
    /** Of every hundred names drawn, how many are ours, all of them together. */
    static final int SHARE = 3;
    /** The names: for any cat, only for males, only for females. They are of people who have helped with this port, and each has said yes. */
    static final String[][] OURS = { { "LocalWeirdo" }, {}, {} };

    // the lists, and how many names the game has in each: English, then the languages with lists of their own
    private static final String[] LISTS = { "neutral", "male", "female" };
    private static final String[] TONGUES = { "en", "ja", "ko", "ru", "zh-cn" };
    private static final int[][] SIZES = { { 7372, 2798, 2388 }, { 7372, 2796, 2388 }, { 7372, 2798, 2388 }, { 1211, 4255, 2032 }, { 2294, 2483, 1852 } };

    /** What to add to a list that has `size` names of its own: the names for any cat go in the three. */
    static String lines(String[][] names, int list, int size) {
        StringBuilder once = new StringBuilder();
        int n = 0;
        for (int from = 0; from <= list; from += Math.max(1, list)) for (String x : names[from]) { once.append(x).append('\n'); n++; }
        if (n == 0) return "";
        long times = Math.max(1, Math.round((double) size * SHARE / (100 - SHARE) / n));
        StringBuilder all = new StringBuilder("\n");    // the game's own lists do not all end their last line; it skips empty ones
        for (long i = 0; i < times; i++) all.append(once);
        return all.toString();
    }

    /** Leaves the mod with these names, or takes it away if there are none. `language` is the game's code. */
    static void toGame(String[][] names, File mods, String language) throws IOException {
        File dir = new File(mods, FOLDER), data = new File(dir, "data");
        if (names[0].length + names[1].length + names[2].length == 0) { wipe(dir); return; }
        if (!data.isDirectory() && !data.mkdirs()) throw new IOException("cannot make " + data);
        for (int t = 0; t < TONGUES.length; t++) for (int l = 0; l < LISTS.length; l++) {
            File f = new File(data, "catnames_" + LISTS[l] + "_" + TONGUES[t] + ".txt.append");
            // the game reads the lists of its language, or the English ones if it has none
            String s = t == 0 || TONGUES[t].equals(language) ? lines(names, l, SIZES[t][l]) : "";
            if (s.isEmpty()) f.delete(); else put(f, s.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void put(File f, byte[] b) throws IOException {
        if (f.length() == b.length && java.util.Arrays.equals(Files.readAllBytes(f.toPath()), b)) return;
        File part = new File(f.getParentFile(), f.getName() + ".part");
        try (OutputStream o = new FileOutputStream(part)) { o.write(b); }
        if (!part.renameTo(f)) { part.delete(); throw new IOException("cannot write " + f.getName()); }
    }

    private static void wipe(File f) {
        File[] in = f.listFiles();
        if (in != null) for (File x : in) wipe(x);
        f.delete();
    }
}
