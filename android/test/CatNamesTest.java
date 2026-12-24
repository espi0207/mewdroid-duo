/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.File;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;

/** javac -d out app/src/main/java/ch/plum/mewgenics/CatNames.java test/CatNamesTest.java && java -cp out ch.plum.mewgenics.CatNamesTest */
public final class CatNamesTest {
    static void yes(boolean b, String what) { if (!b) throw new AssertionError(what); }
    static int count(String s, String line) { int n = 0; for (String l : s.split("\n")) if (l.equals(line)) n++; return n; }

    public static void main(String[] a) throws Exception {
        Set<String> seen = new HashSet<>();                     // the ones we ship: something the game can show, and only once
        for (String[] l : CatNames.OURS) for (String n : l) {
            yes(n.matches("[\\p{L}\\p{Nd}.'!?&-]+( [\\p{L}\\p{Nd}.'!?&-]+)*") && n.length() <= 20, "«" + n + "»");
            yes(seen.add(n.toLowerCase()), "twice: " + n);
        }

        String[][] t = { { "Señor Gato", "Simba" }, { "Thor" }, { "Luna" } };
        for (int[] l : new int[][] { { 0, 7372, 2 }, { 1, 2798, 3 }, { 2, 2388, 3 } }) {
            String s = CatNames.lines(t, l[0], l[1]);
            int mine = s.split("\n").length - 1;                // the first is empty
            double share = 100.0 * mine / (mine + l[1]);
            yes(Math.abs(share - CatNames.SHARE) < .2, "share " + share);
            yes(count(s, "Simba") == mine / l[2] && count(s, "Señor Gato") == mine / l[2], "all alike");
            yes((count(s, "Thor") > 0) == (l[0] == 1) && (count(s, "Luna") > 0) == (l[0] == 2), "each in its own");
        }

        File mods = new File(Files.createTempDirectory("names").toFile(), "mods"), data = new File(mods, CatNames.FOLDER + "/data");
        CatNames.toGame(t, mods, "sp");
        yes(data.list().length == 3, "Spanish uses the English lists");
        CatNames.toGame(t, mods, "ru");
        yes(data.list().length == 6, "Russian has its own");
        CatNames.toGame(new String[][] { {}, { "Thor" }, {} }, mods, "en");
        yes(data.list().length == 1, "only the males' list");
        CatNames.toGame(new String[][] { {}, {}, {} }, mods, "en");
        yes(mods.list().length == 0, "gone");
        System.out.println("CatNamesTest: ok");
    }
}
