/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.File;
import java.nio.file.Files;
import java.util.Random;

/** javac -d out app/src/main/java/ch/plum/mewgenics/CatNames.java test/CatNamesTest.java && java -cp out ch.plum.mewgenics.CatNamesTest */
public final class CatNamesTest {
    static void yes(boolean b, String what) { if (!b) throw new AssertionError(what); }
    static void same(String a, String b) { yes(a.equals(b), "«" + a + "» and not «" + b + "»"); }
    static int count(String s, String line) { int n = 0; for (String l : s.split("\n")) if (l.equals(line)) n++; return n; }

    public static void main(String[] a) throws Exception {
        same(CatNames.clean("  Señor   Bigotes \t"), "Señor Bigotes");
        same(CatNames.clean("n\u0303u"), "ñu");
        same(CatNames.clean("{Catname}[b]<i>\u0000"), "Catnamebi");
        same(CatNames.clean("\uD83D\uDC31 Miau \uD83D\uDC31"), "Miau");
        same(CatNames.clean("../../x\\y"), "....xy");
        same(CatNames.clean("Мурка"), "Мурка");
        yes(CatNames.clean("a".repeat(99)).length() == CatNames.LONGEST, "too long");
        yes(CatNames.clean("abcdefghijklmnopqrs tuv").length() == 19, "a space at the end");

        CatNames c = new CatNames();
        yes(c.add("Luna, Simba\nluna;;  ,\r\n{}", CatNames.ANY) == 2, "two");
        yes(c.add("LUNA", CatNames.FEMALE) == 0 && c.names.get(0).sex == CatNames.FEMALE, "the new sex");
        c.add("Thor", CatNames.MALE);
        for (int often = 0; often < 3; often++) {
            c.often = often;
            for (int[] l : new int[][] { { 0, 7372, 1 }, { 1, 2798, 2 }, { 2, 2388, 2 } }) {
                String s = c.lines(l[0], l[1]);
                int mine = s.split("\n").length - 1;            // the first is empty
                double share = 100.0 * mine / (mine + l[1]);
                yes(Math.abs(share - CatNames.SHARE[often]) < 1, "share " + share);
                yes(count(s, "Simba") == mine / l[2], "all alike");
                yes((count(s, "Thor") > 0) == (l[0] == 1) && (count(s, "Luna") > 0) == (l[0] == 2), "each in its own");
            }
        }

        File dir = Files.createTempDirectory("names").toFile(), f = new File(dir, "cat-names.txt"), mods = new File(dir, "mods");
        c.write(f);
        CatNames d = CatNames.read(f);
        yes(d.often == 2 && d.names.size() == 3 && d.names.get(2).sex == CatNames.MALE, "comes back");
        d.toGame(mods, "sp");
        File data = new File(mods, CatNames.FOLDER + "/data");
        yes(data.list().length == 3, "Spanish uses the English lists");
        d.toGame(mods, "ru");
        yes(data.list().length == 6, "Russian has its own");
        d.names.clear(); d.add("Thor", CatNames.MALE); d.toGame(mods, "en");
        yes(data.list().length == 1, "only the males' list");
        d.names.clear(); d.toGame(mods, "en");
        yes(mods.list().length == 0, "gone");
        yes(CatNames.read(new File(dir, "none")).names.isEmpty(), "no file");

        Random r = new Random(7);                               // whatever is in the file, it opens
        for (int i = 0; i < 20000; i++) {
            byte[] b = new byte[r.nextInt(200)];
            r.nextBytes(b);
            if (i % 2 == 0) for (int k = 0; k < b.length; k++) b[k] = (byte) "012 \n,;aÑ{}".charAt(r.nextInt(11));
            Files.write(f.toPath(), b);
            for (CatNames.Name n : CatNames.read(f).names) yes(!n.text.isEmpty() && n.text.equals(CatNames.clean(n.text)) && n.sex >= 0 && n.sex <= 2, "read " + n.text);
        }
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 9000; i++) many.append("Cat ").append(i).append('\n');
        yes(new CatNames().add(many.toString(), 0) == CatNames.MOST, "no more than " + CatNames.MOST);
        System.out.println("CatNamesTest: ok");
    }
}
