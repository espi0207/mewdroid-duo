/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** The mods that come in the app: on, off, renewed, and what is somebody else's left alone. Run with tools/menu_test.sh. */
public final class OwnModsTest {
    private static int bad, n;
    private static void is(String what, Object got, Object want) { n++; if (!String.valueOf(want).equals(String.valueOf(got))) { bad++; System.out.println("BAD   " + what + ": " + got + ", not " + want); } }
    private static void write(File f, String s) throws IOException { f.getParentFile().mkdirs(); Files.write(f.toPath(), s.getBytes(StandardCharsets.UTF_8)); }
    private static String read(File f) throws IOException { return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); }
    private static String names(File d) { String[] l = d.list(); java.util.Arrays.sort(l); return String.join(" ", l); }

    public static void main(String[] a) throws IOException {
        File game = Files.createTempDirectory("own").toFile(), mods = new File(game, "mods");
        OwnMods.Source app = f -> new FileInputStream(new File(a[0], f));
        for (String id : OwnMods.ALL) {
            is(id + " is off at first", OwnMods.on(mods, id), false);
            is(id + " goes in", OwnMods.turn(mods, app, id, true, null), true);
            is(id + " is on", OwnMods.on(mods, id), true);
            is(id + " has its data", new File(mods, id + "/data/classes").isDirectory() && new File(mods, id + "/swfs").isDirectory(), true);
            is(id + " is up to date", OwnMods.old(mods, app, id), false);
        }
        is("nothing left behind", names(game), "mods");
        is("off", OwnMods.turn(mods, app, "Chef", false, null) && !OwnMods.on(mods, "Chef"), true);
        is("off is out of the game", names(mods), "Bomber Grandmaster Hacker Handyman _Chef");
        is("off twice", OwnMods.turn(mods, app, "Chef", false, null), true);
        write(new File(mods, "_Chef/mine.txt"), "x");
        is("on again without opening it again", OwnMods.turn(mods, app, "Chef", true, null) && new File(mods, "Chef/mine.txt").exists(), true);

        is("nothing old", OwnMods.anyOld(mods, app), false);
        write(new File(mods, "Chef/" + OwnMods.STAMP), "0123");
        OwnMods.turn(mods, app, "Hacker", false, null);
        write(new File(mods, "_Hacker/" + OwnMods.STAMP), "0123");
        is("two are old", OwnMods.anyOld(mods, app), true);
        OwnMods.renew(mods, app, null);
        is("renewed", OwnMods.anyOld(mods, app), false);
        is("what is not in the new one is gone", new File(mods, "Chef/mine.txt").exists(), false);
        is("the one off stays off", names(mods), "Bomber Chef Grandmaster Handyman _Hacker");

        ModZip.wipe(new File(mods, "Bomber"));
        write(new File(mods, "Bomber/description.json"), "{ \"title\": \"b\",\n \"author\": \"espi0207\" }");
        is("by hand: it is mine", OwnMods.on(mods, "Bomber"), true);
        is("by hand: never old", OwnMods.anyOld(mods, app), false);

        ModZip.wipe(new File(mods, "Chef"));
        write(new File(mods, "Chef/description.json"), "{ \"author\": \"somebody\" }");
        is("somebody else's is not mine", OwnMods.on(mods, "Chef") || OwnMods.is(mods, new File(mods, "Chef")), false);
        is("its place is taken", OwnMods.turn(mods, app, "Chef", true, null), false);
        is("and it is left as it was", names(new File(mods, "Chef")), "description.json");

        OwnMods.turn(mods, app, "Hacker", true, null);
        write(new File(mods, "Hacker/" + OwnMods.STAMP), "0123");
        OwnMods.Source cut = f -> f.endsWith(".zip") ? new ByteArrayInputStream(new byte[1000]) : app.open(f);
        String said = "";
        try { OwnMods.renew(mods, cut, null); } catch (ModZip.Bad e) { said = e.why.name(); }
        is("a broken one is not put in", said, "BROKEN");
        is("and the one there stays", new File(mods, "Hacker/data").isDirectory() && names(game).equals("mods"), true);
        ModZip.wipe(game);
        System.out.println(bad == 0 ? "good  OwnModsTest, " + n + " checks" : bad + " bad of " + n);
        if (bad > 0) System.exit(1);
    }
}
