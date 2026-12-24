/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * The player's own names for the cats that are born or turn up. They reach the game as a mod that adds lines to its lists
 * (data/catnames_*.txt.append), so nothing of the game's is changed.
 *
 * The game picks a list, the one of the cat's sex or, one time in four, the neutral one, and then any of its lines, all alike.
 * Ten names among its thousands would never be seen: each is written as many times as it takes for them to come up as often as asked.
 */
final class CatNames {
    /** Its folder among the mods; the menu does not count it as one. */
    static final String FOLDER = "mewdroid_names";
    static final int ANY = 0, MALE = 1, FEMALE = 2;
    static final int MOST = 500, LONGEST = 20;
    /** How many of a list's draws, in a hundred, are for the player's: now and then, often, nearly always. */
    static final int[] SHARE = { 5, 30, 95 };

    static final class Name {
        final String text; int sex;
        Name(String t, int s) { text = t; sex = s; }
    }

    final List<Name> names = new ArrayList<>();
    int often = 1;                                      // which of SHARE

    // the lists, and how many names the game has in each: English, then the languages with lists of their own
    private static final String[] LISTS = { "neutral", "male", "female" };
    private static final String[] TONGUES = { "en", "ja", "ko", "ru", "zh-cn" };
    private static final int[][] SIZES = { { 7372, 2798, 2388 }, { 7372, 2796, 2388 }, { 7372, 2798, 2388 }, { 1211, 4255, 2032 }, { 2294, 2483, 1852 } };

    /** A name as the game can show it, or "" if nothing is left of it. */
    static String clean(String s) {
        StringBuilder b = new StringBuilder();
        String n = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFC);
        for (int i = 0; i < n.length() && b.length() < LONGEST; i++) {
            char c = n.charAt(i);                       // no emoji (two chars), nor the braces of the game's own marks
            if (Character.isLetterOrDigit(c) || ".'-!?&".indexOf(c) >= 0) b.append(c);
            else if (Character.isWhitespace(c) && b.length() > 0 && b.charAt(b.length() - 1) != ' ') b.append(' ');
        }
        return b.toString().trim();
    }

    /** Adds what was typed, one to a line or between commas. Returns how many were new; one that was there takes the new sex. */
    int add(String typed, int sex) {
        int n = 0;
        for (String s : typed.split("[\\r\\n,;]+")) {
            String t = clean(s);
            if (t.isEmpty()) continue;
            Name had = null;
            for (Name x : names) if (x.text.equalsIgnoreCase(t)) had = x;
            if (had != null) { had.sex = sex; continue; }
            if (names.size() >= MOST) break;
            names.add(new Name(t, sex));
            n++;
        }
        names.sort((a, b) -> a.text.compareToIgnoreCase(b.text));
        return n;
    }

    // ---- kept in a file of the app: how often, and then a line for each, its sex in front

    static CatNames read(File f) {
        CatNames c = new CatNames();
        if (!f.isFile() || f.length() > 1 << 20) return c;
        try {
            String[] l = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).split("\n", -1);
            if (l[0].matches("[0-2]")) c.often = l[0].charAt(0) - '0';
            for (int i = 1; i < l.length; i++) if (l[i].matches("[0-2] .+")) c.add(l[i].substring(2), l[i].charAt(0) - '0');
        } catch (IOException e) { /* none, then */ }
        return c;
    }

    void write(File f) throws IOException {
        StringBuilder s = new StringBuilder().append(often).append('\n');
        for (Name n : names) s.append(n.sex).append(' ').append(n.text).append('\n');
        put(f, s.toString());
    }

    private static void put(File f, String s) throws IOException {
        File part = new File(f.getParentFile(), f.getName() + ".part");
        try (OutputStream o = new FileOutputStream(part)) { o.write(s.getBytes(StandardCharsets.UTF_8)); }
        if (!part.renameTo(f)) { part.delete(); throw new IOException("cannot write " + f.getName()); }
    }

    // ---- the mod

    /** What to add to a list that has `size` names of its own. */
    String lines(int list, int size) {
        StringBuilder once = new StringBuilder();
        int n = 0;
        for (Name x : names) if (x.sex == ANY || x.sex == list) { once.append(x.text).append('\n'); n++; }
        if (n == 0) return "";
        int share = SHARE[often];
        long times = Math.max(1, Math.round((double) size * share / (100 - share) / n));
        StringBuilder all = new StringBuilder("\n");    // the game's own lists do not all end their last line; it skips empty ones
        for (long i = 0; i < times; i++) all.append(once);
        return all.toString();
    }

    /** Leaves the mod as these names ask, or takes it away if there are none. `language` is the game's code. */
    void toGame(File mods, String language) throws IOException {
        File dir = new File(mods, FOLDER), data = new File(dir, "data");
        if (names.isEmpty()) { wipe(dir); return; }
        if (!data.isDirectory() && !data.mkdirs()) throw new IOException("cannot make " + data);
        for (int t = 0; t < TONGUES.length; t++) for (int l = 0; l < LISTS.length; l++) {
            File f = new File(data, "catnames_" + LISTS[l] + "_" + TONGUES[t] + ".txt.append");
            // the game reads the lists of its language, or the English ones if it has none
            String s = t == 0 || TONGUES[t].equals(language) ? lines(l, SIZES[t][l]) : "";
            if (s.isEmpty()) f.delete(); else put(f, s);
        }
    }

    private static void wipe(File f) {
        File[] in = f.listFiles();
        if (in != null) for (File x : in) wipe(x);
        f.delete();
    }
}
