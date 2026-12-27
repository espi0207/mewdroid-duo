/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** What a save has of the classes in the app, and the save without them. Run with tools/menu_test.sh; with two folders, it cleans the pieces of a real one (tools/clean_save.py). */
public final class SaveModsTest {
    private static final Set<String> ALL = SaveMods.all();
    private static int bad, n;
    private static void is(String what, Object got, Object want) { n++; if (!String.valueOf(want).equals(String.valueOf(got))) { bad++; System.out.println("BAD   " + what + ": " + got + ", not " + want); } }
    interface Try { byte[] go() throws IOException; }
    private static void fails(String what, Try t) { n++; try { t.go(); bad++; System.out.println("BAD   " + what + ": it did not refuse"); } catch (IOException e) { /* right */ } }

    private static byte[] le(int size, long v) { return Arrays.copyOf(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array(), size); }
    private static void put(ByteArrayOutputStream o, String s) { o.writeBytes(le(8, s.length())); o.writeBytes(s.getBytes(StandardCharsets.US_ASCII)); }
    /** A cat with the shape of a real one. words: attack, 4 abilities, 1 more, 4 of birth, 4 passives, items, class. */
    private static byte[] cat(String words) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.writeBytes(new byte[20]); o.writeBytes("Miso\0".getBytes(StandardCharsets.UTF_16LE)); o.writeBytes(le(8, 0)); o.writeBytes(new byte[100]);
        put(o, "male23"); o.writeBytes(new byte[84]); put(o, "none"); put(o, "DefaultMove");
        String[] w = words.split(" ");
        for (int i = 0; i < w.length; i++) { put(o, w[i]); if (i >= 9 && i < 13) o.writeBytes(le(4, 1)); else if (i >= 13) o.writeBytes(new byte[26]); }
        o.writeBytes(new byte[40]);
        return o.toByteArray();
    }
    private static String read(byte[] x) {
        String s = new String(x, StandardCharsets.ISO_8859_1).replaceAll("[^ -~]+", " ");
        return s.substring(s.indexOf("DefaultMove")).trim().replaceAll(" [^A-Za-z]+(?= )", "").replaceAll(" +", " ");
    }
    private static byte[] unlocks(String... l) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.writeBytes(le(4, 3)); o.writeBytes(le(8, l.length)); for (String s : l) put(o, s);
        o.writeBytes(le(8, 1)); put(o, "Suplex");
        return o.toByteArray();
    }

    public static void main(String[] a) throws IOException {
        if (a.length == 2) { real(new File(a[0]), new File(a[1])); return; }
        is("ours", SaveMods.owner("HkPing") + SaveMods.owner("Chef") + SaveMods.owner("GmCheck2") + SaveMods.owner("STARTER_PLACEHOLDER_Bomber"), "HackerChefGrandmasterBomber");
        is("the game's", "" + SaveMods.owner("Fighter") + SaveMods.owner("Bmx") + SaveMods.owner("Hk") + SaveMods.owner("None") + SaveMods.owner("Chew") + SaveMods.owner("Gmail"), "nullnullnullnullnullnull");

        byte[] plain = cat("BasicMelee Block None None None Interchange None None None Leader None None None Colorless");
        is("a cat of the game is left alone", SaveMods.cleanCat(plain, ALL) == plain, true);
        byte[] chef = cat("CfCucharon CfSarten CfVerdura2 Till RangedHeal CfSarten None None None CfMise Cannibal None None WeirdEgg Chef");
        is("whose", SaveMods.inCat(chef), "[Chef]");
        is("a chef", read(SaveMods.cleanCat(chef, ALL)), read(cat("BasicMedicMelee Rally Prayer2 Till RangedHeal Rally None None None HealingAura Cannibal None None WeirdEgg Medic")));
        is("our ability in a cat of the game", read(SaveMods.cleanCat(cat("BasicMelee BmPolvora None None None Interchange None None None None None None None Colorless"), ALL)), read(cat("BasicMelee Block None None None Interchange None None None None None None None Colorless")));
        is("two classes in one cat", read(SaveMods.cleanCat(cat("HkPing GmFork HkWorm None None None None None None GmMaterial None None None Hacker"), ALL)), read(cat("BasicMagicShortRanged MagicMissile Fireball None None None None None None Micronaps None None None Mage")));
        byte[] both = cat("HkPing GmFork HkWorm None None None None None None GmMaterial None None None Hacker");
        is("only one class out", read(SaveMods.cleanCat(both, Set.of("Grandmaster"))), read(cat("HkPing MagicMissile HkWorm None None None None None None Micronaps None None None Hacker")));
        is("another class out", SaveMods.cleanCat(both, Set.of("Chef")) == both, true);
        is("only its collar", SaveMods.collars(SaveMods.cleanUnlocks(unlocks("Colorless", "Chef", "Hacker"), Set.of("Chef"))), "[Colorless, Hacker]");
        fails("our name where it is not expected", () -> SaveMods.cleanCat(cat("BasicMelee Block None None None None None None None None None None None HkThing Colorless"), ALL));
        fails("not a cat", () -> SaveMods.cleanCat("\5\0\0\0\0\0\0\0HkBad...".getBytes(StandardCharsets.ISO_8859_1), ALL));
        for (int size : new int[] { 25, 269, 270, 271, 525, 5000 }) { byte[] x = new byte[size]; new Random(size).nextBytes(x); is("closed and open, " + size, Arrays.equals(x, SaveMods.open(SaveMods.close(x))), true); }
        fails("an empty cat", () -> SaveMods.open(new byte[0]));
        fails("a cat cut short", () -> SaveMods.open(Arrays.copyOf(SaveMods.close(chef), 60)));

        byte[] u = unlocks("Colorless", "Fighter", "Bomber", "Forecaster", "Hacker");
        is("collars", SaveMods.collars(u), "[Colorless, Fighter, Bomber, Forecaster, Hacker]");
        is("collars without ours, and the rest as it was", Arrays.equals(SaveMods.cleanUnlocks(u, ALL), unlocks("Colorless", "Fighter", "Forecaster")), true);
        fails("a list that is not", () -> SaveMods.cleanUnlocks(new byte[] { 3, 0, 0, 0, 90, 0, 0, 0, 0, 0, 0, 0 }, ALL));
        fails("a list cut short", () -> SaveMods.cleanUnlocks(Arrays.copyOf(u, 40), ALL));

        ByteArrayOutputStream p = new ByteArrayOutputStream(), q = new ByteArrayOutputStream();
        for (ByteArrayOutputStream o : List.of(p, q)) {
            boolean all = o == p;
            o.writeBytes(new byte[50]); o.writeBytes(le(8, all ? 3 : 2)); o.writeBytes(le(4, 1)); put(o, "class_unlock_medic"); if (all) { o.writeBytes(le(4, 1)); put(o, "class_unlock_chef"); } o.writeBytes(le(4, 1)); put(o, "class_unlock_tank");
            o.writeBytes(le(8, all ? 2 : 1)); if (all) put(o, "class_unlock_chef_complete"); put(o, "unlock_tracy"); o.writeBytes(le(8, 1)); put(o, "alley"); put(o, "Chef"); o.writeBytes(new byte[20]);
        }
        is("Butch can give it again", Arrays.equals(SaveMods.cleanProgress(p.toByteArray(), ALL), q.toByteArray()), true);
        is("and nothing to do the second time", Arrays.equals(SaveMods.cleanProgress(q.toByteArray(), ALL), q.toByteArray()), true);
        System.out.println(bad == 0 ? "good  SaveModsTest, " + n + " checks" : bad + " bad of " + n);
        if (bad > 0) System.exit(1);
    }

    private static void real(File in, File out) throws IOException {
        for (File f : in.listFiles()) {
            byte[] d = Files.readAllBytes(f.toPath()), r = d;
            switch (f.getName()) {
                case "unlocks": r = SaveMods.cleanUnlocks(d, ALL); break;
                case "adventure_state": r = SaveMods.cleanTeam(d, ALL); break;
                case "npc_progress": r = SaveMods.cleanProgress(d, ALL); break;
                default: byte[] x = SaveMods.open(d), y = SaveMods.cleanCat(x, ALL); r = x == y ? d : SaveMods.close(y);
            }
            if (r != d) Files.write(new File(out, f.getName()).toPath(), r);
        }
    }
}
