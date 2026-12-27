/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * What a save has of the classes in OwnMods, and the same save without them.
 *
 * Without a class that a save uses, the game keeps the save as it is (it writes the names back, known or not), but it closes
 * when it needs one: on pausing, which draws the collars unlocked, and on starting a fight. So the app looks before playing,
 * and a save for a computer without these mods can go out clean: each cat with the class of the game that is most like the one
 * it had, and abilities and passives of that class. Only copies are changed, and only if everything in them reads as expected.
 */
final class SaveMods {
    private SaveMods() { }

    /** Of each class of ours: its name, how its abilities and passives begin, and what the game has in its place. */
    private static final String[][] CLASSES = {
        { "Hacker", "Hk", "Mage", "BasicMagicShortRanged" }, { "Grandmaster", "Gm", "Fighter", "BasicMelee_Fighter" }, { "Chef", "Cf", "Medic", "BasicMedicMelee" },
        { "Handyman", "Cz", "Tank", "BasicTankMelee" }, { "Bomber", "Bm", "Hunter", "BasicRanged_Hunter" } };
    /** By class of the game: eight abilities (all have an improved one, with a 2) and four passives. */
    private static final String[][] INSTEAD = {
        { "Mage", "MagicMissile Fireball FreezeRay Warp Surf WindSlash Absorb Bolt", "Micronaps HolyMantel Shrapnel BurningPaws" },
        { "Fighter", "FurySwipes Dash Spin Confront FirePunch SideSlash Exert Counter", "BloodLust Avenger Scars KillsHeal" },
        { "Medic", "RangedHeal Rally Prayer FriendOrFoe HolyWeapon Zealot OpenWounds Cleanse", "HealingAura NaturalHealer Blessed TopOff" },
        { "Tank", "TankSwap Toss BellyFlop BatterUp Chew ThrowShield DrawAttention BodyGuard", "Thorns HeavyHanded SlackOff Scabs" },
        { "Hunter", "SpawnPooterFriend BrambleShot SpawnBaitTrap BearTrap TerrainWalk NeedleShot ScatterShot HeavyShot", "TakeAim HuntersBoon Quiver SplitShot" },
        { "Colorless", "Block Rest Brace Roll SharpenClaws Reach Ponder Focus", "SelfAssured Amped Furious Careful" } };

    /** The class of ours that a name in a save belongs to, or null. */
    static String owner(String w) {
        for (String[] c : CLASSES)
            if (w.equals(c[0]) || w.equals("STARTER_PLACEHOLDER_" + c[0]) || w.length() > 2 && w.startsWith(c[1]) && w.charAt(2) >= 'A' && w.charAt(2) <= 'Z') return c[0];
        return null;
    }
    /** Is it a name of one of the classes to take out? */
    private static boolean of(Set<String> gone, String w) { String c = owner(w); return c != null && gone.contains(c); }
    static Set<String> all() { Set<String> s = new TreeSet<>(); for (String[] c : CLASSES) s.add(c[0]); return s; }
    private static String[] of(String[][] t, String name) { for (String[] r : t) if (r[0].equals(name)) return r; return null; }

    // ------------------------------------------------------------ the pieces of a save

    private static final class Word { final int at, end; final String s; Word(int a, int e, String t) { at = a; end = e; s = t; } }

    /** The word at o: u64 length and letters; null if there is none. */
    private static Word word(ByteBuffer b, int o, int least) {
        if (o < 0 || o + 8 > b.capacity()) return null;
        long n = b.getLong(o);
        if (n < least || n > 80 || o + 8 + n > b.capacity()) return null;
        for (int i = 0; i < n; i++) { byte c = b.get(o + 8 + i); if (c < 32 || c > 126) return null; }
        return new Word(o, o + 8 + (int) n, new String(b.array(), o + 8, (int) n, StandardCharsets.US_ASCII));
    }
    private static List<Word> words(byte[] x) {
        ByteBuffer b = ByteBuffer.wrap(x).order(ByteOrder.LITTLE_ENDIAN);
        List<Word> l = new ArrayList<>();
        for (int o = 0; o + 8 < x.length; ) { Word w = word(b, o, 2); if (w == null) o++; else { l.add(w); o = w.end; } }
        return l;
    }
    private static byte[] with(byte[] x, List<Word> at, List<String> now) {
        ByteArrayOutputStream o = new ByteArrayOutputStream(x.length + 64);
        int from = 0;
        for (int i = 0; i < at.size(); i++) {
            byte[] s = now.get(i).getBytes(StandardCharsets.US_ASCII);
            o.write(x, from, at.get(i).at - from);
            o.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(s.length).array(), 0, 8);
            o.write(s, 0, s.length);
            from = at.get(i).end;
        }
        o.write(x, from, x.length - from);
        return o.toByteArray();
    }

    /** A cat as it is in the table: u32 size and an LZ4 block. */
    static byte[] open(byte[] raw) throws IOException {
        int size = raw == null || raw.length < 8 ? 0 : ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).getInt(0);
        byte[] x = size <= 24 || size > 1 << 20 ? null : MewSave.lz4(raw, 4, size);
        if (x == null) throw new IOException("a cat that does not open");
        return x;
    }
    /** The other way round, with nothing compressed: the game reads it the same and writes it its own way the next time. */
    static byte[] close(byte[] x) {
        ByteArrayOutputStream o = new ByteArrayOutputStream(x.length + 32);
        o.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(x.length).array(), 0, 4);
        if (x.length < 15) o.write(x.length << 4);
        else { o.write(0xF0); int n = x.length - 15; for (; n >= 255; n -= 255) o.write(255); o.write(n); }
        o.write(x, 0, x.length);
        return o.toByteArray();
    }

    // ------------------------------------------------------------ what it has

    /** The classes of ours in a cat already open. */
    static Set<String> inCat(byte[] x) {
        Set<String> s = new TreeSet<>();
        for (Word w : words(x)) { String c = owner(w.s); if (c != null) s.add(c); }
        return s;
    }

    /** The collars unlocked: files('unlocks') is u32 version, u64 n and n names, and then other lists. */
    static List<String> collars(byte[] d) throws IOException {
        List<String> l = new ArrayList<>();
        for (Word w : list(d, 4)) l.add(w.s);
        if (!l.contains("Colorless")) throw new IOException("unlocks");
        return l;
    }
    private static List<Word> list(byte[] d, int o) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        long n = o + 8 > d.length ? -1 : b.getLong(o);
        if (n < 0 || n > 500) throw new IOException("a list");
        List<Word> l = new ArrayList<>();
        o += 8;
        for (int i = 0; i < n; i++) { Word w = word(b, o, 1); if (w == null) throw new IOException("a list"); l.add(w); o = w.end; }
        return l;
    }

    // ------------------------------------------------------------ without it

    /** The cat with a class, abilities and passives of the game where it had those of the classes in `gone`; the same array if it had none. */
    static byte[] cleanCat(byte[] x, Set<String> gone) throws IOException {
        if (java.util.Collections.disjoint(inCat(x), gone)) return x;
        List<Word> w = words(x);
        int dm = -1, last = w.size() - 1;
        for (int i = 0; i <= last; i++) if (w.get(i).s.equals("DefaultMove")) { if (dm >= 0) throw new IOException("two moves"); dm = i; }
        if (dm < 0 || last - dm < 14) throw new IOException("a cat of another kind");
        String[] mine = gone.contains(w.get(last).s) ? of(CLASSES, w.get(last).s) : null, theirs = mine != null ? mine : of(CLASSES, w.get(last).s);
        String[] in = of(INSTEAD, theirs != null ? theirs[2] : w.get(last).s);
        if (in == null) in = of(INSTEAD, "Colorless");
        Set<String> has = new HashSet<>();
        for (Word k : w) has.add(k.s);
        List<Word> at = new ArrayList<>();
        List<String> now = new ArrayList<>();
        java.util.Map<String, String> was = new java.util.HashMap<>();
        for (int i = 0; i <= last; i++) {
            String s = w.get(i).s, to;
            if (!of(gone, s)) continue;
            if (i == last) to = mine[2];
            else if (i == dm + 1) to = mine != null ? mine[3] : "BasicMelee";
            else if (i > dm + 1 && i < dm + 14) {
                to = was.get(s);
                boolean ability = i < dm + 10, two = ability && s.endsWith("2");
                if (to == null) for (String t : in[ability ? 1 : 2].split(" ")) if (!has.contains(t) && !has.contains(t + "2")) { to = two ? t + "2" : t; break; }
                if (to == null) throw new IOException("nothing left to put");
                has.add(to);
                was.put(s, to);
            } else throw new IOException("in another place: " + s);
            at.add(w.get(i));
            now.add(to);
        }
        byte[] r = with(x, at, now);
        if (!java.util.Collections.disjoint(inCat(r), gone) || words(r).size() != w.size()) throw new IOException("not clean");
        return r;
    }

    /** The list at o without our names. */
    private static byte[] without(byte[] d, int o, int before, Set<String> gone) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        long n = b.getLong(o), left = n;
        ByteArrayOutputStream r = new ByteArrayOutputStream(d.length);
        r.write(d, 0, o + 8);
        int p = o + 8;
        for (int i = 0; i < n; i++) {
            Word w = word(b, p + before, 1);
            if (w == null) throw new IOException("a list");
            if (mine(w.s, gone)) left--; else r.write(d, p, w.end - p);
            p = w.end;
        }
        r.write(d, p, d.length - p);
        byte[] x = r.toByteArray();
        ByteBuffer.wrap(x).order(ByteOrder.LITTLE_ENDIAN).putLong(o, left);
        return x;
    }
    private static boolean mine(String s, Set<String> gone) {
        if (of(gone, s)) return true;
        for (String[] c : CLASSES) if (gone.contains(c[0])) { String k = "class_unlock_" + c[0].toLowerCase(java.util.Locale.ROOT); if (s.equals(k) || s.equals(k + "_complete")) return true; }
        return false;
    }

    static byte[] cleanUnlocks(byte[] d, Set<String> gone) throws IOException {
        collars(d);
        byte[] r = without(d, 4, 0, gone);
        for (String s : collars(r)) if (mine(s, gone)) throw new IOException("unlocks");
        return r;
    }

    /** files('adventure_state') of an adventure under way has the class of each one in the team. */
    static byte[] cleanTeam(byte[] d, Set<String> gone) {
        List<Word> at = new ArrayList<>();
        List<String> now = new ArrayList<>();
        for (Word w : words(d)) { String[] c = of(CLASSES, w.s); if (c != null && gone.contains(c[0])) { at.add(w); now.add(c[2]); } }
        return at.isEmpty() ? d : with(d, at, now);
    }

    /** files('npc_progress') remembers which collars Butch has given: a list with a number before each name, and at once another without it. Left as it is if it does not read so. */
    static byte[] cleanProgress(byte[] d, Set<String> gone) {
        ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        List<Word> l = words(d);
        boolean any = false;
        for (Word w : l) any |= mine(w.s, gone) && w.s.startsWith("class_unlock_");
        if (!any) return d;
        for (int o = 0; o + 12 < d.length; o++) {
            long n = b.getLong(o);
            if (n < 1 || n > 500) continue;
            int p = o + 8, seen = 0;
            boolean unlock = false;
            for (; seen < n; seen++) { Word w = word(b, p + 4, 4); if (w == null) break; unlock |= w.s.startsWith("class_unlock_"); p = w.end; }
            if (seen < n || !unlock) continue;
            try {
                list(d, p);
                byte[] r = without(d, p, 0, gone);                    // the second one first: the first stays where it was
                r = without(r, o, 4, gone);
                for (Word w : words(r)) if (mine(w.s, gone) && w.s.startsWith("class_unlock_")) return d;
                return r;
            } catch (IOException e) { /* not this one */ }
        }
        return d;
    }
}
